#!/usr/bin/env bash
# Builds My Room for Google TV without Gradle.
# Needs ANDROID_HOME with platforms;android-35 and build-tools;35.0.0.
# Signing key: KEYSTORE / KEYPASS (kept outside the repo).
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"
KEYSTORE="${KEYSTORE:-$HOME/keys/myroom.jks}"
KEYPASS="${KEYPASS:-$(cat "$HOME/keys/myroom.pass")}"
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/flat" "$OUT/gen" "$OUT/classes"

"$BT/aapt2" compile --dir res -o "$OUT/flat"
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml -o "$OUT/base.apk" \
  --java "$OUT/gen" "$OUT"/flat/*.flat --min-sdk-version 24 --target-sdk-version 35

javac --release 11 -nowarn -classpath "$JAR" -d "$OUT/classes" \
  $(find src "$OUT/gen" -name '*.java')
"$BT/d8" --release --min-api 24 --lib "$JAR" --output "$OUT" $(find "$OUT/classes" -name '*.class')

cp "$OUT/base.apk" "$OUT/unsigned.apk"
(cd "$OUT" && zip -q -j unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KEYPASS" --out "$OUT/my-room-tv.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify "$OUT/my-room-tv.apk"
echo "built $OUT/my-room-tv.apk"
