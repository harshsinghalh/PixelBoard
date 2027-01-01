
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
def mic():
    return shell('cmd','appops','get',pkg,'RECORD_AUDIO')
def sources():
    return sp.check_output(['pactl','list','short','sources']).decode()
before=mic()
print('Before recording',before,flush=True)
# Warm up the null sink. The app must have started AudioRecord before we
# feed the short phrase. Waiting for a screenshot can lose several seconds.
warmup=sp.Popen(['pacat','--device=speech','--latency-msec=40','/dev/zero'])
try:
    shell('input','tap',536,y)
    started=time.monotonic()
    while time.monotonic()-started < 85:
        status=mic()
        if 'running' in status.lower() or 'duration=-1' in status or ('time=' in status and 'time=' not in before):
            break
        time.sleep(.12)
    else:
        shot('no-recorder')
        raise AssertionError('Audio recording never started')
    now=time.monotonic()
    print('Recording after %.2f seconds'%(now-started),status,flush=True)
    time.sleep(.17)
    play=sp.Popen(['paplay','--device=speech','--latency-msec=45','build/speech.wav'])
    time.sleep(.32)
    print('During speech',sources(),mic(),flush=True)
    print('Input streams',sp.check_output(['pactl','list','short','source-outputs']).decode(),flush=True)
    with (out/'listening.png').open('wb') as f:
        snap=sp.Popen(['adb','exec-out','screencap','-p'],stdout=f)
        play.wait(timeout=5)
        time.sleep(max(0,1.98-(time.monotonic()-now)))
        print('Finishing after %.2f seconds'%(time.monotonic()-now),flush=True)
        shell('input','tap',935,y+14)
        snap.wait(timeout=15)
    assert not play.returncode
finally:
    warmup.terminate()
    warmup.wait(timeout=5)
print('After Done',mic(),flush=True)
shot('spoken')
while time.monotonic()-now < 105:
    if locate_bar():break
    time.sleep(1)
shot('committed')
values=[v.get('text','') for v in nodes() if v.get('class')=='android.widget.EditText']
print('Speech fixture committed to test field',values[0] if values else 'No editor',flush=True)
assert locate_bar(), 'Keyboard not restored'
find('Password')
time.sleep(2)
shot('password')
assert not locate_bar(),'Offline voice still visible on password field'
print('Password field protection passed',flush=True)
assert values and re.search(r'hello\W+world',values[0],re.I), 'No matching speech reached the editor'
