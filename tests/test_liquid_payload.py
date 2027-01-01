"""Run after bash liquid/build.sh. Uses a synthetic ARM64 archive, never a signed host."""
import io
from pathlib import Path
import sys
import unittest
from zipfile import ZipFile, ZIP_STORED

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
from liquid_payload import add_arm64_payload, NATIVE

BUILD = ROOT / "liquid/build"
LIB = BUILD / "keyboard/arm64-v8a/libpixelboard_asr.so"


class LiquidPayload(unittest.TestCase):
    def test_matches_preview(self):
        with ZipFile(io.BytesIO(), "w") as host, ZipFile(next(BUILD.glob("PixelBoard-Liquid-*.apk"))) as preview:
            host.writestr("lib/arm64-v8a/libfixture.so", b"fixture")
            add_arm64_payload(host, str(LIB))
            required = [s for s in preview.namelist() if s.startswith("assets/pixelboard/")] + [NATIVE]
            self.assertEqual(set(host.namelist()), set(required) | {"lib/arm64-v8a/libfixture.so"})
            for name in required:
                self.assertEqual(host.read(name), preview.read(name), name)
            self.assertEqual(host.getinfo(NATIVE).compress_type, ZIP_STORED)
            with self.assertRaisesRegex(ValueError, "overwrite"):
                add_arm64_payload(host, str(LIB))

    def test_wrong_base(self):
        with ZipFile(io.BytesIO(), "w") as host:
            host.writestr("lib/x86_64/libfixture.so", b"fixture")
            with self.assertRaisesRegex(ValueError, "base"):
                add_arm64_payload(host, str(LIB))

    def test_wrong_library(self):
        with ZipFile(io.BytesIO(), "w") as host:
            host.writestr("lib/arm64-v8a/libfixture.so", b"fixture")
            with self.assertRaisesRegex(ValueError, "shared object"):
                add_arm64_payload(host, str(BUILD / "keyboard/x86_64/libpixelboard_asr.so"))


if __name__ == "__main__":
    unittest.main()
