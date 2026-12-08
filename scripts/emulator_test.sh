#!/usr/bin/env bash
# Installs the release APK on the emulator, exercises every screen and the notification, and saves screenshots.
set -u
OUT="${1:-out}"
APK="${2:-app/build/outputs/apk/release/app-release.apk}"
PKG=com.sappa.ramlens
mkdir -p "$OUT"
shot() { sleep "${2:-4}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
open_tab() { adb shell am start -n $PKG/.ui.MainActivity --es tab "$1" >/dev/null; }

adb install -r "$APK" | tee "$OUT/install.txt"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -n $PKG/.ui.MainActivity
shot 01-memory-locked 8
open_tab apps; shot 02-apps-locked 5
open_tab insights; shot 03-insights-locked 4
adb shell cmd statusbar expand-notifications; shot 04-notification-locked 4
adb shell cmd statusbar collapse

# Generate some usage, then unlock usage access and the memory report the way a user would over ADB.
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 6
adb shell am start -a android.intent.action.DIAL >/dev/null; sleep 6
adb shell am start -a android.intent.action.VIEW -d "content://contacts/people" >/dev/null; sleep 5
adb shell appops set $PKG GET_USAGE_STATS allow
adb shell pm grant $PKG android.permission.PACKAGE_USAGE_STATS
adb shell pm grant $PKG android.permission.DUMP
echo "dump permission: $(adb shell dumpsys package $PKG | grep -c 'android.permission.DUMP: granted=true')" | tee "$OUT/permissions.txt"
adb shell am force-stop $PKG
adb shell am start -n $PKG/.ui.MainActivity >/dev/null
shot 05-memory-full 12
adb shell input swipe 500 1600 500 400 400; shot 06-memory-explained 2
open_tab apps; shot 07-apps-full 8
adb shell input swipe 500 1600 500 400 400; shot 08-apps-list 2
open_tab insights; shot 09-insights 12
adb shell input swipe 500 1600 500 300 400; shot 10-insights-apps 2
adb shell input swipe 500 1600 500 300 400; shot 11-insights-battery 2
open_tab settings; shot 12-settings 4
adb shell input swipe 500 1600 500 300 400; shot 13-settings-privacy 2
adb shell cmd statusbar expand-notifications; shot 14-notification-full 6
adb shell cmd statusbar collapse

adb shell cmd uimode night yes; sleep 3
open_tab memory; shot 15-memory-dark 8
adb shell cmd statusbar expand-notifications; shot 16-notification-dark 6
adb shell cmd statusbar collapse
adb shell cmd uimode night no

# Survives a restart of the app process and keeps the foreground service running.
adb shell dumpsys activity services $PKG | grep -E "ServiceRecord|isForeground" > "$OUT/service.txt" || true
adb shell dumpsys notification --noredact | grep -A3 "pkg=$PKG" | head -20 > "$OUT/notification.txt" || true
adb shell dumpsys meminfo $PKG | head -30 > "$OUT/own-meminfo.txt" || true
adb logcat -d -b crash > "$OUT/crash.txt" || true
adb logcat -d | grep -iE "ramlens|AndroidRuntime" | tail -200 > "$OUT/logcat.txt" || true
echo "crash lines: $(wc -l < "$OUT/crash.txt")"
