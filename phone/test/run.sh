#!/bin/bash
# Runs one of the checks on a computer, without Android: test/run.sh Check route.gpx, test/run.sh Fake folder - route.gpx ...
# Needs Java 8 or later, JSON_JAR, the path of an org.json library, and in $PHONE/countries/FR the maps of France, as the folder FR of
# https://github.com/nbuton/garmin-maps (test/run.sh Phone downloads them).
set -e
cd "$(dirname "$0")/.."
S=app/src/fr/nicolas/gpxwatch
mkdir -p build/test
javac -nowarn -encoding UTF-8 -Xlint:-options -source 8 -target 8 -cp "$JSON_JAR" -d build/test $(find test/shim -name '*.java') $S/{Route,Library,MapShop,MapData,Places,Ways,Forks,Countries,Cells,Router}.java test/*.java
exec java -Dhome="${PHONE:-/tmp/apphome}" -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "build/test:$JSON_JAR" fr.nicolas.gpxwatch."$@"
