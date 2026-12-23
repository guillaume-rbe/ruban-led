#!/usr/bin/env bash
# Vérifications sans appareil (Java simple), lancées par build.sh.
set -euo pipefail
cd "$(dirname "$0")/.."
JDK="${JAVA_HOME:?JAVA_HOME}"
OUT=build/tests
rm -rf "$OUT" && mkdir -p "$OUT"
"$JDK/bin/javac" -Xlint:-options -source 8 -target 8 -encoding UTF-8 -d "$OUT" \
    src/app/rubanled/Zengge.java src/app/rubanled/StripPicture.java tests/StripPictureTest.java
"$JDK/bin/java" -cp "$OUT" app.rubanled.StripPictureTest
