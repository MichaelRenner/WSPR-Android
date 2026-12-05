#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
ndk="$ANDROID_HOME/ndk/28.2.13676358"
cmake="$ANDROID_HOME/cmake/3.22.1/bin/cmake"
# Host build uses exactly the same sources and no-OSD policy as Android.
"$cmake" -S app/src/main/cpp -B build/wsprd-host -DCMAKE_BUILD_TYPE=Release
"$cmake" --build build/wsprd-host --parallel 2
for abi in arm64-v8a armeabi-v7a x86_64 x86; do
  "$cmake" -S app/src/main/cpp -B "build/wsprd-$abi" \
    -DCMAKE_BUILD_TYPE=Release -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-29
  "$cmake" --build "build/wsprd-$abi" --parallel 2
  install -Dm755 "build/wsprd-$abi/libwsprd.so" "app/build/generated/wsprdJniLibs/$abi/libwsprd.so"
done
