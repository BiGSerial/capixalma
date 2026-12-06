"""Motores comparados. Todos recebem só o rascunho (sem metadados do conjunto)."""
from __future__ import annotations

import os
import subprocess
import time
from pathlib import Path

# Nenhum acesso à rede durante o benchmark.
os.environ.setdefault("HF_HUB_OFFLINE", "1")
os.environ.setdefault("HF_HUB_DISABLE_TELEMETRY", "1")
# transformers 5 baixa e executa kernels do Hub por padrão; desligado para reprodutibilidade.
os.environ["USE_HUB_KERNELS"] = "NO"

PREFIX = "Mensagens curtas em português do Brasil, escritas por uma pessoa durante uma conversa do dia a dia.\nMensagem: "
INSTRUCTION = "Escreva uma mensagem curta em português do Brasil, como numa conversa do dia a dia."
SENTENCE_END = ".!?"
# Conectivos que não podem ficar soltos no fim de uma frase cortada ("de um copo de" → "de um copo").
# Mesma lista de engine/prediction/.../neural/NeuralContinuations.kt.
DANGLING = frozenset("de do da dos das em no na nos nas com para pra por pelo pela a o as os um uma ao à aos às que e ou meu minha sem".split())


def drop_dangling(body: list[str]) -> list[str]:
    while len(body) > 1 and body[-1].lower() in DANGLING:
        body = body[:-1]
    return body


class Timed:
    """Mede a latência de cada chamada e guarda em memória as respostas (o mesmo estado reaparece na simulação)."""

    def __init__(self):
        self.latencies_ms: list[float] = []
        self._cache: dict[tuple[str, int], list[str]] = {}

    def suggest(self, text: str, k: int) -> list[str]:
        key = (text, k)
        if key not in self._cache:
            start = time.perf_counter()
            self._cache[key] = self._suggest(text, k)
            self.latencies_ms.append((time.perf_counter() - start) * 1000)
        return self._cache[key]

    def _suggest(self, text: str, k: int) -> list[str]:  # pragma: no cover
        raise NotImplementedError


class LexicalEngine(Timed):
    """Motor do app (ADR 0008) via LexicalStdioServer; pontuação fica com a linha fixa da UI."""

    name = "lexical"

    def __init__(self, classpath_file: str | Path):
        super().__init__()
        cp = Path(classpath_file).read_text().strip()
        self._proc = subprocess.Popen(
            ["java", "-cp", cp, "br.com.capixalma.engine.prediction.bench.LexicalStdioServerKt"],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True, encoding="utf-8", bufsize=1,
        )

    def _suggest(self, text: str, k: int) -> list[str]:
        assert self._proc.stdin and self._proc.stdout
        self._proc.stdin.write(f"{k}\t{text.replace(chr(10), '\\n')}\n")
        self._proc.stdin.flush()
        line = self._proc.stdout.readline().rstrip("\n")
        out = []
        for item in filter(None, line.split("\t")):
            kind, _, applied = item.split("\x1f")
            if kind != "PUNCTUATION":
                out.append(applied.replace("\\n", "\n"))
        return out[:k]

    def close(self):
        self._proc.terminate()


def cut(continuation: str, truncated: bool = True) -> str:
    """
    Corta a geração na primeira quebra de linha ou fim de frase (não gera várias mensagens).
    Se parou pelo limite de tokens sem fim de frase, descarta a última palavra (pode estar pela metade).
    """
    text = continuation.split("\n", 1)[0]
    for i, ch in enumerate(text):
        if ch in SENTENCE_END and (i + 1 == len(text) or text[i + 1] == " "):
            return text[: i + 1]
    text = text.rstrip()
    if truncated and " " in text.strip():
        text = text[: text.rstrip().rfind(" ")]
    return text.rstrip(" ,;:")


def mix(text: str, continuations: list[str], k: int) -> list[str]:
    """
    Alternativas de comprimentos diferentes (documento de preparação): intercala a melhor
    continuação inteira com a próxima palavra isolada, para que um erro no fim da frase
    não impeça aproveitar o começo.
    """
    phrases, words = [], []
    for c in continuations:
        if not c.strip():
            continue
        applied = text + c
        if applied.rstrip() == text.rstrip():
            continue
        if applied not in phrases:
            phrases.append(applied)
        first = c.lstrip().split(" ", 1)[0]
        lead = c[: len(c) - len(c.lstrip())]
        word = text + lead + first.rstrip(",;:.!?") + " "
        if first.strip(",;:.!?") and word not in words and word.rstrip() != applied.rstrip() and word.rstrip() != text.rstrip():
            words.append(word)
    out: list[str] = []
    for i in range(max(len(phrases), len(words))):
        for source in (phrases, words):
            if i < len(source) and source[i] not in out:
                out.append(source[i])
    return out[:k]


class HFEngine(Timed):
    """
    Qwen3-0.6B local (transformers). Modos:
    - base: modelo pré-treinado com moldura mínima de completação (zero-shot);
    - instruct: modelo pós-treinado, instrução enxuta, raciocínio desligado, resposta pré-preenchida com o rascunho;
    - lora: base + adaptador LoRA treinado em ml/scripts/train_lora.py.
    Busca em feixe determinística; nenhuma rede é usada (local_files_only).
    """

    def __init__(self, name: str, model_dir: str, mode: str, adapter: str | None = None, device: str = "cuda",
                 dtype: str = "bfloat16", max_new_tokens: int = 20, quantize_int8: bool = False,
                 decoding: str = "beam", max_words: int = 4, branches: int = 6, threads: int | None = None):
        import torch
        from transformers import AutoModelForCausalLM, AutoTokenizer

        super().__init__()
        self.name, self.mode, self.max_new_tokens = name, mode, max_new_tokens
        self.decoding, self.max_words, self.branches = decoding, max_words, branches
        self.torch = torch
        if threads:
            torch.set_num_threads(threads)
        # Custo por chamada, comparável entre máquinas: tokens processados (prefill + gerados).
        self.prefill_tokens: list[int] = []
        self.generated_tokens: list[int] = []
        self.tok = AutoTokenizer.from_pretrained(model_dir, local_files_only=True)
        torch_dtype = getattr(torch, dtype)
        model = AutoModelForCausalLM.from_pretrained(model_dir, dtype=torch_dtype, local_files_only=True)
        if adapter:
            from peft import PeftModel

            model = PeftModel.from_pretrained(model, adapter).merge_and_unload()
        if quantize_int8:
            # Aproximação de qualidade int8 na CPU; não representa o runtime Android.
            model = torch.ao.quantization.quantize_dynamic(model.float(), {torch.nn.Linear}, dtype=torch.qint8)
        self.model = model.to(device).eval()
        self.device = device
        # Aquecimento (kernels CUDA, cache): fora das medições de latência.
        self._suggest("Oi", 3)
        self.prefill_tokens.clear()
        self.generated_tokens.clear()
        if device.startswith("cuda"):
            torch.cuda.reset_peak_memory_stats()

    def prompt(self, text: str) -> str:
        draft = text.rstrip(" ")
        if self.mode == "instruct":
            chat = self.tok.apply_chat_template(
                [{"role": "user", "content": INSTRUCTION}], tokenize=False, add_generation_prompt=True, enable_thinking=False,
            )
            return chat + draft
        return PREFIX + draft

    def _suggest(self, text: str, k: int) -> list[str]:
        if self.decoding == "branch":
            return self._branch(text, k)
        torch = self.torch
        base = text.rstrip(" ")
        ids = self.tok(self.prompt(text), return_tensors="pt").to(self.device)
        self.prefill_tokens.append(ids["input_ids"].shape[1])
        beams = max(4, k * 2)
        with torch.inference_mode():
            out = self.model.generate(
                **ids, do_sample=False, num_beams=beams, num_return_sequences=beams, max_new_tokens=self.max_new_tokens,
                pad_token_id=self.tok.eos_token_id, early_stopping=True,
            )
        new = out[:, ids["input_ids"].shape[1]:]
        self.generated_tokens.append(int(new.numel()))
        conts = []
        eos = self.tok.eos_token_id
        for row, seq in zip(new, self.tok.batch_decode(new, skip_special_tokens=True)):
            truncated = bool((row != eos).all()) and len(row) >= self.max_new_tokens
            c = cut(seq, truncated)
            if c.strip() and c not in conts:
                conts.append(c)
        return mix(base, conts, k)

    def _branch(self, text: str, k: int) -> list[str]:
        """
        Decodificação por ramos, pensada para o tablet:
        1 prefill (com cache KV) → as `branches` primeiras palavras/tokens mais prováveis →
        cada ramo estendido de forma gulosa, em lote, por poucos tokens, até `max_words`
        palavras ou fim de frase. Custo fixo e baixo (prefill + branches × max_new_tokens),
        determinístico, e cada sugestão começa diferente (sem quase-duplicatas).
        """
        torch = self.torch
        base = text.rstrip(" ")
        ids = self.tok(self.prompt(text), return_tensors="pt").to(self.device)["input_ids"]
        self.prefill_tokens.append(ids.shape[1])
        with torch.inference_mode():
            out = self.model(input_ids=ids, use_cache=True)
            probs = torch.softmax(out.logits[0, -1].float(), dim=-1)
            first: list[int] = []
            for tid in torch.topk(probs, self.branches * 3).indices.tolist():
                piece = self.tok.decode([tid])
                if tid in self.tok.all_special_ids or "\n" in piece or not piece.strip():
                    continue
                first.append(tid)
                if len(first) == self.branches:
                    break
            if not first:
                return []
            past = out.cache
            for layer in getattr(past, "layers", []):
                layer.batch_repeat_interleave(len(first))
            seqs = [[t] for t in first]
            cur = torch.tensor(first, device=self.device).view(-1, 1)
            done = [False] * len(first)
            generated = len(first)
            for _ in range(self.max_new_tokens - 1):
                o = self.model(input_ids=cur, cache=past, use_cache=True)
                past = o.cache
                nxt = o.logits[:, -1].argmax(-1)
                generated += len(first)
                for i, t in enumerate(nxt.tolist()):
                    if done[i]:
                        continue
                    seqs[i].append(t)
                    piece = self.tok.decode(seqs[i])
                    words = piece.strip().split()
                    if (t in self.tok.all_special_ids or "\n" in piece or piece.rstrip()[-1:] in SENTENCE_END
                            or len(words) > self.max_words):
                        done[i] = True
                if all(done):
                    break
                cur = nxt.view(-1, 1)
        self.generated_tokens.append(generated)
        conts = []
        for seq, finished in zip(seqs, done):
            piece = self.tok.decode(seq, skip_special_tokens=True).split("\n", 1)[0]
            lead = piece[: len(piece) - len(piece.lstrip())]
            body = piece.strip().split()
            ended = piece.rstrip()[-1:] in SENTENCE_END
            truncated = len(body) > self.max_words or (not finished and not ended and len(body) > 1)
            if len(body) > self.max_words:
                # Parou porque começou uma palavra além do limite: as max_words primeiras estão completas.
                body = body[: self.max_words]
            elif not finished and not ended and len(body) > 1:
                # Parou pelo limite de tokens: a última palavra pode estar pela metade.
                body = body[:-1]
            if truncated:
                body = drop_dangling(body)
            c = (lead + " ".join(body)).rstrip(" ,;:")
            if c.strip() and c not in conts:
                conts.append(c)
        return mix(base, conts, k)

    def cost(self) -> dict:
        n = max(1, len(self.prefill_tokens))
        return {"prefill_tokens_mean": round(sum(self.prefill_tokens) / n, 1),
                "generated_tokens_mean": round(sum(self.generated_tokens) / n, 1)}

    def peak_memory_mb(self) -> float | None:
        if self.device.startswith("cuda"):
            return self.torch.cuda.max_memory_allocated() / 2**20
        return None
