#!/usr/bin/env bash
set -euo pipefail

output=$1
package=de.huehnerhockey
trap 'adb logcat -d -t 800 > "$output/android-log.txt" 2>/dev/null || true' EXIT

adb shell wm size 720x1560
adb shell wm density 280
adb install "$output/Huehnerhockey-1.0.0.apk"
adb shell am start -W -n "$package/.MainActivity"

dump() {
  adb shell uiautomator dump /sdcard/hh-layout.xml >/dev/null
  adb pull /sdcard/hh-layout.xml "$output/$1.xml" >/dev/null
}

tap_text() {
  local model=$1 label=$2 point
  point=$(python3 - "$output/$model.xml" "$label" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

for element in ET.parse(sys.argv[1]).iter("node"):
    if element.get("text") == sys.argv[2]:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", element.get("bounds")))
        if x1 >= x2 or y1 >= y2:
            break
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
else:
    raise SystemExit(f"Text not found: {sys.argv[2]}")
PY
)
  read -r x y <<<"$point"
  adb shell input tap "$x" "$y"
}

dump menu
grep -q 'WLAN-Spiel eröffnen' "$output/menu.xml"
grep -q 'WLAN-Spiel beitreten' "$output/menu.xml"
adb exec-out screencap -p > "$output/menu.png"
tap_text menu 'Gegen den Computer spielen'
sleep 4
dump match
grep -q 'Bis 7 Tore' "$output/match.xml"
adb shell input swipe 350 1260 560 850 350
adb exec-out screencap -p > "$output/solo.png"
tap_text match 'Ton an'
dump muted
grep -q 'Ton aus' "$output/muted.xml"
tap_text muted 'Menü'
dump returned
grep -q 'Gegen den Computer spielen' "$output/returned.xml"
grep -q 'Ton aus' "$output/returned.xml"
adb shell pidof "$package"
echo "PASS: released APK installs and launches, touch opens solo, audio toggles and game returns to menu."
