#!/bin/sh
# Builds apk/StickerStudio.apk with Ubuntu's android-sdk-platform-23, aapt, dalvik-exchange, zipalign, apksigner.
# Usage: KEYSTORE=/path/key.jks KEYPASS=secret ./build.sh
set -e
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
rm -rf build && mkdir -p build/classes apk
javac -nowarn -encoding utf-8 -source 8 -target 8 -bootclasspath "$JAR" -d build/classes src/com/nikhil/stickerstudio/*.java
dalvik-exchange --dex --min-sdk-version=29 --output=build/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -I "$JAR" -F build/unsigned.apk
mkdir -p build/lib/arm64-v8a
cp engine/out/libsender.so build/lib/arm64-v8a/   # from the engine-build branch (see .github/workflows/engine.yml)
(cd build && aapt add unsigned.apk classes.dex lib/arm64-v8a/libsender.so >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KEYPASS" --v2-signing-enabled true --out apk/StickerStudio.apk build/aligned.apk
rm -f apk/StickerStudio.apk.idsig
