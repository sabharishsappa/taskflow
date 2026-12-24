#!/usr/bin/env bash
# Switches on "Act inside apps" and has it use real apps: YouTube, Settings, Contacts and Play Store.
set -x
APK="$1"; OUT="$2"
mkdir -p "$OUT"
R="$OUT/results.txt"; : > "$R"
PKG=com.sappa.plume.agent
note() { echo "$*" | tee -a "$R"; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
top() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|ResumedActivity" | sed 's/.*u0 //; s/ t[0-9]*.*//'; }
home() { adb shell input keyevent HOME; sleep 1; }
say() { # name, command, seconds to wait at most
  adb logcat -c
  adb shell "am start -n $PKG/.ui.AgentActivity --es say '$2'" >/dev/null
  for i in $(seq 1 "${3:-12}"); do sleep 1; adb logcat -d -s PlumeAgent | grep -q "RESULT" && break; done
  shot "$1"; sleep 2.5; shot "$1-after"
  note "\"$2\" -> $(top)"
  adb logcat -d -s PlumeAgent | grep -E "RESULT|step |  UiNode" | sed 's/.*PlumeAgent: /    /' | tee -a "$R"
  adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime: " | head -20 | tee -a "$R"
}

adb shell settings put global hide_error_dialogs 1
adb logcat -G 8M
adb shell 'echo "_ --disable-fre --no-default-browser-check --no-first-run" > /data/local/tmp/chrome-command-line'
adb shell am set-debug-app --persistent com.android.chrome
adb install -r "$APK"
for p in RECORD_AUDIO READ_CONTACTS CALL_PHONE SEND_SMS POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p; done
for a in youtube apps.messaging apps.maps contacts; do adb shell pm grant com.google.android.$a android.permission.POST_NOTIFICATIONS; done
sleep 30; home
say 00_off "scroll down" 3
adb shell am start -n $PKG/.ui.HomeActivity --es page control; sleep 3; shot 01_control_page; home
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.control.ControlService
adb shell settings put secure accessibility_enabled 1
sleep 4
note "service: $(adb shell dumpsys accessibility | grep -m2 -E 'Bound services|Enabled services')"

# Settings: open, tap, scroll, back, search inside.
say 10_settings_tap "open settings and tap connected devices" 15
say 11_back "go back" 6
say 12_scroll "scroll down" 6
say 13_bottom "scroll to the bottom" 10
adb shell am force-stop com.android.settings; adb shell am start -a android.settings.SETTINGS; sleep 3
say 13b_first "open the first one" 8; say 13c_back "go back" 6
say 14_search "search for battery saver" 20
home

# YouTube, the whole way to a playing video.
say 20_play "play butta bomma on youtube" 30; sleep 5; shot 20_play_later
note "media: $(adb shell dumpsys media_session | grep -m3 -E 'state=PlaybackState|description=')"
say 21_pause "pause" 4
note "media: $(adb shell dumpsys media_session | grep -m2 -E 'state=PlaybackState')"
home
say 22_steps "open youtube search for cricket highlights and play the second video" 35
say 23_like "tap share" 20
adb shell am force-stop com.google.android.youtube; home
say 24_own_search "open youtube and tap shorts" 15
adb shell am force-stop com.google.android.youtube; home

# An app that offers no direct way in: its own search box.
say 30_contacts "search for ravi in contacts" 20
home
say 31_typing "open messages and tap start chat" 15
say 32_type "type 5550103" 8
home

# It asks before risky buttons, and stays away from a PIN screen.
adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$PKG; sleep 3
adb shell "am start -n $PKG/.ui.AgentActivity --es say 'tap uninstall'"; sleep 6; shot 40_asks; sleep 14; note "after no answer to Uninstall? -> $(top), still installed: $(adb shell pm list packages $PKG)"
adb logcat -d -s PlumeAgent | tail -3 | tee -a "$R"
home
adb shell am start -a android.app.action.SET_NEW_PASSWORD; sleep 4
say 41_pin_list "tap pin" 8
say 42_pin_screen "type 1234" 8
home
# The floating mic button: tap it over YouTube, speak, drag it.
adb shell am start -n com.google.android.youtube/.HomeActivity || adb shell monkey -p com.google.android.youtube 1; sleep 5; shot 60_mic_over_youtube
mic() { adb shell dumpsys window windows | grep -A25 "Window #.*u0 $PKG}" | grep -m1 -oE "[^a-zA-Z]frame=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]" | grep -oE "[0-9]+" | tr '\n' ' '; }
set -- $(mic); note "mic button at: $*"
speak() { # sound, seconds to wait
  tail -c +45 "$(dirname "$0")/audio/$1.wav" > /tmp/say.pcm; adb push /tmp/say.pcm /sdcard/Android/data/$PKG/files/say.pcm >/dev/null; sleep "$2"
  note "SPOKEN $1 -> $(top)"
}
tapmic() { set -- $(mic); adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); }
load() { # memory and processor use of the app, over 10 seconds
  local p a b; p=$(adb shell pidof $PKG)
  a=$(adb shell cat /proc/$p/stat | awk '{print $14+$15}'); sleep 10; b=$(adb shell cat /proc/$p/stat | awk '{print $14+$15}')
  note "$1: processor $((b - a)) ticks of 1000 in 10 s, memory $(adb shell dumpsys meminfo $PKG | grep -m1 -E 'TOTAL PSS|TOTAL:' | tr -s ' ')"
}
# Live listening: one tap, then several commands in a row without touching anything.
adb logcat -c; load "before live"
tapmic; sleep 6; shot 61_live; load "live, quiet"
note "service: $(adb shell dumpsys activity services $PKG | grep -m2 -E 'LiveService|isForeground=true' | tr -s ' ' | tr '\n' ' ')"
speak open_settings 7; shot 62_live_settings
speak scroll_down 5; shot 63_live_scrolled
speak chatter 8; shot 64_live_chatter
speak go_back 5
speak open_site 9; shot 65_live_site
speak go_home 5
speak accent_wifi 9; shot 65_accent_wifi
speak accent_site 9; shot 65_accent_site
speak go_home 5
load "live, after commands"
speak call 7; shot 66_live_call; adb shell input keyevent BACK; sleep 4; shot 67_live_again
speak open_settings 7
tapmic; sleep 3; shot 68_stopped; note "after the second tap: $(adb shell dumpsys activity services $PKG | grep -c LiveService) live services"
speak go_home 6
load "after live"
tapmic; sleep 5; speak stop_listening 6; note "after \"stop listening\": $(adb shell dumpsys activity services $PKG | grep -c LiveService) live services"
adb logcat -d -v time -s PlumeAgent | grep -E "live:|asr:|RESULT|step " | sed 's/.*[0-9] \([0-9:.]*\) ./    \1 /' | tee -a "$R"
# Holding it opens the sheet.
set -- $(mic); adb shell input swipe $((($1 + $3) / 2)) $((($2 + $4) / 2)) $((($1 + $3) / 2)) $((($2 + $4) / 2)) 1200; sleep 2; shot 69_held; note "held -> $(top)"; adb shell input keyevent BACK; sleep 2
set -- $(mic); adb shell input swipe $((($1 + $3) / 2)) $((($2 + $4) / 2)) 200 700 600; sleep 1; note "dragged from $* to: $(mic)"; shot 63_mic_dragged
adb shell am start -n $PKG/.ui.HomeActivity --es page log; sleep 3; shot 50_log
adb logcat -d -v time | grep -E "FATAL|AndroidRuntime" > "$OUT/logcat.txt"
exit 0
# Version 1.4: floating mic button.
# Version 1.5: live listening.
# Version 1.6: second recogniser for Indian accents.
