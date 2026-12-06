#!/usr/bin/env bash
# Instala, liga ou desliga o modelo do protótipo de frases no app (build com -Pcapixalma.llm=true).
# O modelo vai para a pasta externa do app; o app o move para o armazenamento interno no 1º uso.
# Nada sai do aparelho; o APK não contém modelo.
#
# Uso:
#   ADB=adb ml/device/install_llm_model.sh instalar [modelo.gguf] [pacote]
#   ADB=adb ml/device/install_llm_model.sh desligar [pacote]   # app volta a ser só lexical
#   ADB=adb ml/device/install_llm_model.sh ligar [pacote]
# Pacote padrão: br.com.capixalma.profile. Depois de ligar/desligar, o app é reiniciado.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ADB="${ADB:-adb}"
path() { if command -v wslpath >/dev/null && [[ "$ADB" == *.exe ]]; then wslpath -w "$1"; else echo "$1"; fi; }
cmd="${1:-instalar}"
case "$cmd" in
  instalar) MODEL="${2:-$ROOT/runs/gguf/trim2-Q4_0.gguf}"; PKG="${3:-br.com.capixalma.profile}" ;;
  *) PKG="${2:-br.com.capixalma.profile}" ;;
esac
DIR="/sdcard/Android/data/$PKG/files/llm"
$ADB shell mkdir -p "$DIR"
case "$cmd" in
  instalar)
    sha256sum "$MODEL"
    $ADB push "$(path "$MODEL")" "$DIR/model.gguf"
    $ADB shell rm -f "$DIR/desligado" ;;
  desligar) $ADB shell touch "$DIR/desligado" ;;
  ligar) $ADB shell rm -f "$DIR/desligado" ;;
  *) echo "comando desconhecido: $cmd" >&2; exit 2 ;;
esac
$ADB shell am force-stop "$PKG"
echo "ok: $cmd ($PKG). Abra o app; no logcat (tag CapixalmaPerf) veja neural_prediction_available."
