#!/bin/bash
P=com.kingkora.app
mkdir -p shots-tv
shot(){ adb exec-out screencap -p > shots-tv/$1.png; }
adb wait-for-device
sleep 8
adb shell input keyevent KEYCODE_WAKEUP || true
sleep 2
shot 00-tv-home-launcher
adb install -r kingkora-tv.apk
adb shell cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER > shots-tv/leanback.txt 2>&1 || true
adb shell am start -n $P/.MainActivity; sleep 30
shot 01-tv-app-home
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 2; shot 02-tv-focus-1
adb shell input keyevent KEYCODE_DPAD_RIGHT; sleep 2; shot 03-tv-focus-2
adb shell input keyevent KEYCODE_DPAD_CENTER; sleep 10; shot 04-tv-opened
adb shell input keyevent KEYCODE_BACK; sleep 3; shot 05-tv-back
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; shot 06-tv-nav-focus
adb shell input keyevent KEYCODE_DPAD_CENTER; sleep 6; shot 07-tv-tab-switch
adb shell input keyevent KEYCODE_DPAD_LEFT; sleep 2; shot 08-tv-dpad-left
adb shell wm size > shots-tv/wm-size.txt 2>&1
adb shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp' > shots-tv/focus.txt 2>&1 || true
adb logcat -d -s AndroidRuntime:E > shots-tv/crash.txt
adb logcat -d | grep -i "ANR in" > shots-tv/anr.txt || true
