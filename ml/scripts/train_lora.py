#!/usr/bin/env python3
"""
Ajuste LoRA experimental do Qwen3-0.6B-Base (docs/roadmap/llm-prediction-preparation.md).

- Usa somente a divisão `train` (validação só para perda); `test` e `adversarial` nunca entram.
- Cada frase vira vários exemplos "prefixo → resto", cortando em fronteiras de palavra a partir
  do rascunho, para o modelo aprender a continuar em qualquer ponto da composição.
- Perda só sobre a continuação. Semente fixa. Pesos e adaptador ficam em ml/runs (fora do Git).
"""
import argparse
import json
import os
import platform
import random
import sys
import time
from pathlib import Path

# Nunca acessar a rede: modelos já baixados e fixados por revisão (ml/models.lock.json).
os.environ["HF_HUB_OFFLINE"] = "1"
os.environ["HF_HUB_DISABLE_TELEMETRY"] = "1"
# transformers 5 baixa e executa kernels do Hub por padrão; desligado para reprodutibilidade.
os.environ["USE_HUB_KERNELS"] = "NO"
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from aacbench.data import load, sha256  # noqa: E402
from aacbench.engines import PREFIX  # noqa: E402


def pairs(examples):
    out = []
    for e in examples:
        for target in e.targets():
            cuts = {len(e.draft)} | {i for i, ch in enumerate(target) if ch == " " and i >= len(e.draft)}
            for c in sorted(cuts):
                prefix, rest = target[:c].rstrip(" "), target[c:].rstrip()
                if rest.strip():
                    if not rest.startswith((" ", ",", ".", "?", "!")) and prefix and e.join_mode != "none":
                        rest = " " + rest
                    out.append((prefix, rest))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--data", default="ml/benchmarks/aac-ptbr-seed.v2.jsonl")
    ap.add_argument("--out", required=True)
    ap.add_argument("--epochs", type=int, default=3)
    ap.add_argument("--lr", type=float, default=2e-4)
    ap.add_argument("--rank", type=int, default=16)
    ap.add_argument("--seed", type=int, default=42)
    args = ap.parse_args()

    import peft
    import torch
    import transformers
    from peft import LoraConfig, get_peft_model
    from transformers import AutoModelForCausalLM, AutoTokenizer

    random.seed(args.seed)
    torch.manual_seed(args.seed)
    torch.cuda.manual_seed_all(args.seed)
    torch.use_deterministic_algorithms(True, warn_only=True)

    data = load(args.data)
    train = pairs([e for e in data if e.split == "train"])
    val = pairs([e for e in data if e.split == "validation"])

    tok = AutoTokenizer.from_pretrained(args.model, local_files_only=True)
    model = AutoModelForCausalLM.from_pretrained(args.model, dtype=torch.bfloat16, local_files_only=True).cuda()
    config = LoraConfig(r=args.rank, lora_alpha=2 * args.rank, lora_dropout=0.05, task_type="CAUSAL_LM",
                        target_modules=["q_proj", "k_proj", "v_proj", "o_proj", "gate_proj", "up_proj", "down_proj"])
    model = get_peft_model(model, config)

    def encode(prefix, rest):
        p = tok(PREFIX + prefix, add_special_tokens=False)["input_ids"]
        r = tok(rest, add_special_tokens=False)["input_ids"] + [tok.eos_token_id]
        return torch.tensor([p + r]), torch.tensor([[-100] * len(p) + r])

    def loss_on(items):
        model.eval()
        total = 0.0
        with torch.no_grad():
            for prefix, rest in items:
                ids, labels = encode(prefix, rest)
                total += model(input_ids=ids.cuda(), labels=labels.cuda()).loss.item()
        model.train()
        return total / max(1, len(items))

    opt = torch.optim.AdamW([p for p in model.parameters() if p.requires_grad], lr=args.lr)
    history = [{"epoch": 0, "val_loss": loss_on(val)}]
    out = Path(args.out)
    best = history[0]["val_loss"]
    started = time.time()
    model.train()
    for epoch in range(1, args.epochs + 1):
        order = train[:]
        random.Random(args.seed + epoch).shuffle(order)
        total = 0.0
        for prefix, rest in order:
            ids, labels = encode(prefix, rest)
            loss = model(input_ids=ids.cuda(), labels=labels.cuda()).loss
            loss.backward()
            opt.step()
            opt.zero_grad()
            total += loss.item()
        history.append({"epoch": epoch, "train_loss": total / len(order), "val_loss": loss_on(val)})
        print(json.dumps(history[-1]))
        # Parada antecipada: guarda só a época com menor perda de validação.
        if history[-1]["val_loss"] < best:
            best = history[-1]["val_loss"]
            model.save_pretrained(out)
            history[-1]["saved"] = True
    if not any(h.get("saved") for h in history):
        model.save_pretrained(out)
    manifest = {
        "base_model": args.model,
        "data": args.data, "data_sha256": sha256(args.data),
        "train_pairs": len(train), "validation_pairs": len(val),
        "hyperparameters": {k: v for k, v in vars(args).items() if k not in {"model", "data", "out"}},
        "lora": {"rank": args.rank, "alpha": 2 * args.rank, "dropout": 0.05, "targets": config.target_modules and sorted(config.target_modules)},
        "history": history, "seconds": round(time.time() - started, 1),
        "adapter_sha256": sha256(out / "adapter_model.safetensors"),
        "environment": {"python": platform.python_version(), "torch": torch.__version__, "transformers": transformers.__version__,
                        "peft": peft.__version__, "gpu": torch.cuda.get_device_name(0)},
    }
    (out / "manifest.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False))
    print("adapter:", out)


if __name__ == "__main__":
    main()
