#!/bin/bash
# Plays a real episode from the real server in the shrunk release build, the way a new guest would.
# Spends one guest key of this one emulator. Fails unless the picture really runs.
#   scripts/play.sh <what to type> <title to open>
# Words to type are entered one by one with a pause; %s stands for a space.
set -u
query=$1; title=$2; pkg=com.zax.manifyanime; mkdir -p out
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
keytool -genkeypair -keystore t.jks -storepass android -keypass android -alias t -keyalg RSA -keysize 2048 -validity 2 -dname CN=test >/dev/null 2>&1
"$tools/apksigner" sign --ks t.jks --ks-pass pass:android --out release.apk app-release-unsigned.apk
adb install -r release.apk || exit 1
adb shell settings put global hide_error_dialogs 1
adb logcat -G 16M; adb logcat -c
began=$SECONDS; say() { echo "[$((SECONDS - began))s] $*"; }
shot() { adb exec-out screencap -p > "out/$1.png"; }
dump() { rm -f ui.xml; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; [ -s ui.xml ]; }
words() { dump && tr '>' '\n' < ui.xml | grep -oE '(text|content-desc)="[^"]+"' | sort -u | tr '\n' ' ' | cut -c1-900; echo; }
# What the media session tells headphones and the lock screen: playing only while the picture moves
state() { adb shell dumpsys media_session | grep -A12 "package=$pkg" | grep -oE 'PlaybackState \{state=[A-Z_]*\(?[0-9]+\)?, position=[0-9]+' | head -1; }
give() {
  say "$1"; shot lost; say "di layar: $(words)"
  adb logcat -d -v time | grep -E 'ExoPlayer|Response code|PlaybackException|MediaCodec.*(rror|ail)|FATAL|AndroidRuntime' | cut -c1-220 | tail -40; exit 1
}
# Waits for something on screen whose line matches, then taps its middle
tap() {
  local n at
  for n in $(seq 1 "${2:-12}"); do
    if dump; then
      at=$(tr '>' '\n' < ui.xml | grep -E "$1" | head -1 | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
      if [ -n "$at" ]; then set -- $at; adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); return 0; fi
      # A slow emulator may complain about its own launcher on top of the app
      at=$(tr '>' '\n' < ui.xml | grep 'text="Close app"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2/p')
      [ -n "$at" ] && { set -- "$1" "${2:-12}" $at; adb shell input tap $(($3 + 30)) $(($4 + 30)); }
    fi
    sleep 2
  done
  return 1
}
adb shell am start -W -n $pkg/.MainActivity | grep TotalTime
tap 'text="Jelajah"|content-desc="Jelajah"' 30 || give 'beranda tidak muncul'
# The full list first: a search typed over it must still load
for n in $(seq 1 15); do words | grep -q ' judul"' && break; sleep 1; done
tap 'class="android.widget.EditText"' || give 'kolom cari tidak ada'
# A busy emulator loses letters, so what was typed is read back
wanted=$(echo "$query" | sed 's/ //g; s/%s/ /g')
for n in 1 2 3 4; do
  sleep 1; for bit in $query; do adb shell input text "$bit"; sleep 1.5; done; sleep 2
  dump; grep -q "text=\"$wanted\"" ui.xml && break
  say "terketik salah, diulang"; tap 'content-desc="Hapus tulisan"' 2; tap 'class="android.widget.EditText"' 3
done
adb shell dumpsys input_method | grep -q 'mInputShown=true' && { adb shell input keyevent KEYCODE_BACK; sleep 1; }
shot 1-search
tap "(text|content-desc)=\"$title\"" || give "tidak ditemukan: $title"
sleep 3; shot 2-anime
tap 'text="(Mulai|Lanjut) episode[^"]*"|text="(Tonton film|Lanjut menonton)"' || give 'tombol putar tidak ada'
tap 'text="Pakai 1 kunci"' || give 'pertanyaan kunci tidak muncul'
asked=$SECONDS; steady=0
while [ $((SECONDS - asked)) -lt 100 ]; do
  now=$(state)
  case "$now" in *PLAYING*|*'state=3,'*) steady=$((steady + 1)); [ $steady = 1 ] && { say "mulai diputar setelah $((SECONDS - asked)) detik: $now"; shot 3-playing; } ;; *) steady=0 ;; esac
  [ $steady -ge 5 ] && break
  sleep 2
done
[ $steady -ge 5 ] || give "video tidak berputar dalam 100 detik: ${now:-tidak ada sesi}"
shot 4-later; say "masih berputar: $(state)"
adb logcat -d -v time | grep -E 'Response code|PlaybackException|FATAL' | cut -c1-200 | tail -12
adb shell pidof $pkg >/dev/null || give 'aplikasi berhenti'
