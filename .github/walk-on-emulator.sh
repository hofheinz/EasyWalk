#!/bin/sh
# Runs the smoke test on the emulator that is already up, and collects its pictures.
mkdir -p walk
adb logcat -c
status=0
./gradlew :app:connectedPreviewAndroidTest -PtestBuildType=preview || status=$?
adb logcat -d > walk/logcat.txt
adb shell 'ls /sdcard/Download/' | tr -d '\r' | grep '^easywalk-' | while read -r f; do adb pull "/sdcard/Download/$f" walk/; done
exit $status
