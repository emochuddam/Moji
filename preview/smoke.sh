set -euo pipefail
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 36
adb install -g preview/moji-0.2.2-preview.apk
adb shell am start -W -n io.github.emochuddam.debloater/.MainActivity
python3 - <<'PY'
import re
import subprocess
import time
from xml.etree import ElementTree

def adb(*cmd):
    return subprocess.check_output(("adb", *cmd), text=True)

def screen():
    adb("shell", "uiautomator", "dump", "/sdcard/moji-smoke.xml")
    return ElementTree.fromstring(adb("shell", "cat", "/sdcard/moji-smoke.xml"))

def node(text, key="text"):
    for item in screen().iter("node"):
        value = item.get(key, "")
        if value == text or ("," in value and text in map(str.strip, value.split(","))):
            return item
    raise AssertionError(f"Missing {text!r}")

def tap(text):
    left, top, right, bottom = map(int, re.findall(r"\d+", node(text).get("bounds")))
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
    time.sleep(.5)

node("READY, 0 percent", "content-desc")
node("High")
node("Root required", "content-desc")
tap("Medium")
node("Recommended packages")
tap("Device")
node("My device")
tap("Restore")
node("Local history")
tap("Settings")
node("Donate via UPI")
tap("Dark")
tap("Apps")
node("READY, 0 percent", "content-desc")
tap("Settings")
tap("Light")
tap("Device")
node("My device")
print("Android 16 smoke passed: launch, four tabs, risk cards, dark and light themes, Donate")
PY
