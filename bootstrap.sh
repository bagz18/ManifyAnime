#!/data/data/com.termux/files/usr/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p tools
cd tools
if [ ! -f android.jar ]; then
  curl -fSL --retry 2 https://dl.google.com/android/repository/platform-35_r02.zip -o platform.zip
  echo '0988cacad01b38a18a47bac14a0695f246bc76c1b06c0eeb8eb0dc825ab0c8e0  platform.zip' | sha256sum -c -
  unzip -jo platform.zip '*/android.jar'
fi
if [ ! -x "extracted$PREFIX/lib/jvm/java-17-openjdk/bin/javac" ]; then
  apt download aapt openjdk-17 libpng libzopfli fmt libandroid-shmem libandroid-spawn libjpeg-turbo littlecms apksigner d8
  for pkg in ./*.deb; do dpkg-deb -x "$pkg" extracted; done
fi
if [ ! -f "extracted$PREFIX/opt/kotlin/lib/kotlin-compiler.jar" ]; then
 apt download kotlin
 dpkg-deb -x kotlin_*.deb extracted
fi
if [ ! -f kotlin-stdlib-2.2.21.jar ]; then
 curl -fSL --retry 2 https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.2.21/kotlin-stdlib-2.2.21.jar -o kotlin-stdlib-2.2.21.jar
fi
echo "6558a3d233da56a20934b32159f9db5f86ed5816ef098f78a2c223dc6abb79dd  kotlin-stdlib-2.2.21.jar" | sha256sum -c -
cd ..
. ./env.sh
javac -version
aapt version
java -cp "$U/share/java/d8.jar" com.android.tools.r8.D8 --version
java -jar "$U/share/java/apksigner.jar" version
