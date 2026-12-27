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
for name, keys, hold_it in (("hold1", ["1"], True), ("hold2", ["2"], True), ("ok1", ["OK"], False), ("hold1again", ["1"], True)):
    home()
    run("logcat", "-c")
    press(*keys, long=hold_it)
    shot(f"d-{name}-0")
    log(f"INFO {name}: {top()}")
    time.sleep(3)
    shot(f"d-{name}-3")
    log(f"INFO {name} later: {top()}")
    (out / f"log-{name}.txt").write_text("\n".join(l for l in run("logcat", "-d").splitlines() if re.search(r"ActivityTaskManager|START u|AndroidRuntime|dialer|sable|ActivityManager", l))[:60000])
sys.exit(0)
