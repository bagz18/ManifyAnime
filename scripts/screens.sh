#!/bin/sh
# Installs the test build on the running emulator, walks through one part of the app and collects the pictures.
set -u
part=$1; pkg=com.zax.manifyanime; mkdir -p out
adb shell settings put global window_animation_scale 1
adb install -r -g app-debug.apk && adb install -r -g app-debug-androidTest.apk || exit 1
adb logcat -c
only=""; [ "$part" = member ] || only="-e class $pkg.JourneyTest"
adb shell am instrument -w -r $only -e part "$part" $pkg.test/androidx.test.runner.AndroidJUnitRunner > out/$part.txt
adb pull /sdcard/Android/data/$pkg/files/shots out/ >/dev/null 2>&1
adb logcat -d -v brief '*:E' | grep -iE "AndroidRuntime|manify|ExoPlayer" | head -150 > out/$part-errors.txt
grep -E "^OK|^FAILURES|Tests run|Error in|AssertionError|Exception:|ComposeTimeout" out/$part.txt | sort -u | head -20
grep -q "^OK (" out/$part.txt
