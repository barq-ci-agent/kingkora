#!/bin/bash
# Phone screenshots of the shell: floating bar, matches tab, movies, channels, settings.
# Tabs are found by their Arabic labels, so the shots keep working when the bar moves.
P=com.kingkora.app
mkdir -p shots-ui
shot(){ adb exec-out screencap -p > shots-ui/$1.png; }
dump(){ for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
    if adb pull /sdcard/u.xml /tmp/u.xml >/dev/null 2>&1 && [ -s /tmp/u.xml ] && grep -q '<hierarchy' /tmp/u.xml; then return 0; fi
    adb shell pkill -f uiautomator >/dev/null 2>&1; sleep 1
  done; return 0; }
find_xy(){ python3 - "$1" <<'PYX'
import sys,re
t=sys.argv[1]
x=open('/tmp/u.xml',encoding='utf-8').read()
hits=[]
for m in re.finditer(r'<node[^>]*?>',x):
    n=m.group(0)
    tx=re.search(r' text="([^"]*)"',n); cd=re.search(r'content-desc="([^"]*)"',n); b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
    if b and ((tx and t == tx.group(1)) or (cd and t == cd.group(1)) or (tx and t in tx.group(1))):
        a=list(map(int,b.groups())); hits.append(((a[0]+a[2])//2,(a[1]+a[3])//2))
if hits:
    print(max(hits,key=lambda p:p[1])[0], max(hits,key=lambda p:p[1])[1])
PYX
}
tapt(){ dump; xy=$(find_xy "$1"); if [ -n "$xy" ]; then adb shell input tap $xy; sleep 1; else echo "tapt: '$1' not found" >> shots-ui/tap-misses.txt; fi }

adb shell pm clear com.kingkora.app >/dev/null 2>&1 || true
adb install -r kingkora.apk
# Grant notifications up front so the system dialog never covers a screenshot.
adb shell pm grant $P android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell am start -n $P/.MainActivity
sleep 22
shot 01-home
adb shell input swipe 540 1600 540 700 350; sleep 2; shot 02-home-scrolled
adb shell input swipe 540 700 540 1900 300; sleep 1
tapt "المباريات"; sleep 6; shot 03-matches
adb shell input swipe 540 1600 540 800 350; sleep 2; shot 04-matches-scrolled
tapt "أفلام"; sleep 5; shot 05-movies
tapt "قنوات"; sleep 5; shot 06-channels
tapt "قنوات"; sleep 4
for i in 1 2 3 4 5 6; do dump; xy=$(find_xy "الجزيرة مباشر"); [ -n "$xy" ] && break; adb shell input swipe 540 1600 540 800 350; sleep 1; done
[ -n "$xy" ] && adb shell input tap $xy; sleep 8; shot 09-ajm-opening
sleep 15; shot 10-ajm-playing
adb shell input keyevent KEYCODE_BACK; sleep 3; shot 11-after-back
adb shell input keyevent KEYCODE_BACK; sleep 2; shot 12-back-again
tapt "الإعدادات"; sleep 3; shot 07-settings
tapt "الرئيسية"; sleep 3; shot 08-home-again
adb logcat -d -s AndroidRuntime:E > shots-ui/crash.txt
ls -la shots-ui
