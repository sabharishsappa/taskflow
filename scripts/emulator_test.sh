#!/usr/bin/env bash
# Installs the APK, loads the sample journal, visits every screen and saves screenshots.
set -u
OUT="${1:-out}"
APK="${2:-app/build/outputs/apk/debug/app-debug.apk}"
TEST_APK="${3:-}"
# Debug build: same code as release, but screenshots are allowed (release sets FLAG_SECURE).
PKG=com.sappa.annals.debug
ACT=com.sappa.annals.MainActivity
mkdir -p "$OUT"
shot() { sleep "${2:-4}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
go() { adb shell am start -n $PKG/$ACT --es route "$1" >/dev/null; }
up() { adb shell input swipe 540 1800 540 700 500; }

adb install -r "$APK" | tee "$OUT/install.txt"
if [ -n "$TEST_APK" ]; then
  adb install -r "$TEST_APK" | tee -a "$OUT/install.txt"
  adb shell am instrument -w $PKG.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | tee "$OUT/device-tests.txt"
  adb shell pm clear $PKG
fi
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell settings put global hide_error_dialogs 1 || true
adb logcat -c
adb shell am start -n $PKG/$ACT
shot 00-first-run 12
go sample; shot 01-home 8
up; shot 02-home-scrolled 3
go timeline; shot 03-timeline 5
adb shell input tap 540 640; shot 03b-entry-detail 5
adb shell input swipe 540 1800 540 700 500; shot 03c-entry-detail-2 3
adb shell input keyevent KEYCODE_BACK; sleep 2
up; shot 04-timeline-2 3
go tags; shot 05-tags 5
go calendar; shot 06-calendar 5
go settings; shot 07-settings 5
up; shot 08-settings-2 3
go search; shot 09-search 5
adb shell input text "health"; shot 10-search-health 5
adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_BACK; sleep 1
go editor; shot 11-editor 6
adb shell input text "Emulator%stest%sentry"; shot 12-editor-typed 4
adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_BACK; sleep 2
go quick; shot 13-quick-entry 5
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
go reminders; shot 14-reminders 5
go backup; shot 15-backup 5
go security; shot 16-security 5
go appearance; shot 17-appearance 5
go export; shot 18-export 5
go stats; shot 19-stats 6
go datatools; shot 20-datatools 4
adb shell input tap 300 600; shot 21-datatools-run 10
go categories; shot 22-categories 4
go about; shot 23-about 4
go memories; shot 23a-memories 5
go webaccess; shot 23b-webaccess-off 4
adb shell input tap 540 600; shot 23c-webaccess-on 6
go vault; shot 23c-vault-lock 4
go vault-demo; shot 23d-vault-group 7
adb shell input keyevent 4; shot 23e-vault-list 4
go notes-demo; shot 23f-note-open 7
adb shell input keyevent 4; shot 23g-notes-grid 4
go vault-insurance; shot 23h-vault-insurance 7
adb shell input keyevent 4
go vault-compact; shot 23k-vault-compact 5
adb shell input keyevent 4
# The line editor: type a checklist with Enter, end it with Enter on an empty item, then join lines with Backspace.
go note-new-check; sleep 4
adb shell input text "Passport"; adb shell input keyevent 66
adb shell input text "Charger"; adb shell input keyevent 66
adb shell input text "Tickets"; adb shell input keyevent 66; adb shell input keyevent 66
adb shell input text "Leave%sby%s9"; shot 23i-note-typed 3
adb shell input keyevent 66; adb shell input text "AM"; adb shell input keyevent 21; adb shell input keyevent 21; adb shell input keyevent 67
shot 23j-note-joined 3
adb shell input keyevent 4; adb shell input keyevent 4
adb shell cmd uimode night yes; sleep 4
go calendar; shot 24-calendar-dark 6
go timeline; shot 25-timeline-dark 5
adb shell cmd uimode night no
adb shell cmd statusbar expand-notifications; shot 26-notifications 5
adb shell cmd statusbar collapse
adb shell am force-stop $PKG; adb shell am start -n $PKG/$ACT; shot 27-relaunch 8
adb logcat -d -b crash > "$OUT/crash.txt" || true
adb logcat -d | grep -iE "AndroidRuntime|annals|sqlcipher|FATAL" | tail -400 > "$OUT/logcat.txt" || true
echo "crash lines: $(wc -l < "$OUT/crash.txt")"
