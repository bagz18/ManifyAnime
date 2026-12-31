#!/data/data/com.termux/files/usr/bin/bash
# Turns the unsigned build from GitHub Actions into an installable update.
# Runs on the phone that holds the release key; the key is read locally and never sent anywhere.
#   scripts/release.sh [commit]
set -euo pipefail
repo=bagz18/ManifyAnime
here=$(cd "$(dirname "$0")/.." && pwd)
home=${MANIFY_HOME:-$HOME/ManifyAnime}
sha=$(git -C "$here" rev-parse "${1:-HEAD}")
work=$(mktemp -d "${TMPDIR:-$PREFIX/tmp}/manify-XXXXXX"); trap 'rm -rf "$work"' EXIT

run=$(gh run list -R $repo -w Android -L 30 --json databaseId,headSha,conclusion --jq ".[] | select(.headSha==\"$sha\" and .conclusion==\"success\") | .databaseId" | head -1)
[ -n "$run" ] || { echo "Belum ada build yang lulus untuk $sha"; exit 1; }
gh run download "$run" -R $repo -n release-unsigned -D "$work"
apk=$(find "$work" -name '*.apk' | head -1)

cd "$home"
[ -s signing/manify.p12 ] && [ -s signing/pass ] || { echo 'Kunci rilis tidak ditemukan di signing/'; exit 1; }
. ./env.sh
signer() { java -jar "$U/share/java/apksigner.jar" "$@"; }
signer sign --ks signing/manify.p12 --ks-pass file:signing/pass --v4-signing-enabled false --out "$work/signed.apk" "$apk"
signer verify --verbose --print-certs "$work/signed.apk" > "$work/signature.txt"
aapt dump badging "$work/signed.apk" > "$work/manifest.txt"

# An update installs over the old app only with the same package, the same certificate and a higher version code.
digest() { grep -m1 'certificate SHA-256 digest' "$1" | awk '{print $NF}'; }
code() { sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" "$1" | head -1; }
name=$(sed -n "s/.*versionName='\([^']*\)'.*/\1/p" "$work/manifest.txt" | head -1)
grep -q "package: name='com.zax.manifyanime'" "$work/manifest.txt"
grep -qE 'v2 scheme .*: true' "$work/signature.txt"
last=$(ls -d versions/*/output/signature.txt | sort -V | tail -1)
[ "$(digest "$work/signature.txt")" = "$(digest "$last")" ] || { echo 'Sertifikat berbeda dari versi sebelumnya'; exit 1; }
[ "$(code "$work/manifest.txt")" -gt "$(code "$(dirname "$last")/manifest.txt")" ] || { echo 'versionCode harus lebih tinggi dari versi sebelumnya'; exit 1; }

out="output/Manify-Anime-$name.apk"
cp "$work/signed.apk" "$out"; cp "$work/signature.txt" "$work/manifest.txt" output/
echo "Commit $sha, build $run"; ls -l "$out" | awk '{print $5" byte"}'; sha256sum "$out"
echo "Sertifikat sama dengan $(basename "$(dirname "$(dirname "$last")")")"
