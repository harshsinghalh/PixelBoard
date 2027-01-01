"""Optional ARM64 assets for fresh builds, before the regular alignment and signing steps."""
from hashlib import file_digest
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile

LIQUID = Path(__file__).resolve().parents[1] / "liquid"
NATIVE = "lib/arm64-v8a/libpixelboard_asr.so"


def add_arm64_payload(archive: ZipFile, library: str):
    names = set(archive.namelist())
    abis = {name.split("/")[1] for name in names if name.startswith("lib/") and name.endswith(".so")}
    if abis != {"arm64-v8a"}:
        raise ValueError(f"Liquid host builds need an ARM64 base, found {sorted(abis)}")
    binary = Path(library)
    with binary.open("rb") as stream:
        header = stream.read(20)
    if header[:6] != b"\x7fELF\x02\x01" or header[16:20] != b"\x03\x00\xb7\x00":
        raise ValueError("The speech library must be an ARM64 shared object")
    deps = LIQUID / "build/deps"
    files = {
        "en.gz": "en.gz", "hi.gz": "hi.gz", "vad.gz": "vad.gz",
        "orb/three.module.js": "three.js", "licenses/TinyASR.txt": "engine/LICENSE",
        "licenses/Three.txt": "three-license", "licenses/Silero.txt": "vad-license",
    }
    expected = {name: sha for sha, name in
                (line.split() for line in (LIQUID / "inputs.sha256").read_text().splitlines())}
    for source in [*files.values(), "pixel.apk"]:
        with (deps / source).open("rb") as stream:
            if file_digest(stream, "sha256").hexdigest() != expected[source]:
                raise ValueError(f"Unexpected offline dependency {source}")
    assets = {name: deps / source for name, source in files.items()}
    for local in ("orb/index.html", "orb/voice.js", "NOTICE"):
        assets[local] = LIQUID / local
    entries = {"assets/pixelboard/" + name: path for name, path in assets.items()}
    entries[NATIVE] = binary
    if names.intersection(entries):
        raise ValueError("Refusing to overwrite an existing Liquid payload")
    for name, path in entries.items():
        compression = ZIP_STORED if name.endswith((".gz", ".so")) else ZIP_DEFLATED
        archive.write(path, name, compression)

    # The verified stock monolithic build lacks the three split libraries. Preserve
    # their exact bytes from the pinned, same-version PixelBoard 1.4.3 release.
    with ZipFile(deps / "pixel.apk") as release:
        for module in ("dictation", "tensorflow", "tenoranimation"):
            name = f"lib/arm64-v8a/lib{module}_jni.so"
            if name not in names:
                archive.writestr(name, release.read(name), ZIP_STORED)
