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
shot 01-home; down; shot 02-home-scrolled
home; tap "Everything done"; sleep 5; shot 03-calendar; down; shot 04-calendar-scrolled
home; tap "Winter base"; sleep 4; shot 05-chicago-week; down; shot 06-chicago-week-scrolled
tap "Plan"; sleep 2; shot 07-chicago-plan; tap "Chart"; sleep 2; shot 08-chicago-chart
home; tap "Interval sessions"; sleep 4; shot 09-bike-setup; down; shot 10-bike-setup-scrolled; down; shot 11-bike-setup-bottom
adb shell input swipe 540 700 540 1800 300; sleep 1; tap "START" && { sleep 20; shot 11b-ride; adb shell input keyevent 4; sleep 2; shot 11c-after-back; }
home; tap "Berlin W1"; sleep 5; shot 12-training
home; down; tap "Montr"; sleep 5; shot 13-compare
home; down; tap "VibeGym sessions"; sleep 4; shot 14-gym-gate; tap "Browse Read-Only for Now"; sleep 3; shot 15-gym-sessions
down; shot 16-gym-sessions-scrolled; adb shell input swipe 540 700 540 1800 300
tap "Exercises"; sleep 3; shot 17-gym-exercises
tap "Gym settings"; sleep 3; shot 18-gym-settings; down; down; shot 18b-gym-settings-section; down; shot 18c-settings-more
home; tap "Settings"; sleep 3; shot 19-settings
adb logcat -d > shots/logcat.txt
exit 0
