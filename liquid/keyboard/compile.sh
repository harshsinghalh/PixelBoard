#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bt="$ANDROID_HOME/build-tools/${BUILD_TOOLS_VERSION:-36.0.0}"
jar="$ANDROID_HOME/platforms/android-${ANDROID_API:-36}/android.jar"
shared=../pixelboard-patches/extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/glass
tmp=build/keyboard
mkdir -p "$tmp"
rm -rf "$tmp/classes"
mkdir "$tmp/classes"
"$bt/aapt2" compile --dir keyboard/res -o "$tmp/res.zip"
"$bt/aapt2" link --manifest keyboard/AndroidManifest.xml --version-code 1 --version-name 1.4.3-preview1 \
    -I "$jar" -o "$tmp/resources.apk" "$tmp/res.zip"
javac -proc:none --release 17 -encoding UTF-8 -cp "$jar" -d "$tmp/classes" keyboard/java/*.java \
    "$shared"/{GlassOptions,GlassSurface,Dictation,ModelFiles,OrbPanel,TinyEngine,Transcript,VoiceMeter,VoiceDock}.java
jar cf "$tmp/preview.jar" -C "$tmp/classes" .
"$bt/d8" --release --lib "$jar" --min-api 29 --output "$tmp" "$tmp/preview.jar"
