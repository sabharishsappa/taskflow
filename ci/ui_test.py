#!/usr/bin/env python3
"""Drives Sable on an emulator the way a person would, and checks what is on screen.

Usage: ui_test.py <sable.apk> <fixture.apk> <output folder>
Every check runs even if an earlier one failed. The exit code is 1 if any failed.
"""
import re
import struct
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "com.sappa.sable"
MAIN = f"{PKG}/.MainActivity"
SETTINGS = f"{PKG}/.SettingsActivity"
FIXTURE = "com.sappa.sable.testfixture"

apk, fixture, out = sys.argv[1], sys.argv[2], Path(sys.argv[3])
out.mkdir(parents=True, exist_ok=True)
results = []


def run(*args, binary=False, timeout=90):
    try:
        done = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired:
        return b"" if binary else ""
    return done.stdout if binary else done.stdout.decode(errors="replace")


def sh(command, **kw):
    return run("shell", command, **kw)


def log(line):
    print(line, flush=True)
    results.append(line)
    (out / "results.txt").write_text("\n".join(results) + "\n")


def check(name, ok, detail=""):
    log(f"{'PASS' if ok else 'FAIL'}  {name}" + (f"  [{detail}]" if detail else ""))
    if not ok:
        shot("fail-" + re.sub(r"\W+", "-", name)[:50])
    return ok


def shot(name):
    (out / f"{name}.png").write_bytes(run("exec-out", "screencap", "-p", binary=True))


def pixel(fx, fy):
    raw = run("exec-out", "screencap", binary=True)
    w, h = struct.unpack("<II", raw[:8])
    header = len(raw) - w * h * 4
    at = header + (int(h * fy) * w + int(w * fx)) * 4
    return tuple(raw[at:at + 3])


class Node:
    def __init__(self, element):
        self.text = element.get("text") or ""
        self.desc = element.get("content-desc") or ""
        self.id = element.get("resource-id") or ""
        self.package = element.get("package") or ""
        self.checked = element.get("checked") == "true"
        self.focused = element.get("focused") == "true"
        self.box = tuple(map(int, re.findall(r"-?\d+", element.get("bounds", "[0,0][0,0]"))))

    @property
    def center(self):
        a, b, c, d = self.box
        return (a + c) // 2, (b + d) // 2


def nodes():
    for _ in range(4):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        text = sh("cat /sdcard/ui.xml")
        try:
            return [Node(e) for e in ET.fromstring(text[text.index("<?xml"):]).iter("node")]
        except (ValueError, ET.ParseError):
            time.sleep(0.7)
    return []


def find(text, exact=True, within=None):
    for n in within if within is not None else nodes():
        for value in (n.text, n.desc):
            if value and (value == text if exact else text.lower() in value.lower()):
                return n
    return None


def wait(text, seconds=6, exact=True):
    end = time.time() + seconds
    while time.time() < end:
        hit = find(text, exact)
        if hit:
            return hit
        time.sleep(0.3)
    return None


def texts():
    return [n.text for n in nodes() if n.text]


def tap(text, seconds=6, exact=True, pause=0.8):
    hit = wait(text, seconds, exact)
    if not hit:
        log(f"  (nothing to tap called '{text}')")
        return False
    x, y = hit.center
    sh(f"input tap {x} {y}")
    time.sleep(pause)
    return True


def hold(x, y, ms=900):
    sh(f"input swipe {x} {y} {x} {y} {ms}")
    time.sleep(0.9)


def hold_text(text, exact=True):
    hit = wait(text, exact=exact)
    if hit:
        hold(*hit.center)
    return hit


size = re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]
W, H = int(size[0]), int(size[1])
API = int(sh("getprop ro.build.version.sdk").strip())


def swipe(x1, y1, x2, y2, ms=200):
    sh(f"input swipe {int(W * x1)} {int(H * y1)} {int(W * x2)} {int(H * y2)} {ms}")
    time.sleep(0.9)


def swipe_up():
    swipe(0.8, 0.62, 0.8, 0.2)


def swipe_down():
    swipe(0.8, 0.3, 0.8, 0.72)


def key(name, pause=0.8):
    sh(f"input keyevent {name}")
    time.sleep(pause)


def home():
    key("KEYCODE_HOME", 1.2)


def back():
    key("KEYCODE_BACK")


def top():
    dump = sh("dumpsys activity activities")
    hit = re.search(r"(?:topResumedActivity|mResumedActivity|ResumedActivity)[=:].*?u\d+ (\S+?)[ }]", dump)
    return hit.group(1) if hit else ""


def on_home():
    return top().endswith(MAIN) or top() == f"{PKG}/{PKG}.MainActivity"


def keyboard_shown():
    return "mInputShown=true" in sh("dumpsys input_method")


def drawer_open():
    return any(n.id.endswith("drawer") for n in nodes())


def type_text(text):
    sh("input text " + text.replace(" ", "%s"))
    time.sleep(1)


def open_settings(*path):
    sh(f"am start -n {SETTINGS} --es route root >/dev/null")
    time.sleep(1.5)
    for step in path:
        for _ in range(8):
            if find(step):
                break
            swipe(0.5, 0.8, 0.5, 0.45, 400)
        tap(step)


def scroll_to(text, tries=14):
    for _ in range(tries):
        hit = find(text)
        if hit and hit.box[3] < H * 0.95 and hit.box[1] > H * 0.1:
            return hit
        swipe(0.5, 0.86, 0.5, 0.66, 500)
    return None


def crashes():
    text = run("logcat", "-d", "-b", "crash,main,system")
    return [line for line in text.splitlines()
            if ("Process: " + PKG in line) or ("ANR in " + PKG in line)]


# --------------------------------------------------------------------------------------------------
log(f"Android API {API}, screen {W}x{H}")
sh("settings put global hide_error_dialogs 1")
sh("settings put secure immersive_mode_confirmations confirmed")
sh("settings put secure show_ime_with_hard_keyboard 1")
run("logcat", "-G", "8M")
run("logcat", "-c")

check("Installs", "Success" in run("install", "-r", apk, timeout=180))
sh(f"cmd package set-home-activity {MAIN}")
home()
time.sleep(3)
if not on_home():  # Google's own setup screen can still be starting on a new emulator
    time.sleep(10)
    home()
check("Home button opens Sable once it is the default", on_home(), top())

# Keypad phone --------------------------------------------------------------------------------------
FIXTURE = "com.sappa.sable.testfixture"


def press(*names, long=False):
    """Presses keys of the keypad phone by their spoken names. Rows on its screen can hold the same digit."""
    shown = nodes()
    for name in names:
        hit = [n for n in shown if n.desc == name]
        if not hit:
            log(f"  (no key called '{name}')")
            continue
        x, y = hit[-1].center
        sh(f"input swipe {x} {y} {x} {y} 900" if long else f"input tap {x} {y}")
        time.sleep(0.3)
    time.sleep(0.7)


def post_notification():
    sh(f"am start -n {FIXTURE}/.Fixture --es post yes")
    time.sleep(2)
    home()


check("The first start asks for the apps", wait("Choose your apps") is not None)
check("The phone app is always included", find("Always, 1") is not None)
shot("k01-setup")
if scroll_to("Clock"):
    tap("Clock")
tap("Start")
time.sleep(1)
shot("k02-phone")
chosen = [n.text for n in nodes() if n.text]
check("The phone shows the chosen apps", find("Inbox") is not None and find("Phone") is not None, ", ".join(chosen))
check("Other apps don't show", find("Settings") is None and find("Contacts") is None)
swipe(0.5, 0.35, 0.5, 0.1)
swipe_up()
check("No swipe leads to the other apps", not drawer_open() and find("Choose your apps") is None and on_home())
home()
press("Down", "OK")
time.sleep(1.5)
check("Down and OK open the second app", not on_home(), top())
home()
press("1", long=True)
time.sleep(4)
check("Holding 1 opens the phone app", not on_home(), top())
home()
press("5", "5", "5", "0", "1", "2", "3")
check("Typed numbers show", find("5550123") is not None)
shot("k03-typing")
tap("Delete")
check("Delete takes the last digit away", find("555012") is not None)
press("Call key")
time.sleep(2)
check("The green key opens the phone app with the number", not on_home(), top())
shot("k04-dialler")
home()
check("The number is gone after coming back", find("555012") is None and find("Inbox") is not None)
press("2", "5", "6", "2", "5")
check("Number keys spell an app name", find("Clock") is not None)
shot("k05-spelling")
press("OK")
time.sleep(2)
check("OK opens the app that was spelled", "clock" in top().lower(), top())
home()
press("Right")
check("The menu opens", find("Torch") is not None and find("Rest screen") is not None)
shot("k06-menu")
back()
check("Back leaves the menu", find("Torch") is None and find("Inbox") is not None)
press("End key")
time.sleep(2.5)
check("The red key rests the screen", pixel(0.5, 0.9) == (0, 0, 0), str(pixel(0.5, 0.9)))
sh(f"input tap {W // 2} {H // 2}")
time.sleep(1)
check("A tap wakes the phone", find("Inbox") is not None)

tap("Inbox")
check("The inbox asks for access first", find("Turn on") is not None)
shot("k07-inbox-off")
tap("Turn on")
time.sleep(2)
check("Turn on opens Android's page for it", "settings" in top().lower(), top())
shot("k08-access-page")
if API < 28:  # no shell command for it yet, so it is done on Android's page
    tap("Sable inbox")
    tap("ALLOW", 3) or tap("Allow", 2)
home()
sh(f"cmd notification allow_listener {PKG}/{PKG}.system.InboxService")
run("install", "-r", "-g", fixture, timeout=120)
time.sleep(2)
post_notification()
check("Notifications of other apps stay out", find("Inbox, 1 new") is None)
open_settings("Your apps")
shot("k09-your-apps")
if scroll_to("Zebra Fixture"):
    tap("Zebra Fixture")
home()
check("A notification of a chosen app is counted", wait("Inbox, 1 new", 5) is not None)
shot("k10-new-notification")
press("Left")
check("The inbox shows it", find("Zebra crossing") is not None)
shot("k11-inbox")
tap("Clear")
time.sleep(1)
check("Clear removes it", find("Zebra crossing") is None and find("Nothing new") is not None)
post_notification()
press("Left", "OK")
time.sleep(1.5)
check("OK opens the notification", FIXTURE in top(), top())
home()
check("An opened notification is gone", find("Inbox, 1 new") is None)
run("uninstall", FIXTURE)
time.sleep(1.5)
check("An uninstalled app leaves the phone", find("Zebra Fixture") is None)

sh("settings put system accelerometer_rotation 0; settings put system font_scale 1.5")
time.sleep(2)
home()
shot("k12-large-text")
sh("settings put system font_scale 1.0")
sh(f"am force-stop {PKG}")
time.sleep(1)
home()
time.sleep(2)
check("The chosen apps are kept", find("Choose your apps") is None and find("Phone") is not None)

sh("locksettings set-pin 1234")
time.sleep(1)
sh(f"am start -n {SETTINGS} >/dev/null")
time.sleep(3)
check("Changing the apps asks for the PIN", find("Your apps") is None and find("Keypad phone") is None, top())
shot("k13-pin")
sh("input text 1234")
key("KEYCODE_ENTER", 2.5)
check("The right PIN opens the settings", find("Your apps") is not None)
shot("k14-settings")
back()
sh(f"am start -n {SETTINGS} >/dev/null")
time.sleep(2)
back()
time.sleep(1.5)
check("Cancelling the PIN keeps the settings closed", find("Your apps") is None)
sh("locksettings clear --old 1234")
for _ in range(6):  # removing the PIN takes some phones a few seconds
    time.sleep(3)
    home()
    sh(f"am start -n {SETTINGS} >/dev/null")
    time.sleep(2)
    if find("Keypad phone"):
        break
tap("Keypad phone")
home()
if find("Swipe up") is None:
    shot("stuck")
    log("FAIL  The keypad phone can be turned off")
    sys.exit(1)

# Home screen with every app -------------------------------------------------------------------------
check("Welcome is shown once", wait("Swipe up") is not None)
shot("01-welcome")
tap("Start") or tap("Try it first")
time.sleep(1)
shot("02-home")
first = [n.text for n in nodes() if n.text]
check("First run picks some home apps", len(first) >= 4, ", ".join(first))

# Drawer and search ---------------------------------------------------------------------------------
swipe_up()
check("Swipe up opens the app drawer", drawer_open())
check("The drawer lists apps", wait("Settings") is not None or wait("Calendar") is not None)
check("The drawer opens without the keyboard", not keyboard_shown())
shot("03-drawer")
back()
check("Back closes the drawer", not drawer_open() and on_home())
back()
check("Back does nothing on the home screen", on_home())

swipe_down()
time.sleep(1)
check("Swipe down opens search", drawer_open())
check("Search opens with the keyboard", keyboard_shown())
type_text("SETT")
found = wait("Settings")
check("Search finds an app by part of its name in any case", found is not None)
shot("04-search")
type_text("zzzq")
check("Search says when nothing matches", wait("No app with that name") is not None)
shot("05-search-none")
tap("Clear search")
check("Clear empties the search", not any("SETT" in t for t in texts()))
type_text("sett")
key("KEYCODE_ENTER", 2.5)
check("Enter opens the best match", "settings" in top().lower() and PKG not in top(), top())
home()
check("Home returns from an app to a clean home screen", on_home() and not drawer_open())
kb_hidden = not keyboard_shown()
swipe_down()
check("The keyboard doesn't come back with the home screen", kb_hidden)
check("Search starts empty the next time", not any(t.lower() == "sett" for t in texts()))
home()
check("Home button closes the drawer", not drawer_open())
check("Closing the drawer closes the keyboard", not keyboard_shown())

# App menu ------------------------------------------------------------------------------------------
swipe_down()
type_text("settings")
target = [n for n in nodes() if n.text == "Settings" and n.package == PKG]
if target:
    hold(*target[-1].center)
check("Holding an app opens its menu", wait("App information") is not None)
shot("06-app-menu")
check("System apps don't offer uninstall", find("Uninstall") is None)
tap("Pin to Home")
time.sleep(1)
home()
check("Pin to Home adds the app", wait("Settings", 4) is not None)
shot("07-home-pinned")

hold_text("Settings")
tap("Rename")
time.sleep(1)
sh("input keyevent --longpress KEYCODE_DEL")
for _ in range(10):
    sh("input keyevent KEYCODE_DEL")
type_text("Tuning")
shot("08-rename")
tap("Save")
check("Rename shows the new name on home", wait("Tuning", 4) is not None)
swipe_down()
type_text("settings")
check("A renamed app is still found by its old name", wait("Tuning", 4) is not None)
home()

hold_text("Tuning")
tap("Hide")
time.sleep(0.5)
check("Hide removes the app from home", find("Tuning") is None)
check("Hide offers undo", find("Undo") is not None)
tap("Undo")
check("Undo brings the app back to home", wait("Tuning", 4) is not None)
hold_text("Tuning")
tap("Hide")
swipe_down()
type_text("tuning")
check("A hidden app isn't found in search", wait("No app with that name", 4) is not None)
home()
open_settings("Hidden apps")
check("The hidden apps page lists it", wait("Tuning") is not None)
shot("09-hidden-apps")
tap("Restore")
check("Restore takes it off the hidden list", wait("No hidden apps yet.") is not None)
home()
swipe_down()
type_text("tuning")
check("A restored app is found again", wait("Tuning", 4) is not None and find("No app with that name") is None)
home()

# Installing and removing ---------------------------------------------------------------------------
run("install", "-r", fixture, timeout=120)
time.sleep(1.5)
swipe_down()
type_text("zebra")
hit = [n for n in nodes() if n.text == "Zebra Fixture"]
check("A newly installed app appears", bool(hit))
if hit:
    hold(*hit[-1].center)
    check("Installed apps offer uninstall", wait("Uninstall") is not None)
    tap("Uninstall", pause=2.5)
    shot("10-uninstall-dialog")
    check("Uninstall opens Android's own dialog", "nstall" in top() or find("uninstall", exact=False) is not None, top())
    back()
    time.sleep(1)
    home()
    swipe_down()
    type_text("zebra")
    hold(*(find("Zebra Fixture") or hit[-1]).center)
    tap("Pin to Home")
home()
check("The new app can be pinned", wait("Zebra Fixture", 4) is not None)
run("install", "-r", fixture, timeout=120)
time.sleep(2)
check("Updating an app keeps it on home", find("Zebra Fixture") is not None)
sh(f"pm disable-user --user 0 {FIXTURE}")
time.sleep(2)
check("A disabled app disappears", find("Zebra Fixture") is None)
sh(f"pm enable {FIXTURE}")
time.sleep(2)
check("An enabled app returns to its place", find("Zebra Fixture") is not None)
run("uninstall", FIXTURE)
time.sleep(2)
check("An uninstalled app disappears", find("Zebra Fixture") is None)

# Gestures ------------------------------------------------------------------------------------------
home()
hold(int(W * 0.85), int(H * 0.33))
check("Holding empty space opens settings", wait("Home screen") is not None and "Settings" in top(), top())
shot("11-settings")
home()
check("Home leaves settings", on_home())

sh(f"input tap {int(W * 0.85)} {int(H * 0.33)}; input tap {int(W * 0.85)} {int(H * 0.33)}")
time.sleep(0.4)
rested = find("Tap to wake") is not None
time.sleep(2.5)
check("Double tap rests the screen", rested or pixel(0.5, 0.5) == (0, 0, 0) and not find("Tuning"))
sh(f"input tap {W // 2} {H // 2}")
time.sleep(1)
check("A tap wakes it", find("Tap to wake") is None and len(texts()) > 3)

clock = find("Time,", exact=False)
if clock:
    sh("input tap %d %d" % clock.center)
    time.sleep(3)
    check("Tapping the clock opens the clock app", "clock" in top().lower(), top())
    home()

open_settings("Gestures", "Swipe left", "Notifications")
home()
swipe(0.85, 0.5, 0.2, 0.5, 150)
time.sleep(1)
focus = sh("dumpsys window | grep mCurrentFocus")
check("A reassigned swipe opens notifications", "StatusBar" in focus or "NotificationShade" in focus, focus.strip())
shot("12-notifications")
sh("cmd statusbar collapse")
time.sleep(1)

# Settings pages ------------------------------------------------------------------------------------
for number, page in enumerate(
        ["Home screen", "App drawer", "Appearance", "Gestures", "Behaviour", "Backup", "Privacy"], start=20):
    open_settings(page)
    time.sleep(0.8)
    shot(f"{number}-{page.lower().replace(' ', '-')}")

open_settings("Home screen", "Home apps")
time.sleep(1)
shot("27-home-apps")
before = [n.text for n in nodes() if n.text]
handles = [n for n in nodes() if n.desc == "Drag to move"]
if len(handles) >= 3:
    x, y = handles[0].center
    _, y2 = handles[2].center
    sh(f"input swipe {x} {y} {x} {y2 + 20} 1500")
    time.sleep(1.2)
    after = [n.text for n in nodes() if n.text]
    check("Dragging reorders the home apps", before != after and sorted(before) == sorted(after),
          f"{before[2:6]} -> {after[2:6]}")
    home()
    shown = [t for t in texts() if t in after]
    check("Home shows the new order", shown == [t for t in after if t in shown], ", ".join(shown))
else:
    check("Dragging reorders the home apps", False, f"{len(handles)} handles")

# Themes, and keeping settings over a restart ---------------------------------------------------------
home()
check("The default background is pure black", pixel(0.95, 0.5) == (0, 0, 0), str(pixel(0.95, 0.5)))
open_settings("Appearance", "Light")
home()
light = pixel(0.95, 0.5)
check("The light theme applies to home", min(light) > 240, str(light))
shot("30-home-light")
sh(f"am force-stop {PKG}")
time.sleep(1)
home()
time.sleep(2)
light = pixel(0.95, 0.5)
check("Theme, names and order survive a restart",
      min(light) > 240 and find("Swipe up") is None and len(texts()) > 3, str(light))
swipe_up()
shot("31-drawer-light")
home()

open_settings("App drawer", "Icon and text")
scroll_to("Recent apps") and tap("Recent apps")
open_settings("Home screen")
scroll_to("Icon and text") and tap("Icon and text")
home()
time.sleep(1.5)
shot("32-home-icons")
swipe_down()
type_text("sett")
key("KEYCODE_ENTER", 2)
home()
swipe_up()
time.sleep(1.5)
check("Recent apps appear when turned on", find("Recent") is not None)
shot("33-drawer-icons")
home()

open_settings("Appearance", "AMOLED black")
scroll_to("Accent") and tap("Accent")
time.sleep(0.8)
shot("34-accent")
tap("#E8C547")
back()
check("A custom accent is stored", wait("#E8C547") is not None)
shot("35-appearance-accent")

open_settings("Behaviour")
scroll_to("Rotate home screen") and tap("Rotate home screen")
scroll_to("Open the only match") and tap("Open the only match")
home()
swipe_down()
type_text("tunin")
time.sleep(2)
check("The only match opens by itself when turned on", PKG not in top(), top())
home()
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1")
time.sleep(2.5)
shot("36-landscape")
sh("settings put system user_rotation 0")
time.sleep(2)

open_settings("Behaviour")
tap("Animations")
home()
swipe_up()
check("The drawer opens with animations off", drawer_open())
home()

# Long use ------------------------------------------------------------------------------------------
def memory(label):
    dump = sh(f"dumpsys meminfo {PKG}")
    pss = re.search(r"TOTAL(?: PSS)?:?\s+(\d+)", dump)
    acts = re.search(r"Activities:\s+(\d+)", dump)
    views = re.search(r"ViewRootImpl:\s+(\d+)", dump)
    log(f"INFO  {label}: {int(pss.group(1)) // 1024 if pss else '?'} MB PSS, "
        f"{acts.group(1) if acts else '?'} activities, {views.group(1) if views else '?'} windows")
    return int(acts.group(1)) if acts else -1


memory("Memory before long use")
for _ in range(25):
    sh(f"input swipe {int(W * .8)} {int(H * .62)} {int(W * .8)} {int(H * .2)} 120; input keyevent KEYCODE_HOME")
for _ in range(12):
    sh(f"am start -n {SETTINGS} >/dev/null; sleep 0.4; input keyevent KEYCODE_BACK; input keyevent KEYCODE_HOME")
time.sleep(1)
pid = sh(f"pidof {PKG}").strip()
# Closed screens stay in memory until the next garbage collection, so ask for one before counting.
# The signal needs root, which these emulator images allow.
run("root")
run("wait-for-device")
time.sleep(2)
for _ in range(2):
    log(f"INFO  Collected garbage: {sh(f'kill -10 {pid} && echo yes').strip() or 'no'}")
    time.sleep(3)
left = memory("Memory after long use")
check("No screens are leaked", 0 <= left <= 2, f"{left} activities")
check("The process survived", bool(pid))



def cold_starts():
    """Time from process start to the first frame, as Android logs it."""
    times = []
    for _ in range(5):
        run("logcat", "-c")
        sh(f"am force-stop {PKG}")
        time.sleep(1)
        home()
        time.sleep(1.5)
        hit = re.search(r"Displayed " + re.escape(MAIN) + r".*?\+(?:(\d+)s)?(\d+)ms", run("logcat", "-d", "-b", "all"))
        if hit:
            times.append(int(hit.group(1) or 0) * 1000 + int(hit.group(2)))
    return times


found = crashes()
log(f"INFO  Cold start in ms, just installed: {cold_starts()}")
found += crashes()
# What Android does by itself overnight, using the profile that ships with the app.
sh(f"cmd package compile -m speed-profile -f {PKG}", timeout=180)
log(f"INFO  Cold start in ms, after Android has optimised it: {cold_starts()}")
found += crashes()

# Larger text, work profile and backup ----------------------------------------------------------------
sh("settings put system font_scale 1.5")
time.sleep(2)
home()
shot("40-home-large-text")
open_settings("App drawer")
shot("41-settings-large-text")
sh("settings put system font_scale 1.0")
time.sleep(1.5)

if API >= 30:
    open_settings("Behaviour")
    scroll_to("Open the only match") and tap("Open the only match")  # off again, two matches are expected
    made = re.search(r"id (\d+)", sh("pm create-user --profileOf 0 --managed Work"))
    if made:
        user = made.group(1)
        sh(f"am start-user -w {user}")
        time.sleep(6)
        home()
        swipe_down()
        type_text("contacts")
        time.sleep(1)
        shot("42-work-profile")
        listed = [n.desc or n.text for n in nodes() if "Contacts" in n.text or "Contacts" in n.desc]
        check("Work apps are listed and marked", "Contacts, work" in listed, ", ".join(listed))
        log("INFO  Apps Android reports for the work profile: "
            + str(sh(f"cmd package query-activities --user {user} --brief -a android.intent.action.MAIN "
                     "-c android.intent.category.LAUNCHER").count("/")))
        home()
        sh(f"pm remove-user {user}")
        time.sleep(4)
        swipe_down()
        type_text("contacts")
        check("Work apps go when the profile is removed", find("Contacts, work") is None and find("Contacts") is not None)
        home()

    open_settings("Backup", "Save to a file")
    time.sleep(2.5)
    shot("43-backup-save")
    tap("SAVE", 5) or tap("Save", 3)
    time.sleep(2)
    open_settings("Appearance", "Light")
    home()
    changed = min(pixel(0.95, 0.5)) > 240
    open_settings("Backup", "Restore from a file")
    time.sleep(2.5)
    shot("44-backup-restore")
    tap("sable-backup.json", 8)  # exactly, since the preview button is named after the file too
    left = find("sable-backup.json")
    if left and PKG not in top():  # the picker on Android 11 only reacts to the picture
        sh(f"input tap {left.center[0]} {left.center[1] - int(H * 0.08)}")
        time.sleep(1)
    shot("45-backup-restored")
    time.sleep(2)
    home()
    check("A backup file brings the settings back", changed and pixel(0.95, 0.5) == (0, 0, 0), str(pixel(0.95, 0.5)))

# Back to the keypad phone, also on its side ----------------------------------------------------------
open_settings("Keypad phone")
home()
check("The keypad phone comes back with its apps", find("Inbox") is not None and find("Phone") is not None)
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1")
time.sleep(2.5)
shot("k15-landscape")
sh("settings put system user_rotation 0")
time.sleep(2)

found += crashes()
check("No crashes or freezes", not found, "; ".join(found[:3]))
if found:
    (out / "logcat.txt").write_text(run("logcat", "-d", "-t", "4000", "*:W"))

if API == 34:
    run("reboot")
    run("wait-for-device", timeout=180)
    for _ in range(90):
        if sh("getprop sys.boot_completed", timeout=10).strip() == "1":
            break
        time.sleep(2)
    time.sleep(20)
    check("The keypad phone is there after a restart", on_home() and find("Inbox") is not None, top())
    shot("50-after-reboot")

failed = [r for r in results if r.startswith("FAIL")]
print(f"\n{sum(r.startswith('PASS') for r in results)} passed, {len(failed)} failed")
sys.exit(1 if failed else 0)
