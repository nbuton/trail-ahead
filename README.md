# Trail Ahead

**User guide: [English](docs/user-guide.md) · [Français](docs/user-guide.fr.md)**

Two extra data screens for the Run and Hike activities of a Garmin watch, without internet, and an Android app to manage them:

- **Offline map**: a detailed map with paths, terrain and zoom, and guidance along a GPX route.
- **Slope**: the profile of the whole route, then each climb in detail from 200 m before it starts. Below it, up to three values of your choice, such as pace, distance and
  heart rate.

**The Android app** shows your GPX routes on the offline map with their profile, sends one to the watch, cuts map areas around a point or along a route, finds a simple way from one place to another without internet, and has gpx.studio built in.

> Still being tested. Made only for the **Forerunner 165** (not the Music), an **Android** phone. There are maps of France and of some neighbouring countries.
> This is a personal project. It is not made or endorsed by Garmin.
> Don't rely on it alone for your safety: the map does not know every path.

## What do you want to install?

| Choice | On the watch | On the phone |
|---|---|---|
| **Only the map** | `OFFLINEMAP.PRG` | `WatchRoutes.apk` |
| **Only the slope** | `PENTE.PRG` | `WatchRoutes.apk` |
| **Both** | both files | both files |

The files are in the [latest release](https://github.com/nbuton/trail-ahead/releases/latest). Nothing has to be built, and any computer with a USB port will do.

**[Install it, step by step](docs/install.md) · [Installation en français](docs/install.fr.md)**

Then see the [user guide](docs/user-guide.md) ([en français](docs/user-guide.fr.md)) for navigation, map areas and the settings.

To put whole departments in the watch by cable, or to change something, [build it yourself](docs/build.md).

## The code

- `watch/app`: the map and the guidance. `watch/slope`: the slope screen. `watch/tools`: making the maps and copying to the watch.
- `phone/app`: the Android app. `phone/maps`: packs the maps of France into one file for the download. `phone/test`: checks on a computer.
- [Build it yourself](docs/build.md)
- [How it works, and how to change it](docs/how-it-works.md)

## Licence

The code is under the [GNU General Public License, version 3](LICENSE): you may use, change and share it, and versions that you distribute must stay open source under the same licence.
The map data has its own licence, below.

## Data

© OpenStreetMap contributors and Overture Maps Foundation (ODbL). Heights: Copernicus DEM.
