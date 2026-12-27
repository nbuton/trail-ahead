#!/bin/bash
# Double-click: builds the apps listed in my-sets.json, or else in sets.json, and copies them to the watch.
# "--build-only" stops before the copy; a name from that list, such as "carte", does only that app.
set -e
cd "$(dirname "$0")"
stop() { echo; echo "$1"; [ -t 0 ] && read -r -p "Press Enter to close."; exit 1; }
trap 'stop "Something went wrong, see the lines above."' ERR

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"
java="$JAVA_HOME/bin/java"
[ -x "$java" ] || stop "Java was not found at $JAVA_HOME."
sdk=$(ls -dt "$HOME/Library/Application Support/Garmin/ConnectIQ/Sdks/"*/ | head -1)
[ -f "$sdk/bin/monkeybrains.jar" ] || stop "Garmin's Connect IQ SDK was not found."
key=../developer_key.der      # beside this folder, or in the folder of the repository's own folder
[ -f "$key" ] || key=../../developer_key.der
[ -f "$key" ] || stop "developer_key.der is missing."
sets=sets.json; [ -f my-sets.json ] && sets=my-sets.json     # your own choice of departments, not in git
copy=yes; only=()
for a in "$@"; do if [ "$a" = "--build-only" ]; then copy=no; else only+=("$a"); fi; done
[ ${#only[@]} -gt 0 ] || only=($(python3 -c "import json; print(*[s['folder'] for s in json.load(open('$sets'))])"))

device="${DEVICE:-fr165}"      # another watch: DEVICE=vivoactive5, for example, with --build-only
[ $copy = no ] || [ "$device" = fr165 ] || stop "Files for another watch are only built: add --build-only."
mkdir -p build
for s in "${only[@]}"; do
    echo "Building $s, about a minute"
    python3 tools/sets.py $sets maps build/sets "$s"
    "$java" -Dfile.encoding=UTF-8 -Djava.awt.headless=true -Xmx8g -jar "$sdk/bin/monkeybrains.jar" \
        -f "build/sets/$s/monkey.jungle" -d "$device" -y "$key" -o "build/$s.prg" -r > "build/$s.log" 2>&1 \
        || { grep ERROR "build/$s.log"; stop "The build failed."; }
    ls -lh "build/$s.prg" | awk '{print "Built, " $5}'
done
[ $copy = no ] && exit 0
for s in "${only[@]}"; do
    file=$(python3 -c "import json, sys; print(next(s['file'] for s in json.load(open('$sets')) if s['folder'] == sys.argv[1]))" "$s")
    echo "Copying $s to the watch as $file"
    python3 tools/send.py "build/$s.prg" "$file" || stop "$s was not updated."
done
# maps that are no longer made
for old in CARTEALN.PRG CARTEALS.PRG; do
    [ ${#only[@]} -gt 1 ] || break
    python3 tools/send.py --remove "$old" || stop "$old was not removed."
done
echo; echo "Done. Unplug the watch and open the activity."
if [ -t 0 ]; then read -r -p "Press Enter to close."; fi
