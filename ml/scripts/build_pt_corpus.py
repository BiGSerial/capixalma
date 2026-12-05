"""
Gera um corpus SINTÉTICO de mensagens curtas em pt-BR com o próprio modelo (amostragem com semente
fixa), para escolher o vocabulário reduzido. Sem dados pessoais e sem rede. A divisão de teste não
entra: os inícios vêm de uma lista genérica e das divisões train/validation.

Uso: ml/.venv/bin/python ml/scripts/build_pt_corpus.py --model ml/runs/lora-merged --out ml/runs/vocab/corpus.txt
"""
from __future__ import annotations

import argparse
import os
import sys
from pathlib import Path

os.environ.setdefault("HF_HUB_OFFLINE", "1")
os.environ.setdefault("HF_HUB_DISABLE_TELEMETRY", "1")
os.environ.setdefault("USE_HUB_KERNELS", "NO")
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from aacbench.data import load  # noqa: E402
from aacbench.engines import PREFIX  # noqa: E402

STARTERS = """Eu|Você|A gente|Hoje|Amanhã|Ontem|Agora|Quero|Queria|Preciso|Não|Sim|Obrigado|Obrigada|Por favor|Onde|Quando|Como|Por que|O que|Quem|Qual|Meu|Minha|Estou|Tô|Vamos|Pode|Posso|Me|Te|Tudo|Bom dia|Boa tarde|Boa noite|Oi|Olá|Tchau|Desculpa|Gostei|Adorei|Achei|Acho|Sinto|Tenho|Estava|Fui|Vou|Ela|Ele|Eles|Elas|Nós|Minha mãe|Meu pai|Na escola|No trabalho|Em casa|Depois|Antes|Mais|Menos|Muito|Pouco|Está|Faz|Fazer|Comer|Beber|Dormir|Sair|Ficar|Ligar|Ver|Ouvir|Falar|Ajuda|Dor|Frio|Calor|Fome|Sede|Cansado|Cansada|Feliz|Triste|Bravo|Brava|Nervoso|Nervosa|Calma|Espera|Já|Ainda|Talvez|Claro|Beleza|Valeu|Que legal|Nossa|Caramba|Poxa|Sério|Exatamente|Também|Só|Então|Mas|Porque|Se|Quanto|Quantos""".split("|")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", default=str(ROOT / "runs/lora-merged"))
    ap.add_argument("--out", default=str(ROOT / "runs/vocab/corpus.txt"))
    ap.add_argument("--samples", type=int, default=24000)
    ap.add_argument("--batch", type=int, default=384)
    ap.add_argument("--max-new-tokens", type=int, default=28)
    ap.add_argument("--seed", type=int, default=42)
    args = ap.parse_args()

    import torch
    from transformers import AutoModelForCausalLM, AutoTokenizer

    torch.manual_seed(args.seed)
    tok = AutoTokenizer.from_pretrained(args.model, local_files_only=True)
    tok.padding_side = "left"
    model = AutoModelForCausalLM.from_pretrained(args.model, dtype=torch.bfloat16, local_files_only=True).to("cuda").eval()
    seeds = [""] + STARTERS + [e.draft.rstrip() for e in load(ROOT / "benchmarks/aac-ptbr-seed.v2.jsonl") if e.split != "test"]
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    n = 0
    with open(args.out, "w", encoding="utf-8") as out:
        while n < args.samples:
            starts = [seeds[(n + i) % len(seeds)] for i in range(args.batch)]
            enc = tok([PREFIX + s for s in starts], return_tensors="pt", padding=True).to("cuda")
            with torch.inference_mode():
                gen = model.generate(**enc, do_sample=True, temperature=1.0, top_p=0.95,
                                     max_new_tokens=args.max_new_tokens, pad_token_id=tok.eos_token_id)
            texts = tok.batch_decode(gen[:, enc["input_ids"].shape[1]:], skip_special_tokens=True)
            for s, t in zip(starts, texts):
                line = (s + t).split("\n")[0].strip()
                if line:
                    out.write(line + "\n")
            n += args.batch
            print(f"{n}/{args.samples}", end="\r", flush=True)
    print(f"\ncorpus: {args.out}")


if __name__ == "__main__":
    main()
