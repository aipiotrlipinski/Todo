#!/bin/bash
# Used by .github/workflows/zegarek-test.yml: installs the watch app on the emulator, taps through it, saves pictures to shots/.
set -x
mkdir -p shots
# The watch shows "Starting…" over everything for a while after boot.
for i in $(seq 40); do
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -q 'Starting' || break
  sleep 3
done
# …and then its charging screen, which would cover the app.
adb shell dumpsys battery unplug
adb shell svc power stayon true
sleep 25
adb shell input keyevent KEYCODE_WAKEUP
adb shell getprop ro.build.version.sdk
adb install -r android/wear/build/outputs/apk/debug/wear-debug.apk
adb install -r -t android/wear/build/outputs/apk/androidTest/debug/wear-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w -e notClass pl.lipinski.plan.watch.TileSeed pl.lipinski.plan.test/androidx.test.runner.AndroidJUnitRunner | tee shots/test.txt
adb logcat -d -s PlanTest AndroidRuntime TestRunner > shots/logcat.txt
adb pull /sdcard/Android/data/pl.lipinski.plan/files/shots/. shots/
bash android/wear/tile-test.sh; TILE_OK=$?
# Release build (shrunk) started from scratch, then the bezel.
adb uninstall pl.lipinski.plan.test
adb install -r android/wear/build/outputs/apk/release/wear-release.apk
adb logcat -c
adb shell am start -W -n pl.lipinski.plan/pl.lipinski.plan.watch.MainActivity
sleep 5
adb exec-out screencap -p > shots/release-1-start.png
for i in 1 2 3; do adb shell input rotaryencoder scroll --axis SCROLL,-1; sleep 0.4; done
sleep 1
adb exec-out screencap -p > shots/release-2-pierscien.png
adb logcat -d -s AndroidRuntime > shots/logcat-release.txt
[ $TILE_OK = 0 ] && grep -q '^OK (' shots/test.txt && ! grep -q 'FATAL' shots/logcat-release.txt
