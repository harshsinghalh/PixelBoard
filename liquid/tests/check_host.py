"""Verify the signed output is the real PixelBoard host with additive offline features."""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
from zipfile import ZipFile, ZIP_STORED

apk = Path(sys.argv[1]).resolve()
root = Path(__file__).resolve().parents[2]
build = root / "liquid/build"
release = build / "deps/pixel.apk"
record = json.loads((build / "host/output/patching-result.json").read_text())
expected = {"Package Rename", "Advanced Voice Typing", "AI Writing Tools"}
assert expected == {p["name"] for p in record["appliedPatches"]}
assert not record["failedPatches"] and all(step["success"] for step in record["patchingSteps"])
assert record["packageVersion"] == "18.8.4.1022711984-release-arm64-v8a"
certificate = next(option["value"] for patch in record["appliedPatches"]
                   for option in patch.get("options", []) if option["key"] == "signing_certificate_sha256")
proof = subprocess.check_output(["apksigner", "verify", "--print-certs", apk], text=True)
assert "certificate SHA-256 digest: " + certificate in proof
print("PixelBoard signing identity matches the certificate used during its build.")

def inspect(path, *args):
    return subprocess.check_output(["aapt", "dump", args[0], path, *args[1:]], text=True)

def permissions(path):
    return set(re.findall(r"android.permission.[A-Z_]+", inspect(path, "permissions")))

badging = inspect(apk, "badging")
assert "package: name='com.akshaykadam.pixelboard'" in badging
assert "native-code: 'arm64-v8a'" in badging
assert "com.harshsinghalh.pixelboard.liquid" not in badging
manifest = inspect(apk, "xmltree", "AndroidManifest.xml")
assert '"com.android.inputmethod.latin.LatinIME"' in manifest and 'BIND_INPUT_METHOD' in manifest
assert 'GboardPatchesSettingsActivity' in manifest and 'LiquidIme' not in manifest
assert "android.permission.RECORD_AUDIO" in permissions(apk)
assert not (permissions(apk) - permissions(release)), permissions(apk) - permissions(release)
with ZipFile(apk) as dest, ZipFile(release) as original:
    assert len(dest.namelist()) == len(set(dest.namelist()))
    names = [n for n in original.namelist() if n.startswith("lib/") and n.endswith(".so")]
    assert len(names) >= 17
    for name in names:
        assert dest.read(name) == original.read(name), name
        assert dest.getinfo(name).compress_type == ZIP_STORED
    library = "lib/arm64-v8a/libpixelboard_asr.so"
    assert dest.getinfo(library).compress_type == ZIP_STORED
    assert dest.read(library) == (build / "arm64-v8a/libpixelboard_asr.so").read_bytes()
    for name in ("en.gz", "hi.gz", "vad.gz"):
        assert dest.read("assets/pixelboard/" + name) == (build / "deps" / name).read_bytes()
    for name in ("orb/index.html", "orb/voice.js", "NOTICE"):
        assert dest.read("assets/pixelboard/" + name) == (root / "liquid" / name).read_bytes()
    assert dest.read("assets/pixelboard/orb/three.module.js") == (build / "deps/three.js").read_bytes()
    code = b"".join(dest.read(f) for f in dest.namelist() if re.fullmatch(r"classes\d*\.dex", f))
    for marker in (b"GboardRamblerDictationRuntime;", b"GboardAdvancedVoiceSettings;",
                   b"GboardAiWritingToolsSettings;", b"GboardPatchesSettingsActivity;",
                   b"glass/VoiceBar;", b"glass/TinyEngine;", b"glass/OrbPanel;", b"glass/GlassSurface;"):
        assert marker in code, marker
    assert b"glass/LiquidIme;" not in code
    print(f"Original IME, voice, writing and settings code present. {len(names)} original native libraries match.")
    print("Offline engine, both language packs and local Orb verified. No new Android permissions.")
