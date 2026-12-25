#!/bin/bash
# Used by .github/workflows/zegarek-test.yml: the phone app must start normally where there is no watch.
set -x
mkdir -p shots
adb shell settings put global hide_error_dialogs 1 # the emulator's launcher is often slow to answer
sleep 20
adb install -r android/app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -W -n pl.lipinski.plan/.MainActivity
sleep 12
adb exec-out screencap -p > shots/telefon.png
# Projekty → Ustawienia → the "Zegarek" section
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb shell cat /sdcard/ui.xml | python3 -c "
import re, sys
for n in re.findall(r'<node [^>]*>', sys.stdin.read()):
    if re.search(r'(text|content-desc)=\"\s*$1\"', n):
        a, b, c, d = map(int, re.search(r'bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n).groups())
        if c > a and d > b: print((a + c) // 2, (b + d) // 2); break
" | xargs -r adb shell input tap
  sleep 2
}
tap Projekty
tap Ustawienia
for i in 1 2 3 4 5 6; do
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null
  adb shell cat /sdcard/ui.xml | grep -q 'Wyślij teraz' && break
  adb shell input swipe 540 1700 540 700 400; sleep 1
done
adb exec-out screencap -p > shots/telefon-ustawienia.png
adb logcat -d | grep -E 'AndroidRuntime|Capacitor|chromium' | tail -80 > shots/logcat-telefon.txt
adb shell pidof pl.lipinski.plan && ! grep -q FATAL shots/logcat-telefon.txt
