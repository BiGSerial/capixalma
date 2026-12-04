#!/usr/bin/env bash
# Falha se o manifesto mesclado do release declarar permissões fora da lista permitida.
# Bibliotecas podem injetar permissões silenciosamente; este gate torna isso visível.
# Uso: ./gradlew :app:processReleaseMainManifest && scripts/check-manifest-permissions.sh
set -euo pipefail

manifest="app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml"
# Permissão de assinatura criada pelo androidx.core para receivers não exportados (inofensiva).
allowed='^br\.com\.capixalma\.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION$'

if [[ ! -f "$manifest" ]]; then
  echo "Manifesto mesclado não encontrado: $manifest" >&2
  echo "Execute antes: ./gradlew :app:processReleaseMainManifest" >&2
  exit 2
fi

permissions=$(grep -oE '<uses-permission[^>]*android:name="[^"]+"' "$manifest" \
  | sed -E 's/.*android:name="([^"]+)"/\1/' | sort -u)
unexpected=$(grep -vE "$allowed" <<<"$permissions" || true)

if [[ -n "$unexpected" ]]; then
  echo "Permissões não autorizadas no release:" >&2
  echo "$unexpected" >&2
  echo "Remova a dependência, use tools:node=\"remove\" ou registre uma ADR." >&2
  exit 1
fi
echo "Permissões OK:"; echo "$permissions"
