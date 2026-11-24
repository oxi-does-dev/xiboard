#!/usr/bin/env bash
# JVM-проверки xiboard: раскладки, словарь, автозамена. Телефон не нужен.
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -d build-local/classes ]; then
  echo "сначала собери APK: bash build-termux.sh" >&2
  exit 1
fi

OUT=build-local/test-classes
rm -rf "$OUT"
mkdir -p "$OUT"

javac -encoding UTF-8 -cp build-local/classes -d "$OUT" \
    test/ru/oxi/xiboard/T.java
java -cp "build-local/classes:$OUT" ru.oxi.xiboard.T
