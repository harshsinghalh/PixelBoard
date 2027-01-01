#!/usr/bin/env bash
# Only run on a disposable Actions emulator. Never automate a person's keyboard settings.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]] || exit 2
cd "$(dirname "$0")/../.."
bash tests/liquid/build.sh
out="$PWD/liquid/build/replay"
result="$out/result"
mkdir -p "$result"
sdkmanager "emulator" "system-images;android-33;google_apis;x86_64" >"$out/sdk.log"
echo no | avdmanager create avd --name stress --package "system-images;android-33;google_apis;x86_64" --device "pixel_2"
export ANDROID_SERIAL=emulator-5554
if [[ ! -w /dev/kvm ]];then sudo setfacl -m "u:$(id -un):rw" /dev/kvm;fi
adb start-server
"$ANDROID_HOME/emulator/emulator" -avd stress -port 5554 -accel on -no-window -no-snapshot -no-boot-anim \
    -no-audio -gpu swiftshader_indirect -no-metrics -camera-back none -camera-front none >"$out/emulator.log" 2>&1 &
emulator_pid=$!
cleanup() {
    if kill -0 "$emulator_pid" 2>/dev/null;then
        timeout 10 adb logcat -d -b crash -t 120 >"$result/crashes.txt" || true
        timeout 10 adb exec-out screencap -p >"$result/last.png" || true
        timeout 6 adb emu kill || true
    fi
    tail -10 "$out/emulator.log"
}
trap cleanup EXIT
for i in {1..120}; do
    kill -0 "$emulator_pid"
    if [[ "$(timeout 4 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]];then break;fi
    sleep 2
done
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
adb shell getprop ro.build.version.release
adb shell input keyevent 82
adb install "$out/Editor.apk"
adb install download/PixelBoard-Liquid-*.apk
app=com.harshsinghalh.pixelboard.liquid
ime=$app/com.akshaykadam.pixelboard.extension.glass.LiquidIme
for i in {1..20};do
    if adb shell ime list -a -s | grep -F "$ime";then break;fi
    sleep 1
done
adb shell ime enable "$ime"
adb shell ime set "$ime"
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell pm grant "$app" android.permission.RECORD_AUDIO
adb shell am start -W -n "$app/com.akshaykadam.pixelboard.extension.glass.LiquidSetup"
sleep 2
adb shell input swipe 502 1610 502 380 370
sleep 1
adb shell uiautomator dump /sdcard/setup.xml
adb exec-out cat /sdcard/setup.xml >"$out/setup.xml"
python3 - "$out/setup.xml" <<'PY'
import re,subprocess,sys,xml.etree.ElementTree as ET
for e in ET.parse(sys.argv[1]).iter('node'):
    if e.get('text')=='TinyASR offline dictation':
        left,top,right,bottom=map(int,re.findall(r'\d+',e.get('bounds')))
        if e.get('checked')!='true':
            subprocess.run(['adb','shell','input','tap',str((left+right)//2),str((top+bottom)//2)],check=True)
        break
else:
    sys.exit('Missing dictation switch')
PY
sleep 1
adb shell screenrecord --size 540x960 --time-limit 24 --bit-rate 3000000 /sdcard/liquid.mp4 </dev/null >"$out/record.log" 2>&1 &
recorder=$!
adb shell am instrument -w -r org.pixelboard.probe/.Stress | tee "$result/status.txt"
wait "$recorder" || cat "$out/record.log"
adb pull /sdcard/liquid.mp4 "$result/screen.mp4" || true
for name in $(adb shell run-as org.pixelboard.probe ls files | tr -d '\r');do
    if [[ "$name" =~ ^[a-z]+[0-9]?.png$ ]];then
        adb exec-out run-as org.pixelboard.probe cat "files/$name" >"$result/$name"
    fi
done
adb shell dumpsys gfxinfo "$app" | head -35 || true
adb shell pidof "$app"
adb logcat -d -b crash -t 120 >"$result/crashes.txt"
if grep -Fq "$app" "$result/crashes.txt"; then echo "Unexpected keyboard crash";exit 1;fi
grep -F "STRESS PASSED" "$result/status.txt"
grep -F "INSTRUMENTATION_CODE: -1" "$result/status.txt"
