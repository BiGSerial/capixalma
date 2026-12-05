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
        if applied not in phrases:
            phrases.append(applied)
        first = c.lstrip().split(" ", 1)[0]
        lead = c[: len(c) - len(c.lstrip())]
        word = text + lead + first.rstrip(",;:")
        if word not in words and word != applied:
            words.append(word + " ")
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
                 dtype: str = "bfloat16", max_new_tokens: int = 20, quantize_int8: bool = False):
        import torch
        from transformers import AutoModelForCausalLM, AutoTokenizer

        super().__init__()
        self.name, self.mode, self.max_new_tokens = name, mode, max_new_tokens
        self.torch = torch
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
        torch = self.torch
        base = text.rstrip(" ")
        ids = self.tok(self.prompt(text), return_tensors="pt").to(self.device)
        beams = max(4, k * 2)
        with torch.inference_mode():
            out = self.model.generate(
                **ids, do_sample=False, num_beams=beams, num_return_sequences=beams, max_new_tokens=self.max_new_tokens,
                pad_token_id=self.tok.eos_token_id, early_stopping=True,
            )
        new = out[:, ids["input_ids"].shape[1]:]
        conts = []
        eos = self.tok.eos_token_id
        for row, seq in zip(new, self.tok.batch_decode(new, skip_special_tokens=True)):
            truncated = bool((row != eos).all()) and len(row) >= self.max_new_tokens
            c = cut(seq, truncated)
            if c.strip() and c not in conts:
                conts.append(c)
        return mix(base, conts, k)

    def peak_memory_mb(self) -> float | None:
        if self.device.startswith("cuda"):
            return self.torch.cuda.max_memory_allocated() / 2**20
        return None
