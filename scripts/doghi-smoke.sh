#!/usr/bin/env bash
# Installs smoke.apk (the DoghiPlayer release build) on the running emulator, opens it three times and fails
# when it crashes. Used by .github/workflows/build-doghi-apk.yml ("smoke").
set -euo pipefail
APP=com.doghiplayer.tv
adb install -r smoke.apk
adb logcat -c
for round in 1 2 3; do
  adb shell am force-stop "$APP"
  adb shell am start -W -n "$APP/com.tmplayer.MainActivity" | grep -E "Status|TotalTime|WaitTime" | sed "s/^/open $round: /"
  sleep 15
  adb shell pidof "$APP" >/dev/null || { echo "::error::the app is not running after opening it ($round)"; adb logcat -d -b crash | tail -60; exit 1; }
done
# Installed as a store would leave it: compiled by its profile.
adb shell cmd package compile -m speed-profile -f "$APP" || true
adb shell am force-stop "$APP"
adb shell am start -W -n "$APP/com.tmplayer.MainActivity" | grep -E "TotalTime" | sed "s/^/compiled: /"
sleep 8
adb shell dumpsys meminfo "$APP" | grep -E "TOTAL PSS|TOTAL " | head -2 || true
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
adb shell cat /sdcard/ui.xml 2>/dev/null | grep -oE 'text="[^"]+"' | sort -u | head -30 || true
adb exec-out screencap -p > smoke-open.png || true
adb logcat -d > smoke-log.txt || true
if adb logcat -d -b crash | grep -q "$APP"; then echo "::error::it crashed"; adb logcat -d -b crash | tail -80; exit 1; fi
grep -E "tm-perf|ClassNotFound|NoSuchMethod|UnsatisfiedLink|NoClassDef" smoke-log.txt | head -30 || true
echo "opened without a crash"
