#!/usr/bin/env bash
# Сборка xiboard.apk в Termux: aapt2 -> javac -> d8 -> zipalign -> apksigner.
set -euo pipefail
cd "$(dirname "$0")"

OUT="$PWD/build-local"
# Пути можно переопределить env для обычной сборки на десктопе
# (SDK из Android Studio / build-tools), Termux-дефолты не меняются.
PLATFORM="${XB_PLATFORM_JAR:-$HOME/android-sdk/platforms/android-34/android.jar}"
D8JAR="${XB_D8_JAR:-$HOME/android-sdk/tools/r8-9.5.32.jar}"
D8BIN="${XB_D8_BIN:-}"
AAPT2="${XB_AAPT2:-aapt2}"
ZIPALIGN="${XB_ZIPALIGN:-zipalign}"
APKSIGNER="${XB_APKSIGNER:-apksigner}"
KS="${XB_KEYSTORE:-$PWD/.keys/xiboard.jks}"
KSP="${XB_KEYSTORE_PASS:-$PWD/.keys/password.txt}"
VOSK_JAR="$PWD/libs/vosk/classes.jar"
JNA_JAR="$PWD/libs/jna/classes.jar"

for f in "$PLATFORM" "$KS" "$KSP" "$VOSK_JAR" "$JNA_JAR"; do
  [ -e "$f" ] || { echo "нет $f" >&2; exit 1; }
done
if [ -z "$D8BIN" ] && [ ! -e "$D8JAR" ]; then
  echo "нет ни XB_D8_BIN, ни $D8JAR" >&2; exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT/res" "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "== aapt2 compile"
"$AAPT2" compile --dir res -o "$OUT/res/compiled.zip"

echo "== aapt2 link"
"$AAPT2" link \
    -o "$OUT/unsigned.apk" \
    -I "$PLATFORM" \
    --manifest AndroidManifest.xml \
    -A "$PWD/assets" \
    --java "$OUT/gen" \
    --min-sdk-version 26 \
    --target-sdk-version 34 \
    --auto-add-overlay \
    "$OUT/res/compiled.zip"

echo "== javac"
find src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
if ! javac --release 11 -encoding UTF-8 \
        -classpath "$PLATFORM:$VOSK_JAR:$JNA_JAR" \
        -d "$OUT/classes" \
        @"$OUT/sources.txt" > "$OUT/javac.log" 2>&1; then
  grep -v "^Note:" "$OUT/javac.log" >&2 || cat "$OUT/javac.log" >&2
  echo "javac failed" >&2
  exit 1
fi
grep -v "^Note:" "$OUT/javac.log" || true

echo "== d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
printf '%s\n' "$VOSK_JAR" "$JNA_JAR" >> "$OUT/classes.txt"
if [ -n "$D8BIN" ]; then
  "$D8BIN" --release --min-api 26 --lib "$PLATFORM" --output "$OUT/dex" \
      $(cat "$OUT/classes.txt")
else
  java -cp "$D8JAR" com.android.tools.r8.D8 --release --min-api 26 \
      --lib "$PLATFORM" --output "$OUT/dex" @"$OUT/classes.txt"
fi

echo "== native libs (Vosk + JNA)"
mkdir -p "$OUT/native/lib/arm64-v8a"
cp "$PWD/libs/vosk/jni/arm64-v8a/libvosk.so" "$OUT/native/lib/arm64-v8a/"
cp "$PWD/libs/jna/jni/arm64-v8a/libjnidispatch.so" "$OUT/native/lib/arm64-v8a/"
(cd "$OUT/native" && zip -q -9 "$OUT/unsigned.apk" \
    lib/arm64-v8a/libvosk.so lib/arm64-v8a/libjnidispatch.so)

echo "== package dex"
DEXES=()
while IFS= read -r dex; do DEXES+=("$dex"); done < <(find "$OUT/dex" -name '*.dex' | sort)
python3 tools/recompress.py "$OUT/unsigned.apk" "$OUT/withdex.apk" "${DEXES[@]}"

echo "== zipalign"
"$ZIPALIGN" -f -p 4 "$OUT/withdex.apk" "$OUT/aligned.apk"

echo "== apksigner"
PASS="$(cat "$KSP")"
"$APKSIGNER" sign \
    --ks "$KS" --ks-pass "pass:$PASS" --key-pass "pass:$PASS" \
    --ks-key-alias sch --min-sdk-version 26 \
    --out "$OUT/xiboard.apk" "$OUT/aligned.apk"

"$APKSIGNER" verify "$OUT/xiboard.apk" && echo "подпись ok"
echo
ls -lh "$OUT/xiboard.apk"
