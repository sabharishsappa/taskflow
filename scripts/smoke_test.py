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

def in_app():
    out = adb("shell", "dumpsys", "activity", "activities", check=False)
    m = re.search(r"mResumedActivity.*?\{[^}]*\}", out) or re.search(r"topResumedActivity.*", out)
    return bool(m and "com.taskflow.app" in m.group(0))

def ensure_app():
    if not in_app():
        print("app left foreground; relaunching")
        launch(PKG); time.sleep(3)
        tap(text="Tasks", required=False)

def back():
    adb("shell", "input", "keyevent", "4"); time.sleep(1)
    ensure_app()

def to_tabs():
    """Back out of sheets, dialogs and pages until the tab bar shows."""
    for _ in range(4):
        ns = nodes()
        if any(n.get("text") == "Settings" for n in ns) and not any(n.get("text") in ("New task", "New habit", "Filters") for n in ns):
            return
        adb("shell", "input", "keyevent", "4"); time.sleep(1)
    ensure_app()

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
    shot("u2_version3_after_upgrade")
    if not find_text("Finalize Q1 product roadmap"):
        failures.append("upgrade lost a 1.0.0 task")
    shot("u3_version3_after_upgrade_scrolled")
    adb("shell", "am", "force-stop", REL)
else:
    print("skipping upgrade check", OLD_APK, NEW_APK)

# ---- Part 2: fresh install walkthrough ----
adb("shell", "pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS", check=False)
adb("shell", "appops", "set", PKG, "SCHEDULE_EXACT_ALARM", "allow", check=False)
launch(PKG)
time.sleep(8)  # first launch seeds sample data
shot("00_timeline"); swipe_up(); shot("00b_timeline_scrolled")
adb("shell", "input", "swipe", "540", "700", "540", "1900", "200"); time.sleep(1)
tap(desc="Mark done", index=1, required=False); shot("00c_timeline_checked")
swipe_left_on("Task Pay credit card bill"); shot("00d_timeline_swiped_to_tomorrow")
tap(text="Tasks")
shot("01_tasks_by_date")
swipe_up(); shot("02_tasks_scrolled")
adb("shell", "input", "swipe", "540", "900", "540", "1900", "300"); time.sleep(1)
# Tap the date line to ungroup, then again to group by date
tap(desc="Date,", contains=True); shot("03_ungrouped")
tap(desc="Date,", contains=True); shot("03b_grouped_again")

# Category row (multi-select), priority row, scheduled / unscheduled
tap(desc="Category filter", contains=True); tap(desc="Option Work", contains=True); tap(desc="Option Finance", contains=True); shot("04_category_dropdown")
tap(text="Done"); tap(desc="Priority filter", contains=True); tap(desc="Option Urgent", contains=True); tap(desc="Option High", contains=True); tap(text="Done")
shot("04b_categories_and_priorities")
tap(desc="Category filter", contains=True); tap(text="Clear"); tap(text="Done")
tap(desc="Priority filter", contains=True); tap(text="Clear"); tap(text="Done")
tap(desc="Schedule filter", contains=True); shot("04c_schedule_dropdown"); tap(desc="Option Unscheduled", contains=True); tap(text="Done"); shot("04d_unscheduled")
tap(desc="Schedule filter", contains=True); tap(desc="Option All", contains=True); tap(text="Done")

# Subtasks expand with +
tap(desc="Show subtasks", contains=True); shot("04e_subtasks_open")
tap(desc="Subtask", contains=True); shot("04f_subtask_ticked")
tap(desc="Hide subtasks", contains=True)

# Menu (top-left)
tap(desc="Menu"); shot("04g_menu")
tap(desc="Menu Completed"); shot("04h_completed_view")
tap(desc="Back to all tasks")

# Search
tap(desc="Search")
adb("shell", "input", "text", "roadmap"); time.sleep(1); back()
shot("05_search_roadmap")
tap(desc="Close search")

# Filters: several categories + priority, combined
tap(desc="Filters", contains=True); shot("06_filter_sheet")
tap(desc="Categories:", contains=True); tap(desc="Work"); shot("06b_filter_categories_ticked"); tap(text="Done")
tap(desc="Priority:", contains=True); tap(desc="High"); tap(text="Done"); shot("07_filter_selected")
tap(text="Show results"); shot("08_filtered_list")
tap(desc="Category filter", contains=True); tap(text="Clear"); tap(text="Done")
tap(desc="Priority filter", contains=True); tap(text="Clear"); tap(text="Done")
tap(desc="Sort and views"); shot("08b_sort_menu"); tap(text="Save current view…"); time.sleep(0.5)
tap(text="Name, e.g. Work this week", required=False)
adb("shell", "input", "text", "Work%sand%smoney"); time.sleep(2)
tap(text="Save"); shot("09_saved_view")
shot("10_filters_cleared")

# Quick add
tap(desc="Add task"); shot("11_quick_add")
adb("shell", "input", "text", "Prepare%sweekly%sreview"); time.sleep(2)
back()  # hide keyboard
tap(desc="Date"); shot("12a_date_menu"); tap(text="Tomorrow")
tap(desc="Time"); shot("12e_time_wheel"); tap(text="OK")
tap(desc="Repeat"); shot("12b_repeat_menu"); tap(text="On chosen days…"); shot("12c_repeat_editor")
tap(desc="Repeats:", contains=True); shot("12c2_repeat_dropdown"); tap(desc="On chosen days")
tap(desc="Days:", contains=True); tap(desc="Monday"); tap(desc="Friday"); shot("12c3_days_ticked"); tap(text="Done")
tap(desc="Ends:", contains=True); tap(desc="After a number of times"); shot("12d_repeat_editor_filled"); tap(text="Done")
tap(desc="Priority"); tap(text="Urgent")
tap(desc="Category"); tap(desc="Work"); tap(text="Done")
shot("13_quick_add_filled")
tap(text="Add task"); to_tabs(); shot("14_after_add")

# Complete with undo
tap(desc="Mark as completed"); shot("15_completed_with_undo")
tap(text="Undo", required=False); time.sleep(1)

# Task detail
ensure_app()
find_text("Task Client presentation", scrolls=2)
tap(desc="Task Client presentation", contains=True); shot("16_task_detail")
tap(desc="Priority:", contains=True, required=False); shot("16b_priority_dropdown"); back()
swipe_up(); shot("17_task_detail_bottom")
back(); time.sleep(1)
if any(n.get("text") == "Discard changes?" for n in nodes()): tap(text="Discard")

# Long-press actions
ensure_app()
for n in nodes():
    if "Task Team stand-up notes" in n.get("content-desc", ""):
        x, y = center(n); adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "900"); time.sleep(1.5); break
shot("18_long_press_actions")
back()

# Swipe to delete a repeating task asks which occurrences
swipe_left_on("Task Weekly grocery run"); shot("19_delete_repeating_dialog")
tap(text="This occurrence", required=False); shot("19b_after_delete_occurrence")
tap(text="Undo", required=False)

# Habits and insights
to_tabs()
tap(text="Habits"); shot("20a_habits")
tap(desc="Check in", contains=True); shot("20b_habit_checked")
tap(desc=" on ", contains=True, index=3, required=False); shot("20c_habit_history_tap")
tap(desc="Add habit"); shot("20d_habit_editor"); back(); back()
tap(desc="Insights"); shot("20e_insights"); swipe_up(); shot("20f_insights_more"); back()

# Calendar (from the menu)
to_tabs()
tap(text="Tasks"); tap(desc="Menu"); tap(desc="Menu Calendar"); shot("20_calendar")
tap(desc="Next month"); shot("21_calendar_next_month"); tap(text="Today", required=False)

# Categories through the menu
tap(text="Tasks"); tap(desc="Menu"); tap(desc="Menu Work"); shot("22_category_from_menu"); back()
tap(desc="Menu"); tap(text="Manage"); shot("23_categories")
tap(desc="New category"); shot("24_new_category"); back(); back()

# Settings, archive, Excel and backup entry points
to_tabs()
tap(text="Settings"); shot("25_settings")
def scroll_to(desc):
    for _ in range(6):
        if any(desc in n.get("content-desc", "") for n in nodes()): return True
        adb("shell", "input", "swipe", "540", "1700", "540", "700", "400"); time.sleep(1.2)
    return False
def settings_page(name):
    to_tabs(); tap(text="Settings", required=False)
    tap(desc="Back", required=False)  # in case a section page is still open
    return tap(desc=name, required=False)
settings_page("Notifications & reminders"); shot("25a_settings_notifications")
tap(desc="Default reminder:", contains=True, required=False); shot("25a2_default_reminder_menu"); back()
settings_page("Appearance"); shot("25d_settings_appearance")
tap(desc="Accent colour:", contains=True, required=False)
shot("25b_accent_menu"); tap(desc="Teal", required=False); time.sleep(1); shot("25c_accent_teal")
tap(desc="View:", contains=True, required=False); tap(desc="Compact", required=False); time.sleep(1); shot("25e_compact_setting")
tap(desc="Back", required=False)
tap(text="Timeline"); time.sleep(1); shot("25f_timeline_compact")
tap(text="Tasks"); time.sleep(1); shot("25g_tasks_compact")
tap(text="Habits"); time.sleep(1); shot("25h_habits_compact")
settings_page("Appearance"); tap(desc="View:", contains=True, required=False); tap(desc="Comfortable", required=False); time.sleep(1)
settings_page("General"); shot("25i_settings_general")
settings_page("Backup & restore"); shot("26_settings_backup")
settings_page("Excel import & export"); shot("27_settings_excel")
settings_page("Archived tasks"); shot("28_archive"); back()

# Dark theme
found_dark = False
if settings_page("Appearance") and tap(desc="Theme:", contains=True, required=False):
    tap(desc="Dark", required=False); found_dark = True
shot("29_settings_dark")
tap(text="Timeline"); shot("30a_timeline_dark")
tap(text="Tasks"); shot("30_tasks_dark")
tap(desc="Show subtasks", contains=True, required=False); shot("31_subtasks_dark")
tap(text="Habits"); shot("32_habits_dark")
tap(desc="Insights"); shot("32b_insights_dark"); back()
tap(text="Tasks"); tap(desc="Add task"); back(); shot("33_quick_add_dark"); back()
tap(desc="Menu"); tap(desc="Menu Completed"); shot("34_completed_dark")

# Notification shade with today's agenda
adb("shell", "cmd", "statusbar", "expand-notifications", check=False); time.sleep(2); shot("35_agenda_notification")
tap(text="Today's agenda", contains=True, required=False)
for n in nodes():
    if "due today" in n.get("text", ""):
        x, y = center(n); adb("shell", "input", "swipe", str(x), str(y), str(x), str(y + 500), "300"); time.sleep(1.5); break
shot("36_agenda_expanded")
adb("shell", "cmd", "statusbar", "collapse", check=False)

if crashed():
    failures.append("app crashed")
    print(adb("logcat", "-d", "-b", "crash", check=False))
with open(os.path.join(OUT, "logcat.txt"), "w") as f:
    f.write(adb("logcat", "-d", check=False))
print("FAILURES:", failures)
sys.exit(1 if any(f == "app crashed" or f.startswith("upgrade") for f in failures) else 0)
