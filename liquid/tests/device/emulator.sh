#!/usr/bin/env bash
# Disposable CI emulator only. Never select another IME or enter text on a real phone.
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ "${GITHUB_ACTIONS:-}" == true ]] || { echo "Run on a disposable Actions runner"; exit 1; }
out="$PWD/build/device"
mkdir -p "$out/result"
bash tests/device/build.sh
sdkmanager "emulator" "system-images;android-30;google_apis;x86_64" >"$out/sdk.log"
echo no | avdmanager create avd --name keyboard-test --package "system-images;android-30;google_apis;x86_64" --device "pixel_2"
export ANDROID_SERIAL=emulator-5554
if [[ ! -w /dev/kvm ]]; then sudo setfacl -m "u:$(id -un):rw" /dev/kvm; fi
adb start-server
"$ANDROID_HOME/emulator/emulator" -avd keyboard-test -port 5554 -accel on -no-window -no-snapshot -no-boot-anim \
    -no-audio -gpu swiftshader_indirect -no-metrics -camera-back none -camera-front none >"$out/emulator.log" 2>&1 &
emulator_pid=$!
cleanup() {
    if kill -0 "$emulator_pid" 2>/dev/null; then
        timeout 8 adb logcat -d -b crash -t 120 >"$out/result/crashes.txt" || true
        timeout 12 adb exec-out screencap -p >"$out/result/final.png" || true
        timeout 5 adb emu kill || true
    fi
    tail -12 "$out/emulator.log"
}
trap cleanup EXIT
for i in {1..120}; do
    kill -0 "$emulator_pid"
    if [[ "$(timeout 4 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then break; fi
    sleep 2
done
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
adb shell getprop ro.product.cpu.abilist | grep x86_64
adb shell input keyevent 82
adb install "$out/Editor.apk"
adb install build/PixelBoard-Liquid-*.apk
ime=com.harshsinghalh.pixelboard.liquid/com.akshaykadam.pixelboard.extension.glass.LiquidIme
adb shell ime list -a -s | grep -F "$ime"
adb shell ime enable "$ime"
adb shell ime set "$ime"
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell am start -W -n com.harshsinghalh.pixelboard.liquid/com.akshaykadam.pixelboard.extension.glass.LiquidSetup
sleep 2
adb exec-out screencap -p >"$out/result/setup.png"
# Enable local speech through the real UI on this silent emulator only.
adb shell pm grant com.harshsinghalh.pixelboard.liquid android.permission.RECORD_AUDIO
adb shell input swipe 502 1610 502 380 370
sleep 1
adb shell uiautomator dump /sdcard/setup.xml
adb exec-out cat /sdcard/setup.xml >"$out/setup.xml"
python3 - "$out/setup.xml" <<'PY'
import re,subprocess,sys,xml.etree.ElementTree as ET
for e in ET.parse(sys.argv[1]).iter('node'):
    if e.get('text')=='TinyASR offline dictation':
        left,top,right,bottom=map(int,re.findall(r'\d+',e.get('bounds')))
        subprocess.run(['adb','shell','input','tap',str((left+right)//2),str((top+bottom)//2)],check=True)
        break
else:
    print('No visible dictation switch on this profile')
PY
adb shell am start -W -n org.pixelboard.probe/.Editor
for i in {1..45}; do
    adb shell dumpsys input_method >"$out/method.txt"
    if grep -q 'mInputShown=true' "$out/method.txt" && adb shell pidof com.harshsinghalh.pixelboard.liquid >/dev/null;then break;fi
    sleep 2
done
sleep 5
adb shell dumpsys input_method >"$out/method.txt"
grep -E 'mCurId=|mCurMethodId=|mInputShown=' "$out/method.txt"
grep -F "$ime" "$out/method.txt" | grep -E 'mCurId=|mCurMethodId='
grep -q 'mInputShown=true' "$out/method.txt"
adb shell pidof com.harshsinghalh.pixelboard.liquid
adb exec-out screencap -p >"$out/result/keyboard.png"
# The Pixel 2 profile is 1080x1920 with a 420 dpi screen. Exercise real touch events.
adb shell wm size
adb shell 'for i in $(seq 1 20);do input tap 537 1430;done'
sleep 1
adb shell uiautomator dump /sdcard/editor.xml
adb exec-out cat /sdcard/editor.xml >"$out/editor.xml"
python3 - "$out/editor.xml" <<'PY'
import sys,xml.etree.ElementTree as ET
editors=[e for e in ET.parse(sys.argv[1]).iter('node') if e.get('class')=='android.widget.EditText']
assert editors and editors[0].get('focused')=='true'
assert editors[0].get('text') not in ('',None,'Type or dictate a message'), 'No tap committed to the editor'
typed=editors[0].get("text")
print("Characters received from 20 taps:",len(typed))
assert len(typed)==20, "Missing or duplicate key presses"
PY
adb shell pidof com.harshsinghalh.pixelboard.liquid

# Keep a separate capture of the silent microphone test. Real speech uses the desktop JNI suite.
adb exec-out screencap -p >"$out/result/typed.png"
adb shell input tap 1008 1152
sleep 4
adb exec-out screencap -p >"$out/result/voice.png"
adb shell input keyevent 4
sleep 1
adb shell pidof com.harshsinghalh.pixelboard.liquid
adb logcat -d -b crash -t 120 >"$out/result/crashes.txt"
if grep -Fq 'com.harshsinghalh.pixelboard.liquid' "$out/result/crashes.txt";then
    echo "Unexpected preview crash"
    exit 1
fi
