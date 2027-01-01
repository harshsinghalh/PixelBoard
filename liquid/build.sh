#!/usr/bin/env bash
# ARM64 development APK from the original 1.4.3 release and the changed extension sources.
set -euo pipefail
cd "$(dirname "$0")"
echo "82a0df2ff881d83d5ca8b4f9a6ce196bd4ac3b87ff147fe37845c296b436806c  ../tools/patcher.jar" |sha256sum -c -
python3 fetch.py
bash native/link.sh "$PWD/build/deps/engine" "$PWD/build"
bash compile.sh "$PWD/build/deps/pixel.apk"
bash package.sh
