#!/usr/bin/env bash
# No GitHub Packages token required. Never ship the compile-only symbols.
set -euo pipefail
cd "$(dirname "$0")/.."
out=liquid/build
sdk=${ANDROID_HOME:?}
bt="$sdk/build-tools/${BUILD_TOOLS_VERSION:-36.0.0}"
jar="$sdk/platforms/android-${ANDROID_API:-36}/android.jar"
ext=pixelboard-patches/extensions/extension/src/main
pkg=com/akshaykadam/pixelboard/extension
rm -rf "$out/classes" "$out/new" "$out/symbols"
mkdir -p "$out"/{classes,new,symbols}
echo "f81459d43995c97d3f4561b57f6e5cde9b8dde4e2b6057a298beb011c8b61028  patches/PixelBoard.mpp" | sha256sum -c -
unzip -p patches/PixelBoard.mpp extensions/pixelboard-patches.rve >"$out/original.dex"
python3 - "$ext" "$out/symbols" <<'PY'
from pathlib import Path
from sys import argv
from xml.etree import ElementTree
catalog=ElementTree.parse(Path(argv[1])/'settings-text/gboard_settings_text.xml')
p=Path(argv[2])
package='package com.akshaykadam.pixelboard.extension'
(p/'R.java').write_text(package+'; public final class R {public static class string {'+
    ''.join('public static int '+node.attrib['name']+';' for node in catalog.findall('string'))+'}}')
(p/'BuildConfig.java').write_text(package+'; public final class BuildConfig {public static final String PATCH_VERSION="1.4.3";}')
(p/'GboardSettingsTextCatalog.java').write_text(package+""".settings;
class GboardSettingsTextCatalog {
    static native String template(int id, String code);
    static native String quantityTemplate(int id,String code,int n);
}""")
PY
find "$ext/java" "$out/symbols" -name '*.java' |sort >"$out/sources"
javac -encoding UTF-8 -proc:none -source 17 -target 17 -classpath "$jar" -d "$out/classes" @"$out/sources"
(
    cd "$out/classes"
    jar cf ../changes.jar "$pkg"/glass "$pkg"/settings/GboardPatchesSettingsActivity*.class \
        "$pkg"/keyboard/GboardKeyboardAppearanceRuntime*.class
)
"$bt/d8" --release --lib "$jar" --classpath "$out/classes" --min-api 29 --output "$out/new" "$out/changes.jar"
javac -proc:none -cp tools/patcher.jar -d "$out" liquid/Assemble.java
java -cp "$out:tools/patcher.jar" Assemble "$out/original.dex" "$out/new/classes.dex" "$out/classes.dex"
