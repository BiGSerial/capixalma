#!/usr/bin/env bash
# Copia os registros de toques do protótipo (só números, sem texto) e resume.
# Uso: ml/device/pull_usage.sh [pacote] [pasta-destino]
# Os arquivos são do paciente: guarde fora do Git (ml/runs/ é ignorado) e apague após a análise.
set -euo pipefail
PKG="${1:-br.com.capixalma.profile}"
OUT="${2:-$(dirname "$0")/../runs/uso}"
ADB="${ADB:-adb}"
mkdir -p "$OUT"
SRC="/sdcard/Android/data/$PKG/files/llm"
for f in $("$ADB" shell ls "$SRC" | tr -d '\r' | grep '^toques-.*\.json$'); do
  "$ADB" pull "$SRC/$f" "$OUT/$f" >/dev/null
done
python3 -I "$(dirname "$0")/../scripts/analyze_usage.py" "$OUT"/toques-*.json
