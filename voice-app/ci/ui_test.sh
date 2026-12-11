#!/usr/bin/env bash
# Installs Plume Voice on the emulator, turns on its accessibility service and captures screenshots.
set -x
APK="$1"; OUT="$2"
mkdir -p "$OUT"
PKG=com.sappa.plume.voice
SVC=$PKG/com.sappa.plume.bubble.BubbleService
ACT=$PKG/com.sappa.plume.settings.SettingsActivity
adb install -r "$APK"
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell settings put global hide_error_dialogs 1
sleep 10
adb logcat -c

shot() { sleep "${2:-1.5}"; adb exec-out screencap -p > "$OUT/$1.png"; }
tap_text() {
  local nth=${2:-1}
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  b=$( (grep -o "<node[^>]*text=\"$1\"[^>]*>" /tmp/ui.xml; grep -o "<node[^>]*\(text\|content-desc\)=\"[^\"]*$1[^\"]*\"[^>]*>" /tmp/ui.xml) | sed -n "${nth}p" | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  set -- $b
  [ -n "$4" ] && adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}
bounds_of() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  grep -o "<node[^>]*$1[^>]*>" /tmp/ui.xml | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' '
}

# 1. First launch: setup screen (accessibility still off).
adb shell am start -n $ACT
shot 00_home_setup 4
# Find the search box now: uiautomator suspends other accessibility services, so it isn't used after step 2.
SB=$(bounds_of 'class="android.widget.EditText"'); echo "search box: $SB"
set -- $SB; EX=$(( ($1 + $3) / 2 )); EY=$(( ($2 + $4) / 2 ))
tap_text "Turn on"
shot 01_accessibility_explainer 1.5
adb shell input keyevent BACK
# 2. Turn the accessibility service on (as the user would in Settings) and start the mic service from the app.
adb shell settings put secure enabled_accessibility_services $SVC
adb shell settings put secure accessibility_enabled 1
sleep 4
adb shell settings get secure enabled_accessibility_services > "$OUT/a11y.txt"
adb shell dumpsys accessibility | grep -iE "plume|Bound services|Enabled services|crash" | head -20 >> "$OUT/a11y.txt"
cat "$OUT/a11y.txt"
adb shell am start -n $ACT; sleep 1; adb shell input keyevent BACK; sleep 1; adb shell am start -n $ACT
shot 02_home_ready 4
# 3. Tap the "try it" text box: the bubble appears.
tap_editable() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  b=$(grep -o '<node[^>]*class="android.widget.EditText"[^>]*>' /tmp/ui.xml | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  set -- $b
  [ -n "$4" ] && adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}
adb shell input tap $EX $EY
shot 03_bubble_over_keyboard 3
adb shell dumpsys window windows > "$OUT/windows.txt"
echo "overlays with keyboard open: $(grep -c 'ty=ACCESSIBILITY_OVERLAY' "$OUT/windows.txt")"
# 3b. Close the keyboard (the text box keeps focus): the bubble should go away.
adb shell input keyevent BACK
shot 03b_keyboard_closed_no_bubble 2.5
echo "overlays with keyboard closed: $(adb shell dumpsys window windows | grep -c 'ty=ACCESSIBILITY_OVERLAY')"
adb shell input tap $EX $EY
sleep 2.5
# 4. Long-press the bubble for its menu (bubble is a 80 dp window at the right edge).
W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); SW=${W%x*}; SH=${W#*x}
B=$(adb shell dumpsys window windows | grep -B2 -A30 "ty=ACCESSIBILITY_OVERLAY" | grep -o "mFrame=\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]" | head -1 | grep -o '[0-9]\+' | tr '\n' ' ')
echo "bubble frame: $B"
set -- $B
if [ -n "$4" ]; then BX=$(( ($1 + $3) / 2 )); BY=$(( ($2 + $4) / 2 )); else BX=$((SW - 110)); BY=$((SH * 42 / 100 + 80)); fi
adb shell input swipe $BX $BY $BX $BY 900
shot 04_bubble_menu 1.5
adb shell input keyevent BACK; adb shell input tap 100 300
# 5. Tap the bubble: no model is downloaded, so it explains what to do.
adb shell input tap $EX $EY
sleep 2
adb shell input tap $BX $BY
shot 05_bubble_tap_no_model 1.2
# 5b. Leave the app while listening: dictation should stop by itself.
sleep 2
adb shell input keyevent HOME
shot 06_left_app 3
adb logcat -d | grep -E "PlumeVoice.*(dictation (started|stopped))" || echo "no start/stop lines"
# 6. Settings pages.
for page in voice ai bubble history backup about; do
  adb shell am start -n $ACT --es page $page
  shot "10_page_$page" 2.5
  adb shell input swipe 540 1800 540 600 300
  shot "11_page_${page}_more" 1.2
done
adb shell am start -n $ACT --es page home
sleep 2; adb shell input tap $EX $EY; sleep 1; adb shell input text "api"
shot 20_settings_search 2
adb shell input keyevent BACK
adb shell input keyevent BACK
adb shell am start -n $ACT --es page about; sleep 1; adb shell am start -n $ACT --es page home; sleep 2
adb shell input swipe 540 1900 540 400 300; sleep 0.5; adb shell input swipe 540 1900 540 400 300; sleep 0.5; adb shell input swipe 540 1900 540 400 300
shot 21_home_quick_settings 1.5
adb logcat -d | grep -E "FATAL|Exception|PlumeVoice|PlumeOffline|PlumeAI|PlumeCloud|ModelStore|AccessibilityManager|com.sappa" | grep -v uiautomator | head -200 > "$OUT/logcat.txt"
cat "$OUT/logcat.txt"
