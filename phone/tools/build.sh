#!/bin/bash
# Builds the phone app without Android Studio: tools/build.sh key.jks out.apk
# ANDROID_JAR and BUILD_TOOLS point into Google's Android SDK; KEYPASS is the password of the key.
set -e
cd "$(dirname "$0")/.."
# the departments that are in the watch by cable, which the app then leaves out of its zones
sets=../watch/sets.json; [ -f ../watch/my-sets.json ] && sets=../watch/my-sets.json
python3 -c "import json, sys; print(*[c for s in json.load(open(sys.argv[1])) for c in s.get('maps', [])])" $sets > app/assets/builtin.txt
rm -rf build; mkdir -p build/gen build/classes build/dex
"$BUILD_TOOLS/aapt2" compile --dir app/res -o build/res.zip
"$BUILD_TOOLS/aapt2" link -o build/raw.apk -I "$ANDROID_JAR" --manifest app/AndroidManifest.xml -A app/assets --java build/gen build/res.zip
javac -encoding UTF-8 -Xlint:-options -source 8 -target 8 -bootclasspath "$BUILD_TOOLS/core-lambda-stubs.jar:$ANDROID_JAR" -d build/classes build/gen/fr/nicolas/gpxwatch/R.java app/src/fr/nicolas/gpxwatch/*.java
"$BUILD_TOOLS/d8" --release --min-api 26 --lib "$ANDROID_JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../raw.apk classes.dex)
"$BUILD_TOOLS/zipalign" -f 4 build/raw.apk build/aligned.apk
"$BUILD_TOOLS/apksigner" sign --ks "$1" --ks-pass env:KEYPASS --out "$2" build/aligned.apk
