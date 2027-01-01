#!/bin/bash
# Rebuilds the markup engine for the phone (arm64) and the emulator (x86_64).
# Needs Rust with both Android targets and ANDROID_NDK_HOME. Local paths can go to env.local.sh.
set -e
cd "$(dirname "$0")"
[ -f env.local.sh ] && . ./env.local.sh
N="${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
# Keeps the paths of the build computer out of the library.
MAP="--remap-path-prefix=${CARGO_HOME:-$HOME/.cargo}=/cargo --remap-path-prefix=$PWD=/src --remap-path-prefix=${RUSTUP_HOME:-$HOME/.rustup}=/rustup"
for t in aarch64-linux-android:arm64-v8a x86_64-linux-android:x86_64; do
  T="${t%%:*}"; V="${T//-/_}"
  export "CC_$V=$N/${T}29-clang" "AR_$V=$N/llvm-ar" "CARGO_TARGET_${V^^}_LINKER=$N/${T}29-clang"
  export "CARGO_TARGET_${V^^}_RUSTFLAGS=-C link-arg=-Wl,-z,max-page-size=16384 $MAP"
  cargo build --release -p ftmljni --lib --target "$T"
  install -D "target/$T/release/libftmljni.so" "../model/src/main/jniLibs/${t##*:}/libftmljni.so"
done
