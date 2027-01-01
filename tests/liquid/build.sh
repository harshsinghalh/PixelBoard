#!/usr/bin/env bash
# Only the disposable editor is built here. The separate keyboard APK remains unchanged.
set -euo pipefail
cd "$(dirname "$0")/../.."
out=liquid/build/replay
mkdir -p "$out"
tools="$ANDROID_HOME/build-tools/36.0.0"
jar="$ANDROID_HOME/platforms/android-36/android.jar"
javac --release 17 -cp "$jar" -d "$out" liquid/tests/device/Editor.java tests/liquid/Stress.java
"$tools/d8" --lib "$jar" --min-api 33 --output "$out" "$out"/org/pixelboard/probe/*.class
"$tools/aapt2" link --manifest tests/liquid/AndroidManifest.xml -I "$jar" -o "$out/base.apk"
(cd "$out" && zip -q -u base.apk classes.dex)
"$tools/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
if [[ ! -f "$out/editor.jks" ]]; then
    umask 077
    python3 -c 'import secrets; print(secrets.token_hex(24))' >"$out/.password"
    keytool -genkeypair -keystore "$out/editor.jks" -alias editor -storepass:file "$out/.password" \
        -keypass:file "$out/.password" -dname "CN=Disposable keyboard test" -keyalg RSA -validity 2
fi
"$tools/apksigner" sign --ks "$out/editor.jks" --ks-pass file:"$out/.password" --out "$out/Editor.apk" "$out/aligned.apk"
