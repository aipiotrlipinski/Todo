#!/bin/bash
# Used by .github/workflows/zegarek-test.yml: the phone app must start normally where there is no watch.
set -x
mkdir -p shots
adb install -r android/app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -W -n pl.lipinski.plan/.MainActivity
sleep 12
adb exec-out screencap -p > shots/telefon.png
adb logcat -d | grep -E 'AndroidRuntime|Capacitor|chromium' | tail -80 > shots/logcat-telefon.txt
adb shell pidof pl.lipinski.plan && ! grep -q FATAL shots/logcat-telefon.txt
