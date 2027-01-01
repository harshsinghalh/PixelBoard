"""Exercise the real PixelBoard settings and IME on the disposable emulator."""
import os
from pathlib import Path
import re
import subprocess as sp
import time
import xml.etree.ElementTree as ET

def adb(*args):
    return sp.check_output(['adb', *map(str,args)], timeout=25)

assert os.environ.get('GITHUB_ACTIONS')=='true'
assert adb('shell','getprop','ro.kernel.qemu').strip()==b'1'
out=Path('build/device/result')
pkg='com.akshaykadam.pixelboard'
def shell(*args): return adb('shell',*args).decode().strip()

def shot(name):
    (out/(name+'.png')).write_bytes(adb('exec-out','screencap','-p'))

def nodes():
    shell('uiautomator','dump','/sdcard/ui.xml')
    data=adb('exec-out','cat','/sdcard/ui.xml')
    (out/'last.xml').write_bytes(data)
    return list(ET.fromstring(data).iter('node'))

def find(text, scrolls=0, *, tap=True):
    for attempt in range(scrolls+1):
        for n in nodes():
            t=(n.get('text','')+' '+n.get('content-desc','')).lower()
            if text.lower() not in t: continue
            x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
            if y1>=y2 or x1>=x2: continue
            if tap:
                shell('input','tap',(x1+x2)//2,(y1+y2)//2)
                time.sleep(1.4)
            print('Found',text,flush=True)
            return n
        if attempt<scrolls:
            shell('input','swipe',510,1520,510,555,470)
            time.sleep(.7)
    raise AssertionError('Not found: '+text)

def editor():
    shell('am','force-stop','org.pixelboard.probe')
    shell('am','start','-W','-n','org.pixelboard.probe/.Editor')
    time.sleep(4)

def settings():
    shell('am','start','-W','-n',pkg+'/com.google.android.apps.inputmethod.latin.preference.SettingsActivity')
    time.sleep(3)
    find('Advanced settings',4)
    shot('advanced')

def colors():
    import struct
    buf=adb('exec-out','screencap')
    width,height,fmt=struct.unpack_from('<3I',buf)
    assert fmt in (1,2) and (width,height)==(1080,1920)
    header=len(buf)-width*height*4
    assert 12<=header<=32
    def rgb(x,y):
        i=header+(width*y+x)*4
        return tuple(buf[i:i+3])
    return rgb

def locate_bar():
    # An unfocused IME is absent from uiautomator's active application window.
    # Inspect two empty areas of the in-app gradient on the Pixel 2 emulator.
    rgb=colors()
    def match(x,y,expected):
        return all(abs(a-b)<=3 for a,b in zip(rgb(x,y),expected))
    hits=[y for y in range(450,1820) if match(60,y,(18,22,24))
          and match(1019,y,(18,22,24)) and match(340,y,(25,32,33))]
    return hits[len(hits)//2] if len(hits)>50 else None

settings()
shell('pm','grant',pkg,'android.permission.RECORD_AUDIO')
find('TinyASR offline dictation',5)
find('Cosmos Orb',2)
shot('enabled')
find('Liquid Glass',4)
time.sleep(1)
shot('themes')
editor()
shot('voice-bar')
y=locate_bar()
assert y, 'No TinyASR row visible'
print('Dedicated offline shortcut visible at',y,flush=True)
shell('input','tap',536,y)
start=time.monotonic()
time.sleep(1)
shot('opening')
# The first model extraction and native translation can be slow. Wait for the
# actual enabled Done chip, sampling both ends of the panel to exclude the IME.
while time.monotonic()-start < 90:
    rgb=colors()
    if (rgb(870,y+15)[0]>150 and rgb(540,y+80)[0]<15 and rgb(115,y+48)[0]<90):
        break
    if locate_bar(): raise AssertionError('Recording exited before reaching the listening state')
    time.sleep(1)
else:
    raise AssertionError('Done button did not become active')
print('Recorder entered listening mode in %.1f seconds'%(time.monotonic()-start),flush=True)
shot('listening')
time.sleep(4)
shot('active')
shell('input','swipe',750,1500,320,1500,300)
time.sleep(2)
shot('swipe')
shell('input','tap',125,y+15)
time.sleep(2)
assert locate_bar(), 'Cancel did not restore the regular keyboard'
find('Password')
time.sleep(2)
shot('password')
assert not locate_bar(), 'Voice shortcut remained in password field'
print('Keyboard restored after cancel, shortcut hidden on password fields.')
