#!/bin/bash
# Runs the smoke test on the emulator that is already up, and collects its pictures.
mkdir -p walk
# A slow emulator may say that its own home screen is not responding, on top of the app.
adb shell settings put global hide_error_dialogs 1
adb logcat -c
adb logcat > walk/logcat.txt &

fetch_pictures() {
  adb shell ls /data/local/tmp/ 2> /dev/null | tr -d '\r' | grep '^easywalk-' | while read -r f; do
    [ "$1" = again ] || [ ! -e "walk/$f" ] || continue
    adb pull "/data/local/tmp/$f" walk/ > /dev/null < /dev/null
  done
}
# Also while the test runs, so that they survive if the emulator crashes.
(while sleep 4; do fetch_pictures; done) &
fetcher=$!

status=0
./gradlew :smoketest:connectedPreviewAndroidTest || status=$?
kill $fetcher
timeout 60 bash -c "$(declare -f fetch_pictures); fetch_pictures again"

if [ $status != 0 ]; then
  echo "::group::Failure"
  find smoketest/build/outputs/androidTest-results -name '*.xml' -exec head -c 6000 {} +
  echo
  grep -E 'E AndroidRuntime' walk/logcat.txt | head -80 | cut -c1-300
  grep -E 'AndroidRuntime|FATAL|SIG[A-Z]+|libc +:|DEBUG +:|easywalk' walk/logcat.txt | grep -v 'I PackageManager' | tail -150 | cut -c1-300
  echo "::endgroup::"
fi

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
