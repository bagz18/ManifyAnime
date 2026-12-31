#!/data/data/com.termux/files/usr/bin/sh
set -eu
cd "$(dirname "$0")"
. ./env.sh
jarfile=$PWD/tools/android.jar
mkdir -p output signing
chmod 700 signing
tmp=$(mktemp -d "$PWD/tools/apk-XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes"
K=$U/opt/kotlin
export K
java -XX:TieredStopAtLevel=1 -Xmx460m -XX:ActiveProcessorCount=2 -Dkotlin.home="$K" -cp "$K/lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -language-version 2.2 -api-version 2.2 -Xmetadata-version=2.2.0 -jvm-target 1.8 -no-reflect -no-stdlib -classpath "$jarfile:$PWD/tools/kotlin-stdlib-2.2.21.jar" -d "$tmp/classes" app/src/*.kt app/src/*.java
javac -encoding UTF-8 --release 8 -classpath "$jarfile:$PWD/tools/kotlin-stdlib-2.2.21.jar:$tmp/classes" -d "$tmp/classes" app/src/*.java
jar cf "$tmp/classes.jar" -C "$tmp/classes" .
cp "$tmp/classes.jar" tools/current-classes.jar
java -XX:TieredStopAtLevel=1 -XX:ActiveProcessorCount=2 -Xmx430m -cp "$U/share/java/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib "$jarfile" --output "$tmp" "$tmp/classes.jar" "$PWD/tools/kotlin-stdlib-2.2.21.jar" "$K/lib/annotations-13.0.jar"
aapt package -f -M app/AndroidManifest.xml -S app/res -A app/assets -I "$jarfile" -F "$tmp/unsigned.apk"
(cd "$tmp"; aapt add unsigned.apk classes.dex)
zipalign -f 4 "$tmp/unsigned.apk" "$tmp/aligned.apk"
umask 077
if [ ! -f signing/manify.p12 ]; then
 test ! -e signing/pass
 node -e 'process.stdout.write(require("crypto").randomBytes(32).toString("hex")+"\n")' >signing/pass
 keytool -genkeypair -storetype PKCS12 -keystore signing/manify.p12 -storepass:file signing/pass -keypass:file signing/pass -alias manify -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Manify Anime Android"
fi
apk="$PWD/output/Manify-Anime.apk"
sign(){ java -jar "$U/share/java/apksigner.jar" "$@"; }
sign sign --ks signing/manify.p12 --ks-pass file:signing/pass --v4-signing-enabled false --out "$tmp/signed.apk" "$tmp/aligned.apk"
sign verify --verbose --print-certs "$tmp/signed.apk" > "$tmp/signature.txt"
zipalign -c 4 "$tmp/signed.apk"
aapt dump badging "$tmp/signed.apk" > "$tmp/manifest.txt"
mv "$tmp/signed.apk" "$apk"
cp "$tmp/signature.txt" "$tmp/manifest.txt" output/
sha256sum "$apk"
