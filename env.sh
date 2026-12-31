U=$PWD/tools/extracted$PREFIX
export JAVA_HOME=$U/lib/jvm/java-17-openjdk
export PATH=$JAVA_HOME/bin:$U/bin:$PATH LD_LIBRARY_PATH=$U/lib:$PREFIX/lib
