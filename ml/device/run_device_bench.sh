#!/usr/bin/env bash
# Mede no aparelho (adb) o custo de UMA chamada de sugestão com decodificação por ramos:
# prefill de 33 tokens compartilhado + B ramos × 8 tokens (llama-batched-bench -pps).
# Nada é instalado no app; arquivos em /data/local/tmp/capixalma-llm são apagados ao final.
# Uso: ADB=adb ml/device/run_device_bench.sh [repetições]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ADB="${ADB:-adb}"
REPS="${1:-10}"
D=/data/local/tmp/capixalma-llm
path() { if command -v wslpath >/dev/null && [[ "$ADB" == *.exe ]]; then wslpath -w "$1"; else echo "$1"; fi; }
$ADB shell mkdir -p $D
$ADB push "$(path "$ROOT/vendor/llama.cpp/build-android-dotprod/bin/llama-batched-bench")" $D/batched >/dev/null
$ADB push "$(path "$ROOT/runs/gguf/lora-Q4_K_M.gguf")" $D/model.gguf >/dev/null
$ADB push "$(path "$ROOT/device/measure.sh")" $D/measure.sh >/dev/null
$ADB shell chmod 755 $D/batched $D/measure.sh
echo "modelo=$($ADB shell getprop ro.product.model | tr -d '\r') temp_inicio=$($ADB shell dumpsys battery | awk '/temperature/{print $2}' | tr -d '\r')"
for i in $(seq 1 "$REPS"); do
  $ADB shell input keyevent KEYCODE_WAKEUP
  $ADB shell "$D/measure.sh ./batched -m model.gguf -c 256 -b 64 -ub 64 -npp 33 -ntg 8 -pps -npl 1,3,6 -t 4 -lm none" | tr -d '\r' | grep -E '^\|  +33|PEAK'
done
echo "temp_fim=$($ADB shell dumpsys battery | awk '/temperature/{print $2}' | tr -d '\r')"
$ADB shell rm -rf $D
