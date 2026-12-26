#!/bin/sh
# Runs the smoke test on the emulator that is already up, and collects its pictures.
mkdir -p walk
adb logcat -c
status=0
./gradlew :smoketest:connectedPreviewAndroidTest || status=$?
adb logcat -d > walk/logcat.txt
adb shell 'ls /sdcard/Download/' | tr -d '\r' | grep '^easywalk-' | while read -r f; do adb pull "/sdcard/Download/$f" walk/; done

# Small copies in the log, for whoever cannot download the pictures: base64 -d turns one back into a JPEG.
if command -v convert > /dev/null; then
  for f in walk/*.png; do
    echo "::group::$f"
    convert "$f" -resize 540x -quality 70 jpg:- | base64 -w 0
    echo
    echo "::endgroup::"
  done
fi
exit $status
