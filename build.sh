#!/bin/sh
# Builds Lock In without Gradle: just the Android SDK build tools and a JDK.
#
#   ./build.sh            debug build, signed with your debug key  -> build/lockin.apk
#   ./build.sh release    release build, needs LOCKIN_KEYSTORE and LOCKIN_KEYSTORE_PASS
#
# Needs ANDROID_HOME (or ~/Android/Sdk) with platforms;android-35 and build-tools 35+.
set -e
cd "$(dirname "$0")"

VERSION_CODE=4
VERSION_NAME=1.0.3
MIN_SDK=26
TARGET_SDK=35

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
JAR="$SDK/platforms/android-$TARGET_SDK/android.jar"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
[ -f "$JAR" ] || { echo "Missing $JAR. Install it: sdkmanager 'platforms;android-$TARGET_SDK'"; exit 1; }

MODE="${1:-debug}"
OUT=build
rm -rf "$OUT/obj" "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT"/*.apk
mkdir -p "$OUT/obj" "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "1/5 resources"
"$BT/aapt2" compile --dir app/res -o "$OUT/obj/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$JAR" \
  --manifest app/AndroidManifest.xml --java "$OUT/gen" \
  --min-sdk-version $MIN_SDK --target-sdk-version $TARGET_SDK \
  --version-code $VERSION_CODE --version-name $VERSION_NAME \
  "$OUT/obj/res.zip"

echo "2/5 java"
find app/src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -nowarn -Xlint:-options --release 11 -encoding UTF-8 -classpath "$JAR" -d "$OUT/classes" @"$OUT/sources.txt" 2>&1 \
  | grep -v "^Note:" || true
[ -f "$OUT/classes/com/isaacishimwe/lockin/MainActivity.class" ] || { echo "Java compile failed"; exit 1; }

echo "3/5 dex"
D8_MODE=--debug
[ "$MODE" = release ] && D8_MODE=--release
"$BT/d8" $D8_MODE --min-api $MIN_SDK --lib "$JAR" --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

echo "4/5 package"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -j ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "5/5 sign"
if [ "$MODE" = release ]; then
  [ -n "$LOCKIN_KEYSTORE" ] && [ -n "$LOCKIN_KEYSTORE_PASS" ] || { echo "Set LOCKIN_KEYSTORE and LOCKIN_KEYSTORE_PASS"; exit 1; }
  "$BT/apksigner" sign --ks "$LOCKIN_KEYSTORE" --ks-pass env:LOCKIN_KEYSTORE_PASS --out "$OUT/lockin.apk" "$OUT/aligned.apk"
else
  KS="$HOME/.android/debug.keystore"
  if [ ! -f "$KS" ]; then
    mkdir -p "$HOME/.android"
    keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias androiddebugkey \
      -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10000 >/dev/null
  fi
  "$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --out "$OUT/lockin.apk" "$OUT/aligned.apk"
fi
rm -f "$OUT/unsigned.apk" "$OUT/aligned.apk" "$OUT/base.apk" "$OUT"/*.idsig
"$BT/apksigner" verify "$OUT/lockin.apk"
echo "Built $OUT/lockin.apk ($(du -k "$OUT/lockin.apk" | cut -f1) KB)"
