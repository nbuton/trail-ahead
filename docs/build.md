# Build it yourself

You don't need this to use Trail Ahead: the [release](https://github.com/nbuton/trail-ahead/releases/latest) has ready-made files, see [Installation](install.md).
To put whole regions in the watch, use the [map page](https://nbuton.github.io/trail-ahead/). Build it yourself to change something.

**Going from the release to your own build:** the phone only accepts an app over another one with the same signature, so remove the released app
from the phone first. The Forerunner 165 accepts a map signed with another key; if your watch refuses, remove the screen there first.

## 1. Prepare the computer (Mac)

1. Install Java and libusb: `brew install openjdk@21 libusb`.
2. Install [Garmin's Connect IQ SDK](https://developer.garmin.com/connect-iq/sdk/), then the device of your watch in its SDK Manager (Forerunner 165, or see [another watch](#5-for-another-watch)).
3. Make your signing key and keep it. Put it in the folder of this repository, or in the
   folder that contains it. Git ignores it.

   ```
   openssl genrsa -out key.pem 4096
   openssl pkcs8 -topk8 -inform PEM -outform DER -in key.pem -out developer_key.der -nocrypt
   ```

## 2. Choose departments (you can skip this)

As it is, the map app holds no maps and shows the areas that the phone sends. You can also build whole departments into it.

The maps are not in this repository. For Paris, for example:

```
cd watch
python3 -m venv .venv && . .venv/bin/activate
pip install pyarrow shapely numpy rasterio contourpy scipy
python3 tools/departments.py
python3 tools/france.py 3600 1 75
mkdir -p maps && cp work/maps/75.* maps/
cp sets.json my-sets.json
```

Put the numbers of your departments in the `maps` line of `my-sets.json`. Together, their `.map` files can take 48 MB.

## 3. Install on the watch

1. Plug the watch into the Mac, and close other programs that use it (Garmin Express, MacDroid…).
2. In `watch/`, run one of these. With departments, the map needs up to 8 GB of free memory to build.

   | Choice | Command |
   |---|---|
   | Only the map | `"./Update maps.command" carte` |
   | Only the slope | `"./Update maps.command" pente` |
   | Both | `"./Update maps.command"` |

3. Unplug the watch. In the activity, add a custom data screen with one field, then choose "Connect IQ" and "Offline Map" or "Slope ahead"
   ([step by step](user-guide.md#1-add-the-screens-to-an-activity)).

On another system, build the `.prg` files with Garmin's SDK and copy them to `GARMIN/Apps` on the watch, as `OFFLINEMAP.PRG` and `PENTE.PRG`.
This has not been tried.

## 4. Install the Android app

You need the Android SDK (`ANDROID_JAR` is the path of its `android.jar`, `BUILD_TOOLS` the folder with `aapt2` and `d8`, version 35 or later) and a key made with `keytool`:

```
cd phone
KEYPASS=… tools/build.sh my-key.jks WatchRoutes.apk
```

For map areas and for the forks along a route, the app also needs maps: download them in the app. How they are made is in [How it works](how-it-works.md). For only the slope you don't need them if the GPX contains heights.

## 5. For another watch

The [release](watches.md) has files for every supported watch. To build your own, add the watch in Garmin's SDK Manager and give its name in Garmin's SDK (the names are in `watch/watches.json`):

```
cd watch
DEVICE=vivoactive5 "./Update maps.command" --build-only
```

This writes `build/carte.prg` and `build/pente.prg`. Copy them to `GARMIN/Apps` on the watch as `OFFLINEMAP.PRG` and `PENTE.PRG`. The script
copies files by itself only to a Forerunner 165.

## 6. All files of a release

`python3 tools/release.py "$sdk/bin/monkeybrains.jar" developer_key.der out` builds the zip of every watch, the two files for the Forerunner 165 that older links use, and `SHA256SUMS.txt`.
`$sdk` is the folder of Garmin's SDK. The script also checks that the docs link to every zip. Add `WatchRoutes.apk` to the release yourself.
