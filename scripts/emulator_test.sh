#!/usr/bin/env bash
# Installs the APK, walks through the main screens by tapping visible labels, and saves screenshots.
set -u
OUT="${1:-out}"
APK="$2"
PKG=com.aistudio.ramlens.qvtxmk
mkdir -p "$OUT"
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "shot $1"; }
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml
  local b
  b=$(python3 - "$1" <<'PY'
import re,sys
t=sys.argv[1]; x=open('/tmp/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>', x):
    n=m.group(0)
    tx=re.search(r' text="([^"]*)"',n); cd=re.search(r'content-desc="([^"]*)"',n)
    if (tx and tx.group(1)==t) or (cd and cd.group(1)==t):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1))))
        print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
)
  if [ -n "$b" ]; then adb shell input tap $b; echo "tap $1 at $b"; else echo "MISSING $1"; fi
}
scroll() { adb shell input swipe 540 1700 540 600 350; }

adb install -r "$APK" | tee "$OUT/install.txt"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true
adb shell appops set $PKG GET_USAGE_STATS allow || true
adb logcat -c
adb shell am start -W -n $PKG/com.example.MainActivity
shot 01-launch 10
scroll; shot 02-launch-scroll 2
scroll; shot 03-launch-scroll2 2
tap_text "Speed"; shot 04-memory 4
scroll; shot 05-memory-scroll 2
tap_text "Vitals"; shot 06-resources 4
tap_text "Storage"; shot 06b-storage 4
tap_text "Usage"; shot 07-usage 4
tap_text "Customize"; shot 08-notify 4
tap_text "Settings"; shot 09-settings 4
tap_text "Home"; shot 10-home-again 3
tap_text "Switch to light theme"; shot 13-light-home 3
tap_text "Vitals"; shot 14-light-battery 3
tap_text "Home"; sleep 1
tap_text "Switch to dark theme"; sleep 2
adb shell input swipe 540 700 540 1500 300; shot 10b-pull-refresh 1
adb shell input keyevent KEYCODE_BACK
adb shell cmd uimode night yes; sleep 2
adb shell cmd uimode night no; sleep 2
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/com.example.MainActivity
shot 11-relaunch 8
adb shell cmd statusbar expand-notifications; shot 12-shade 3
adb shell cmd statusbar collapse
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > "$OUT/last-ui.xml"
adb logcat -d -b crash > "$OUT/crash.txt" || true
adb logcat -d | grep -E "AndroidRuntime|FATAL" | tail -100 > "$OUT/logcat.txt" || true
echo "crash lines: $(wc -l < "$OUT/crash.txt")"
