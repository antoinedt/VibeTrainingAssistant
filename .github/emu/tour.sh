#!/bin/bash
# Seeds a phone copy of a Drive plan (start Dec 14) and checks the Calendar and bike setup use it.
set -x
mkdir -p shots
PKG=com.vibetraining.assistant
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell settings put global hide_error_dialogs 1
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher || true
adb shell "run-as com.vibetraining.assistant mkdir -p files/datastore"
adb shell "echo ChsKEHN0cmF2YV9jbGllbnRfaWQSByoFMTIzNDUKJQoUc3RyYXZhX2NsaWVudF9zZWNyZXQSDSoLZHVtbXlzZWNyZXQ= | base64 -d | run-as com.vibetraining.assistant sh -c 'cat > files/datastore/vibe_prefs.preferences_pb'"
adb shell "echo eyJ2ZXJzaW9uIjogNSwgIl9jYWNoZVZlcnNpb24iOiA1LCAic3RhcnQiOiAiMjAyNi0xMi0xNCIsICJyYWNlIjogeyJkYXRlIjogIjIwMjYtMTItMjAiLCAidGl0bGUiOiAiU2VlZGVkIHJhY2UiLCAiZGV0YWlsIjogIjEwIGttIn0sICJub1J1bkRheXMiOiBbInRodSJdLCAid2Vla3MiOiBbeyJuIjogMSwgInBoYXNlIjogIlNlZWQiLCAicnVucyI6IDMsICJrbSI6IDIwLCAibG9uZ19rbSI6IDksICJoYXJkIjogIkJpa2U6IDMgeCAyIG1pbiBoYXJkLCAyIG1pbiBlYXN5IiwgImRheXMiOiB7Im1vbiI6IFt7ImtpbmQiOiAicnVuIiwgInRpdGxlIjogIlNlZWRlZCBNb25kYXkgcnVuIiwgImRldGFpbCI6ICI2IGttIn1dLCAidHVlIjogW3sia2luZCI6ICJiaWtlIiwgInRpdGxlIjogIlNlZWRlZCBiaWtlIiwgImRldGFpbCI6ICIzIHggMiBtaW4gaGFyZCwgMiBtaW4gZWFzeSJ9LCB7ImtpbmQiOiAiZ3ltIiwgInRpdGxlIjogIlNlZWRlZCB3ZWlnaHRzIiwgImRldGFpbCI6ICIzMCBtaW4ifV0sICJ3ZWQiOiBbXSwgInRodSI6IFtdLCAiZnJpIjogW3sia2luZCI6ICJydW4iLCAidGl0bGUiOiAiU2VlZGVkIGxvbmcgcnVuIiwgImRldGFpbCI6ICI5IGttIn1dLCAic2F0IjogW10sICJzdW4iOiBbXX19LCB7Im4iOiAyLCAicGhhc2UiOiAiU2VlZCIsICJydW5zIjogMywgImttIjogMjAsICJsb25nX2ttIjogOSwgImhhcmQiOiAiQmlrZTogNCB4IDMgbWluIGhhcmQsIDIgbWluIGVhc3kifV19 | base64 -d | run-as com.vibetraining.assistant sh -c 'cat > files/chicago_plan_cache.json'"
adb shell "run-as com.vibetraining.assistant cat files/chicago_plan_cache.json"
adb shell date
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
sleep 25
launch() { adb shell am start -W -n $PKG/.MainActivity; sleep 8; }
shot() { adb exec-out screencap -p > "shots/$1.png"; adb exec-out uiautomator dump /dev/tty > "shots/$1.xml" 2>/dev/null; }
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
down; shot 02-today
adb shell input swipe 540 700 540 1800 300; sleep 1
tap "14" && { down; shot 03-dec14; }
adb shell input swipe 540 700 540 1800 300; sleep 1
tap "20" && { down; shot 04-dec20-race; }
adb shell input swipe 540 700 540 1800 300; sleep 1
tap "22" && { down; shot 05-dec22-week2; }
home; tap "Interval sessions"; sleep 5; shot 06-bike-setup
adb logcat -d > shots/logcat.txt
exit 0
