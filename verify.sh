#!/data/data/com.termux/files/usr/bin/sh
set -eu
cd "$(dirname "$0")"
. ./env.sh
apk=output/Manify-Anime.apk
unzip -tq "$apk"
zipalign -c 4 "$apk"
java -jar "$U/share/java/apksigner.jar" verify --verbose --print-certs "$apk" >output/signature.txt
aapt dump badging "$apk" >output/manifest.txt
grep -F "package: name='com.zax.manifyanime'" output/manifest.txt
grep -F "application-label:'Manify Anime'" output/manifest.txt
grep -F "launchable-activity: name='com.zax.manifyanime.MainActivity'" output/manifest.txt
test "$(grep -c '^uses-permission:' output/manifest.txt)" -eq 1
grep -F "uses-permission: name='android.permission.INTERNET'" output/manifest.txt
grep -E 'v[23] scheme .*: true' output/signature.txt
for file in app/assets/*; do
  unzip -p "$apk" "assets/${file##*/}" | cmp "$file" -
done
(cd output; sha256sum Manify-Anime.apk >SHA256SUMS; sha256sum -c SHA256SUMS)
grep -q "versionCode='2' versionName='0.2.0'" output/manifest.txt
if [ -r versions/0.1.0/output/signature.txt ]; then
 old=$(grep 'certificate SHA-256 digest' versions/0.1.0/output/signature.txt | head -1)
 test -n "$old" && grep -Fq "$old" output/signature.txt || exit 1
 echo "Signer matches 0.1.0"
fi
unzip -p "$apk" classes.dex | node -e 'const b=require("fs").readFileSync(0);for(const k of ["MainActivity","Bridge","Player","CommunityKt","BrowseKt","LibraryKt","Layout"])if(!b.includes("Lcom/zax/manifyanime/"+k+";"))throw Error(k);console.log("Native classes present")'
