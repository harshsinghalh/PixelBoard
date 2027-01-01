"""Fetch fixed build inputs, never called by the app. All downloads require a pinned SHA-256."""
from concurrent.futures import ThreadPoolExecutor
from hashlib import file_digest
from pathlib import Path
import subprocess

here = Path(__file__).resolve().parent
cache = here / 'build/deps'
tiny = 'https://raw.githubusercontent.com/dkaraush/tinyasr/388ffb2eb7d3ba39d9c6b39272f2d6a47b1dc454/'
fixed = {
    'gboard.apk': 'https://d.apkpure.net/b/APK/com.google.android.inputmethod.latin?versionCode=176125094&nc=arm64-v8a&sv=26',
    'pixel.apk': 'https://github.com/Akshayykadam/PixelBoard/releases/download/1.4.3/PixelBoard-1.4.3.apk',
    'en.gz': tiny+'models/en-es-it-pt.tzf.gz',
    'hi.gz': tiny+'models/hi-mr-ur.tzf.gz',
    'vad.gz': tiny+'models/silero_vad.onnx.gz',
    'three.js': 'https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.module.js',
    'three-license': 'https://cdn.jsdelivr.net/npm/three@0.160.0/LICENSE',
    'vad-license': 'https://raw.githubusercontent.com/snakers4/silero-vad/master/LICENSE'
}

def sha(file):
    with file.open('rb') as src:
        return file_digest(src,'sha256').hexdigest()

def obtain(line):
    expected, name = line.split()
    target = cache/name
    if target.is_file() and sha(target) == expected:
        return
    url = fixed.get(name) or tiny+name.removeprefix('engine/')
    target.parent.mkdir(parents=True, exist_ok=True)
    part = target.with_name(target.name+'.part')
    try:
        subprocess.run(['curl','--proto','=https','--proto-redir','=https','-fsSL','--retry','3',
                        '--connect-timeout','25','--max-time','360',url,'-o',str(part)],check=True)
        if sha(part) != expected:
            raise ValueError(f'Checksum mismatch for {name}')
        part.replace(target)
    finally:
        part.unlink(missing_ok=True)

if __name__ == '__main__':
    with ThreadPoolExecutor(5) as workers:
        list(workers.map(obtain, (here/'inputs.sha256').read_text().splitlines()))
    print('Verified release, Rust sources, language packs, voice detector, renderer and licenses.')
