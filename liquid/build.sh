#!/usr/bin/env bash
# Check the source extension against PixelBoard 1.4.3. Package the independent IME only.
set -euo pipefail
cd "$(dirname "$0")"
echo "82a0df2ff881d83d5ca8b4f9a6ce196bd4ac3b87ff147fe37845c296b436806c  ../tools/patcher.jar" |sha256sum -c -
python3 fetch.py
for arch in arm64-v8a x86_64; do
  bash native/link.sh "$PWD/build/deps/engine" "$PWD/build/keyboard/$arch" "$arch"
done
bash keyboard/compile.sh
bash package.sh
bash compile.sh "$PWD/build/deps/pixel.apk"
