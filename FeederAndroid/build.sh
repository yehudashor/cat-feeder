#!/usr/bin/env bash
# Builds the signed APK without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Needs: ANDROID_HOME (platform 35, build-tools 35.0.0), JDK 17, KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS
# (KEY_PASSWORD defaults to KEYSTORE_PASSWORD). The key is this app's own signing key; it never enters the repo.
set -euo pipefail
cd "$(dirname "$0")"
BT="$ANDROID_HOME/build-tools/35.0.0"
JAR="$ANDROID_HOME/platforms/android-35/android.jar"
VERSION=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)

rm -rf build && mkdir -p build/gen build/classes build/dex ../dist
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml -A assets --java build/gen build/res.zip
javac --release 11 -Xlint:-options -classpath "$JAR" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 29 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -j ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
export KEYSTORE_PASSWORD KEY_PASSWORD="${KEY_PASSWORD:-$KEYSTORE_PASSWORD}"
"$BT/apksigner" sign --ks "$KEYSTORE_PATH" --ks-key-alias "$KEY_ALIAS" --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD \
  --out "../dist/Cat-Feeder-v$VERSION.apk" build/aligned.apk
"$BT/apksigner" verify "../dist/Cat-Feeder-v$VERSION.apk"
echo "APK: dist/Cat-Feeder-v$VERSION.apk"
