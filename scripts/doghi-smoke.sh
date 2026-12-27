#!/usr/bin/env bash
# Installs smoke.apk (the release build with src/smoke) on the running emulator and uses it
# as a remote does: opens the app, walks the catalog, opens a video's page, asks for a newer version. Fails when
# it crashes. Used by .github/workflows/build-doghi-apk.yml ("smoke"); its pictures go to the log.
set -euo pipefail
APP=com.doghiplayer.tv
CATALOG="$APP/com.doghiplayer.catalog.SmokeActivity"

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
  adb shell am start -W -n "$APP/com.doghiplayer.MainActivity" | grep -E "TotalTime" | sed "s/^/open $round: /"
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
# The banner goes on by itself with the remote resting on it.
sleep 8; shot banner-later
key 20; sleep 1; shot first-row
key 20; sleep 2; shot second-row
key 20; sleep 2; shot box-office
key 22 22 22 22 22 22 22 22; sleep 1; shot row-right; frames "a row"
key 20 20 20; sleep 2; shot foot; frames "down the page"
key 23; sleep 5; shot video-page; crashed "a video's page" || true
key 4; sleep 2; shot back-again
key 4; sleep 2; shot back-to-top
key 20 20; sleep 1; key 19 19; sleep 1; shot up-to-banner
key 19; sleep 1; shot top
key 22 22; key 23; sleep 2; shot genres; key 20 20; key 23; sleep 5; shot one-genre; key 4; sleep 2; shot after-genre
key 21; key 23; sleep 5; shot browse
key 20 20; sleep 1; shot filters
key 20 20; sleep 1; shot grid
key 20 20 20; sleep 2; shot grid-down
key 19 19 19 19 19 19 19 19; sleep 1; shot grid-top; frames "the grid"
key 4; sleep 2; shot after-browse
key 84; sleep 4; shot voice; key 4; sleep 1
adb logcat -d -s doghi-smoke | tail -5
adb shell dumpsys meminfo "$APP" | grep -E "TOTAL PSS|Graphics:|Java Heap:|Native Heap:" | head -4 || true
adb shell du -sk "/data/data/$APP" 2>/dev/null || true

# A message from the owner: a banner that leaves the remote alone, and a window with OK.
adb shell am force-stop "$APP"
adb shell "am start -n '$CATALOG' --es say 'سلام! امشب ساعت ۹ چند دقیقه قطع می‌شویم و زود برمی‌گردیم.'" >/dev/null
sleep 14; shot message
key 20 20; sleep 1; shot message-remote
adb shell am force-stop "$APP"
adb shell "am start -n '$CATALOG' --ez ask true --es say 'Please install the new version today, the old one stops working on Monday.'" >/dev/null
sleep 14; shot message-ok
key 23; sleep 2; shot message-answered
adb logcat -d -s doghi-smoke | grep said | tail -2 || true

# In Persian, with a film that was watched.
adb shell am force-stop "$APP"
adb shell am start -n "$CATALOG" --es language fa --es seen tmdb:969681 >/dev/null
sleep 12; shot persian
key 20 20 20; sleep 2; shot persian-seen
adb shell am force-stop "$APP"
adb shell am start -n "$CATALOG" --es language en >/dev/null
sleep 6

# A newer version: the window, when one is published.
adb shell am force-stop "$APP"
adb shell am start -n "$CATALOG" --ez update true >/dev/null
sleep 12; shot update
adb logcat -d -s doghi-smoke | tail -3

# And the whole way of one, from this machine: the window, Android's leave to install, the download, the install.
version() { adb shell dumpsys package "$APP" | grep -m1 versionName | tr -d ' \r'; }
mkdir -p feed && cp smoke-new.apk feed/new.apk
python3 -m http.server 8099 --bind 127.0.0.1 --directory feed >/dev/null 2>&1 &
SERVER=$!
adb reverse tcp:8099 tcp:8099
echo "before: $(version)"
offer() {
  adb shell am force-stop "$APP"
  adb shell am start -n "$CATALOG" --es offer 1.0.2 --es url http://127.0.0.1:8099/new.apk \
    --es sha "$(sha256sum feed/new.apk | cut -d' ' -f1)" --es size "$(stat -c %s feed/new.apk)" >/dev/null
  sleep 8
}
offer; shot offer
# To Android's own switch, whose turning on closes the app: opened again, it installs.
key 23; sleep 4; key 23; sleep 3; shot offer-leave
adb shell pidof "$APP" >/dev/null && echo "the switch leaves the app open" || echo "the switch closes the app"
offer; shot offer-allowed
key 23; sleep 12; shot offer-installer
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep -oE 'text="[^"]+"|focused="true"' | tr '\n' ' ' | cut -c1-600; echo
for _ in 1 2 3; do
  [ "$(version)" = "versionName=1.0.2" ] && break
  # Android's own window starts on Cancel, with Install to its right.
  key 22 23; sleep 10
done
shot offer-installed
echo "after: $(version)"
adb logcat -d -s doghi-smoke | tail -4
kill "$SERVER" || true
[ "$(version)" = "versionName=1.0.2" ] || echo "::error::the new version did not install over the old one"

adb logcat -d > smoke-log.txt || true
crashed "using it" || true
grep -E "ANR in|ClassNotFound|NoSuchMethodError|NoSuchField|UnsatisfiedLink|NoClassDef|SomiCatalog|JobFail|a background job" smoke-log.txt | head -30 || true
echo "used without a crash"
