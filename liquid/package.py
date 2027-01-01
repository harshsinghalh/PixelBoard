"""Bundle the new standalone IME code and assets. Do not modify or sign a released host APK."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED, ZIP_STORED
import shutil

root=Path(__file__).resolve().parent
out=root/'build'
deps=out/'deps'
preview=out/'keyboard'
with ZipFile(preview/'resources.apk') as resources, ZipFile(out/'unsigned.apk','w',compression=ZIP_DEFLATED) as apk:
    for item in resources.infolist():
        with resources.open(item) as src,apk.open(item,'w') as dst:
            shutil.copyfileobj(src,dst)
    apk.write(preview/'classes.dex','classes.dex')
    for arch in ('arm64-v8a','x86_64'):
        apk.write(preview/arch/'libpixelboard_asr.so','lib/'+arch+'/libpixelboard_asr.so',ZIP_STORED)
    prefix='assets/pixelboard/'
    for key in ('en','hi','vad'):
        apk.write(deps/(key+'.gz'),prefix+key+'.gz',ZIP_STORED)
    for file in ('index.html','voice.js'):
        apk.write(root/'orb'/file,prefix+'orb/'+file)
    apk.write(deps/'three.js',prefix+'orb/three.module.js')
    apk.write(root/'NOTICE',prefix+'NOTICE')
    for source,name in [('engine/LICENSE','TinyASR'),('three-license','Three'),('vad-license','Silero')]:
        apk.write(deps/source,prefix+'licenses/'+name+'.txt')
