#!/bin/bash
# Builds the app that holds only the maps: tools/build_maps.sh key.jks out.apk (settings as in build.sh). About 900 MB.
set -e
cd "$(dirname "$0")/.."
mkdir -p build-maps
"$BUILD_TOOLS/aapt2" compile --dir maps/res -o build-maps/res.zip
"$BUILD_TOOLS/aapt2" link -o build-maps/raw.apk -I "$ANDROID_JAR" --manifest maps/AndroidManifest.xml -A maps/assets -0 .map build-maps/res.zip
"$BUILD_TOOLS/zipalign" -f 4 build-maps/raw.apk build-maps/aligned.apk
"$BUILD_TOOLS/apksigner" sign --ks "$1" --ks-pass env:KEYPASS --out "$2" build-maps/aligned.apk
