#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
out=build/device
mkdir -p "$out"
tools="$ANDROID_HOME/build-tools/${BUILD_TOOLS_VERSION:-36.0.0}"
jar="$ANDROID_HOME/platforms/android-${ANDROID_API:-36}/android.jar"
javac --release 17 -cp "$jar" -d "$out" tests/device/Editor.java
"$tools/d8" --lib "$jar" --min-api 29 --output "$out" "$out"/org/pixelboard/probe/*.class
"$tools/aapt2" link --manifest tests/device/AndroidManifest.xml -I "$jar" -o "$out/base.apk"
(cd "$out" && zip -q -u base.apk classes.dex)
"$tools/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
"$tools/apksigner" sign --ks build/development.jks --ks-pass file:build/.password --out "$out/Editor.apk" "$out/aligned.apk"
