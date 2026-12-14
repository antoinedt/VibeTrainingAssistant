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

OV='{"version":1,"_cacheVersion":1,"handled":[],"weekNotes":{"2026-12-14":"Test note from Claude: easier week while you settle back in."},"days":{"2026-12-15":[{"kind":"bike","title":"Indoor bike","detail":"Test 4 x 2 min hard","steps":[{"s":600,"f":0.55},{"s":120,"f":1.1},{"s":120,"f":0.55},{"s":120,"f":1.1},{"s":120,"f":0.55},{"s":120,"f":1.1},{"s":120,"f":0.55},{"s":120,"f":1.1},{"s":480,"f":0.45}]}],"2026-12-16":[]}}'
echo "$OV" | base64 -w0 > /tmp/ov.b64
adb shell "echo $(cat /tmp/ov.b64) | base64 -d | run-as com.vibetraining.assistant sh -c 'cat > files/chicago_plan_overrides_cache.json'"
tap "Wait" || true
launch
tap "Wait" || true
tap "Later" || true
sleep 3
shot 00-home
tap "Indoor bike" || { adb shell input swipe 500 1600 500 600; sleep 1; tap "Indoor bike"; }
sleep 3
adb shell input swipe 500 1800 500 300; sleep 2
shot 01-setup-scrolled
adb shell input swipe 500 1800 500 300; sleep 2
shot 02-setup-bottom
tap "Recovery Spin" || tap "Mine" || true
sleep 2
shot 03-dropdown-open
adb shell input keyevent 4; sleep 2
tap "Edit / Save as"; sleep 3
shot 04-edit-detail
adb shell am force-stop $PKG
launch
tap "Wait" || true
tap "Later" || true
tap "Calendar"; sleep 5
shot 05-calendar
adb shell input swipe 500 1800 500 700; sleep 2
shot 06-calendar-scrolled
tap "Plan"; sleep 2
shot 07-plan-dialog
tap "This week" || tap "Next week" || true; sleep 1
shot 08-plan-weeks
tap "Next week" || true; sleep 1
tap "Directives for Claude" && adb shell input text "away%sThursday%sto%sSaturday"; sleep 1
adb shell input keyevent 111; sleep 1
shot 09-plan-filled
adb logcat -d > shots/logcat.txt
grep -iE "AndroidRuntime|FATAL" -A20 shots/logcat.txt | tail -80 > shots/logcat-crash.txt
exit 0
