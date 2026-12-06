#!/bin/bash
# Phone emulator test of the player + server switching, using the demo build (public test streams).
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

adb install -r kingkora-demo.apk
adb shell am start -n $P/.MainActivity; sleep 25
shot 01-home
# match details: open first live/upcoming card
tapt "القناة غير معلنة" first; sleep 3; shot 02-match-details
adb shell input keyevent KEYCODE_BACK; sleep 2
tapt "القنوات"; sleep 3; shot 03-channels
tapt "قناة تجريبية" first; sleep 4; shot 04-player-opening-server1-fails
sleep 6; shot 05-auto-fallback-to-server2
sleep 6; shot 06-server2-playing
tapt "سيرفر 3" first; sleep 8; shot 07-switched-to-server3
tapt "سيرفر 2" first; sleep 6; shot 08-switched-back-server2
adb shell input tap 540 520; sleep 2; shot 09-player-controls
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell am start -n $P/.MainActivity; sleep 5; shot 10-after-background
adb shell input keyevent KEYCODE_BACK; sleep 2; shot 11-back-to-channels
tapt "البحث"; sleep 2; adb shell input tap 540 420; sleep 1; adb shell input text "Real"; sleep 3; shot 12-search-real
# notifications: settings screen, permission prompt, then the shade
tapt "المزيد"; sleep 2; shot 13-more-tab
tapt "الإشعارات"; sleep 3; shot 14-notif-settings
adb shell pm revoke com.kingkora.app android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am force-stop com.kingkora.app; sleep 1; adb shell am start -n com.kingkora.app/.MainActivity; sleep 12
tapt "المزيد"; sleep 2; tapt "الإشعارات"; sleep 3
tapt "الإشعارات موقوفة"; sleep 3; shot 15-permission-prompt
adb shell pm grant com.kingkora.app android.permission.POST_NOTIFICATIONS; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 1
tapt "إشعار تجريبي"; sleep 3
adb shell cmd statusbar expand-notifications; sleep 3; shot 16-shade-notifications
adb shell cmd statusbar collapse; sleep 1
tapt "5 دقيقة"; sleep 2; shot 17-lead-5
adb logcat -d -s AndroidRuntime:E > shots-demo/crash.txt
adb logcat -d | grep -i "ANR in" > shots-demo/anr.txt || true
