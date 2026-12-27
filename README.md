# Trail Ahead

**User guide: [English](docs/user-guide.md) · [Français](docs/user-guide.fr.md)**

Two extra data screens for the Run and Hike activities of a Garmin watch, without internet, and an Android app to manage them:

- **Offline map**: a detailed map with paths, terrain and zoom, and guidance along a GPX route.
- **Slope**: the profile of the whole route, then each climb in detail from 200 m before it starts. Below it, up to three values of your choice, such as pace, distance and
  heart rate.

**The Android app** shows your GPX routes on the offline map with their profile, sends one to the watch, cuts map areas around a point or along a route, finds a simple way from one place to another without internet, and has gpx.studio built in.

> Still being tested. Made and tested only for the **Forerunner 165** (not the Music) and maps of France.
> This is a personal project. It is not made or endorsed by Garmin.
> Don't rely on it alone for your safety: the map does not know every path.

## What do you want to install?

| Choice | File on the watch | Command, in `watch/` | Maps to prepare |
|---|---|---|---|
| **Only the map** | `OFFLINEMAP.PRG` | `"./Update maps.command" carte` | yes |
| **Only the slope** | `PENTE.PRG` | `"./Update maps.command" pente` | no |
| **Both** | both files | `"./Update maps.command"` | yes |

You can start with one and add the other later. The Forerunner 165 seems to allow two custom data screens per activity, so both fit.

The Android app is the same in all three cases, and you need it to send a GPX. Under each GPX, two boxes, "Map" and "Slope", say which screen gets it.

## Installation

### 1. Prepare the computer (Mac)

1. Install Java and libusb: `brew install openjdk@21 libusb`.
2. Install [Garmin's Connect IQ SDK](https://developer.garmin.com/connect-iq/sdk/), then the Forerunner 165 device in its SDK Manager.
3. Make your signing key and keep it: the watch only accepts updates signed with the same key. Put it in the folder of this repository, or in the
   folder that contains it. Git ignores it.

   ```
   openssl genrsa -out key.pem 4096
   openssl pkcs8 -topk8 -inform PEM -outform DER -in key.pem -out developer_key.der -nocrypt
   ```

### 2. Prepare the maps (skip this for only the slope)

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

### 3. Install on the watch

1. Plug the watch into the Mac, and close other programs that use it (Garmin Express, MacDroid…).
2. Run the command of your choice from the table above. The map needs up to 8 GB of free memory to build.
3. Unplug the watch. In the activity, add a custom data screen with one field, then choose "Connect IQ" and "Offline Map" or "Slope ahead"
   ([step by step](docs/user-guide.md#1-add-the-screens-to-an-activity)).

On another system, build the `.prg` files with Garmin's SDK and copy them to `GARMIN/Apps` on the watch, with the file name from the table.
This has not been tried.

### 4. Install the Android app

You need the Android SDK (`ANDROID_JAR` is the path of its `android.jar`, `BUILD_TOOLS` the folder with `aapt2` and `d8`, version 35 or later) and a key made with `keytool`:

```
cd phone
KEYPASS=… tools/build.sh my-key.jks WatchRoutes.apk
```

For map areas and for the forks along a route, the app also needs the maps. Those of the [regions along the French border](https://github.com/nbuton/garmin-maps)
can be downloaded in the app. Those of France are made with `watch/tools/france.py`, `watch/tools/map_list.py` and `phone/tools/build_maps.sh`
(see [How it works](docs/how-it-works.md)). For only the slope you don't need them if the GPX contains heights.

To send a route: add the GPX in the app, then open the activity on the watch, with the phone near and Garmin Connect connected.

Everything else, such as navigation, map areas and the settings, is in the [user guide](docs/user-guide.md) ([en français](docs/user-guide.fr.md)).

## The code

- `watch/app`: the map and the guidance. `watch/slope`: the slope screen. `watch/tools`: making the maps and copying to the watch.
- `phone/app`: the Android app. `phone/maps`: the app that holds only the maps. `phone/test`: checks on a computer.
- [How it works, and how to change it](docs/how-it-works.md)

## Data

© OpenStreetMap contributors and Overture Maps Foundation (ODbL). Heights: Copernicus DEM.
