#!/usr/bin/env bash
# Installs the APK on the emulator, turns on Plume, and captures screenshots of each screen.
set -x
APK="$1"; OUT="$2"; TAPS=$(cat "${3:-/dev/null}" 2>/dev/null | grep -v "^#" | tr "\n" ";" | sed "s/;*$//")
mkdir -p "$OUT"
PKG=com.sappa.plume
IME=$PKG/.ime.PlumeInputMethodService
adb install -r "$APK"
adb shell pm grant $PKG android.permission.RECORD_AUDIO
for n in 1 2 3 4 5 6 7 8 9 10; do adb shell ime list -a -s | grep -q plume && break; sleep 3; done
adb shell ime list -a -s
adb shell ime enable $IME
adb shell ime set $IME
adb shell settings put system pointer_location 0
# The emulator's launcher sometimes stalls on first boot; don't let its "isn't responding" dialog cover the screen.
adb shell settings put global hide_error_dialogs 1
sleep 15
adb logcat -c

shot() { sleep "${2:-1.5}"; adb exec-out screencap -p > "$OUT/$1.png"; }

# Tap the centre of the first (or $2-th) UI element whose text is $1 (else contains $1).
tap_text() {
  local nth=${2:-1}
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  # Prefer an exact text match, then any element containing the text.
  b=$( (grep -o "<node[^>]*text=\"$1\"[^>]*>" /tmp/ui.xml; grep -o "<node[^>]*\(text\|content-desc\)=\"[^\"]*$1[^\"]*\"[^>]*>" /tmp/ui.xml) | sed -n "${nth}p" | grep -o 'bounds="[^"]*"' | grep -o '[0-9]\+' | tr '\n' ' ')
  set -- $b
  [ -n "$4" ] && adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
}

# Dismiss a system "isn't responding" dialog if one is showing.
dismiss_anr() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  if grep -q "isn&apos;t responding\|isn't responding" /tmp/ui.xml; then tap_text "Wait"; sleep 1; fi
}

dismiss_anr
adb shell am start -n $PKG/.settings.SettingsActivity
shot 00_settings_home 3
tap_text "Try your keyboard"
shot 01_keyboard 2.5
adb shell wm size; adb shell wm density
adb shell dumpsys window windows | grep -E "Window #|mFrame|InputMethod" | grep -A2 -i inputmethod | head -20

# Optional key taps: "x,y x,y ..." with a screenshot name after each group separated by ';'
IFS=';' read -ra groups <<< "$TAPS"
i=2
for g in "${groups[@]}"; do
  name=${g%%:*}; coords=${g#*:}
  dismiss_anr
  for c in $coords; do
    case "$c" in
      H:*) xy=${c#H:}; adb shell input swipe ${xy/,/ } ${xy/,/ } 3500 & sleep 1.2 ;;
      T2:*) tap_text "$(echo ${c#T2:} | tr '_' ' ')" 2; sleep 1.5 ;;
      T:*) tap_text "$(echo ${c#T:} | tr '_' ' ')"; sleep 1.5 ;;
      A:*) adb shell am start -S -n $PKG/.settings.SettingsActivity; sleep 4 ;;
      P:*) adb shell am start -n $PKG/.settings.SettingsActivity --es page ${c#P:}; sleep 3 ;;
      G:*) # swipe through points x,y/x,y/... with smooth moves
        pts=(${c#G:}); IFS='/' read -ra pts <<< "${c#G:}"
        cmd="input motionevent DOWN ${pts[0]/,/ }"
        for ((q=1; q<${#pts[@]}; q++)); do
          IFS=',' read -r ax ay <<< "${pts[q-1]}"; IFS=',' read -r bx by <<< "${pts[q]}"
          for st in 1 2 3 4 5 6; do cmd="$cmd; input motionevent MOVE $((ax+(bx-ax)*st/6)) $((ay+(by-ay)*st/6))"; done
        done
        IFS=',' read -r lx ly <<< "${pts[-1]}"; cmd="$cmd; input motionevent UP $lx $ly"
        adb shell "$cmd"; sleep 1 ;;
      K:*) adb shell input keyevent ${c#K:}; sleep 1 ;;
      W:*) sleep ${c#W:} ;;
      S:*) adb shell input swipe 540 1900 540 ${c#S:} 400; sleep 1 ;;
      *) adb shell input tap ${c/,/ }; sleep 0.3 ;;
    esac
  done
  shot "$(printf '%02d' $i)_$name" 1.5
  i=$((i+1))
done

adb logcat -d | grep -E "AndroidRuntime|FATAL|PlumeOffline|PlumeAI|SpeechModels|ModelStore|sherpa" | grep -v uiautomator | head -150 > "$OUT/logcat.txt"
cat "$OUT/logcat.txt"
