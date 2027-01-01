#!/bin/sh
# Installs the test build on the running emulator, walks through one part of the app and collects the pictures.
set -u
part=$1; pkg=com.zax.manifyanime; mkdir -p out
adb install -r -g app-debug.apk && adb install -r -g app-debug-androidTest.apk || exit 1
# A slow emulator may announce that its own launcher hangs; that must not cover the app
adb shell settings put global hide_error_dialogs 1
adb logcat -c
case $part in member) only="";; party) only="-e class $pkg.JourneyTest#party,$pkg.JourneyTest#hosting,$pkg.JourneyTest#offline";; *) only="-e class $pkg.JourneyTest#$part";; esac
adb shell am instrument -w -r $only -e part "$part" $pkg.test/androidx.test.runner.AndroidJUnitRunner > out/$part.txt
# The debug build may read its own folder, which works the same on every Android version
adb exec-out run-as $pkg tar cf - -C files shots | tar xf - -C out
adb logcat -d -v brief '*:E' | grep -iE "AndroidRuntime|manify|ExoPlayer" | head -150 > out/$part-errors.txt
grep -E "^OK|^FAILURES|Tests run|Error in|AssertionError|Exception:" out/$part.txt | sort -u | head -20
grep -q "^OK (" out/$part.txt
