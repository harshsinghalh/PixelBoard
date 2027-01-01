
# Runs in the same ephemeral emulator and uses the helpers in check_options.py.
assert os.environ.get('PULSE_SOURCE')=='speech.monitor'
assert sp.check_output(['pactl','get-default-source']).strip()==b'speech.monitor'
print(adb('emu','avd','hostmicon').decode(),flush=True)
shell('pm','grant',pkg,'android.permission.RECORD_AUDIO')
settings()
find('TinyASR offline dictation',5)
shot('tiny-enabled')
editor()
shot('shortcut')
y=locate_bar()
assert y
shell('input','tap',536,y)
started=time.monotonic()
attempt=0
ready=False
seen=False
while time.monotonic()-started < 80:
    attempt+=1
    rgb=colors()
    # Inspect two points on the Cancel and Done buttons, away from their text.
    left, right=rgb(65,y),rgb(886,y)
    panel=left[2]>left[0]+9 and left[2]>39
    print('seconds',int(time.monotonic()-started),'chip colours',left,right,flush=True)
    if attempt<=3 or attempt%6==0:shot('voice-%02d'%attempt)
    if panel:
        seen=True
        if right[0]>150:
            ready=True
            break
    elif seen and locate_bar():
        shot('early-return')
        break
    time.sleep(.65)
shot('ready')
print(shell('cmd','appops','get',pkg,'RECORD_AUDIO'),flush=True)
print('Recording state of virtual source',sp.check_output(['pactl','list','short','sources']).decode(),flush=True)
assert ready,'Did not observe enabled Done control'
print('Listening',flush=True)
sp.run(['paplay','--device=speech','build/speech.wav'],check=True,timeout=20)
time.sleep(1)
shot('spoken')
if not locate_bar():shell('input','tap',935,y)
time.sleep(6)
shot('committed')
values=[v.get('text','') for v in nodes() if v.get('class')=='android.widget.EditText']
print('Speech fixture committed to test field',values[0] if values else 'No editor',flush=True)
assert locate_bar(), 'Keyboard not restored'
find('Password')
time.sleep(2)
shot('password')
assert not locate_bar(),'Offline voice still visible on password field'
print('Password field protection passed',flush=True)
assert values and 'quick brown fox' in values[0].lower(), 'No matching speech reached the editor'
