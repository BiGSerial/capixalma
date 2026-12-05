#!/usr/bin/env python3
"""Valida os conjuntos JSONL do benchmark (somente biblioteca padrão)."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from aacbench.data import load, sha256, validate  # noqa: E402

paths = sys.argv[1:] or ["ml/benchmarks/aac-ptbr-seed.v2.jsonl", "ml/benchmarks/aac-ptbr-adversarial.v1.jsonl"]
errors = validate(paths)
if errors:
    for e in errors:
        print("ERRO", e)
    sys.exit(1)
for p in paths:
    examples = load(p)
    counts = {}
    for e in examples:
        counts[e.split] = counts.get(e.split, 0) + 1
    print(f"{p}: {len(examples)} exemplos {counts} sha256={sha256(p)[:16]}")
