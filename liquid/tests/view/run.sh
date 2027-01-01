#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
test -s build/test/libpixelboard_asr.so || { echo 'Run bash liquid/tests/run.sh first'; exit 1; }
sdk="$ANDROID_HOME/platforms/android-${ANDROID_API:-36}/android.jar"
out=build/test/view
mkdir -p "$out"
deps=$(python3 tests/view/deps.py)
cp="$out:build/classes:$deps:$sdk"
pkg=com.akshaykadam.pixelboard.extension.glass
javac -proc:none --release 17 -cp "$cp" -d "$out" tests/view/*.java
timeout -k 10s -s QUIT 150s java -Xmx1200m -Djava.awt.headless=true -Djava.library.path="$PWD/build/test" \
    -Dglass.apk="${PIXELBOARD_TEST_APK:-$PWD/build/PixelBoard-1.4.3-TinyASR-arm64.apk}" -Dglass.assets="$PWD/build/test" -Dglass.preview="$PWD/build/PixelBoard-Glass-Preview.png" \
    -Drobolectric.offline=true -Drobolectric.dependency.dir="$PWD/build/robo" \
    -cp "$cp" org.junit.runner.JUnitCore "$pkg.GlassRenderTest" "$pkg.PaletteTest" "$pkg.RecorderTest" "$pkg.HostIntegrationTest"
