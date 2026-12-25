#!/bin/bash
# Used by .github/workflows/zegarek-test.yml after emulator-test.sh has installed the debug build:
# puts the tile into the watch's own carousel and taps it, at the screen size of Galaxy Watch 8 Classic.
set -x
mkdir -p shots
TILE=pl.lipinski.plan/pl.lipinski.plan.watch.PlanTileService
op() { adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation "$@"; }
show() { adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0; sleep 4; }
shot() { adb exec-out screencap -p > "shots/kafelek-$1.png"; }
seed() { adb shell am instrument -w -e class "pl.lipinski.plan.watch.TileSeed#$1" pl.lipinski.plan.test/androidx.test.runner.AndroidJUnitRunner | tee "shots/$1.txt"; sleep 2; }
# taps are given in thousandths of the screen
tap() { adb shell input tap $((W * $1 / 1000)) $((W * $2 / 1000)); sleep 3; }

adb shell wm size 438x438
adb shell wm density 340
W=438
sleep 12
adb shell input keyevent KEYCODE_WAKEUP
seed seedNavy
adb logcat -c
op add-tile --ecn component $TILE | tee shots/kafelek.txt
sleep 5
show
shot 1-granat
tap 500 370
shot 2-odhaczona-rutyna
tap 500 620
shot 3-odhaczone-zadanie
tap 390 870
shot 4-cofniete
tap 500 150
shot 5-otwarta-aplikacja
# Unticked in the app: the tile must follow by itself (PlanListener).
tap 300 740
shot 6-odznaczona-w-aplikacji
adb shell input keyevent KEYCODE_HOME
sleep 2
show
shot 7-po-zmianie-w-aplikacji
tap 500 870
sleep 2
shot 8-dodaj
adb shell dumpsys activity activities | grep -E 'ResumedActivity' | tee -a shots/kafelek.txt
adb shell input keyevent KEYCODE_HOME
sleep 2
seed seedGreen
adb shell input keyevent KEYCODE_WAKEUP
show
shot 8-zielen
# The shrunk release build over it, the list stays.
adb install -r android/wear/build/outputs/apk/release/wear-release.apk
sleep 4
op add-tile --ecn component $TILE | tee -a shots/kafelek.txt
sleep 4
show
shot 9-release
tap 500 370
shot 9-release-odhaczona
adb logcat -d | grep -iE 'AndroidRuntime|PlanTile|TileService|protolayout|tiles' | tail -150 > shots/logcat-kafelek.txt
adb shell wm size reset
adb shell wm density reset
sleep 6
! grep -q 'FATAL' shots/logcat-kafelek.txt
