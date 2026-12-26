#!/bin/bash
# Runs the smoke test on the emulator that is already up, and collects its pictures.
mkdir -p walk
# A slow emulator may say that its own home screen is not responding, on top of the app.
adb shell settings put global hide_error_dialogs 1
adb logcat -c
adb logcat > walk/logcat.txt &

# The same app signed with another key, for the update at the end of the test.
.github/sign-with-test-key.sh app/build/outputs/apk/preview/app-preview.apk update.apk || exit 1
adb push update.apk /data/local/tmp/update.apk

fetch_pictures() {
  adb shell ls /data/local/tmp/ 2> /dev/null | tr -d '\r' | grep '^easywalk-' | while read -r f; do
    [ "$1" = again ] || [ ! -e "walk/$f" ] || continue
    adb pull "/data/local/tmp/$f" walk/ > /dev/null < /dev/null
  done
  # The picture that was made for sending. Only the app itself can read it, or root.
  adb exec-out "su 0 sh -c 'cat /data/data/io.github.hofheinz.easywalk.preview/cache/share/*.jpg 2> /dev/null'" > walk/sent.tmp < /dev/null
  if [ "$(tail -c 2 walk/sent.tmp | xxd -p)" = ffd9 ]; then mv walk/sent.tmp "walk/sent-$(md5sum < walk/sent.tmp | cut -c1-6).jpg"; else rm -f walk/sent.tmp; fi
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
  echo "::group::System crashes"
  timeout 20 adb logcat -d -b crash | tail -80 | cut -c1-300
  echo "::endgroup::"
  # Everything of the last minutes: base64 -d | gunzip
  echo "::group::logcat"
  tail -20000 walk/logcat.txt | gzip -9 | base64 -w 0
  echo
  echo "::endgroup::"
fi

# Small copies in the log, for whoever cannot download the pictures: base64 -d turns one back into a JPEG.
if command -v convert > /dev/null; then
  for f in walk/*.png walk/sent-*.jpg; do
    [ -e "$f" ] || continue
    echo "::group::$f"
    convert "$f" -resize 540x -quality 70 jpg:- | base64 -w 0
    echo
    echo "::endgroup::"
  done
fi
exit $status
