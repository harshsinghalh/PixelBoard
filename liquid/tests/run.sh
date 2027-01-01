#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=build/test
engine=build/deps/engine
sdk="$ANDROID_HOME/platforms/android-${ANDROID_API:-36}/android.jar"
mkdir -p "$tmp"
javac -proc:none -cp ../tools/patcher.jar:build -d "$tmp" tests/CheckLinkage.java
java -cp "../tools/patcher.jar:build:$tmp:$sdk" CheckLinkage build/classes.dex
node tests/scene.mjs
test -s "$tmp/json.jar" || curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$tmp/json.jar"
echo "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed  $tmp/json.jar" |sha256sum -c -
javac --release 17 -cp "$tmp/json.jar:build/classes:$sdk" -d "$tmp" tests/{LogicTest,NativeStress,LongStream}.java
java -ea -cp "$tmp:$tmp/json.jar:build/classes:$sdk" com.akshaykadam.pixelboard.extension.glass.LogicTest
cargo build --release --offline --manifest-path "$engine/Cargo.toml" --features c-api
gcc -O3 -fPIC -shared -Wall -Wextra -Werror -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
    -I"$engine/include" native/tiny_jni.c "$engine/target/release/libtinyasr.a" \
    -Wl,--exclude-libs,ALL -lm -ldl -pthread -o "$tmp/libpixelboard_asr.so"
gzip -dc build/deps/en.gz >"$tmp/en.tzf"
gzip -dc build/deps/hi.gz >"$tmp/hi.tzf"
gzip -dc build/deps/vad.gz >"$tmp/vad.onnx"
ffmpeg -y -loglevel error -f lavfi -i "flite=text='The quick brown fox jumps over the lazy dog. I am testing the new keyboard on my phone.':voice=slt" \
   -ar 16000 -ac 1 -f s16le "$tmp/speech.pcm"
java -Xcheck:jni -Djava.library.path="$tmp" -cp "$tmp:$tmp/json.jar:build/classes" \
    com.akshaykadam.pixelboard.extension.glass.NativeStress "$tmp" "$tmp/speech.pcm" "${1:-2}"
if [[ ${STREAM_MINUTES:-0} -gt 0 ]]; then
  java -Xcheck:jni -Djava.library.path="$tmp" -cp "$tmp:$tmp/json.jar:build/classes" \
    com.akshaykadam.pixelboard.extension.glass.LongStream "$tmp" "$tmp/speech.pcm" "$STREAM_MINUTES"
fi
