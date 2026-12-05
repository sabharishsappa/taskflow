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
    return "FATAL EXCEPTION" in log and ("com.taskflow.app" in log)

def swipe_left_on(desc):
    for n in nodes():
        if desc in n.get("content-desc", ""):
            x, y = center(n)
            adb("shell", "input", "swipe", "980", str(y), "120", str(y), "250"); time.sleep(1.5)
            return True
    failures.append(f"not found for swipe: {desc}")
    return False

def find_text(text, scrolls=4):
    for i in range(scrolls + 1):
        for n in nodes():
            if text in n.get("text", "") or text in n.get("content-desc", ""):
                return True
        swipe_up()
    return False

def launch(pkg):
    adb("shell", "am", "start", "-W", "-n", f"{pkg}/com.taskflow.app.MainActivity")

adb("logcat", "-c", check=False)

# ---- Part 1: upgrade a real 1.0.0 install to this build and check the data survives ----
OLD_APK = "releases/Taskflow-1.0.0.apk"
NEW_APK = os.environ.get("NEW_RELEASE_APK", "")
REL = "com.taskflow.app"
if os.path.exists(OLD_APK) and NEW_APK and os.path.exists(NEW_APK):
    adb("uninstall", REL, check=False)
    print(adb("install", OLD_APK))
    adb("shell", "pm", "grant", REL, "android.permission.POST_NOTIFICATIONS", check=False)
    launch(REL); time.sleep(10)  # 1.0.0 seeds its sample tasks on first launch
    shot("u1_version1_before_upgrade")
    adb("shell", "am", "force-stop", REL)
    out = adb("install", "-r", NEW_APK)
    print("upgrade install:", out)
    if "Success" not in out:
        failures.append("upgrade install failed: " + out.strip())
    launch(REL); time.sleep(6)
    shot("u2_version2_after_upgrade")
    if not find_text("Finalize Q1 product roadmap"):
        failures.append("upgrade lost a 1.0.0 task")
    shot("u3_version2_after_upgrade_scrolled")
    adb("shell", "am", "force-stop", REL)
else:
    print("skipping upgrade check", OLD_APK, NEW_APK)

# ---- Part 2: fresh install walkthrough ----
adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS", check=False)
adb("shell", "appops", "set", PKG, "SCHEDULE_EXACT_ALARM", "allow", check=False)
launch(PKG)
time.sleep(8)  # first launch seeds sample data
shot("01_main_by_date")
swipe_up(); shot("02_main_scrolled")
tap(text="By category"); shot("03_by_category")
swipe_up(); shot("04_by_category_scrolled")
tap(text="By date")

tap(desc="Filters"); shot("05_filter_sheet")
tap(text="Work"); tap(text="Finance"); tap(text="Next 7 days"); shot("06_filter_selected")
tap(text="Done"); shot("07_filtered_list")
tap(text="Clear all"); shot("08_filters_cleared")

tap(desc="Add activity"); shot("09_quick_add")
adb("shell", "input", "text", "Prepare%sweekly%sreview"); time.sleep(0.5)
back()  # hide keyboard
tap(text="Today"); shot("10a_date_menu"); tap(text="Tomorrow")
tap(text="Repeat"); shot("10b_repeat_menu"); tap(text="Weekly")
tap(text="Remind me"); shot("10c_reminder_menu"); tap(text="Tomorrow morning", required=False)
tap(text="Work"); tap(text="Learning")
shot("10_quick_add_filled")
tap(text="Add activity"); shot("11_after_add")

tap(desc="Mark as completed"); shot("12_completed_with_undo")
tap(text="Undo", required=False); time.sleep(1); shot("13_after_undo")

tap(desc="Activity Client presentation", contains=True); shot("14_edit_activity")
swipe_up(); shot("15_edit_activity_bottom")
back(); time.sleep(1)

tap(desc="Add activity")
adb("shell", "input", "text", "Back%sup%sphotos"); back()
tap(text="Repeat"); tap(text="Custom…"); shot("16_custom_repeat"); tap(text="Done")
shot("16b_custom_repeat_set")
tap(text="Add activity")

swipe_left_on("Activity Call the plumber"); shot("17_swipe_delete_undo")
tap(text="Undo", required=False)

tap(desc="More options"); tap(text="Categories"); shot("18_categories")
tap(desc="New category"); shot("19_new_category"); back(); back()
tap(desc="More options"); tap(text="Settings"); shot("20_settings")
tap(text="Dark"); back(); shot("21_main_dark")
swipe_up(); shot("21b_main_dark_scrolled")
tap(text="By category"); shot("22_by_category_dark")
tap(desc="Add activity"); back(); shot("23_quick_add_dark"); back()
if any(n.get("text") == "New activity" for n in nodes()): back()
tap(desc="Filters"); tap(text="Completed"); tap(text="Done"); shot("24_completed_filter_dark")

if crashed():
    failures.append("app crashed")
    print(adb("logcat", "-d", "-b", "crash", check=False))
with open(os.path.join(OUT, "logcat.txt"), "w") as f:
    f.write(adb("logcat", "-d", check=False))
print("FAILURES:", failures)
sys.exit(1 if any(f == "app crashed" or f.startswith("upgrade") for f in failures) else 0)
