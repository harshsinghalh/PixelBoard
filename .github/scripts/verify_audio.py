# Appended to the emulator-only helpers in liquid/tests/device/check_options.py.
# The audio fixture is synthetic Flite output. Generate hello.pcm with
# ffmpeg -f lavfi -i "flite=text='Hello world.':voice=slt" -ar 16000 -ac 1 -f s16le hello.pcm
import grpc
from microphone_pb2 import AudioFormat, AudioPacket

assert os.environ.get('ANDROID_SERIAL') == 'emulator-5554'
audio=Path('../.github/scripts/hello.pcm').read_bytes()
assert len(audio)==39520
fmt=AudioFormat(samplingRate=16000,format=1)
def packets():
    pcm=bytes(3200)+audio+bytes(6400)
    for i in range(0,len(pcm),640):
        yield AudioPacket(format=fmt,audio=pcm[i:i+640])

def mic():
    return shell('cmd','appops','get',pkg,'RECORD_AUDIO')

# The SDK emulator accepts input locally, including in a headless environment
# without PulseAudio or a physical microphone. Leave the host microphone off.
channel=grpc.insecure_channel('127.0.0.1:8556')
grpc.channel_ready_future(channel).result(timeout=10)
send_audio=channel.stream_unary('/android.emulation.control.EmulatorController/injectAudio',
    request_serializer=AudioPacket.SerializeToString)
shell('pm','grant',pkg,'android.permission.RECORD_AUDIO')
settings()
find('TinyASR offline dictation',5)
shot('tiny-enabled')
editor()
shot('shortcut')
y=locate_bar()
assert y
before=mic()
print('Before recording',before,flush=True)
shell('input','tap',536,y)
started=time.monotonic()
while time.monotonic()-started < 85:
    status=mic()
    if 'running' in status.lower() or 'duration=-1' in status or ('time=' in status and 'time=' not in before):
        break
    time.sleep(.10)
else:
    shot('no-recorder')
    raise AssertionError('Audio recording never started')
now=time.monotonic()
print('Recording after %.2f seconds'%(now-started),status,flush=True)
response=send_audio.future(packets(),timeout=6)
time.sleep(.64)
with (out/'listening.png').open('wb') as f:
    snap=sp.Popen(['adb','exec-out','screencap','-p'],stdout=f)
    print('During speech',mic(),flush=True)
    time.sleep(max(0,2.12-(time.monotonic()-now)))
    print('Finishing after %.2f seconds'%(time.monotonic()-now),flush=True)
    shell('input','tap',935,y+14)
    snap.wait(timeout=15)
response.result(timeout=7)
channel.close()
print('Synthetic microphone stream completed',mic(),flush=True)
shot('spoken')
while time.monotonic()-now < 110:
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
