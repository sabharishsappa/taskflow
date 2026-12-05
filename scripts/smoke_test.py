#!/usr/bin/env python3
"""Emulator smoke test: drives the app through every screen via adb + uiautomator,
captures screenshots, and fails if the app crashes."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET

PKG = "com.taskflow.app.debug"
OUT = sys.argv[1] if len(sys.argv) > 1 else "screenshots"
os.makedirs(OUT, exist_ok=True)
failures = []

def adb(*args, check=True):
    r = subprocess.run(["adb", *args], capture_output=True, text=True)
    if check and r.returncode != 0:
        print("adb failed:", args, r.stderr)
    return r.stdout

def shot(name):
    time.sleep(1.2)
    dismiss_system_dialogs(nodes())
    with open(os.path.join(OUT, name + ".png"), "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
    print("shot", name)

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
    xml = adb("shell", "cat", "/sdcard/ui.xml", check=False)
    try:
        return list(ET.fromstring(xml[xml.find("<"):]).iter("node"))
    except Exception:
        return []

def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2

def dismiss_system_dialogs(ns):
    # The CI emulator's launcher sometimes shows an ANR dialog that has nothing to do with the app.
    if any("isn't responding" in n.get("text", "") for n in ns):
        for n in ns:
            if n.get("text") == "Wait":
                x, y = center(n); adb("shell", "input", "tap", str(x), str(y)); time.sleep(1)
                return True
    return False

def tap(text=None, desc=None, contains=False, required=True, index=0):
    for _ in range(4):
        ns = nodes()
        if dismiss_system_dialogs(ns):
            ns = nodes()
        matches = []
        for n in ns:
            t, d = n.get("text", ""), n.get("content-desc", "")
            if text is not None and ((text in t) if contains else (t == text)):
                matches.append(n)
            elif desc is not None and ((desc in d) if contains else (d == desc)):
                matches.append(n)
        if len(matches) > index:
            x, y = center(matches[index])
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(1.0)
            return True
        time.sleep(1.5)
    if required:
        failures.append(f"not found: text={text} desc={desc}")
        print("NOT FOUND", text, desc)
    return False

def back():
    adb("shell", "input", "keyevent", "4"); time.sleep(1)

def swipe_up():
    adb("shell", "input", "swipe", "540", "1800", "540", "700", "350"); time.sleep(1)

def crashed():
    log = adb("logcat", "-d", "-b", "crash", check=False)
    return PKG in log and "FATAL EXCEPTION" in log

adb("logcat", "-c", check=False)
adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS", check=False)
adb("shell", "appops", "set", PKG, "SCHEDULE_EXACT_ALARM", "allow", check=False)
adb("shell", "am", "start", "-W", "-n", f"{PKG}/com.taskflow.app.MainActivity")
time.sleep(8)  # first launch seeds sample data
shot("01_home")
swipe_up(); shot("02_home_scrolled")
swipe_up(); shot("03_home_bottom")

tap(text="Tasks"); shot("04_tasks_list")
tap(desc="Expand"); shot("05_tasks_expanded")
tap(desc="Board view"); shot("06_board")
adb("shell", "input", "draganddrop", "405", "690", "960", "900", "2500"); time.sleep(2); shot("06b_board_after_drag")
adb("shell", "input", "swipe", "900", "1200", "200", "1200", "300"); shot("07_board_scrolled")
tap(desc="Timeline view"); shot("08_timeline")
tap(desc="List view")
tap(desc="Filters"); shot("09_filters")
tap(text="Urgent"); tap(text="Apply"); shot("10_filtered")
tap(text="Clear filters")
tap(desc="Sort"); shot("11_sort_menu"); tap(text="Priority")
tap(text="Calendar"); shot("12_calendar_month")
tap(text="Week"); shot("13_calendar_week")
tap(text="Categories"); shot("14_categories")
tap(text="New"); shot("15_new_category"); back()
tap(text="Settings"); shot("16_settings")
swipe_up(); shot("17_settings_bottom")

tap(text="Home")
tap(desc="New task"); shot("18_editor_empty")
adb("shell", "input", "text", "Prepare%sweekly%sreview"); time.sleep(0.5)
back()  # hide keyboard
tap(text="Tomorrow"); tap(text="High")
shot("19a_editor_title")
swipe_up()
shot("19b_editor_scrolled")
tap(desc="Add a subtask", required=False) or tap(text="Add a subtask", required=False)
adb("shell", "input", "text", "Collect%snotes"); adb("shell", "input", "keyevent", "66"); time.sleep(0.5)
back()
shot("19_editor_filled")
tap(text="Create"); shot("20_after_create")

tap(text="Tasks")
tap(text="Finalize Q1 product roadmap"); shot("21_detail")
swipe_up(); shot("22_detail_bottom")
back()
tap(desc="Mark as completed", contains=False, required=False); shot("23_completed_snackbar")

tap(text="Settings")
for _ in range(3):
    adb("shell", "input", "swipe", "540", "700", "540", "1900", "250"); time.sleep(0.4)
tap(text="Dark"); tap(text="Home"); shot("24_home_dark")
tap(text="Tasks"); shot("25_tasks_dark")
tap(text="Calendar"); shot("26_calendar_dark")
tap(text="Tasks"); tap(text="Finalize Q1 product roadmap"); shot("27_detail_dark")

if crashed():
    failures.append("app crashed")
    print(adb("logcat", "-d", "-b", "crash", check=False))
with open(os.path.join(OUT, "logcat.txt"), "w") as f:
    f.write(adb("logcat", "-d", check=False))
print("FAILURES:", failures)
sys.exit(1 if "app crashed" in failures else 0)
