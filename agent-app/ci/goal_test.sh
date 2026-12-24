#!/usr/bin/env bash
# Smart mode on an emulator: the language model reads the screen and works towards a goal by itself.
set -x
APK="$1"; OUT="$2"
mkdir -p "$OUT"
R="$OUT/results.txt"; : > "$R"
PKG=com.sappa.plume.agent
note() { echo "$*" | tee -a "$R"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
top() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|ResumedActivity" | sed 's/.*u0 //; s/ t[0-9]*.*//'; }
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
adb push /tmp/brain.litertlm /sdcard/Android/data/$PKG/files/brain.litertlm; rm /tmp/brain.litertlm
adb shell am force-stop $PKG
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.control.ControlService
adb shell settings put secure accessibility_enabled 1
sleep 5
adb shell am start -n $PKG/.ui.HomeActivity --es page smart; sleep 3; shot 01_smart_ready

goal 10_dark "turn on dark theme"; note "dark theme: $(adb shell cmd uimode night)"
goal 11_timeout "make my screen stay on for five minutes"; note "timeout: $(adb shell settings get system screen_off_timeout)"
goal 11b_wifi "is my wifi switched on"
note "memory with the model: $(adb shell dumpsys meminfo $PKG | grep -m1 'TOTAL PSS')"
goal 12_android "which android version does this phone have"
goal 12b_alarm "add an alarm for monday in the clock app" 120
goal 13_storage "how much storage is used on my phone"
goal 14_stopwatch "please start the stopwatch"
goal 15_vibrate "turn off tap and click sounds"; note "touch sounds: $(adb shell settings get system sound_effects_enabled)"
adb shell am start -n $PKG/.ui.HomeActivity --es page log; sleep 3; shot 50_log
exit 0
