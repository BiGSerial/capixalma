#!/usr/bin/env bash
# Compila llama.cpp (release fixada) para arm64-v8a e para o PC (conversão/quantização).
# Requer: Android SDK com ndk;30.0.16248370 e cmake;4.1.2 (sdkmanager). Saída em ml/vendor (fora do Git).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}"
NDK="$SDK/ndk/30.0.16248370"
export PATH="$SDK/cmake/4.1.2/bin:$PATH"
LLAMA="$ROOT/vendor/llama.cpp"
TAG=v1.1.1   # commit 1579b02545274244eb159d204218d8dfab37baf0, licença MIT
[ -d "$LLAMA" ] || git clone --depth 1 --branch "$TAG" https://github.com/ggml-org/llama.cpp "$LLAMA"
cd "$LLAMA"
common=(-G Ninja -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DLLAMA_OPENSSL=OFF -DLLAMA_BUILD_TESTS=OFF)
cmake -S . -B build-host "${common[@]}" -DLLAMA_CURL=OFF
cmake --build build-host -j"$(nproc)" --target llama-quantize llama-server
android=(-DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-31
         -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF)
cmake -S . -B build-android-portable "${common[@]}" "${android[@]}"
# SM-P619 (Snapdragon 720G) tem asimddp/fphp: variante com dotprod+fp16.
cmake -S . -B build-android-dotprod "${common[@]}" "${android[@]}" -DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16
for b in build-android-portable build-android-dotprod; do
  cmake --build "$b" -j"$(nproc)" --target llama-batched-bench
done
