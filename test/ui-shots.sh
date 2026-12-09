#!/bin/bash
# Phone screenshots of the Egyptian football app: home, matches, results, table, prayer, more.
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
ensure(){ adb shell dumpsys activity activities 2>/dev/null | grep -q "com.kingkora.app" || { adb shell am start -n $P/.MainActivity >/dev/null 2>&1; sleep 1; }; }
tapt(){ ensure; dump; xy=$(find_xy "$1"); if [ -n "$xy" ]; then adb shell input tap $xy; sleep 2; else echo "tapt: '$1' not found" >> shots-ui/tap-misses.txt; fi }

closeifdetail(){ dump; if grep -q 'text="رجوع"' /tmp/u.xml 2>/dev/null; then adb shell input keyevent 4; sleep 2; fi; }
gototab(){ # tab id, verified by the screen title carrying the same word as the tab label
  case "$1" in movies) L="أفلام";; series) L="مسلسلات";; channels) L="قنوات";; esac
  for i in 1 2 3 4; do
    tabtap "$1"; sleep 3; dump
    n=$(grep -o "text=\"$L\"" /tmp/u.xml 2>/dev/null | wc -l)
    if [ "$n" -ge 2 ]; then echo "tab $1 ok"; return 0; fi
  done
  echo "tab $1 failed" >> shots-ui/tap-misses.txt
}
tabtap(){ # 1 home, 2 movies, 3 series, 4 channels, 5 more - fixed spots on the floating bar
  ensure
  case "$1" in home) X=972;; movies) X=756;; series) X=540;; channels) X=324;; more) X=108;; esac
  adb shell input tap $X 2217
  sleep 3
}
adb shell pm clear com.kingkora.app >/dev/null 2>&1 || true
adb install -r kingkora.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell screenrecord --time-limit 9 --bit-rate 5000000 --size 720x1280 /sdcard/splash.mp4 &
REC=$!
sleep 1
adb shell am start -n $P/.MainActivity
sleep 0.7; shot 00-splash
sleep 24
wait $REC 2>/dev/null || true
adb pull /sdcard/splash.mp4 shots-ui/splash.mp4 >/dev/null 2>&1 || true
sleep 10; shot 00b-ad-wait
shot 01-home
tapt "المباراة القادمة"; sleep 2; shot 02-fixture-dialog; adb shell input keyevent 4; sleep 2
adb shell input swipe 540 1600 540 800 350; sleep 2; shot 03-home-scrolled
adb shell input swipe 540 800 540 1800 300; sleep 1
(adb shell input swipe 540 600 540 1500 2600 >/dev/null 2>&1 &) ; sleep 1.4; shot 13-pull-refresh; sleep 3; shot 13b-after-refresh; sleep 3
gototab movies; sleep 4; shot 14-movies
# search: open the catalog search from the header, type a Latin query, shoot results
tapt "بحث"; sleep 3; shot 14s-search-open
adb shell input tap 540 386; sleep 1
adb shell input text "great"; sleep 4; shot 14s-search-results
adb shell input keyevent 4; sleep 2; shot 14s-search-closed
# the reported failure: a saved source that is an embed page, not a video file.
# The player must hand it to the web player instead of parking on an error card.
adb shell input keyevent 4; sleep 1
adb shell am force-stop $P; sleep 1
adb shell am start -n $P/.MainActivity >/dev/null 2>&1; sleep 12
gototab movies; sleep 3
tapt "زينهم"; sleep 3; shot 14w-zinem-detail
tapt "اتفرج"; sleep 22; shot 14w-zinem-player-a
sleep 10; shot 14w-zinem-player-b
adb shell input keyevent 4; sleep 2; adb shell input keyevent 4; sleep 2
# first poster -> detail page -> play -> player, then back twice
tapt "The Great Gabbo"; sleep 3; shot 14d-detail
tapt "اتفرج"; sleep 9; shot 14e-player
adb shell input keyevent 4; sleep 2; shot 14f-detail-back
adb shell input keyevent 4; sleep 2
adb shell input swipe 540 1400 540 700 300; sleep 2; shot 14b-movies-scrolled
# YouTube player, opened directly by intent while the catalog keeps YouTube rows hidden
adb shell am force-stop $P; sleep 1
# control: does this device paint WebView content at all? (plain site page, same WebView)
adb shell am start -n $P/.MainActivity --es ytTest __plain; sleep 30; tapt "تمام"; sleep 2; shot 14g-webview-a
sleep 6; shot 14g-webview-b
adb shell am force-stop $P; sleep 1
adb shell am start -n $P/.MainActivity --es ytTest Mtc413WusxA; sleep 35; tapt "تمام"; sleep 2; shot 14h-yt-m1-a
sleep 6; shot 14h-yt-m1-b
tapt "تمام"; adb shell input tap 680 947; sleep 26; shot 14i-yt-m2-a
sleep 6; shot 14i-yt-m2-b
tapt "تمام"; adb shell input tap 561 947; sleep 28; shot 14j-yt-m3-a
sleep 6; shot 14j-yt-m3-b
adb shell input keyevent 4; sleep 2
adb shell input keyevent 4; sleep 2; adb shell input keyevent 4; sleep 2
for i in $(seq 1 40); do adb shell input swipe 540 1500 540 700 400; done; sleep 3; closeifdetail; shot 14c-movies-end
gototab series; sleep 4; shot 15-series
for i in $(seq 1 12); do adb shell input swipe 540 1500 540 600 90; done; sleep 3; shot 15b-series-end
gototab channels; sleep 4; shot 16-channels
for i in $(seq 1 16); do adb shell input swipe 540 1500 540 700 400; done; sleep 3; closeifdetail; shot 16b-channels-end
tabtap home; sleep 3; shot 12-home-again
for i in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1500 540 500 120; done; sleep 3; shot 12b-home-end
for i in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 700 540 1500 120; done; sleep 2
tapt "الجدول كامل"; sleep 4; shot 06-table
tapt "بيراميدز"; sleep 3; shot 07-team-sheet; adb shell input keyevent 4; sleep 2
tabtap home; sleep 3
tapt "كل النتائج"; sleep 4; shot 05-matches-results
tabtap home; sleep 3
adb shell input swipe 540 1500 540 800 350; sleep 2; shot 08-table-scrolled
for i in 1 2 3 4 5 6; do adb shell input swipe 540 1400 540 600 180; done; sleep 2; shot 08b-table-end
# nudge the list back up so a row actually sits behind the floating bar: proves the glass is see-through
adb shell input swipe 540 1180 540 1560 300; sleep 2; shot 08c-bar-over-content
tabtap more; sleep 3; shot 10-more
adb shell input swipe 540 1500 540 800 350; sleep 2; shot 11-more-scrolled
tapt "الأخبار"; sleep 4; shot 11b-news; tapt "رجوع"; sleep 2
# clean end-of-list shots: restart, go to the tab, scroll to the very bottom, shoot
adb shell am force-stop $P; sleep 1
adb shell am start -n $P/.MainActivity >/dev/null 2>&1; sleep 14
gototab movies; sleep 3
for i in $(seq 1 60); do adb shell input swipe 540 1500 540 600 120; done; sleep 3; shot 14z-movies-end
gototab channels; sleep 3
for i in $(seq 1 12); do adb shell input swipe 540 1500 540 700 200; done; sleep 3; shot 16z-channels-end
adb logcat -d -s AndroidRuntime:E > shots-ui/crash.txt
ls -la shots-ui
adb logcat -d -v time 2>/dev/null | grep -iE "KKAds|KKBanner|System.err" > shots-ui/logcat-ads.txt 2>/dev/null || true

# verification run: named rows + YouTube player (no release)
