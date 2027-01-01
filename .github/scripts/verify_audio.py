# Appended to the emulator-only helpers in liquid/tests/device/check_options.py.
# The audio fixture is synthetic Flite output. Generate hello.pcm with
# ffmpeg -f lavfi -i "flite=text='Hello world.':voice=slt" -ar 16000 -ac 1 -f s16le hello.pcm
import grpc
from microphone_pb2 import AudioFormat, AudioPacket

assert os.environ.get('ANDROID_SERIAL') == 'emulator-5554'
# For fox.pcm replace the Flite text above with The quick brown fox jumps.
def packets(name,rate):
    data=Path('../.github/scripts/'+name+'.pcm').read_bytes()
    if rate==48000:
        # Feed the virtual HAL its native sample rate. Both channels carry
        # the same signal. Linear interpolation avoids discontinuities.
        from array import array
        samples=array('h',data)
        raw=array('h')
        for a,b in zip(samples,samples[1:]):
            for n in (a,(a*2+b)//3,(a+b*2)//3):
                raw.extend([n,n])
        data=raw.tobytes()
    channels=2 if rate==48000 else 1
    fmt=AudioFormat(samplingRate=rate,channels=channels-1,format=1)
    size=2*channels*rate//50
    pcm=bytes(size*5)+data+bytes(size*8)
    start=time.monotonic()
    for i in range(0,len(pcm),size):
        time.sleep(max(0,start+i/size*.02-time.monotonic()))
        yield AudioPacket(format=fmt,audio=pcm[i:i+size].ljust(size,b'\0'))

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
def exercise(name,rate,limit,expected):
    editor()
    shot(name+'-shortcut')
    y=locate_bar()
    assert y
    print('Before recording',name,rate,mic(),flush=True)
    shell('input','tap',536,y)
    started=time.monotonic()
    while time.monotonic()-started < 100:
        status=mic()
        if 'running' in status.lower() or 'duration=-1' in status:
            break
        time.sleep(.10)
    else:
        shot(name+'-no-recorder')
        raise AssertionError('Audio recording never started')
    now=time.monotonic()
    print('Recording after %.2f seconds'%(now-started),status,flush=True)
    response=send_audio.future(packets(name,rate),timeout=8)
    time.sleep(.68)
    with (out/(name+'-listening.png')).open('wb') as f:
        snap=sp.Popen(['adb','exec-out','screencap','-p'],stdout=f)
        print('During speech',mic(),flush=True)
        time.sleep(max(0,limit-(time.monotonic()-now)))
        print('Finishing after %.2f seconds'%(time.monotonic()-now),flush=True)
        shell('input','tap',935,y+14)
        snap.wait(timeout=15)
    response.result(timeout=8)
    print('Microphone stream completed',mic(),flush=True)
    shot(name+'-spoken')
    print('After Done',mic(),flush=True)
    i=0
    while time.monotonic()-now < 120:
        i+=1
        if locate_bar():break
        if i%5==1:shot(name+'-processing-%d'%i)
    shot(name+'-committed')
    values=[v.get('text','') for v in nodes() if v.get('class')=='android.widget.EditText']
    text=values[0] if values and values[0]!='Type or dictate a message' else ''
    print('Text in test field',name,repr(text),flush=True)
    assert locate_bar(), 'Keyboard not restored'
    return bool(re.search(expected,text,re.I))

hello=exercise('hello',48000,2.10,r'hello\W+world')
fox=exercise('fox',16000,2.37,r'quick\W+brown\W+fox')
channel.close()
print('Speech checks',hello,fox,flush=True)
find('Password')
time.sleep(2)
shot('password')
assert not locate_bar(),'Offline voice still visible on password field'
print('Password field protection passed',flush=True)
assert hello and fox, 'The two utterances must independently reach the editor'
