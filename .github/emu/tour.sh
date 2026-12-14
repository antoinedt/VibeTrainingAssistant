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
home() { adb shell am force-stop $PKG; launch; tap "Wait" || true; tap "Later" || true; sleep 2; }
down() { adb shell input swipe 540 1800 540 700 400; sleep 2; }
home
if tap "Client ID"; then
  tap "Client ID"; adb shell input text 12345; sleep 1
  tap "Client Secret" && adb shell input text dummysecret; sleep 1
  adb shell input keyevent 111; tap "Save"; sleep 2; adb shell input keyevent 4; sleep 2
fi
home; tap "Everything done"; sleep 5; shot 01-calendar
down; shot 02-calendar-day
tap "ADD"; sleep 2; shot 03-weight-dialog
adb shell input text 78,4; sleep 1; shot 04-weight-typed
tap "Save"; sleep 2; shot 05-weight-saved
adb shell input swipe 540 700 540 1800 300; sleep 1
tap "10" && { down; tap "ADD"; sleep 2; adb shell input text 79.6; tap "Save"; sleep 2; shot 06-second-day; }
adb shell input swipe 540 700 540 1800 300; sleep 1
tap "3" && { down; tap "ADD"; sleep 2; adb shell input text 79.1; tap "Save"; sleep 2; shot 07-third-day; }
adb shell input swipe 540 700 540 1800 300; sleep 1
tap "Today"; sleep 1; down; shot 08-today-trend
tap "EDIT"; sleep 2; shot 09-edit-dialog
adb shell input keyevent 4; sleep 1
home; tap "Everything done"; sleep 5; down; shot 10-reopened
adb shell "run-as com.vibetraining.assistant cat files/weights.json" > shots/weights.json
adb logcat -d > shots/logcat.txt
exit 0
