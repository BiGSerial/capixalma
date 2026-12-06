"""
Reduz o vocabulário do Qwen3 (151.936 tokens) aos tokens usados em pt-BR, para o aparelho:
menos memória (embedding) e menos cálculo por token gerado (projeção de saída).

Mantém:
- todos os tokens usados pelas formas do dicionário pt-BR expandido (expand_hunspell.py), em
  minúscula, com inicial maiúscula e no início do texto: toda palavra do dicionário é tokenizada
  de forma idêntica ao original;
- tokens com frequência >= --min-count nos corpora sintéticos (build_pt_corpus.py) e nas divisões
  train/validation (a divisão de teste fica de fora, para medir a cobertura), desde que escritos
  só com caracteres do português: outras escritas e idiomas são descartados;
- os 256 tokens de byte (qualquer texto continua tokenizável);
- o fechamento das fusões BPE: se um token fica, as partes que o formam também ficam.
  Com isso, todo texto cuja tokenização original usa só tokens mantidos é tokenizado de forma
  IDÊNTICA pelo tokenizador reduzido;
- os tokens especiais.

Uso: ml/.venv/bin/python ml/scripts/trim_vocab.py --model ml/runs/lora-merged --out ml/runs/lora-trimmed
"""
from __future__ import annotations

import argparse
import collections
import json
import os
import shutil
import sys
from pathlib import Path

os.environ.setdefault("HF_HUB_OFFLINE", "1")
os.environ.setdefault("HF_HUB_DISABLE_TELEMETRY", "1")
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from aacbench.data import load  # noqa: E402
from aacbench.engines import PREFIX  # noqa: E402


def byte_alphabet() -> list[str]:
    bs = list(range(ord("!"), ord("~") + 1)) + list(range(ord("¡"), ord("¬") + 1)) + list(range(ord("®"), ord("ÿ") + 1))
    cs, n = bs[:], 0
    for b in range(256):
        if b not in bs:
            bs.append(b)
            cs.append(256 + n)
            n += 1
    return [chr(c) for c in cs]


PT_CHARS = set("abcdefghijklmnopqrstuvwxyzáàâãéêíóôõúüç" "ABCDEFGHIJKLMNOPQRSTUVWXYZÁÀÂÃÉÊÍÓÔÕÚÜÇ" "0123456789"
               " \t\n.,;:!?¡¿'\"()[]{}-–—…/\\@#$%&*+=<>_|~^`ºª°§€£“”‘’«»")


def portuguese_script(text: str) -> bool:
    return bool(text) and all(ch in PT_CHARS for ch in text)


def texts(examples) -> list[str]:
    out = []
    for e in examples:
        out.append(PREFIX + e.draft.rstrip())
        out.extend(PREFIX + t for t in e.targets())
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", default=str(ROOT / "runs/lora-merged"))
    ap.add_argument("--out", default=str(ROOT / "runs/lora-trimmed"))
    ap.add_argument("--corpus", nargs="+", default=[str(ROOT / f"runs/vocab/{n}.txt") for n in
                                                     ("corpus", "corpus-base", "corpus-contexts", "corpus-topics")])
    ap.add_argument("--min-count", type=int, default=3)
    ap.add_argument("--dict-counts", default=str(ROOT / "runs/vocab/dict-token-counts.json"),
                    help="contagens de tokens das formas do dicionário ('' para não usar)")
    ap.add_argument("--holdout", default=str(ROOT / "benchmarks/vocab-holdout.v1.txt"))
    args = ap.parse_args()

    from transformers import AutoTokenizer

    src = Path(args.model)
    tok = AutoTokenizer.from_pretrained(src, local_files_only=True)
    tj = json.loads((src / "tokenizer.json").read_text())
    vocab: dict[str, int] = tj["model"]["vocab"]
    merges = [tuple(m) if isinstance(m, list) else tuple(m.split(" ")) for m in tj["model"]["merges"]]
    id2tok = {i: t for t, i in vocab.items()}
    specials = {a["id"]: a["content"] for a in tj["added_tokens"]}

    seed = load(ROOT / "benchmarks/aac-ptbr-seed.v2.jsonl")
    adv = load(ROOT / "benchmarks/aac-ptbr-adversarial.v1.jsonl")
    lines = [PREFIX]
    for c in args.corpus:
        lines += [PREFIX + l.rstrip("\n") for l in open(c, encoding="utf-8") if l.strip()]
    lines += texts([e for e in seed if e.split != "test"])
    counts = collections.Counter()
    for ids in tok(lines, add_special_tokens=False)["input_ids"]:
        counts.update(ids)

    def decoded(i):
        return tok.decode([i])
    keep = {i for i, c in counts.items() if c >= args.min_count and i in id2tok and portuguese_script(decoded(i))}
    from_corpus = len(keep)
    from_dict = 0
    if args.dict_counts:
        dict_ids = {int(i) for i in json.loads(Path(args.dict_counts).read_text())}
        from_dict = len(dict_ids)
        keep |= {i for i in dict_ids if i in id2tok}
    keep |= {vocab[ch] for ch in byte_alphabet() if ch in vocab}
    parts = {a + b: (a, b) for a, b in merges}
    stack = [id2tok[i] for i in keep]
    while stack:
        t = stack.pop()
        if t in parts:
            for p in parts[t]:
                if vocab[p] not in keep:
                    keep.add(vocab[p])
                    stack.append(p)
    old_ids = sorted(keep) + sorted(specials)
    new_id = {o: n for n, o in enumerate(old_ids)}

    # Cobertura na divisão de teste e nos adversariais (não usados na seleção).
    def coverage(exs):
        total = miss = 0
        for ids in tok(texts(exs), add_special_tokens=False)["input_ids"]:
            total += len(ids)
            miss += sum(i not in new_id for i in ids)
        return 1 - miss / total, total
    cov_test = coverage([e for e in seed if e.split == "test"])
    cov_adv = coverage(adv)
    holdout = [l.strip() for l in open(args.holdout, encoding="utf-8") if l.strip() and not l.startswith("#")]
    h_total = h_miss = 0
    for ids in tok([PREFIX + h for h in holdout], add_special_tokens=False)["input_ids"]:
        h_total += len(ids)
        h_miss += sum(i not in new_id for i in ids)

    # Tokenizador reduzido.
    tj["model"]["vocab"] = {id2tok[o]: new_id[o] for o in sorted(keep)}
    tj["model"]["merges"] = [[a, b] for a, b in merges
                             if a in tj["model"]["vocab"] and b in tj["model"]["vocab"] and a + b in tj["model"]["vocab"]]
    for a in tj["added_tokens"]:
        a["id"] = new_id[a["id"]]
    out = Path(args.out)
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    (out / "tokenizer.json").write_text(json.dumps(tj, ensure_ascii=False))
    tc = json.loads((src / "tokenizer_config.json").read_text())
    if "added_tokens_decoder" in tc:
        tc["added_tokens_decoder"] = {str(new_id[int(k)]): v for k, v in tc["added_tokens_decoder"].items()}
    (out / "tokenizer_config.json").write_text(json.dumps(tc, ensure_ascii=False, indent=2))
    for name in ("config.json", "generation_config.json"):
        if not (src / name).exists():
            continue
        c = json.loads((src / name).read_text())
        for key in ("bos_token_id", "eos_token_id", "pad_token_id"):
            v = c.get(key)
            if isinstance(v, int) and v in new_id:
                c[key] = new_id[v]
            elif isinstance(v, list):
                c[key] = [new_id[x] for x in v if x in new_id]
        if name == "config.json":
            c["vocab_size"] = len(old_ids)
        (out / name).write_text(json.dumps(c, indent=2))
    if (src / "chat_template.jinja").exists():
        shutil.copy(src / "chat_template.jinja", out / "chat_template.jinja")

    # Pesos: só as linhas mantidas do embedding (e da saída, se não for compartilhada).
    from safetensors.torch import load_file, save_file
    import torch
    sd = load_file(str(src / "model.safetensors"))
    idx = torch.tensor(old_ids)
    for k in list(sd):
        if k.endswith("embed_tokens.weight") or k == "lm_head.weight":
            sd[k] = sd[k][idx].contiguous()
    save_file(sd, str(out / "model.safetensors"), metadata={"format": "pt"})
    (out / "vocab_map.json").write_text(json.dumps({"old_ids": old_ids}))

    # Verificação: tokenização idêntica (após remapear) em todo texto coberto.
    small = AutoTokenizer.from_pretrained(out, local_files_only=True)
    checked = same = 0
    for t in texts(seed) + texts(adv) + [PREFIX + h for h in holdout] + lines[:5000]:
        a = tok(t, add_special_tokens=False)["input_ids"]
        if all(i in new_id for i in a):
            checked += 1
            same += [new_id[i] for i in a] == small(t, add_special_tokens=False)["input_ids"]
    report = {
        "vocab_original": len(vocab) + len(specials),
        "vocab_reduzido": len(old_ids),
        "min_count_corpus": args.min_count,
        "tokens_do_corpus": from_corpus,
        "tokens_do_dicionario": from_dict,
        "corpus_linhas": len(lines),
        "cobertura_tokens_teste": round(cov_test[0], 4),
        "cobertura_tokens_adversariais": round(cov_adv[0], 4),
        "cobertura_tokens_holdout_amigos_familia_trabalho": round(1 - h_miss / h_total, 4),
        "tokenizacao_identica": f"{same}/{checked}",
    }
    (out / "trim_report.json").write_text(json.dumps(report, indent=2, ensure_ascii=False))
    print(json.dumps(report, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
