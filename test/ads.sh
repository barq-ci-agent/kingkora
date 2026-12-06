#!/bin/bash
# Proves the ad really renders: installs the demo build (Unity test ads), opens a film,
# screenshots whatever appears between the tap and the video, and keeps the SDK log.
P=com.kingkora.app
mkdir -p shots-ads
shot(){ adb exec-out screencap -p > shots-ads/$1.png; }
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
    if b and ((tx and t in tx.group(1)) or (cd and t in cd.group(1))):
        a=list(map(int,b.groups())); hits.append(((a[0]+a[2])//2,(a[1]+a[3])//2))
if hits:
    print(max(hits,key=lambda p:p[1])[0], max(hits,key=lambda p:p[1])[1])
PYX
}
tapt(){ dump; xy=$(find_xy "$1"); if [ -n "$xy" ]; then adb shell input tap $xy; sleep 1; else echo "tapt: '$1' not found" >> shots-ads/tap-misses.txt; fi }

adb shell pm clear $P >/dev/null 2>&1 || true
adb install -r kingkora-demo.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell settings put global kk_testsuite 0 >/dev/null 2>&1 || true
adb shell am start -n $P/.MainActivity
sleep 28
shot 01-home
tapt "أفلام"; sleep 5; shot 02-movies
tapt "فيلم 1"; sleep 2; shot 03-tap-plus-2s
sleep 2; shot 04-tap-plus-4s
sleep 3; shot 05-tap-plus-7s
sleep 4; shot 06-tap-plus-11s
sleep 6; shot 07-tap-plus-17s
# LevelPlay integration test suite: real test ad from the network, per ad unit.
adb shell am force-stop $P
adb shell settings put global kk_testsuite 1
adb shell am start -n $P/.MainActivity
sleep 20
shot 10-testsuite
tapt "Ad units"; sleep 3; shot 11-adunits
tapt "Interstitial"; sleep 3; shot 12-adunit
tapt "Load ad"; sleep 15; shot 13-load-ad
tapt "Show ad"; sleep 4; shot 14-ad-shown
sleep 2; shot 15-ad-shown-2s
adb shell settings put global kk_testsuite 0 >/dev/null 2>&1 || true

adb logcat -d | grep -iE "KKAds|System.err|UnityAds|unityads|LevelPlay|ironSource|AdsManager" > shots-ads/ads-log.txt || true
adb logcat -d -s AndroidRuntime:E > shots-ads/crash.txt || true
wc -l shots-ads/ads-log.txt
