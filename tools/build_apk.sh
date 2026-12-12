#!/usr/bin/env bash
# Builds a signed, installable APK without Gradle, using the Android SDK command line tools:
#   aapt2, javac (Java 8 bytecode), d8 or dx, zipalign, apksigner.
# Usage: tools/build_apk.sh [output.apk]
# Environment overrides: ANDROID_JAR, BUILD_TOOLS, KEYSTORE, KS_PASS
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT_APK="${1:-$ROOT/build/PulseVector.apk}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/lib/android-sdk}}"
ANDROID_JAR="${ANDROID_JAR:-$(ls -d "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1)}"
BUILD_TOOLS="${BUILD_TOOLS:-$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)}"
AAPT2="$BUILD_TOOLS/aapt2"
ZIPALIGN="$(command -v zipalign || echo "$BUILD_TOOLS/zipalign")"
APKSIGNER="$(command -v apksigner || echo "$BUILD_TOOLS/apksigner")"
B="$ROOT/build/apk"
rm -rf "$B"
mkdir -p "$B/res" "$B/classes" "$B/dex" "$(dirname "$OUT_APK")"
echo "android.jar: $ANDROID_JAR"
echo "build-tools: $BUILD_TOOLS"

# 1. resources (Gradle supplies the package name from build.gradle's namespace; inject it here)
sed 's#<manifest xmlns:android="http://schemas.android.com/apk/res/android"#<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.pulsevector"#' \
    "$ROOT/app/src/main/AndroidManifest.xml" > "$B/AndroidManifest.xml"
"$AAPT2" compile --dir "$ROOT/app/src/main/res" -o "$B/res/compiled.zip"
"$AAPT2" link -o "$B/base.apk" -I "$ANDROID_JAR" \
    --manifest "$B/AndroidManifest.xml" \
    -A "$ROOT/app/src/main/assets" \
    --min-sdk-version 21 --target-sdk-version 34 \
    --version-code 1 --version-name 1.0 \
    -0 png -0 txt -0 pvl \
    "$B/res/compiled.zip"

# 2. java -> class files (Java 8 bytecode, no Java 8 library APIs are used)
find "$ROOT/app/src/main/java" -name '*.java' > "$B/sources.txt"
env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS javac -nowarn -encoding UTF-8 -source 8 -target 8 \
    -bootclasspath "$ANDROID_JAR" -classpath "$ANDROID_JAR" -Xlint:-options \
    -d "$B/classes" @"$B/sources.txt"

# 3. class files -> classes.dex (d8 if present, else dx / dalvik-exchange)
if [ -x "$BUILD_TOOLS/d8" ]; then
    "$BUILD_TOOLS/d8" --release --min-api 21 --lib "$ANDROID_JAR" --output "$B/dex" $(find "$B/classes" -name '*.class')
elif command -v dalvik-exchange >/dev/null; then
    dalvik-exchange --dex --output="$B/dex/classes.dex" "$B/classes"
else
    "$BUILD_TOOLS/dx" --dex --output="$B/dex/classes.dex" "$B/classes"
fi

# 4. package, align, sign
cp "$B/base.apk" "$B/unaligned.apk"
(cd "$B/dex" && zip -q -X "$B/unaligned.apk" classes.dex)
"$ZIPALIGN" -p -f 4 "$B/unaligned.apk" "$B/aligned.apk"
KEYSTORE="${KEYSTORE:-$ROOT/build/debug.keystore}"
KS_PASS="${KS_PASS:-pulsevector}"
if [ ! -f "$KEYSTORE" ]; then
    env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" \
        -alias pulsevector -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Pulse Vector, O=Pulse Vector" >/dev/null 2>&1
fi
env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS "$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
    --min-sdk-version 21 --out "$OUT_APK" "$B/aligned.apk"
env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS "$APKSIGNER" verify "$OUT_APK"
echo "APK: $OUT_APK ($(du -h "$OUT_APK" | cut -f1))"
