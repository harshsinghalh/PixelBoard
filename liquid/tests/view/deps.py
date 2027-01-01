"""Fetch checksum-pinned JVM test dependencies, including Robolectric's Android 17 runtime."""
import concurrent.futures
import hashlib
from pathlib import Path
import subprocess
import zipfile

source = Path(__file__).resolve().parent
cache = source.parents[1] / 'build/robo'
cache.mkdir(parents=True,exist_ok=True)

def valid(path, sha):
    if not path.is_file():
        return False
    with path.open('rb') as handle:
        return hashlib.file_digest(handle, 'sha256').hexdigest() == sha

def resolve(row):
    sha,group,name,version,ext = row.split()
    filename = f'{name}-{version}.{ext}'
    path = cache/filename
    if not valid(path,sha):
        root = ('https://dl.google.com/dl/android/maven2' if group.startswith('androidx.')
                else 'https://repo.maven.apache.org/maven2')
        url = '/'.join([root,group.replace('.','/'),name,version,filename])
        part = cache/(filename+'.part')
        subprocess.run(['curl','-fsSL','--proto','=https','--retry','3','--max-time','360',
                        url,'-o',str(part)],check=True)
        if not valid(part,sha):
            raise ValueError(f'Incorrect checksum for {filename}')
        part.replace(path)
    if ext=='aar':
        with zipfile.ZipFile(path) as archive:
            path=path.with_suffix('.jar')
            path.write_bytes(archive.read('classes.jar'))
    return str(path) if name!='android-all-instrumented' else ''

with concurrent.futures.ThreadPoolExecutor(5) as workers:
    jars = workers.map(resolve, (source/'inputs.sha256').read_text().splitlines())
    print(':'.join(filter(None,jars)))
