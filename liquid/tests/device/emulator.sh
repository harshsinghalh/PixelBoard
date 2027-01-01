#!/usr/bin/env bash
# Disposable CI emulator only. Never select another IME or enter text on a real phone.
set -euo pipefail
cd "$(dirname "$0")/../.."
[[ "${GITHUB_ACTIONS:-}" == true ]] || { echo "Run on a disposable Actions runner"; exit 1; }
out="$PWD/build/device"
mkdir -p "$out/result"
bash tests/device/build.sh
image="system-images;android-${EMULATOR_API:-34};${EMULATOR_FLAVOR:-google_apis_playstore};x86_64"
if [[ "${EMULATOR_API:-34}" == 33 ]]; then
    # The newer API 33 images only support x86_64. Use Google's ARM-capable
    # revision in this disposable runner, verified before running any of it.
    image="system-images;android-33;google_apis;x86_64"
    sdkmanager "emulator" >"$out/sdk.log"
    curl --proto '=https' --proto-redir '=https' --retry 3 --max-time 280 -fsSL \
        https://dl.google.com/android/repository/sys-img/google_apis/x86_64-33_r10.zip -o "$out/api33.zip"
    echo "71cd5ab0990ae34a98f48d1b282414219ba22160e253f7bf8d91d84a08d4da57  $out/api33.zip" | sha256sum -c -
    location="$ANDROID_HOME/system-images/android-33/google_apis"
    mkdir -p "$location"
    unzip -qo "$out/api33.zip" -d "$location"
    grep -F 'ro.system.product.cpu.abilist=x86_64,arm64-v8a' "$location/x86_64/build.prop"
else
    sdkmanager "emulator" "$image" >"$out/sdk.log"
fi
echo no | avdmanager create avd --name keyboard-test --package "$image" --device "pixel_2"
export ANDROID_SERIAL=emulator-5554
if [[ ! -w /dev/kvm ]]; then sudo setfacl -m "u:$(id -un):rw" /dev/kvm; fi
adb start-server
"$ANDROID_HOME/emulator/emulator" -avd keyboard-test -port 5554 -accel on -no-window -no-snapshot -no-boot-anim \
    -no-audio -gpu swiftshader_indirect -no-metrics -camera-back none -camera-front none >"$out/emulator.log" 2>&1 &
emulator_pid=$!
cleanup() {
    if kill -0 "$emulator_pid" 2>/dev/null; then
        timeout 8 adb logcat -d -b crash -t 120 >"$out/result/crashes.txt" || true
        timeout 8 adb logcat -d -v brief -s PixelBoard AndroidRuntime libc DEBUG chromium AudioRecord AudioFlinger WebViewFactory |
            tail -n 140 >"$out/result/keyboard-log.txt" || true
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
adb shell getprop ro.product.cpu.abilist | tee "$out/result/abis.txt" | grep arm64-v8a
adb install build/PixelBoard-1.4.3-TinyASR-arm64.apk
package=com.akshaykadam.pixelboard
ime=$package/com.android.inputmethod.latin.LatinIME
# Package registration on a cold Play image can lag behind a large streamed install.
for i in {1..25}; do
    adb shell ime list -a -s > "$out/result/imes.txt"
    if grep -Fq "$ime" "$out/result/imes.txt"; then break;fi
    sleep 1
done
cat "$out/result/imes.txt"
if ! grep -Fq "$ime" "$out/result/imes.txt"; then
    adb shell dumpsys package "$package" | grep -iE 'LatinIME|InputMethod|Activity|installed=' | head -45 || true
    adb logcat -d | grep -E 'InputMethodManagerService|com.akshaykadam.pixelboard' | tail -32 || true
    adb shell am start -W -n "$package/com.google.android.apps.inputmethod.latin.preference.SettingsActivity"
    sleep 4
    adb shell ime list -a -s | grep -F "$ime"
fi
adb shell ime enable "$ime"
adb shell ime set "$ime"
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell am start -W -n org.pixelboard.probe/.Editor
for i in {1..25};do
    adb shell dumpsys input_method >"$out/method.txt"
    if grep -q 'mInputShown=true' "$out/method.txt" && adb shell pidof "$package" >/dev/null;then break;fi
    sleep 1
done
sleep 5
adb shell dumpsys input_method >"$out/method.txt"
grep -E 'mCurId=|mCurMethodId=|mInputShown=' "$out/method.txt"
grep -F "$ime" "$out/method.txt" | grep -E 'mCurId=|mCurMethodId='
grep -q 'mInputShown=true' "$out/method.txt"
adb shell pidof "$package"
adb exec-out screencap -p >"$out/result/keyboard.png"
adb shell wm size
adb shell 'for i in $(seq 1 20);do input tap 537 1430;done'
sleep 1
adb shell uiautomator dump /sdcard/editor.xml
adb exec-out cat /sdcard/editor.xml >"$out/result/editor.xml"
python3 - "$out/result/editor.xml" <<'PY'
import sys,xml.etree.ElementTree as ET
editors=[e for e in ET.parse(sys.argv[1]).iter('node') if e.get('class')=='android.widget.EditText']
# The stock emoji introduction can take accessibility focus after typing.
# Measure the result in the test editor and require all 20 key presses.
assert editors and editors[0].get('package')=='org.pixelboard.probe'
typed=editors[0].get('text','')
print("Characters received from 20 taps:",len(typed))
assert len(typed)==20 and typed.isalpha(), 'Not all taps reached the editor'
PY
adb exec-out screencap -p >"$out/result/typing.png"
adb shell am start -W -n "$package/com.google.android.apps.inputmethod.latin.preference.SettingsActivity"
sleep 4
adb shell uiautomator dump /sdcard/settings.xml
adb exec-out cat /sdcard/settings.xml >"$out/result/settings.xml"
adb exec-out screencap -p >"$out/result/settings.png"
if [[ "${CHECK_OFFLINE_VOICE:-true}" == true ]]; then
    python3 tests/device/check_options.py
fi
if adb logcat -b crash -d | grep -F "$package";then exit 1;fi
