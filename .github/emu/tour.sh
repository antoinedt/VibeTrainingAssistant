#!/bin/bash
# Tours the Gym section in portrait (360 dp and 411 dp wide) and landscape, taking screenshots.
set -x
mkdir -p shots
PKG=com.vibetraining.assistant
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
adb shell "run-as com.vibetraining.assistant mkdir -p files/datastore"
adb shell "echo ChsKEHN0cmF2YV9jbGllbnRfaWQSByoFMTIzNDUKJQoUc3RyYXZhX2NsaWVudF9zZWNyZXQSDSoLZHVtbXlzZWNyZXQ= | base64 -d | run-as com.vibetraining.assistant sh -c 'cat > files/datastore/vibe_prefs.preferences_pb'"
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
sleep 25
W=1080; H=2400; P=x
launch() { adb shell am start -W -n $PKG/.MainActivity; sleep 8; }
shot() { adb exec-out screencap -p > "shots/$P-$1.png"; adb exec-out uiautomator dump /dev/tty > "shots/$P-$1.xml" 2>/dev/null; }
# tap the centre of the first (or last, with LAST=1) node whose text or content-desc matches $1, ignoring case
tap() {
  adb exec-out uiautomator dump /dev/tty > /tmp/ui.xml 2>/dev/null
  b=$(python3 - "$1" "${LAST:-0}" <<'PY'
import re,sys,html
x=open('/tmp/ui.xml',errors='replace').read(); t=sys.argv[1].lower(); last=sys.argv[2]=='1'
nodes=re.findall(r'<node [^>]*>', x)
def lab(n):
    return [html.unescape((re.search(r' text="([^"]*)"',n) or [0,''])[1]).lower(), html.unescape((re.search(r'content-desc="([^"]*)"',n) or [0,''])[1]).lower()]
hit=[n for n in nodes if t in lab(n)] or [n for n in nodes if any(l.startswith(t) for l in lab(n))] or [n for n in nodes if any(t in l for l in lab(n))]
if hit:
    h=hit[-1] if last else hit[0]
    a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',h).group(1))))
    print((a[0]+a[2])//2,(a[1]+a[3])//2)
PY
)
  if [ -n "$b" ]; then adb shell input tap $b; sleep 2; return 0; fi
  echo "not found: $1"; return 1
}
down() { adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H*3/10)) 400; sleep 2; }
back() { adb shell input keyevent 4; sleep 2; }
gym() {
  adb shell am force-stop $PKG; launch; tap "Wait" || true; tap "Later" || true; sleep 2
  # dismiss any Road to Chicago milestone cards first
  for i in 1 2 3 4 5 6; do tap "ONWARD" || tap "NICE" || tap "LET'S RUN" || break; sleep 2; done
  for i in 1 2 3 4 5 6 7 8; do tap "GYM" && break; down; done; sleep 3
}

tour() {
  gym
  shot 01-sessions; down; shot 02-sessions-scrolled; down; shot 03-sessions-scrolled2
  gym
  tap "Filter" && { sleep 1; shot 04-filter; down; shot 05-filter-scrolled; back; }
  tap "Leg Strength" && { sleep 2; shot 06-detail; down; shot 07-detail-scrolled; tap "Bulgarian" && { shot 08-exercise-info; back; }; back; }
  gym
  tap "EDIT" && { sleep 2; shot 09-editor; down; shot 10-editor-2; down; shot 11-editor-3; down; shot 12-editor-4; down; shot 13-editor-5
    tap "Add Another Exercise" && { sleep 2; shot 14-picker; back; }; back; }
  gym
  tap "NEW SESSION" && { sleep 2; shot 15-new-session; down; shot 16-new-session-2; back; }
  gym
  tap "Exercises" && { sleep 2; shot 17-exercises; down; shot 18-exercises-scrolled
    tap "Filter" && { sleep 1; shot 19-ex-filter; down; shot 20-ex-filter-2; back; }
    tap "Push-Ups" && { sleep 2; shot 21-ex-detail; down; shot 22-ex-detail-2; back; }; }
  # timed session, finished and saved
  gym
  for i in 1 2 3 4; do tap "Core & Stride" && break; down; done && { sleep 2; LAST=1 tap "START SESSION"; sleep 3
    shot 23-timed; down; shot 24-timed-scrolled
    tap "Start Timer"; sleep 3; shot 25-timer-running
    tap "Complete Set"; sleep 2; shot 26-rest; down; shot 27-rest-scrolled
    tap "End workout"; sleep 1; shot 28-exit-dialog
    tap "Finish & Save"; sleep 3; shot 29-summary; down; shot 30-summary-2; down; shot 31-summary-3
    tap "Done"; }
  # weighted session through to the pause between exercises, then discarded
  gym
  for i in 1 2 3; do tap "Leg Strength" && break; down; done && { sleep 2; LAST=1 tap "START SESSION"; sleep 3
    shot 32-weighted; down; shot 33-weighted-2; down; shot 34-weighted-3
    for i in 1 2; do tap "Complete Set"; sleep 1; tap "Skip Pause"; sleep 1; done
    tap "Finish Exercise"; sleep 2; shot 35-pause-between; down; shot 36-pause-between-2
    tap "End workout"; sleep 1; shot 37-exit-dialog-sets; tap "Discard"; }
  # gym settings inside the app settings
  gym
  tap "Gym settings" && { sleep 2; for i in 1 2 3 4 5 6; do down; done; shot 38-settings-gym; down; shot 39-settings-gym-2; tap "Accessible Equipment" && { shot 40-settings-equipment; down; shot 41-settings-equipment-2; }; }
}

adb shell wm density 480; sleep 3; W=1080; H=2400; P=p360; tour
adb shell wm density reset; sleep 3; P=p411; tour
adb shell settings put system user_rotation 1; sleep 3; W=2400; H=1080; P=land; tour
adb shell settings put system user_rotation 0
adb logcat -d > shots/logcat.txt
exit 0
