#!/usr/bin/env bash
# Installs the APK, visits every screen and saves screenshots.
set -u
OUT="${1:-out}"
APK="${2:-app/build/outputs/apk/release/app-release.apk}"
PKG=com.sappa.cadence
ACT=com.example.MainActivity
mkdir -p "$OUT"
shot() { sleep "${2:-4}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
open_tab() { adb shell am start -n $PKG/$ACT --es tab "$1" >/dev/null; }

adb install -r "$APK" | tee "$OUT/install.txt"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -n $PKG/$ACT
shot 01-today 10
adb shell input swipe 540 1800 540 700 500; shot 02-today-scrolled 3
open_tab habits; shot 03-habits 5
open_tab insights; shot 04-insights 6
adb shell input swipe 540 1800 540 500 500; shot 05-insights-2 3
adb shell input swipe 540 1800 540 500 500; shot 06-insights-3 3
adb shell input swipe 540 1800 540 500 500; shot 07-insights-4 3
open_tab settings; shot 08-settings 5
open_tab editor; shot 09-editor 5
adb shell input swipe 540 1800 540 600 500; shot 10-editor-2 3
adb shell input keyevent KEYCODE_BACK; sleep 2
open_tab list; shot 11-list-view 5
open_tab today; sleep 2
adb shell cmd uimode night yes; sleep 4
open_tab today; shot 12-today-dark 6
open_tab insights; shot 13-insights-dark 6
adb shell cmd uimode night no
adb shell cmd statusbar expand-notifications; shot 14-notifications 5
adb shell cmd statusbar collapse
adb logcat -d -b crash > "$OUT/crash.txt" || true
adb logcat -d | grep -iE "AndroidRuntime|cadence" | tail -300 > "$OUT/logcat.txt" || true
echo "crash lines: $(wc -l < "$OUT/crash.txt")"
