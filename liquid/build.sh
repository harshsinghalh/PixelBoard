#!/usr/bin/env bash
# Full PixelBoard only. Keep the stock APK, upstream bundle and signing workflow intact.
set -euo pipefail
unset GH_TOKEN GITHUB_TOKEN
cd "$(dirname "$0")/.."
out="$PWD/liquid/build"
export PATH="${JAVA_HOME:?}/bin:${ANDROID_HOME:?}/build-tools/36.0.0:$PATH"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:--Xmx3500m -XX:ActiveProcessorCount=4}"
echo "82a0df2ff881d83d5ca8b4f9a6ce196bd4ac3b87ff147fe37845c296b436806c  tools/patcher.jar" | sha256sum -c -
python3 liquid/fetch.py
base="$out/deps/gboard.apk"
apksigner verify --print-certs "$base" > "$out/base-signer.txt"
grep -Fq 'f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83' "$out/base-signer.txt"
grep -Fq '7ce83c1b71f3d572fed04c8d40c5cb10ff75e6d87d9df6fbd53f0468c2905053' "$out/base-signer.txt"
apksigner verify "$out/deps/pixel.apk"
bash liquid/native/link.sh "$out/deps/engine" "$out/arm64-v8a" arm64-v8a
bash liquid/compile.sh
python3 liquid/bundle.py
export PIXELBOARD_TINYASR_ARM64="$out/arm64-v8a/libpixelboard_asr.so"
# Keep upstream build.sh, bundle, options, build output and signing directory intact.
# Use a dedicated build directory and the normal local signing process for this variant.
host="$out/host"
mkdir -p "$host"/{patches,tools,pixelboard-patches}
cp build.sh "$host/"
cp pixelboard-patches/gradle.properties "$host/pixelboard-patches/"
cp "$out/options.json" "$host/"
cp "$out/PixelBoard-TinyASR.mpp" "$host/patches/PixelBoard.mpp"
for tool in patcher.jar sanitize_apk_resources.py liquid_payload.py; do
    ln -sfn "$PWD/tools/$tool" "$host/tools/$tool"
done
bash "$host/build.sh" "$base"
apk="$out/PixelBoard-1.4.3-TinyASR-arm64.apk"
cp "$host/output/PixelBoard.apk" "$apk"
apksigner verify --verbose "$apk"
zipalign -P 16 -c 4 "$apk"
python3 liquid/tests/check_host.py "$apk"
(cd "$out" && sha256sum "$(basename "$apk")" | tee "$(basename "$apk").sha256")
