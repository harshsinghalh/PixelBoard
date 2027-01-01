"""Wait for LatinIME to draw keys before sending touch events on the CI Pixel 2."""
import os
import struct
import subprocess as sp
import time

def adb(*args):
    return sp.check_output(['adb',*args],timeout=15)

assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert os.environ.get('ANDROID_SERIAL') == 'emulator-5554'
assert adb('shell','getprop','ro.kernel.qemu').strip()==b'1'
pkg='com.akshaykadam.pixelboard'
def diagnostics():
    sp.run(['adb','shell','dumpsys','activity','exit-info',pkg],timeout=10,check=False)
    events=adb('logcat','-d','-b','events','-v','brief','-t','1000').decode(errors='replace')
    print('\n'.join([line for line in events.splitlines() if pkg in line][-24:]),flush=True)

for attempt in range(3):
    if attempt:
        diagnostics()
        adb('shell','am','force-stop','org.pixelboard.probe')
        adb('shell','am','start','-W','-n',pkg+'/com.google.android.apps.inputmethod.latin.preference.SettingsActivity')
        time.sleep(5)
        adb('shell','am','start','-W','-n','org.pixelboard.probe/.Editor')
        time.sleep(3)
    deadline=time.monotonic()+35
    ready=0
    while time.monotonic()<deadline:
        buf=adb('exec-out','screencap')
        w,h,fmt=struct.unpack_from('<3I',buf)
        assert (w,h)==(1080,1920) and fmt in (1,2)
        first=len(buf)-w*h*4
        assert 12<=first<=32
        # The empty probe background is uniform at key height. Only proceed
        # after high-contrast key labels appear on two consecutive frames.
        row=buf[first+1320*w*4:first+1580*w*4:4]
        if sum(v>152 for v in row)>400 and sum(v<96 for v in row)>400:
            ready+=1
            if ready>=2:
                print('Keyboard labels visible', flush=True)
                raise SystemExit(0)
        else:
            ready=0
        time.sleep(.75)
diagnostics()
raise AssertionError('Keyboard still blank after reopening test editor')
