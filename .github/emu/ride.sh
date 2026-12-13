#!/bin/bash
# Drives the app to the indoor bike ride and takes screenshots.
set -x
mkdir -p shots
PKG=com.vibetraining.assistant
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
# No ANR or crash dialogs over the app, and test Strava keys so Home doesn't send us to Settings.
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
adb shell "run-as com.vibetraining.assistant mkdir -p files/datastore"
adb shell "echo ChsKEHN0cmF2YV9jbGllbnRfaWQSByoFMTIzNDUKJQoUc3RyYXZhX2NsaWVudF9zZWNyZXQSDSoLZHVtbXlzZWNyZXQ= | base64 -d | run-as com.vibetraining.assistant sh -c 'cat > files/datastore/vibe_prefs.preferences_pb'"
adb shell "run-as com.vibetraining.assistant ls -la files/datastore"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
sleep 25
launch() { adb shell am start -W -n $PKG/.MainActivity; sleep 8; }
shot() { adb exec-out screencap -p > "shots/$1.png"; adb exec-out uiautomator dump /dev/tty > "shots/$1.xml" 2>/dev/null; }
# tap the centre of the first node whose text or content-desc contains $1
tap() {
  adb exec-out uiautomator dump /dev/tty > /tmp/ui.xml 2>/dev/null
  b=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',errors='replace').read(); t=sys.argv[1]
nodes=re.findall(r'<node [^>]*>', x)
def lab(n):
    return [(re.search(r' text="([^"]*)"',n) or [0,''])[1], (re.search(r'content-desc="([^"]*)"',n) or [0,''])[1]]
hit=[n for n in nodes if t in lab(n)] or [n for n in nodes if any(l.startswith(t) for l in lab(n))]
if hit:
    a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',hit[0]).group(1))))
    print((a[0]+a[2])//2,(a[1]+a[3])//2)
PY
)
  if [ -n "$b" ]; then adb shell input tap $b; sleep 2; return 0; fi
  echo "not found: $1"; return 1
}
tap "Wait" || true
launch
tap "Wait" || true
shot 00-launch
tap "Later" || true
sleep 4
if tap "Client ID"; then
  for i in 1 2 3; do
    tap "Client ID"; sleep 1
    adb shell input text 12345; sleep 1
    adb exec-out uiautomator dump /dev/tty 2>/dev/null | grep -q 'text="12345"' && break
  done
  tap "Client Secret" && adb shell input text dummysecret; sleep 1
  adb shell input keyevent 111; sleep 1
  tap "Save"; sleep 2
  shot 00b-settings
  adb shell input keyevent 4; sleep 3
fi
tap "Later" || true
tap "Indoor bike" || { adb shell input swipe 500 1600 500 600; sleep 1; tap "Indoor bike"; }
sleep 3
shot 01-setup
tap "Start:" || { adb shell input swipe 500 1800 500 900; sleep 1; tap "Start:"; }
sleep 8
shot 02-ride-portrait
sleep 6
shot 03-ride-portrait-later
adb shell settings put system user_rotation 1
sleep 6
shot 04-ride-landscape
sleep 6
shot 05-ride-landscape-later
adb shell settings put system user_rotation 0
sleep 6
shot 06-ride-back-portrait
# Calendar from Home
adb shell am force-stop $PKG
launch
tap "Wait" || true
tap "Later" || true
shot 07-home
tap "Calendar"
sleep 4
shot 08-calendar
adb shell input swipe 500 1800 500 700; sleep 2
shot 09-calendar-scrolled
adb shell settings put system user_rotation 1
sleep 5
shot 10-calendar-landscape
adb shell settings put system user_rotation 0
adb shell input keyevent 4; sleep 2
tap "Gym" && sleep 4 && shot 11-gym
adb logcat -d > shots/logcat.txt
grep -iE "chromium|console|AndroidRuntime|FATAL|WebView" shots/logcat.txt | tail -200 > shots/logcat-web.txt
exit 0
