#!/bin/bash
# Installs a version with the public key and updates it to one with a private key. Everything that was stored must stay.
# Android 8 keeps using the public key. From Android 9 on, the public key must not be accepted any more afterwards.
set -euo pipefail
app=io.github.hofheinz.easywalk.preview
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
old=app/build/outputs/apk/preview/app-preview.apk
.github/sign-with-test-key.sh $old update.apk

stored() {
  adb shell am force-stop $app
  adb shell "su 0 sh -c 'cd /data/data/$app && md5sum databases/* files/kept'" | tr -d '\r' | sort
}
installed() { adb shell dumpsys package $app | tr -d '\r' | grep firstInstallTime | head -1; }
start() {
  adb shell am start -W -n "$(adb shell cmd package resolve-activity --brief $app | tr -d '\r' | tail -1)" > /dev/null
  sleep 8
  adb shell pidof $app > /dev/null || { echo "The app does not run"; adb logcat -d | grep -A20 AndroidRuntime | tail -40; exit 1; }
}

adb install $old
start
adb shell "su 0 sh -c 'mkdir -p /data/data/$app/files; echo walk > /data/data/$app/files/kept'"
before="$(stored) $(installed)"
echo "$before"
case "$before" in *easywalk*|*walks*|*.db*) ;; *) echo "There is no database to compare"; exit 1 ;; esac
adb install -r update.apk
after="$(stored) $(installed)"
[ "$before" = "$after" ] || { echo "Changed by the update: $after"; exit 1; }
start
echo "Android API $api: updated, and everything stored is still there."

if adb install -r $old; then
  [ "$api" -lt 28 ] || { echo "The public key can still update the app"; exit 1; }
else
  [ "$api" -ge 28 ] || { echo "Android 8 must accept the next version"; exit 1; }
  echo "The public key cannot update the app any more, as it should be."
fi
