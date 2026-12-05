#!/usr/bin/env python3
"""Baixa as revisões fixadas em ml/models.lock.json para ml/models/ e confere o SHA-256 dos pesos.

Download explícito, manual, sem credenciais. Nunca roda em segundo plano nem no app.
"""
import json
import os
import sys
from pathlib import Path

os.environ["HF_HUB_DISABLE_TELEMETRY"] = "1"
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
from aacbench.data import sha256  # noqa: E402
from huggingface_hub import snapshot_download  # noqa: E402

lock = json.loads((ROOT / "models.lock.json").read_text())
ok = True
for key, m in lock["models"].items():
    target = ROOT / "models" / f"{m['repo'].split('/')[1]}@{m['revision'][:12]}"
    snapshot_download(m["repo"], revision=m["revision"], local_dir=target)
    digest = sha256(target / "model.safetensors")
    match = digest == m["model_safetensors_sha256"]
    ok &= match
    print(f"{key}: {target} sha256 {'OK' if match else 'DIVERGENTE ' + digest}")
sys.exit(0 if ok else 1)
