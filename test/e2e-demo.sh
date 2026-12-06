#!/bin/bash
# Phone emulator test: player UX (open, spinner, controls, quality, speed, fullscreen, back) + shell screens.
# Runs on the demo build (test streams) so playback is deterministic.
P=com.kingkora.app
mkdir -p shots-demo
shot(){ adb exec-out screencap -p > shots-demo/$1.png; }
dump(){ for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
    if adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 && [ -s /tmp/u.xml ]; then
      if grep -q '<hierarchy' /tmp/u.xml; then return 0; fi
    fi
    adb shell pkill -f uiautomator >/dev/null 2>&1; sleep 1
  done; return 0; }
find_xy(){ python3 - "$1" "${2:-last}" <<'PYX'
import sys,re
t,mode=sys.argv[1],sys.argv[2]
x=open('/tmp/u.xml',encoding='utf-8').read()
hits=[]
for m in re.finditer(r'<node[^>]*?>',x):
    n=m.group(0)
    tx=re.search(r' text="([^"]*)"',n); cd=re.search(r'content-desc="([^"]*)"',n); b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
    if b and ((tx and t in tx.group(1)) or (cd and t in cd.group(1))):
        a=list(map(int,b.groups())); hits.append(((a[0]+a[2])//2,(a[1]+a[3])//2))
if hits:
    h=hits[0] if mode=="first" else max(hits,key=lambda p:p[1])
    print(h[0],h[1])
PYX
}
fixanr(){ dump; if grep -qiE 'isn.t responding|Not responding' /tmp/u.xml; then
  xy=$(find_xy "Wait"); [ -z "$xy" ] && xy=$(find_xy "انتظار")
  if [ -n "$xy" ]; then adb shell input tap $xy; echo "dismissed ANR $(date +%T)" >> shots-demo/anr.txt; sleep 2; fi; fi }
tapt(){ fixanr; dump; xy=$(find_xy "$1" "${2:-last}")
  if [ -n "$xy" ]; then adb shell input tap $xy; else echo "tapt: '$1' not found" >> shots-demo/tap-misses.txt; fi; }
tapx(){ adb shell input tap $1 $2; }
close_menu(){ tapx 90 300; sleep 1; }
ensure_controls(){ dump; if ! grep -q 'الجودة' /tmp/u.xml; then tapx 540 550; sleep 1; fi; }
# bottom bar (1080x2340, RTL order): films, more, channels, matches, home
tab_films(){ tapx 148 2113; }
tab_matches(){ tapx 734 2113; }
tab_more(){ tapx 344 2113; }

adb shell settings put global window_animation_scale 0 >/dev/null 2>&1
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1
adb shell pm clear $P >/dev/null 2>&1 || true
adb install -r kingkora-demo.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am force-stop com.google.android.apps.nexuslauncher >/dev/null 2>&1 || true
adb shell am start -n $P/.MainActivity; sleep 18
fixanr; shot 01-home

# ---- player: record the opening ----
adb shell screenrecord --size 480x960 --bit-rate 3000000 --time-limit 26 /sdcard/rec1.mp4 &
sleep 1
tapt "فيلم 1" first
sleep 1; shot 02-opening-spinner
sleep 4; shot 03-player-controls
adb shell input keyevent KEYCODE_MEDIA_PAUSE; sleep 1
ensure_controls; tapt "الجودة" first; sleep 1; shot 04-quality-menu
close_menu
ensure_controls; tapt "1x" first; sleep 1; shot 05-speed-menu
close_menu
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 5; shot 06-landscape-fullscreen
adb shell settings put system user_rotation 0; sleep 3
adb shell input keyevent KEYCODE_MEDIA_PLAY; sleep 2
wait
adb pull /sdcard/rec1.mp4 shots-demo/player-open.mp4 >/dev/null 2>&1 || true

adb shell input keyevent KEYCODE_BACK; sleep 3; shot 07-back-to-list

# ---- shell screens (coordinate taps: uiautomator can stall after video) ----
tab_films; sleep 3; shot 08-section-films
adb shell input keyevent KEYCODE_BACK; sleep 2
tab_matches; sleep 4; shot 09-matches-tab
tab_more; sleep 3; shot 10-more
adb logcat -d -s AndroidRuntime:E > shots-demo/crash.txt
adb logcat -d | grep -i "ANR in" > shots-demo/anr-log.txt || true
