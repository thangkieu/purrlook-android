#!/usr/bin/env bash
# On an emulator: an app signed with the old key updates to the new key, keeps its data, and refuses the old key after.
set -euo pipefail
app=com.thangkieu.purrlook
installed() { adb shell dumpsys package $app | grep -m1 firstInstallTime | tr -d '\r '; }
opens() {
  adb logcat -c
  adb shell am start -W -n $app/.MainActivity
  sleep 8
  if adb logcat -d | grep -A 30 "FATAL EXCEPTION"; then echo "$1 crashed"; exit 1; fi
  adb shell pidof $app || { echo "$1 did not stay open"; exit 1; }
}

adb install purrlook-old-key.apk
opens "The old app"
adb shell "run-as $app sh -c 'echo kept > files/key-update-test'"
first=$(installed)

adb install -r purrlook-test.apk
opens "The test build"
[ "$(adb shell run-as $app cat files/key-update-test | tr -d '\r')" = kept ] || { echo "The update lost data"; exit 1; }

adb install -r purrlook-release.apk
opens "The release build"
[ "$(installed)" = "$first" ] || { echo "The app was reinstalled, not updated"; exit 1; }

if adb install -r purrlook-old-key.apk; then echo "The old key can still update the app"; exit 1; fi
echo "The key update works"
