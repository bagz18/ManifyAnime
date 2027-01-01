#!/bin/sh
# Opens the shrunk release build against the real server, looks around as a guest and checks that it stays alive.
# It only reads public pages: no login, no messages, no guest key is spent.
set -u
pkg=com.zax.manifyanime; mkdir -p out; bad=0
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
keytool -genkeypair -keystore t.jks -storepass android -keypass android -alias t -keyalg RSA -keysize 2048 -validity 2 -dname CN=test >/dev/null 2>&1
"$tools/apksigner" sign --ks t.jks --ks-pass pass:android --out release.apk app-release-unsigned.apk
adb install -r release.apk || exit 1
# A slow emulator may announce that its own launcher hangs; that must not cover the app
adb shell settings put global hide_error_dialogs 1
adb logcat -c

look() { sleep "${2:-3}"; adb exec-out screencap -p > "out/release-$1.png"; }
# Finds a word or label on screen and taps its middle
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  at=$(tr '>' '\n' < ui.xml | grep -E "(text|content-desc)=\"$1\"" | head -1 | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
  [ -n "$at" ] || { echo "not on screen: $1"; bad=1; return; }
  set -- $at; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}
# Closes the emulator's own complaint about its launcher, if a slow start brought one up
settle() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; if adb shell grep -q "responding" /sdcard/ui.xml; then tap 'Close app'; sleep 2; fi; }
sleep 20; settle
adb shell am start -W -n $pkg/.MainActivity | grep -E 'Status|TotalTime'
# Second cold start, photographed while the splash screen shows
adb shell am force-stop $pkg; sleep 2; adb shell "am start -n $pkg/.MainActivity >/dev/null; sleep 0.9; screencap -p /sdcard/splash.png"; adb pull /sdcard/splash.png out/release-0splash.png >/dev/null 2>&1
# The page must fill itself from the real server, even if the network is slow to come up
for i in 1 2 3 4 5 6 7 8 9 10; do sleep 5; settle; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell grep -c 'Baru rilis' /sdcard/ui.xml | grep -q '^0' || break; done
adb shell grep -q 'Baru rilis' /sdcard/ui.xml || { echo 'the home screen never loaded'; bad=1; }
look 1home 5
tap Jadwal; look 2schedule 5
tap Jelajah; look 3search 5
tap Profil; look 4profile 4
tap Pengaturan; look 4settings 3
tap Koleksi; look 5library 2
tap Beranda; sleep 2; tap Acak; look 6random 6
adb shell pidof $pkg >/dev/null || { echo 'the app is no longer running'; bad=1; }
# The icon among other apps
adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell input swipe 540 2000 540 500 250; look 7icon 3
adb logcat -d -v brief '*:E' | grep -E 'AndroidRuntime|manify' | head -80 > out/release-errors.txt
grep -q 'FATAL EXCEPTION' out/release-errors.txt && { cat out/release-errors.txt; bad=1; }
exit $bad
