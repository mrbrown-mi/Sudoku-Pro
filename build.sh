#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk}"; export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-$HOME/workspace/tools/android-sdk}"; BT="$SDK/build-tools/36.0.0"; ANDROID_JAR="$SDK/platforms/android-36/android.jar"
OUT_DIR="${OUT_DIR:-$HOME/workspace/goals/sudoku-pro-game/files}"; [ -d "$(dirname "$OUT_DIR")" ] || OUT_DIR="."; mkdir -p "$OUT_DIR"
rm -rf build/gen build/classes build/dex build/compiled.zip build/unsigned.apk build/aligned.apk
mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/compiled.zip
"$BT/aapt2" link -o build/unsigned.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml --java build/gen -A assets --min-sdk-version 26 --target-sdk-version 36 --version-code 1 --version-name 1.0.0 build/compiled.zip
find src build/gen -name '*.java' > build/sources.txt
javac -encoding UTF-8 -source 8 -target 8 -classpath "$ANDROID_JAR" -d build/classes @build/sources.txt
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output build/dex $(find build/classes -name '*.class')
cd build/dex && zip -q ../unsigned.apk classes.dex && cd ../..
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f private/release.keystore ]; then
  mkdir -p private && chmod 700 private
  if [ ! -f private/keystore-password.txt ]; then
    python3 -c "import secrets,string; print(''.join(secrets.choice(string.ascii_letters+string.digits) for _ in range(24)))" > private/keystore-password.txt
    chmod 600 private/keystore-password.txt
  fi
  keytool -genkeypair -keystore private/release.keystore -alias sudokupro -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$(cat private/keystore-password.txt)" -keypass "$(cat private/keystore-password.txt)" \
    -dname "CN=Sudoku Pro, O=Adda, C=BD" >/dev/null 2>&1
  chmod 600 private/release.keystore
fi
"$BT/apksigner" sign --ks private/release.keystore --ks-key-alias sudokupro --ks-pass "file:private/keystore-password.txt" --out "$OUT_DIR/SudokuPro.apk" build/aligned.apk
rm -f "$OUT_DIR/SudokuPro.apk.idsig"
echo "Built: $OUT_DIR/SudokuPro.apk"
