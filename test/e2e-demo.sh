#!/bin/bash
# Phone emulator test: dynamic shell UI from remote.json, unified player with server switching, notifications.
P=com.kingkora.app
mkdir -p shots-demo
shot(){ adb exec-out screencap -p > shots-demo/$1.png; }
tapt(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1
  xy=$(python3 - "$1" "${2:-last}" <<'PYX'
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
)
  if [ -n "$xy" ]; then adb shell input tap $xy; else echo "tapt: '$1' not found" >> shots-demo/tap-misses.txt; fi; }

adb shell pm clear com.kingkora.app >/dev/null 2>&1 || true
adb install -r kingkora-demo.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am start -n $P/.MainActivity; sleep 25
shot 01-home-sections
adb shell screenrecord --size 480x960 --bit-rate 2000000 --time-limit 14 /sdcard/rec1.mp4 &
sleep 1
tapt "فيلم 1" first; sleep 6; shot 02-item-player-server1-fails
sleep 8; shot 03-auto-fallback-playing
tapt "سيرفر 3" first; sleep 8; shot 04-switched-server3
tapt "سيرفر 2" first; sleep 6; shot 05-switched-back-server2
adb pull /sdcard/rec1.mp4 shots-demo/player-open.mp4 >/dev/null 2>&1 || true
adb shell input keyevent KEYCODE_BACK; sleep 3; shot 06-back-home
tapt "أفلام" first; sleep 3; shot 07-section-movies
adb shell input keyevent KEYCODE_BACK; sleep 2
tapt "مباريات" first; sleep 4; shot 08-matches-tab
tapt "البحث"; sleep 2; adb shell input tap 540 420; sleep 1; adb shell input text "test"; sleep 3; shot 09-search
adb shell input keyevent KEYCODE_BACK; sleep 2
tapt "المزيد"; sleep 2; shot 10-more
tapt "الإشعارات"; sleep 3; shot 11-notif-settings
adb shell am broadcast -a com.kingkora.app.TEST_NOTIF -n com.kingkora.app/.TestReceiver >/dev/null 2>&1; sleep 3
adb shell cmd statusbar expand-notifications; sleep 3; shot 12-shade-notifications
adb shell cmd statusbar collapse; sleep 1
adb logcat -d -s AndroidRuntime:E > shots-demo/crash.txt
adb logcat -d | grep -i "ANR in" > shots-demo/anr.txt || true
