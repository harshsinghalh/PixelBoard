"""Rebuild just PixelBoard's extension. Leave the upstream patch code and default bundle alone."""
import json
from pathlib import Path
from zipfile import ZipFile

out = Path(__file__).resolve().parent / 'build'
root = out.parents[1]
path = 'extensions/pixelboard-patches.rve'
before = root / 'patches/PixelBoard.mpp'
after = out / 'PixelBoard-TinyASR.mpp'
with ZipFile(before) as src, ZipFile(after, 'w') as dest:
    assert src.namelist().count(path) == 1
    for entry in src.infolist():
        data = (out / 'classes.dex').read_bytes() if entry.filename == path else src.read(entry)
        dest.writestr(entry, data)
with ZipFile(before) as src, ZipFile(after) as dst:
    assert src.namelist() == dst.namelist()
    assert all(src.read(n) == dst.read(n) for n in src.namelist() if n != path)
options = json.loads((root / 'options.json').read_text())
required = {'Advanced Voice Typing', 'Package Rename', 'AI Writing Tools'}
for item in options:
    for key, value in item['patches'].items():
        value['enabled'] = key in required
(out / 'options.json').write_text(json.dumps(options))
