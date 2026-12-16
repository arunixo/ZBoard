#!/usr/bin/env bash
# Launch gate: install the debug APK, fire the MAIN/LAUNCHER intent exactly like a
# home-screen tap, and fail unless the process stays alive with MainActivity resumed
# and an empty crash buffer. Everything lives in this file so the whole test runs in
# one shell — variables must survive from line to line.
set -euxo pipefail

APK=""
# The emulator is x86_64: prefer that build, then the universal APK. The debug
# build splits per ABI, and a mismatched install fails with NO_MATCHING_ABIS.
for candidate in \
  app/build/outputs/apk/debug/app-x86_64-debug.apk \
  app/build/outputs/apk/debug/app-universal-debug.apk; do
  if [ -f "$candidate" ]; then APK="$candidate"; break; fi
done
if [ -z "$APK" ]; then
  echo "::error::no x86_64 or universal debug APK under app/build/outputs/apk/debug/"
  ls -la app/build/outputs/apk/debug/ || true
  exit 1
fi

adb install -r "$APK"
adb logcat -c

# A launcher tap: monkey resolves the MAIN/LAUNCHER filter of the enabled alias.
adb shell monkey -p app.zenithboard -c android.intent.category.LAUNCHER 1
sleep 10

PID=$(adb shell pidof app.zenithboard | tr -d '\r' || true)
if [ -z "$PID" ]; then
  echo "::error::ZenithBoard process died after the launcher tap"
  adb logcat -d -b crash || true
  adb logcat -d | tail -300 || true
  exit 1
fi

adb logcat -d -b crash | tee crash-buffer.txt
if grep -q app.zenithboard crash-buffer.txt; then
  echo "::error::fatal exception inside ZenithBoard"
  exit 1
fi

RESUMED=$(adb shell dumpsys activity activities | tr -d '\r' | grep ResumedActivity | head -5 || true)
echo "$RESUMED"
if ! echo "$RESUMED" | grep -q app.zenithboard; then
  echo "::error::MainActivity is not the resumed activity"
  adb logcat -d | tail -300 || true
  exit 1
fi

adb exec-out screencap -p > launch-screenshot.png
adb shell am force-stop app.zenithboard
echo "LAUNCH TEST PASSED (pid $PID)"
