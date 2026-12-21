#!/usr/bin/env bash
set -euxo pipefail
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-35" "build-tools;35.0.0" "ndk;28.2.13676358" "cmake;3.22.1"
toolchain="$ANDROID_HOME/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin"
for pair in arm64-v8a:aarch64-linux-android armeabi-v7a:armv7a-linux-androideabi x86_64:x86_64-linux-android x86:i686-linux-android; do
  abi=${pair%:*}
  compiler=${pair#*:}
  stage="native/hamlib-$abi"
  dest="app/src/main/jniLibs/$abi"
  mkdir -p "$dest"
  cp "$stage/lib/libhamlib.so" "$dest/"
  case "$abi" in
    armeabi-v7a) triple=arm-linux-androideabi ;;
    *) triple="$compiler" ;;
  esac
  cp "$toolchain/../sysroot/usr/lib/$triple/libc++_shared.so" "$dest/"
  "$toolchain/${compiler}29-clang" -shared -fPIC -I"$stage/include" tools/hamlib-catalog.c -L"$dest" -lhamlib -lm -Wl,--no-undefined -o "$dest/libhamlibcatalog.so"
done
