#!/usr/bin/env bash
set -euo pipefail
mkdir -p screenshots
adb install /tmp/moji-0.1.0-preview.apk
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell am start -W -n io.github.emochuddam.debloater/.MainActivity

capture_tab() {
  local label=$1
  local filename=$2
  adb shell uiautomator dump /sdcard/moji-window.xml >/dev/null
  adb pull /sdcard/moji-window.xml /tmp/moji-window.xml >/dev/null
  local coords
  coords=$(python3 - "$label" <<'PY'
import re
import sys
from xml.etree import ElementTree
label = sys.argv[1]
elements = ElementTree.parse("/tmp/moji-window.xml").iter("node")
for element in elements:
    if label in (element.get("text"), element.get("content-desc")):
        left, top, right, bottom = map(int, re.findall(r"\d+", element.attrib["bounds"]))
        print((left + right) // 2, (top + bottom) // 2)
        break
else:
    raise SystemExit(f"Tab {label} was not found on screen")
PY
  )
  read -r x y <<< "$coords"
  adb shell input tap "$x" "$y"
  adb shell uiautomator dump /sdcard/moji-window.xml >/dev/null
  adb exec-out screencap -p > "screenshots/$filename.png"
}

capture_tab Apps apps
capture_tab Device device
capture_tab Restore restore
capture_tab Settings settings
