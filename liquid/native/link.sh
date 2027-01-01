#!/usr/bin/env bash
set -euo pipefail
engine=${1:?Path to pinned TinyASR source}
out=${2:?Output directory}
abi=${3:-arm64-v8a}
case "$abi" in
  arm64-v8a) target=aarch64-linux-android ;;
  x86_64) target=x86_64-linux-android ;;
  *) echo "Unsupported ABI" >&2; exit 1 ;;
esac
ndk=${ANDROID_NDK_HOME:?}/toolchains/llvm/prebuilt/linux-x86_64/bin
cargo build --offline --manifest-path "$engine/Cargo.toml" --target "$target" --release --features c-api
mkdir -p "$out"
"$ndk/${target}29-clang" -O3 -fPIC -shared -Wall -Wextra -Werror -I"$engine/include" \
  "$(dirname "$0")/tiny_jni.c" "$engine/target/$target/release/libtinyasr.a" \
  -Wl,-z,max-page-size=16384,-z,defs,--exclude-libs,ALL,--gc-sections,-soname,libpixelboard_asr.so \
  -ldl -lm -llog -landroid -s -o "$out/libpixelboard_asr.so"
