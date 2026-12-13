#!/bin/bash
# Drives the app to the indoor bike ride and takes screenshots.
set -x
mkdir -p shots
PKG=com.vibetraining.assistant
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1
sleep 8
shot() { adb exec-out screencap -p > "shots/$1.png"; adb exec-out uiautomator dump /dev/tty > "shots/$1.xml" 2>/dev/null; }
# tap the centre of the first node whose text or content-desc contains $1
tap() {
  adb exec-out uiautomator dump /dev/tty > /tmp/ui.xml 2>/dev/null
  b=$(python3 - "$1" <<'PY'
import re,sys
x=open('/tmp/ui.xml',errors='replace').read(); t=sys.argv[1]
for m in re.finditer(r'<node [^>]*>', x):
    n=m.group(0)
    if t in (re.search(r' text="([^"]*)"',n) or [0,''])[1] or t in (re.search(r'content-desc="([^"]*)"',n) or [0,''])[1]:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1))))
        print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
)
  if [ -n "$b" ]; then adb shell input tap $b; sleep 2; return 0; fi
  echo "not found: $1"; return 1
}
shot 00-launch
tap "Later" || true
tap "Indoor bike" || { adb shell input swipe 500 1600 500 600; sleep 1; tap "Indoor bike"; }
sleep 3
shot 01-setup
tap "Start:"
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
adb logcat -d > shots/logcat.txt
grep -iE "chromium|console|AndroidRuntime|FATAL|WebView" shots/logcat.txt | tail -200 > shots/logcat-web.txt
exit 0
