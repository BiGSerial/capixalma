#!/usr/bin/env bash
# Compila a sonda nativa (ml/device/probe) para arm64-v8a com dotprod+fp16 e para o PC.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SDK="${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}"
NDK="$SDK/ndk/30.0.16248370"
export PATH="$SDK/cmake/4.1.2/bin:$PATH"
P="$ROOT/device/probe"
common=(-G Ninja -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DLLAMA_OPENSSL=OFF -DGGML_OPENMP=OFF)
cmake -S "$P" -B "$P/build-host" "${common[@]}"
cmake --build "$P/build-host" -j"$(nproc)" --target llm-probe
cmake -S "$P" -B "$P/build-android" "${common[@]}" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-31 -DGGML_NATIVE=OFF -DGGML_LLAMAFILE=OFF \
  -DGGML_CPU_ARM_ARCH=armv8.2-a+dotprod+fp16
cmake --build "$P/build-android" -j"$(nproc)" --target llm-probe
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" -o "$P/build-android/llm-probe.stripped" "$P/build-android/llm-probe"
ls -la "$P/build-android/llm-probe.stripped"
