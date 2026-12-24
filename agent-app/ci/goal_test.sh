#!/usr/bin/env bash
# Smart mode on an emulator: the language model reads the screen and works towards a goal by itself. Slow computers need about five seconds a step.
set -x
APK="$1"; OUT="$2"
mkdir -p "$OUT"
R="$OUT/results.txt"; : > "$R"
PKG=com.sappa.plume.agent
note() { echo "$*" | tee -a "$R"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
top() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|ResumedActivity" | sed 's/.*u0 //; s/ t[0-9]*.*//'; }
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  local b
  b=$(adb shell cat /sdcard/ui.xml | grep -o "<node[^>]*text=\"$1[^\"]*\"[^>]*>" | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  note "tap $1: $b"
  set -- $b
  [ -n "$4" ] && adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}
goal() { # name, words, seconds to wait at most
  adb shell input keyevent HOME; sleep 1; adb logcat -c
  local t=$SECONDS
  adb shell "am start -n $PKG/.ui.AgentActivity --es say '$2'" >/dev/null
  for i in $(seq 1 "${3:-150}"); do sleep 1; adb logcat -d -s PlumeAgent | grep -q "RESULT" && break; done
  shot "$1"
  note "== \"$2\" -> $(top), $((SECONDS - t)) s"
  adb logcat -d -s PlumeAgent | grep -E "RESULT|GOAL|model|step " | sed 's/.*PlumeAgent: /    /' | cut -c1-900 | tee -a "$R"
  adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime: |Fatal signal|lowmemorykiller.*$PKG" | head -12 | tee -a "$R"
}

curl -sfL -o /tmp/brain.litertlm "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm" || { note "no model"; exit 1; }
adb shell settings put global hide_error_dialogs 1
adb logcat -G 8M
adb install -r "$APK"
for p in RECORD_AUDIO READ_CONTACTS POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p; done
note "memory: $(adb shell cat /proc/meminfo | head -3 | tr '\n' ' ')"; note "disk: $(adb shell df -h /data | tail -1)"
adb shell am start -n $PKG/.ui.HomeActivity --es page smart; sleep 4; shot 00_smart_page
# The way a user does it: the file is in Downloads and gets picked in the app.
adb push /tmp/brain.litertlm /sdcard/Download/gemma-4-E2B-it.litertlm; rm /tmp/brain.litertlm
adb shell content call --method scan_volume --uri content://media --arg external_primary >/dev/null
tap_text "Choose gemma"; sleep 5; shot 00b_picker
tap_text "gemma-4-E2B-it"; sleep 6; shot 00c_copying
for i in $(seq 1 60); do adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml | grep -q "Delete the downloaded copy" && break; sleep 3; done
shot 00d_copied; note "picked and copied in: about $((i * 4)) s"
tap_text "Delete the downloaded copy"; sleep 3; note "left in Downloads: $(adb shell ls /sdcard/Download | tr '\n' ' ')"
adb shell am force-stop $PKG
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.control.ControlService
adb shell settings put secure accessibility_enabled 1
sleep 5
adb shell am start -n $PKG/.ui.HomeActivity --es page smart; sleep 3; shot 01_smart_ready

goal 10_dark "turn on dark theme"; note "dark theme: $(adb shell cmd uimode night)"
goal 11_timeout "make my screen stay on for five minutes"; note "timeout: $(adb shell settings get system screen_off_timeout)"
goal 11b_wifi "is my wifi switched on"
note "memory with the model: $(adb shell dumpsys meminfo $PKG | grep -m1 'TOTAL PSS')"
goal 13_storage "how much storage is used on my phone"
adb shell am start -n $PKG/.ui.HomeActivity --es page log; sleep 3; shot 50_log
exit 0
