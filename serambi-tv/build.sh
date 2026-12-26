#!/bin/bash
# Merakit Serambi TV menjadi build/serambi-tv.apk memakai alat Android yang sudah ada di Mac.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-34/android.jar"
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
OUT="$PWD/build"
mkdir -p "$OUT"
rm -rf "$OUT/classes" "$OUT/gen" "$OUT/dex"
mkdir -p "$OUT/classes" "$OUT/gen" "$OUT/dex"
"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java "$OUT/gen" -o "$OUT/raw.apk" "$OUT/res.zip"
find src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -Xlint:-options -source 17 -target 17 -classpath "$JAR" -d "$OUT/classes" $(sed 's/.*/"&"/' "$OUT/sources.txt" | tr '\n' ' ' | tr -d '"')
find "$OUT/classes" -name '*.class' -print0 | xargs -0 "$BT/d8" --release --min-api 28 --lib "$JAR" --output "$OUT/dex"
(cd "$OUT/dex" && zip -q "$OUT/raw.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/raw.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "$OUT/serambi-tv.apk" "$OUT/aligned.apk"
ls -lh "$OUT/serambi-tv.apk"
