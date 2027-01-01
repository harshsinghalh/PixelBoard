#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bt="${ANDROID_HOME:?}/build-tools/${BUILD_TOOLS_VERSION:-36.0.0}"
python3 package.py
"$bt/zipalign" -P 16 -f 4 build/unsigned.apk build/aligned.apk
rm build/unsigned.apk
# Use a private local development identity. Do not commit the keystore or password.
umask 077
if [[ ! -f build/development.jks ]]; then
  python3 -c 'import secrets; print(secrets.token_hex(24))' >build/.password
  keytool -genkeypair -keystore build/development.jks -alias liquid -storepass:file build/.password \
    -keypass:file build/.password -dname "CN=PixelBoard Liquid Development" -keyalg RSA -keysize 3072 -validity 3650
fi
apk=build/PixelBoard-1.4.3-Liquid-TinyASR-arm64.apk
"$bt/apksigner" sign --ks build/development.jks --ks-pass file:build/.password \
  --ks-key-alias liquid --v4-signing-enabled false --out "$apk" build/aligned.apk
rm build/aligned.apk
"$bt/zipalign" -c -P 16 4 "$apk"
"$bt/apksigner" verify --verbose --print-certs "$apk"
sha256sum "$apk" | tee "$apk.sha256"
