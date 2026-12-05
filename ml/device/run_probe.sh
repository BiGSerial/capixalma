#!/usr/bin/env bash
# Mede no aparelho (adb) a sonda nativa de decodificação por ramos sobre uma sequência de digitação
# (ml/device/typing-test.txt, derivada da divisão de teste). Nada é instalado no app; a pasta
# temporária no aparelho é apagada ao final.
# Uso: ADB=adb ml/device/run_probe.sh <modelo.gguf> [opções da sonda, ex.: --repack 0 -B 6 -t 4]
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ADB="${ADB:-adb}"
MODEL="$1"; shift
D=/data/local/tmp/capixalma-llm
path() { if command -v wslpath >/dev/null && [[ "$ADB" == *.exe ]]; then wslpath -w "$1"; else echo "$1"; fi; }
$ADB shell mkdir -p $D
$ADB push "$(path "$ROOT/device/probe/build-android/llm-probe.stripped")" $D/llm-probe >/dev/null
$ADB push "$(path "$MODEL")" $D/model.gguf >/dev/null
$ADB push "$(path "$ROOT/device/typing-test.txt")" $D/typing.txt >/dev/null
$ADB shell chmod 755 $D/llm-probe
echo "modelo=$($ADB shell getprop ro.product.model | tr -d '\r') temp_inicio=$($ADB shell dumpsys battery | awk '/temperature/{print $2}' | tr -d '\r')"
$ADB shell input keyevent KEYCODE_WAKEUP
$ADB shell "cd $D && ./llm-probe -m model.gguf -f typing.txt --quiet 1 $*" | tr -d '\r'
echo "temp_fim=$($ADB shell dumpsys battery | awk '/temperature/{print $2}' | tr -d '\r')"
$ADB shell rm -rf $D
