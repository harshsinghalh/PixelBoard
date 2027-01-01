"""Package only a verified release with the rebuilt extension, local assets and ARM64 library."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED, ZIP_STORED
import hashlib
import re
import shutil

root = Path(__file__).resolve().parent
out = root/'build'
deps = out/'deps'
release = deps/'pixel.apk'
with release.open('rb') as f:
    if hashlib.file_digest(f, 'sha256').hexdigest() != '65ba1107a22d0c12c7084404e61ed8f44e44c250a921b42b562c138448715faf':
        raise SystemExit('Expected unmodified PixelBoard 1.4.3')
with ZipFile(release) as base, ZipFile(out/'unsigned.apk','w',compression=ZIP_DEFLATED,compresslevel=4) as apk:
    for item in base.infolist():
        name = item.filename
        if name=='classes.dex' or re.fullmatch(r'META-INF/(?:MANIFEST.MF|[^/]+\.(?:SF|RSA|DSA|EC))',name,re.I):
            continue
        if name.startswith('assets/pixelboard/') or name.endswith('/libpixelboard_asr.so'):
            raise ValueError('Unexpected overlay: '+name)
        with base.open(item) as src, apk.open(item,'w') as dst:
            shutil.copyfileobj(src, dst, 256*1024)
    apk.write(out/'classes.dex','classes.dex')
    apk.write(out/'libpixelboard_asr.so','lib/arm64-v8a/libpixelboard_asr.so',ZIP_STORED)
    prefix='assets/pixelboard/'
    for key in ('en','hi','vad'):
        apk.write(deps/(key+'.gz'), prefix+key+'.gz', ZIP_STORED)
    for file in ('index.html','voice.js'):
        apk.write(root/'orb'/file,prefix+'orb/'+file)
    apk.write(deps/'three.js',prefix+'orb/three.module.js')
    apk.write(root/'NOTICE',prefix+'NOTICE')
    for source, name in [('engine/LICENSE','TinyASR'),('three-license','Three'),('vad-license','Silero')]:
        apk.write(deps/source,prefix+'licenses/'+name+'.txt')
