#!/data/data/com.termux/files/usr/bin/sh
set -eu
cd "$(dirname "$0")/.."
. ./env.sh
cp="tools/current-classes.jar:tools/kotlin-stdlib-2.2.21.jar"
javac -classpath "$cp" -d tools tests/Checks.java
java -classpath "$cp:tools" Checks
