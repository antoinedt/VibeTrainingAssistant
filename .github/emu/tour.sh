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
# Seed eight weeks of runs and lifts, and a boss already beaten, then move the clock to Wed Feb 10, 2027.
python3 .github/emu/seed.py
adb shell am force-stop $PKG
for f in strava_activities.json road_to_chicago.json repas_cache.json; do
  adb push $f /data/local/tmp/$f
  adb shell "cat /data/local/tmp/$f | run-as $PKG sh -c 'cat > files/$f'"
done
adb shell "run-as $PKG ls -la files"
adb root; sleep 3
adb shell settings put global auto_time 0
adb shell date 021009002027.00
adb shell date
home
if tap "Client ID"; then
  tap "Client ID"; adb shell input text 12345; sleep 1
  tap "Client Secret" && adb shell input text dummysecret; sleep 1
  adb shell input keyevent 111; tap "Save"; sleep 2; adb shell input keyevent 4; sleep 2
fi
home; sleep 3; shot 01-home-reveal
for n in 02 03 04 05 06 07 08 09 10 11 12; do tap "NICE" || break; sleep 1; shot $n-after-nice; done
tap "ONWARD" || tap "Onward" || true; sleep 1; shot 12b-after-onward
shot 13-home
home; sleep 3; tap "2857 points" || tap "LVL"; sleep 4; shot 14a-road-from-points
adb shell input keyevent 4; sleep 3; shot 14b-back-home
tap "of 1380 km to Chicago"; sleep 4; shot 14-road
down; shot 15-road-2
tap "Montréal" && { sleep 2; shot 15b-montreal-again; tap "ONWARD" || tap "Onward" || adb shell input keyevent 4; sleep 1; }
down; shot 16-road-3
tap "How it works" && { sleep 1; shot 21-how; down; shot 22-how-2; }
# Calendar: tap the Feb 9 ride, it should open Strava's page (browser on the emulator).
home; tap "CALENDAR" || tap "Calendar"; sleep 4; shot 30-calendar
tap "9"; sleep 2; down; shot 31-calendar-feb9
tap "VIRTUALRIDE"; sleep 6; shot 32-after-tap
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity|ResumedActivity" > shots/32-resumed.txt
adb shell dumpsys activity activities | grep -E "act=android.intent.action.VIEW|dat=" | head -20 >> shots/32-resumed.txt
# Move the clock to Feb 22: Kingston is reached.
adb shell date 022209002027.00
home; sleep 3; shot 40-home-feb22
tap "ONWARD" || tap "Onward" || true; sleep 1; shot 41-after-onward
adb shell "run-as $PKG cat files/road_to_chicago.json" > shots/road_to_chicago.json
adb logcat -d > shots/logcat.txt
exit 0
