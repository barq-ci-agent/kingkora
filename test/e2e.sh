#!/bin/bash
P=com.kingkora.app
mkdir -p shots
shot(){ adb exec-out screencap -p > shots/$1.png; }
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
  if [ -n "$xy" ]; then adb shell input tap $xy; else echo "tapt: '$1' not found" >> shots/tap-misses.txt; fi; }
adb shell pm clear com.kingkora.app >/dev/null 2>&1 || true
adb install -r kingkora.apk
adb shell am start -n $P/.MainActivity; sleep 25
shot 01-online-home
adb shell input swipe 540 1700 540 600 400; sleep 2; shot 01b-home-scrolled
adb shell input swipe 540 1700 540 600 400; sleep 2; shot 01c-home-scrolled2
adb shell input swipe 540 600 540 2000 400; sleep 1
tapt "المباريات"; sleep 6; shot 02-online-matches
# airplane mode ON
adb shell cmd connectivity airplane-mode enable; adb shell svc wifi disable; adb shell svc data disable; sleep 8
shot 03-airplane-matches-offline-banner
tapt "القنوات"; sleep 3; shot 04-airplane-channels
adb shell input tap 300 520; sleep 20; shot 05-airplane-player-error
adb shell input keyevent KEYCODE_BACK; sleep 2; shot 06-back-from-player
# cold start while offline
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity; sleep 12
shot 07-coldstart-offline-cached
# rotation
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 4; shot 08-rotated-landscape
adb shell settings put system user_rotation 0; sleep 3; shot 09-rotated-back
# process death
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell am kill $P; sleep 2
adb shell am start -n $P/.MainActivity; sleep 8; shot 10-after-process-death
# airplane OFF
adb shell cmd connectivity airplane-mode disable; adb shell svc wifi enable; adb shell svc data enable; sleep 25
shot 11-network-back-auto-refresh
tapt "المباريات"; sleep 5; shot 12-matches-online-again
adb shell input tap 300 520; sleep 15; shot 13-player-online
adb shell input keyevent KEYCODE_BACK; sleep 2; shot 14-back-to-list
adb logcat -d -s AndroidRuntime:E > shots/crash.txt
adb logcat -d | grep -i "ANR in" > shots/anr.txt || true

# ---- D-pad / TV remote readiness (no touch at all) ----
adb shell am force-stop $P; adb shell am start -n $P/.MainActivity; sleep 12
shot 15-dpad-home
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; shot 16-dpad-focus-1
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1
adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 1; shot 17-dpad-focus-2
adb shell input keyevent KEYCODE_DPAD_CENTER; sleep 8; shot 18-dpad-opened
adb shell input keyevent KEYCODE_BACK; sleep 2; shot 19-dpad-back
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; shot 20-dpad-more
# leanback launcher entry declared?
adb shell cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER > shots/leanback.txt 2>&1 || true
adb shell dumpsys package $P > shots/pkgdump.txt 2>&1 || true
grep -i -m5 'leanback' shots/pkgdump.txt > shots/leanback-dump.txt 2>&1 || true

# search tab + match details
tapt "البحث" first; sleep 3; shot 21-search-tab
adb shell input keyevent KEYCODE_BACK; sleep 1
tapt "الرئيسية"; sleep 3
tapt "الكل" first; sleep 1
