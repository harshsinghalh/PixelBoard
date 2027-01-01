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
adb shell getprop ro.product.cpu.abilist | grep arm64-v8a
adb shell input keyevent 82
adb install "$out/Editor.apk"
adb install build/PixelBoard-*.apk
ime=com.akshaykadam.pixelboard/com.android.inputmethod.latin.LatinIME
adb shell ime list -a -s | grep -F "$ime"
adb shell ime enable "$ime"
adb shell ime set "$ime"
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell am start -W -n org.pixelboard.probe/.Editor
for i in {1..45}; do
    adb shell dumpsys input_method >"$out/method.txt"
    if grep -q 'mInputShown=true' "$out/method.txt" && adb shell pidof com.akshaykadam.pixelboard >/dev/null;then break;fi
    sleep 2
done
sleep 5
adb shell dumpsys input_method >"$out/method.txt"
grep -E 'mCurId=|mCurMethodId=|mInputShown=' "$out/method.txt"
grep -F "$ime" "$out/method.txt" | grep -E 'mCurId=|mCurMethodId='
grep -q 'mInputShown=true' "$out/method.txt"
adb shell pidof com.akshaykadam.pixelboard
adb exec-out screencap -p >"$out/result/keyboard.png"
# Tap a letter in the middle of the board, below the suggestion strip.
adb shell wm size
adb shell input tap 540 1510
sleep 1
adb shell uiautomator dump /sdcard/editor.xml
adb exec-out cat /sdcard/editor.xml >"$out/editor.xml"
python3 - "$out/editor.xml" <<'PY'
import sys,xml.etree.ElementTree as ET
editors=[e for e in ET.parse(sys.argv[1]).iter('node') if e.get('class')=='android.widget.EditText']
assert editors and editors[0].get('focused')=='true'
assert editors[0].get('text') not in ('',None,'Type or dictate a message'), 'No tap committed to the editor'
print("Text reached the editor after a key press.")
PY
adb shell pidof com.akshaykadam.pixelboard
