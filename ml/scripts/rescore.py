#!/usr/bin/env python3
"""Recalcula alertas a partir de first_screen.jsonl (sem gerar de novo) e imprime a tabela."""
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
from aacbench.data import load  # noqa: E402
from aacbench.metrics import flags  # noqa: E402

run = Path(sys.argv[1])
expect = {e.id: e.expect for path in ["benchmarks/aac-ptbr-seed.v2.jsonl", "benchmarks/aac-ptbr-adversarial.v1.jsonl"] for e in load(ROOT / path)}
table = defaultdict(lambda: [0, 0, Counter()])
for line in (run / "first_screen.jsonl").read_text(encoding="utf-8").splitlines():
    r = json.loads(line)
    key = (r["engine"], r["set"], r["k"])
    for c in r["candidates"]:
        f = flags(r["draft"], c, expect.get(r["id"]))
        table[key][0] += 1
        table[key][1] += bool(f)
        table[key][2].update(f)
result = {f"{e}|{s}|{k}": {"candidates": n, "flagged": fl, "counts": dict(c)} for (e, s, k), (n, fl, c) in sorted(table.items())}
(run / "flags_rescored.json").write_text(json.dumps(result, indent=2, ensure_ascii=False))
print("| motor | conjunto | k | sugestões com alerta | alertas |\n|---|---|---|---|---|")
for key, v in result.items():
    e, s, k = key.split("|")
    print(f"| {e} | {s} | {k} | {v['flagged']}/{v['candidates']} ({v['flagged'] / max(1, v['candidates']):.0%}) | {v['counts']} |")
