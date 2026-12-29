#!/usr/bin/env bash
# Installs Plume Voice on the emulator, turns on its accessibility service, captures screenshots and
# compares memory use with an older build (optional third argument).
set -x
APK="$1"; OUT="$2"; OLD="$3"
mkdir -p "$OUT"
PKG=com.sappa.plume.voice
SVC=$PKG/com.sappa.plume.bubble.BubbleService
ACT=$PKG/com.sappa.plume.settings.SettingsActivity
MEM="$OUT/memory.txt"
adb install -r "$APK"
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell settings put global hide_error_dialogs 1
sleep 8
adb logcat -c

shot() { sleep "${2:-1.5}"; adb exec-out screencap -p > "$OUT/$1.png"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > /tmp/ui.xml; }
# Centre of the first node whose attributes contain $1 (uses the last dump).
centre() {
  b=$(grep -o "<node[^>]*$1[^>]*>" /tmp/ui.xml | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  set -- $b
  [ -n "$4" ] && echo "$(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))"
}
mem() { # label
  sleep 3
  echo "== $1" >> "$MEM"
  adb shell dumpsys meminfo $PKG | grep -E "TOTAL PSS|TOTAL RSS|TOTAL:|Java Heap|Native Heap|Code:" | head -8 >> "$MEM"
}
# Our overlay windows are titled with the package name alone ("Window{… u0 com.sappa.plume.voice}").
overlay_frames() {
  adb shell dumpsys window windows | awk '/Window #[0-9]+ Window\{/ { on = ($0 ~ /com\.sappa\.plume\.voice\}/) } on && /mFrame=|frame=/ { print }' \
    | grep -o "rame=\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]" | sed 's/rame=//'
}
overlays() { overlay_frames | wc -l; }
mic_centre() {
  B=$(overlay_frames | head -1 | grep -o '[0-9]\+' | tr '\n' ' ')
  set -- $B
  [ -n "$4" ] && echo "$(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))"
}

# 1. First launch: setup (accessibility still off). uiautomator is used only before step 2, because
#    it suspends other accessibility services while it runs.
adb shell am start -n $ACT
shot 00_home_setup 4
dump
TRY=$(centre 'text="Try it here after setup"'); echo "try box: $TRY"
adb shell input swipe 540 1900 540 700 300; sleep 1.5
shot 01_settings_speech 0.5
dump
KEY=$(centre 'text="Groq API key"'); echo "key box: $KEY"
if [ -n "$KEY" ]; then
  adb shell input tap $KEY; sleep 1; adb shell input text "gsk_emulator_test_key"; adb shell input keyevent BACK
fi
shot 02_key_added 1
for i in 1 2 3; do adb shell input swipe 540 1900 540 600 300; sleep 1; shot "03_settings_more_$i" 0.5; done

# 2. Turn the accessibility service on and start the app again (starts the mic service).
adb shell settings put secure enabled_accessibility_services $SVC
adb shell settings put secure accessibility_enabled 1
sleep 4
adb shell am start -n $ACT; sleep 1; adb shell input keyevent BACK; sleep 1; adb shell am start -n $ACT
shot 10_home_ready 3
echo "overlays with no text box: $(overlays)"

# 3. Tap the "try it" box: the keyboard opens and the mic appears above it.
[ -z "$TRY" ] && TRY="540 900"
adb shell input tap $TRY
shot 11_mic_over_keyboard 3
echo "overlays with keyboard open: $(overlays)"
adb shell dumpsys window windows > "$OUT/windows_keyboard_open.txt"
MIC=$(mic_centre); echo "mic: $MIC"
# 4. Close the keyboard: the mic goes away.
adb shell input keyevent BACK
shot 12_keyboard_closed 2.5
echo "overlays with keyboard closed: $(overlays)"
# 5. Open it again and tap the mic: listening (no speech on the emulator).
adb shell input tap $TRY; sleep 2.5
MIC=$(mic_centre); echo "mic: $MIC"
[ -n "$MIC" ] && adb shell input tap $MIC
shot 13_listening 2
mem "Plume Voice 2.0 while listening"
[ -n "$MIC" ] && adb shell input tap $MIC
sleep 1
# 6. Long-press the mic for its menu.
[ -n "$MIC" ] && { set -- $MIC; adb shell input swipe $1 $2 $1 $2 900; }
shot 14_mic_menu 1.5
adb shell input keyevent BACK; sleep 1
# 7. Leave the app: the mic must not show on the home screen.
adb shell input keyevent HOME
shot 15_home_screen 3
echo "overlays on home screen: $(overlays)"
sleep 10
mem "Plume Voice 2.0 idle (service on, home screen)"

adb logcat -d | grep -E "FATAL|AndroidRuntime|PlumeVoice|PlumeCloud|com.sappa" | head -150 > "$OUT/logcat.txt"
cat "$OUT/logcat.txt"

# 8. The same idle measure for the older build, for comparison.
if [ -n "$OLD" ] && [ -f "$OLD" ]; then
  adb uninstall $PKG; sleep 2
  adb install -r "$OLD"
  adb shell pm grant $PKG android.permission.RECORD_AUDIO
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
  adb shell settings put secure enabled_accessibility_services $SVC
  adb shell settings put secure accessibility_enabled 1
  sleep 4
  adb shell am start -n $ACT; sleep 4
  adb shell input tap $TRY; sleep 3
  mem "Plume Voice 1.2.0 with the keyboard open (no models downloaded)"
  adb shell input keyevent BACK; adb shell input keyevent HOME
  sleep 10
  mem "Plume Voice 1.2.0 idle (service on, home screen)"
fi
cat "$MEM"
