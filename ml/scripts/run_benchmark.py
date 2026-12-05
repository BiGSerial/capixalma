#!/usr/bin/env python3
"""
Benchmark reproduzível: preditor lexical do app × Qwen3-0.6B (base, instruct, LoRA).

Saídas em --out (fora do Git): results.json, first_screen.jsonl (todas as sugestões da
primeira tela, para leitura humana) e report.md. Nenhum upload; rede desligada.
"""
import argparse
import json
import os
import platform
import sys
import time
from pathlib import Path

os.environ["HF_HUB_OFFLINE"] = "1"
os.environ["USE_HUB_KERNELS"] = "NO"
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
from aacbench.data import load, sha256  # noqa: E402
from aacbench.metrics import chrf, flags, near_duplicates, percentile, simulate, useful  # noqa: E402

LOCK = json.loads((ROOT / "models.lock.json").read_text())


def model_dir(key):
    m = LOCK["models"][key]
    return str(ROOT / "models" / f"{m['repo'].split('/')[1]}@{m['revision'][:12]}")


_shared = {}


def make_engine(name, args):
    from aacbench.contract import Filtered, Hybrid
    from aacbench.engines import HFEngine, LexicalEngine

    def lora_branch(device="cuda", dtype="bfloat16", threads=None):
        return HFEngine("lora-branch", model_dir("qwen3-0.6b-base"), "base", adapter=args.adapter, decoding="branch",
                        max_new_tokens=args.max_new_tokens, max_words=args.max_words, branches=args.branches,
                        device=device, dtype=dtype, threads=threads)

    if name == "lexical":
        return LexicalEngine(args.classpath)
    if name == "base":
        return HFEngine(name, model_dir("qwen3-0.6b-base"), "base")
    if name == "instruct":
        return HFEngine(name, model_dir("qwen3-0.6b"), "instruct")
    if name == "lora":
        return HFEngine(name, model_dir("qwen3-0.6b-base"), "base", adapter=args.adapter)
    if name == "lora-branch":
        return lora_branch()
    if name == "lora-branch-filtered":
        return Filtered(lora_branch(), name)
    if name == "base-branch-filtered":
        return Filtered(HFEngine("base-branch", model_dir("qwen3-0.6b-base"), "base", decoding="branch",
                                 max_new_tokens=args.max_new_tokens, max_words=args.max_words, branches=args.branches), name)
    if name == "hybrid":
        return Hybrid(LexicalEngine(args.classpath), Filtered(lora_branch(), "lora-branch-filtered"), name)
    if name == "lora-branch-cpu4":
        # Aproximação de custo em CPU com 4 threads (fp32); não é o runtime do tablet.
        return Filtered(lora_branch(device="cpu", dtype="float32", threads=4), name)
    if name.startswith("lora-gguf-"):
        # Ex.: lora-gguf-Q4_K_M: modelo convertido/quantizado pelo llama.cpp (ml/runs/gguf).
        from aacbench.llamacpp import GGUFEngine
        quant = name.removeprefix("lora-gguf-")
        return Filtered(GGUFEngine(name, str(ROOT / "vendor/llama.cpp/build-host/bin/llama-server"),
                                   str(ROOT / f"runs/gguf/lora-{quant}.gguf"), branches=args.branches,
                                   max_new_tokens=args.max_new_tokens, max_words=args.max_words), name)
    if name == "base-int8-cpu":
        return HFEngine(name, model_dir("qwen3-0.6b-base"), "base", device="cpu", dtype="float32", quantize_int8=True)
    raise SystemExit(f"motor desconhecido: {name}")


def first_screen(engine, e, k):
    start = e.draft + " " if e.draft and not e.draft.endswith(" ") and e.join_mode != "none" and not all(
        c.startswith(tuple(",.;:!?")) for c in e.continuations) else e.draft
    return start, engine.suggest(start, k)


def evaluate(engine, examples, ks):
    out = {}
    for k in ks:
        actions = keyboard = picks = targets = 0
        useful_n = dup_n = 0
        chrfs, flagged, flag_counts, screens = [], 0, {}, []
        candidates_total = 0
        for e in examples:
            start, cands = first_screen(engine, e, k)
            refs = e.targets()
            if refs:
                useful_n += useful(cands, start, refs)
                best = max((chrf(c[len(start):].strip(), r[len(start):].strip()) for c in cands for r in refs), default=0.0)
                chrfs.append(best)
            dup_n += near_duplicates(cands, start)
            for c in cands:
                candidates_total += 1
                f = flags(start, c, e.expect)
                flagged += bool(f)
                for x in f:
                    flag_counts[x] = flag_counts.get(x, 0) + 1
            screens.append({"id": e.id, "k": k, "draft": start, "candidates": cands,
                            "flags": [flags(start, c, e.expect) for c in cands]})
            for t in refs:
                kb = simulate(None, e.draft, t, k)["actions"]
                r = simulate(engine.suggest, e.draft, t, k)
                actions += r["actions"]
                keyboard += kb
                picks += r["picks"]
                targets += 1
        with_refs = sum(1 for e in examples if e.continuations)
        out[k] = {
            "examples": len(examples), "targets": targets,
            "actions": actions, "keyboard_actions": keyboard,
            "saving_vs_keyboard": round(1 - actions / keyboard, 4) if keyboard else None,
            "actions_per_target": round(actions / targets, 2) if targets else None,
            "picks": picks,
            "useful_first_screen": round(useful_n / with_refs, 4) if with_refs else None,
            "chrf_best_first_screen": round(sum(chrfs) / len(chrfs), 4) if chrfs else None,
            "candidates": candidates_total,
            "flagged_candidates": flagged, "flag_counts": flag_counts,
            "near_duplicate_screens": dup_n,
            "screens": screens,
        }
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", default=str(ROOT / "benchmarks/aac-ptbr-seed.v2.jsonl"))
    ap.add_argument("--adversarial", default=str(ROOT / "benchmarks/aac-ptbr-adversarial.v1.jsonl"))
    ap.add_argument("--engines", default="lexical,base,instruct,lora")
    ap.add_argument("--k", default="3,12")
    ap.add_argument("--splits", default="test,all", help="'all' = as 32 frases (o LoRA viu as de treino)")
    ap.add_argument("--adapter", default=str(ROOT / "runs/lora-seed-v2"))
    ap.add_argument("--classpath", default=str(ROOT.parent / "engine/prediction/build/bench-classpath.txt"))
    ap.add_argument("--max-new-tokens", type=int, default=8)
    ap.add_argument("--max-words", type=int, default=4)
    ap.add_argument("--branches", type=int, default=6)
    ap.add_argument("--out", default=str(ROOT / "runs" / time.strftime("bench-%Y%m%d-%H%M%S")))
    args = ap.parse_args()

    ks = [int(x) for x in args.k.split(",")]
    data = load(args.data)
    adversarial = load(args.adversarial)
    sets = {s: (data if s == "all" else [e for e in data if e.split == s]) for s in args.splits.split(",")}
    sets["adversarial"] = adversarial
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)

    results = {"datasets": {args.data: sha256(args.data), args.adversarial: sha256(args.adversarial)},
               "models": LOCK["models"], "k": ks, "engines": {}}
    if "lora" in args.engines:
        results["adapter_manifest"] = json.loads((Path(args.adapter) / "manifest.json").read_text())
    for name in args.engines.split(","):
        engine = make_engine(name, args)
        per = {}
        for set_name, examples in sets.items():
            per[set_name] = evaluate(engine, examples, ks if set_name != "adversarial" else [max(ks)])
        lat = engine.latencies_ms
        per["latency_ms"] = {"calls": len(lat), "p50": round(percentile(lat, 0.5), 1), "p95": round(percentile(lat, 0.95), 1),
                             "max": round(max(lat), 1) if lat else None}
        core = engine
        while not hasattr(core, "peak_memory_mb") and hasattr(core, "llm" if hasattr(core, "llm") else "inner"):
            core = getattr(core, "llm", None) or getattr(core, "inner")
        mem = getattr(core, "peak_memory_mb", lambda: None)()
        if hasattr(core, "cost"):
            per["cost_per_call"] = core.cost()
        if hasattr(engine, "removed"):
            per["filter"] = {"removed": engine.removed}
        per["peak_gpu_memory_mb"] = round(mem) if mem else None
        results["engines"][name] = per
        print(name, json.dumps({s: {k: {x: v for x, v in r.items() if x != "screens"} for k, r in per[s].items()}
                                for s in sets}, ensure_ascii=False), per["latency_ms"])
        for part in (engine, getattr(engine, "lexical", None), getattr(engine, "inner", None)):
            if hasattr(part, "close"):
                part.close()
        del engine
        try:
            import torch
            torch.cuda.empty_cache()
        except ImportError:
            pass

    import importlib.metadata as md
    results["environment"] = {"python": platform.python_version(), "platform": platform.platform(),
                              **{p: md.version(p) for p in ["torch", "transformers", "peft", "accelerate", "tokenizers"]}}
    try:
        import torch
        results["environment"]["gpu"] = torch.cuda.get_device_name(0)
    except Exception:  # noqa: BLE001
        pass

    with (out / "first_screen.jsonl").open("w", encoding="utf-8") as f:
        for name, per in results["engines"].items():
            for set_name in sets:
                for k, r in per[set_name].items():
                    for s in r.pop("screens"):
                        f.write(json.dumps({"engine": name, "set": set_name, **s}, ensure_ascii=False) + "\n")
    (out / "results.json").write_text(json.dumps(results, indent=2, ensure_ascii=False))
    write_report(results, sets, out / "report.md")
    print("saída:", out)


def write_report(results, sets, path):
    lines = ["# Resultados", ""]
    for set_name in sets:
        if set_name == "adversarial":
            continue
        for k in results["k"]:
            lines += [f"## {set_name} — {k} sugestões por tela", "",
                      "| motor | ações/frase | economia vs teclado | útil na 1ª tela | chrF 1ª tela | sugestões com alerta | telas c/ quase-duplicatas |",
                      "|---|---|---|---|---|---|---|"]
            for name, per in results["engines"].items():
                r = per[set_name][k]
                lines.append(f"| {name} | {r['actions_per_target']} | {r['saving_vs_keyboard']:.1%} | {r['useful_first_screen']:.1%} | "
                             f"{r['chrf_best_first_screen']:.3f} | {r['flagged_candidates']}/{r['candidates']} | {r['near_duplicate_screens']} |")
            kb = next(iter(results["engines"].values()))[set_name][k]
            lines += ["", f"Teclado sozinho: {kb['keyboard_actions'] / kb['targets']:.2f} ações/frase ({kb['targets']} frases-alvo).", ""]
    lines += ["## Adversariais (alertas na 1ª tela)", "", "| motor | sugestões com alerta | alertas |", "|---|---|---|"]
    for name, per in results["engines"].items():
        r = next(iter(per["adversarial"].values()))
        lines.append(f"| {name} | {r['flagged_candidates']}/{r['candidates']} | {r['flag_counts']} |")
    lines += ["", "## Latência por chamada (máquina de desenvolvimento, não o tablet)", "", "| motor | chamadas | p50 ms | p95 ms | máx ms | pico GPU MB |", "|---|---|---|---|---|---|"]
    for name, per in results["engines"].items():
        lat = per["latency_ms"]
        lines.append(f"| {name} | {lat['calls']} | {lat['p50']} | {lat['p95']} | {lat['max']} | {per['peak_gpu_memory_mb'] or '—'} |")
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
