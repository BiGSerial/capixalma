#!/usr/bin/env bash
# Funde o adaptador LoRA no Qwen3-0.6B-Base e gera GGUF f16, Q8_0 e Q4_K_M em ml/runs/gguf (fora do Git).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PY="$ROOT/.venv/bin/python"
export HF_HUB_OFFLINE=1 USE_HUB_KERNELS=NO
ADAPTER="${1:-$ROOT/runs/lora-seed-v2}"
"$PY" - "$ADAPTER" "$ROOT" <<'PYEOF'
import sys, torch
from transformers import AutoModelForCausalLM, AutoTokenizer
from peft import PeftModel
adapter, root = sys.argv[1], sys.argv[2]
base = f"{root}/models/Qwen3-0.6B-Base@da87bfb608c1"
m = AutoModelForCausalLM.from_pretrained(base, dtype=torch.bfloat16, local_files_only=True)
PeftModel.from_pretrained(m, adapter).merge_and_unload().save_pretrained(f"{root}/runs/lora-merged")
AutoTokenizer.from_pretrained(base, local_files_only=True).save_pretrained(f"{root}/runs/lora-merged")
PYEOF
mkdir -p "$ROOT/runs/gguf"
cd "$ROOT/vendor/llama.cpp"
PYTHONPATH=gguf-py "$PY" convert_hf_to_gguf.py "$ROOT/runs/lora-merged" --outtype f16 --outfile "$ROOT/runs/gguf/lora-f16.gguf"
for q in Q8_0 Q4_K_M; do build-host/bin/llama-quantize "$ROOT/runs/gguf/lora-f16.gguf" "$ROOT/runs/gguf/lora-$q.gguf" "$q"; done
sha256sum "$ROOT"/runs/gguf/*.gguf
