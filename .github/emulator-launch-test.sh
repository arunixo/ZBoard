#!/usr/bin/env bash
# Launch gate: install the APK users actually run, fire the MAIN/LAUNCHER intent
# exactly like a home-screen tap, require the process to stay alive with MainActivity
# resumed and an empty crash buffer — then enable the IME, focus the setup screen's
# try-field and require the keyboard itself to be shown with an empty crash buffer.
# Everything lives in this file so the whole test runs in one shell — variables must
# survive from line to line.
set -euxo pipefail

APK=""
# Prefer the RELEASE build: that is what ships, R8 minification and all. Fall back to
# debug splits if the release outputs are not on disk. The emulator is x86_64: an
# ABI-mismatched install fails with NO_MATCHING_ABIS.
for candidate in \
  app/build/outputs/apk/release/app-x86_64-release.apk \
  app/build/outputs/apk/release/app-universal-release.apk \
  app/build/outputs/apk/debug/app-x86_64-debug.apk \
  app/build/outputs/apk/debug/app-universal-debug.apk; do
  if [ -f "$candidate" ]; then APK="$candidate"; break; fi
done
if [ -z "$APK" ]; then
  echo "::error::no installable APK under app/build/outputs/apk/"
  ls -la app/build/outputs/apk/release/ app/build/outputs/apk/debug/ || true
  exit 1
fi

adb install -r "$APK"
adb logcat -c

# A launcher tap: monkey resolves the MAIN/LAUNCHER filter of the enabled alias.
adb shell monkey -p app.zboard -c android.intent.category.LAUNCHER 1
sleep 10

PID=$(adb shell pidof app.zboard | tr -d '\r' || true)
if [ -z "$PID" ]; then
  echo "::error::ZBoard process died after the launcher tap"
  adb logcat -d -b crash || true
  adb logcat -d | tail -300 || true
  exit 1
fi

adb logcat -d -b crash | tee crash-buffer.txt
if grep -q app.zboard crash-buffer.txt; then
  echo "::error::fatal exception inside ZBoard"
  exit 1
fi

RESUMED=$(adb shell dumpsys activity activities | tr -d '\r' | grep ResumedActivity | head -5 || true)
echo "$RESUMED"
if ! echo "$RESUMED" | grep -q app.zboard; then
  echo "::error::MainActivity is not the resumed activity"
  adb logcat -d | tail -300 || true
  exit 1
fi

adb exec-out screencap -p > launch-screenshot.png

# --- settings screenshot for the README ------------------------------------
# The setup screen carries a "ZBoard settings" button; tap it through its
# uiautomator bounds (resolution-independent), let the screen settle, capture
# it, then come back. A missed button must not fail the launch gate — the
# screenshot is documentation, not a check.
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
adb shell cat /sdcard/ui.xml > ui.xml 2>/dev/null || true
if [ -f ui.xml ]; then
  SETTINGS_TAP=$(python3 - <<'PY'
import re
xml = open("ui.xml", encoding="utf-8", errors="replace").read()
for tag in re.findall(r"<node[^>]*>", xml):
    if "ZBoard settings" in tag:
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
PY
)
  if [ -n "${SETTINGS_TAP:-}" ]; then
    # shellcheck disable=SC2086
    adb shell input tap $SETTINGS_TAP
    sleep 4
    # exec-out screencap returned an empty stream once; pull from /sdcard with
    # retries instead so the artifact always carries a real PNG.
    for attempt in 1 2 3; do
      if adb shell screencap -p /sdcard/zboard-settings.png &&
        adb pull /sdcard/zboard-settings.png settings-screenshot.png; then
        break
      fi
      sleep 2
    done
    adb shell input keyevent KEYCODE_BACK || true
    sleep 1
  fi
fi
rm -f ui.xml

# --- IME phase -------------------------------------------------------------
# The launcher tap never starts the input method, so an IME that dies on this
# device would pass every check above. Enable + select the service, focus the
# try-field on the setup screen, and require mInputShown=true with an empty
# crash buffer — the exact flow reported as "the keyboard never opens".
# Force-stop BEFORE selecting: killing the package of the selected IME makes
# Android revert the default, which would leave step 2 unchecked for no reason.
adb shell am force-stop app.zboard
adb shell ime enable app.zboard/.ime.ZenithImeService || true
adb shell ime set app.zboard/.ime.ZenithImeService
adb shell settings get secure default_input_method || true
adb shell monkey -p app.zboard -c android.intent.category.LAUNCHER 1
sleep 6

# The try-field sits below several sections: scroll it into view with
# screen-relative swipes until the dump contains it (resolution-independent).
SIZE=$(adb shell wm size | tr -d '\r' | sed -n 's/.*: \([0-9]*\)x\([0-9]*\).*/\1 \2/p')
W=$(echo "$SIZE" | cut -d' ' -f1)
H=$(echo "$SIZE" | cut -d' ' -f2)
TAP=""
for attempt in 1 2 3 4 5; do
  adb shell uiautomator dump /sdcard/ui.xml
  adb pull /sdcard/ui.xml ui.xml
  TAP=$(python3 - <<'EOF'
import xml.etree.ElementTree as ET
try:
    root = ET.parse('ui.xml').getroot()
except Exception:
    raise SystemExit
for node in root.iter('node'):
    hay = (node.get('text', '') or '') + ' ' + (node.get('content-desc', '') or '')
    if 'Try the keyboard here' in hay:
        b = node.get('bounds', '')
        nums = [int(v) for v in b.replace('[', '').replace(']', ' ').replace(',', ' ').split()]
        print((nums[0] + nums[2]) // 2, (nums[1] + nums[3]) // 2)
        break
EOF
)
  if [ -n "$TAP" ]; then break; fi
  adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 300
  sleep 1
done
if [ -z "$TAP" ]; then
  echo "::error::try-field not found after scrolling"
  adb exec-out screencap -p > ime-fail.png || true
  adb logcat -d -b crash || true
  exit 1
fi
adb shell input tap $TAP
sleep 4

adb exec-out screencap -p > ime-screenshot.png
SHOWN=$(adb shell dumpsys input_method | tr -d '\r' | grep -E 'mInputShown=true' | head -1 || true)
if [ -z "$SHOWN" ]; then
  echo "::error::keyboard did not show for the try-field"
  adb shell dumpsys input_method | tail -60 || true
  adb logcat -d -b crash || true
  adb logcat -d | tail -300 || true
  exit 1
fi

adb logcat -d -b crash | tee ime-crash-buffer.txt
if grep -q app.zboard ime-crash-buffer.txt; then
  echo "::error::fatal exception while showing the keyboard"
  exit 1
fi

adb shell am force-stop app.zboard
echo "LAUNCH TEST PASSED (pid $PID, keyboard shown)"
