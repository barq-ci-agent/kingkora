#!/bin/bash
# Phone emulator test: player UX (open, spinner, controls, quality, speed, fullscreen, back) + shell screens.
# Runs on the demo build (test streams) so playback is deterministic.
P=com.kingkora.app
mkdir -p shots-demo
shot(){ adb exec-out screencap -p > shots-demo/$1.png; }
dump(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1; }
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
ensure_controls(){ dump; if ! grep -q 'الجودة' /tmp/u.xml; then adb shell input tap 360 420; sleep 1; fi; }
close_menu(){ adb shell input tap 90 300; sleep 1; }

adb shell settings put global window_animation_scale 0 >/dev/null 2>&1
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1
adb shell pm clear $P >/dev/null 2>&1 || true
adb install -r kingkora-demo.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am force-stop com.google.android.apps.nexuslauncher >/dev/null 2>&1 || true
adb logcat -c
adb shell am start -n $P/.MainActivity; sleep 18
fixanr; shot 01-home

# ---- player: record the opening ----
adb shell screenrecord --size 480x960 --bit-rate 3000000 --time-limit 22 /sdcard/rec1.mp4 &
sleep 1
tapt "فيلم 1" first
sleep 1; shot 02-opening-spinner
sleep 2; ensure_controls; sleep 1; shot 03-player-controls
ensure_controls; tapt "الجودة" first; sleep 1; shot 04-quality-menu
close_menu
ensure_controls; tapt "1x" first; sleep 1; shot 05-speed-menu
close_menu
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 5; shot 06-landscape-fullscreen
adb shell settings put system user_rotation 0; sleep 4
wait
adb pull /sdcard/rec1.mp4 shots-demo/player-open.mp4 >/dev/null 2>&1 || true
adb logcat -d | grep -E "KK.*(firstFrameMs|playerStart)" > shots-demo/startup.txt || true

adb shell input keyevent KEYCODE_BACK; sleep 3; shot 07-back-to-list

# ---- shell screens ----
tapt "أفلام" first; sleep 3; shot 08-section-movies
adb shell input keyevent KEYCODE_BACK; sleep 2
tapt "المباريات" first; sleep 4; shot 09-matches-tab
tapt "البحث"; sleep 2; adb shell input tap 540 420; sleep 1; adb shell input text "test"; sleep 3; shot 10-search
adb shell input keyevent KEYCODE_BACK; sleep 2
tapt "المزيد" first; sleep 2; shot 11-more
tapt "الإشعارات" first; sleep 3; shot 12-notif-settings
adb logcat -d -s AndroidRuntime:E > shots-demo/crash.txt
adb logcat -d | grep -i "ANR in" > shots-demo/anr-log.txt || true
