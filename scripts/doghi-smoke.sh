#!/usr/bin/env bash
# Installs smoke.apk (the DoghiPlayer release build with src/doghiSmoke) on the running emulator and uses it
# as a remote does: opens the app, walks the catalog, opens a video's page, asks for a newer version. Fails when
# it crashes. Used by .github/workflows/build-doghi-apk.yml ("smoke"); its pictures go to the log.
set -euo pipefail
APP=com.doghiplayer.tv
CATALOG="$APP/com.tmplayer.doghi.SmokeActivity"

crashed() {
  adb logcat -d -b crash | grep -q "$APP" || return 1
  echo "::error::it crashed ($1)"
  adb logcat -d -b crash | tail -80
  exit 1
}
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.35; done; }
shot() {
  adb exec-out screencap -p > "smoke-$1.png" || return 0
  convert "smoke-$1.png" -resize 960x -quality 55 "smoke-$1.jpg" 2>/dev/null || return 0
  base64 -w 3000 "smoke-$1.jpg" | sed "s/^/SHOT $1 /"
}
frames() { adb shell dumpsys gfxinfo "$APP" | grep -E "Total frames|Janky frames:|50th|90th|95th" | sed "s/^/frames $1: /" || true; adb shell dumpsys gfxinfo "$APP" reset >/dev/null; }

adb install -r -g smoke.apk
adb logcat -c
for round in 1 2; do
  adb shell am force-stop "$APP"
  adb shell am start -W -n "$APP/com.tmplayer.MainActivity" | grep -E "TotalTime" | sed "s/^/open $round: /"
  sleep 12
  adb shell pidof "$APP" >/dev/null || { crashed "opening"; echo "::error::the app is not running"; exit 1; }
done

# The catalog, from nothing and again from its kept answer.
adb shell am force-stop "$APP"
adb shell pm clear "$APP" >/dev/null
adb shell am start -W -n "$CATALOG" | grep -E "TotalTime" | sed "s/^/catalog first: /"
sleep 14; shot home-first; frames "opening"
adb shell am force-stop "$APP"
adb shell am start -W -n "$CATALOG" | grep -E "TotalTime" | sed "s/^/catalog again: /"
sleep 4; shot home-after-4s
key 20; sleep 1; shot first-row
key 20 20 20; sleep 1; shot rows
key 22 22 22 22 22 22 22 22; sleep 1; shot row-right; frames "a row"
key 20 20 20 20 20 20 20 20 20 20 20 20; sleep 2; shot far-down; frames "down the page"
key 23; sleep 5; shot video-page; crashed "a video's page" || true
key 4; sleep 2; shot back-again
key 4; sleep 2; shot back-to-top
key 20 20; sleep 1; key 19 19; sleep 1; shot up-to-banner
key 19; sleep 1; shot top
key 84; sleep 4; shot voice; key 4; sleep 1
adb logcat -d -s doghi-smoke | tail -5
adb shell dumpsys meminfo "$APP" | grep -E "TOTAL PSS|Graphics:|Java Heap:|Native Heap:" | head -4 || true
adb shell du -sk "/data/data/$APP" 2>/dev/null || true

# A newer version: the window, when one is published.
adb shell am force-stop "$APP"
adb shell am start -n "$CATALOG" --ez update true >/dev/null
sleep 12; shot update
adb logcat -d -s doghi-smoke | tail -3

adb logcat -d > smoke-log.txt || true
crashed "using it" || true
grep -E "ANR in|ClassNotFound|NoSuchMethodError|NoSuchField|UnsatisfiedLink|NoClassDef|SomiCatalog|JobFail|a background job" smoke-log.txt | head -30 || true
echo "used without a crash"
