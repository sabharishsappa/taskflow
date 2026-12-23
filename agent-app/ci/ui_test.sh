#!/usr/bin/env bash
# Runs Plume Agent on an emulator: every screen, typed commands, and spoken ones played in from files.
set -x
APK="$1"; OUT="$2"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
R="$OUT/results.txt"; : > "$R"
PKG=com.sappa.plume.agent
HOME_ACT=$PKG/.ui.HomeActivity
SHEET=$PKG/.ui.AgentActivity
note() { echo "$*" | tee -a "$R"; }
shot() { sleep "${2:-1.5}"; adb exec-out screencap -p > "$OUT/$1.png"; }
top() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|ResumedActivity" | sed 's/.*u0 //; s/ t[0-9]*.*//'; }
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  local b
  b=$( (grep -o "<node[^>]*\(text\|content-desc\)=\"$1\"[^>]*>" /tmp/ui.xml; grep -o "<node[^>]*\(text\|content-desc\)=\"[^\"]*$1[^\"]*\"[^>]*>" /tmp/ui.xml) | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  set -- $b
  [ -n "$4" ] && adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}
sheet() { adb shell am start -n $SHEET >/dev/null; sleep "${1:-2}"; }
typed() { # name, command
  sheet; note "  sheet up: $(top) pid $(adb shell pidof $PKG)"; tap_text "Type instead"; sleep 1
  adb shell input text "$(echo "$2" | sed 's/ /%s/g')"; adb shell input keyevent ENTER
  shot "$1" 1
  sleep 2.5
  note "TYPED \"$2\" -> $(top)"
}
speak() { # Plays a recording into the test build, and waits until it has been said.
  tail -c +45 "$HERE/audio/$1.wav" > /tmp/say.pcm
  adb push /tmp/say.pcm /sdcard/Android/data/$PKG/files/say.pcm >/dev/null
  sleep "$(( $(stat -c %s /tmp/say.pcm) / 32000 + 1 ))"
}
home() { adb shell input keyevent HOME; sleep 1; }

adb shell settings put global hide_error_dialogs 1
adb shell settings put system end_button_behavior 0
adb logcat -G 8M
# Skip Chrome's welcome pages.
adb shell 'echo "_ --disable-fre --no-default-browser-check --no-first-run" > /data/local/tmp/chrome-command-line'
adb shell am set-debug-app --persistent com.android.chrome
adb install -r "$APK"
for p in RECORD_AUDIO READ_CONTACTS CALL_PHONE SEND_SMS POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p; done
adb shell pm list packages | grep -E "chrome|youtube|maps|phonepe|whatsapp" | tee -a "$R"
contact() { # id, name, number
  adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$1 --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'$2'"
  adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$1 --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:$3 --bind data2:i:2"
}
contact 1 "Ravi Kumar" 5550101; contact 2 "Ravi Teja" 5550102; contact 3 "Amma" 5550103; contact 4 "Martin" 5550104
sleep 40
tap_text "Wait"; home
adb logcat -c

# 1. Home before it is the assistant.
adb shell am start -n $HOME_ACT; shot 00_home 4
note "recogniser before: $(adb shell settings get secure voice_recognition_service)"
adb shell am start -n $HOME_ACT --es page places; shot 01_places_not_assistant 5

# 2. Make it the default digital assistant, as the user does in Settings.
adb shell cmd role add-role-holder android.app.role.ASSISTANT $PKG; sleep 3
note "assistant: $(adb shell settings get secure voice_interaction_service)"
note "recogniser after: $(adb shell settings get secure voice_recognition_service)"
adb shell am start -n $HOME_ACT --es page home; shot 02_home_ready 2
adb shell input swipe 540 1900 540 500 300; shot 03_home_more 1
adb shell am start -n $HOME_ACT --es page places; shot 04_places 5
for p in help words; do adb shell am start -n $HOME_ACT --es page $p; shot "05_$p" 2; done
adb shell am start -n $HOME_ACT --es page speech; shot 06_speech 3
adb shell input swipe 540 1900 540 300 300; sleep 1; tap_text "Run the check"; shot 07_speech_check 20
adb logcat -d | grep "self test" -A3 | tee -a "$R"

# 4. Spoken commands into the open sheet.
home; sheet 3; speak open_settings; shot 30_spoken 1; sleep 4; note "SPOKEN \"open settings\" -> $(top)"
home; sheet 3; speak call; sleep 4; shot 31_spoken_call 0.1; speak yes; sleep 5; note "SPOKEN \"call Martin\", \"yes\" -> $(top)"; shot 32_spoken_yes 0.1; adb shell input keyevent KEYCODE_ENDCALL; sleep 2

# 5. The wake phrase, from the home screen with the app closed.
adb shell am start -n $HOME_ACT --es page wake; sleep 2; shot 40_wake_off 1
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > /tmp/ui.xml
B=$(grep -o '<node[^>]*checkable="true"[^>]*>' /tmp/ui.xml | head -1 | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' '); set -- $B
adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )); shot 41_wake_on 3
home; sleep 5
cpu() { adb shell cat /proc/$(adb shell pidof $PKG)/stat | awk '{print $14+$15}'; }
note "memory while waiting for the phrase: $(adb shell dumpsys meminfo $PKG | grep -m1 'TOTAL PSS')"
note "microphone while waiting: $(adb shell dumpsys audio | grep -A12 "RecordActivityMonitor" | grep -i "$PKG" | head -2)"
A=$(cpu); sleep 20; Z=$(cpu); note "processor while waiting in silence: $((Z - A)) hundredths of a second in 20 seconds"
A=$(cpu); for i in 1 2 3; do speak chatter; done; Z=$(cpu); note "processor while people talk: $((Z - A)) hundredths of a second in about 11 seconds"
sleep 3; note "other talk -> $(top)"
speak wake; sleep 3; note "WAKE PHRASE -> $(top)"; shot 42_woken 0.1
speak open_settings; sleep 5; note "then SPOKEN \"open settings\" -> $(top)"; shot 43_after_wake 0.1
home; sleep 4; speak wake; sleep 3; speak open_site; sleep 6; note "WAKE + \"open quick buzz website in chrome\" -> $(top)"; shot 44_wake_site 3
home; sleep 4; adb shell input keyevent SLEEP; sleep 3; speak wake; sleep 3; note "screen off + phrase -> wakefulness $(adb shell dumpsys power | grep -m1 mWakefulness=)"
adb shell rm -f /sdcard/Android/data/$PKG/files/say.pcm
adb shell input keyevent WAKEUP; adb shell input keyevent MENU; sleep 5
adb shell cmd statusbar expand-notifications; shot 45_notification 2; adb shell cmd statusbar collapse
# 3. Typed commands.
home; adb shell input keyevent KEYCODE_ASSIST; sleep 2; note "ASSIST KEY -> $(top)"; shot 10_sheet 0.5; adb shell input keyevent BACK
home; typed 11_settings "go to settings"
home; typed 12_wifi "open wifi settings"
home; typed 13_site "open cricbuzz website in chrome"; shot 13b_site_open 4
home; typed 14_ai_mode "open google ai model"; shot 14b_ai_open 4
home; typed 15_app "open clock"
home; typed 16_place "open calendar new event"; shot 16b_place_open 2
home; typed 17_youtube "play butta bomma on youtube"; shot 17b_youtube_open 5
home; typed 18_unknown "why is the sky blue"; adb shell input keyevent BACK
home; typed 19_phonepe "open phonepe scanner"; adb shell input keyevent BACK
home; typed 20_two_ravis "call ravi"; adb shell input keyevent BACK
home; typed 21_call "call amma"; note "before confirming, calls: $(adb shell dumpsys telecom | grep -c 'state: \(DIALING\|ACTIVE\|CONNECTING\)\|DIALING')"
tap_text "Call"; sleep 4; note "after confirming -> $(top)"; shot 22_calling 0.5; adb shell input keyevent KEYCODE_ENDCALL; sleep 2
home; typed 23_sms "send a message to amma saying I will be late"; note "before confirming, sent: $(adb shell content query --uri content://sms/sent --projection address:body)"
tap_text "Send"; sleep 4; shot 24_sms_sent 0.1; note "after confirming, sent: $(adb shell content query --uri content://sms/sent --projection address:body)"
home; typed 25_whatsapp "whatsapp amma good morning"; adb shell input keyevent BACK
home; typed 26_timer "set a timer for ten minutes"

adb shell am start -n $HOME_ACT --es page log; shot 50_log 2

note "how the app's processes ended:"; adb shell dumpsys activity exit-info $PKG | grep -E "timestamp|reason|description" | tee -a "$R"
adb logcat -d -v time | grep -E "PlumeAgent" | tee -a "$R" | tail -80
adb logcat -d -v time | grep -E "FATAL EXCEPTION|Fatal signal|AndroidRuntime: (  |java|kotlin|Caused)|F DEBUG|Background activity|while-in-use|$PKG" | grep -v uiautomator > "$OUT/logcat.txt"
grep -E "FATAL|Fatal|AndroidRuntime|F DEBUG" "$OUT/logcat.txt" | head -60
exit 0
