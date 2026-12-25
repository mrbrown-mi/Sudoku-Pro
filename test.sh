#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="$HOME/workspace/tools/jdk"; export PATH="$JAVA_HOME/bin:$PATH"
SDK="$HOME/workspace/tools/android-sdk"; ANDROID_JAR="$SDK/platforms/android-36/android.jar"
mkdir -p build/test-classes
javac -encoding UTF-8 -classpath "$ANDROID_JAR" -d build/test-classes src/com/sudoku/pro/SudokuEngine.java src/com/sudoku/pro/SoundFx.java test/com/sudoku/pro/EngineTest.java
java -cp build/test-classes com.sudoku.pro.EngineTest
