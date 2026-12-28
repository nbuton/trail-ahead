<p align="center"><img src="docs/images/logo.png" width="112" alt="Trail Ahead logo"></p>

<h1 align="center">Trail Ahead</h1>

<p align="center">
Offline maps and guidance for hiking, running and trail running,<br>
inside the Hike and Run activities of <b>Garmin watches that have no maps</b>.
</p>

<p align="center">
<b>English</b> · <a href="README.fr.md">Français</a><br>
<a href="docs/install.md"><b>Install it</b></a> · <a href="docs/user-guide.md">User guide</a> · <a href="https://github.com/nbuton/trail-ahead/releases/latest">Latest release</a>
</p>

![A fork on the watch, a route in the Android app, and a climb on the watch](docs/images/hero-en.png)

> Still being tested. Used on a real **Forerunner 165**; [27 other watches](docs/watches.md), such as the vívoactive 5, Venu 3 and Forerunner 265, were tested only in Garmin's simulator. You need an **Android** phone. There are maps of France with its overseas territories, Germany, Belgium, Luxembourg, Switzerland, Italy and Spain.
> This is a personal project. It is not made or endorsed by Garmin.
> Don't rely on it alone for your safety: the map does not know every path.

## The offline map

<img align="right" src="docs/images/guidance-en.gif" width="300" alt="Animation: the map follows the runner and shows the right path at a fork">

A detailed map with paths, terrain and zoom, as an extra screen of your normal activity. No phone or internet is needed on the way.

- **It works without a route**, and shows where you are.
- **With a GPX route it guides you.** Before a fork it draws the paths and shows the right one in pink.
- **It warns you** when you move away from the route, and shows the way back.
- Day and night colours, and six zooms from 300 m to 10 km.

<br clear="right">

![The map while running, a wider view, and the night colours at a fork](docs/images/map-views-en.png)

## The slope screen

The profile of the whole route, then each climb in detail from 200 m before it starts: gradient, length, and what is left. Below it are up to three values of your choice, such as pace, distance and heart rate.

<p align="center"><img src="docs/images/slope-en.png" width="640" alt="The whole route, and one climb"></p>

## The Android app

It shows your GPX routes on the offline map with their profile, and sends one to the watch. It finds a simple way from one place to another without internet, cuts map areas around a point or along a route, and has gpx.studio built in.

![A route with its profile, the same route on the large map, a simple route, and the map areas on the watch](docs/images/phone-app-en.png)

*The pictures come from the watch simulator and from the app running on a computer, with made-up routes and values. The watch and the phone around them are drawn.*

## What do you want to install?

**First look for your watch in the [list of supported watches](docs/watches.md).** Each model has its own file, a zip with the files below.

| Choice | On the watch | On the phone |
|---|---|---|
| **Only the map** | `OFFLINEMAP.PRG` | `WatchRoutes.apk` |
| **Only the slope** | `PENTE.PRG` | `WatchRoutes.apk` |
| **Both** | both files | `WatchRoutes.apk` |

The files are in the [latest release](https://github.com/nbuton/trail-ahead/releases/latest). Nothing has to be built, and any computer with a USB port will do.

**[Install it, step by step](docs/install.md) · [Installation en français](docs/install.fr.md)**

Then see the [user guide](docs/user-guide.md) ([en français](docs/user-guide.fr.md)) for navigation, map areas and the settings.

### Fixed maps and changing maps

![About 60 MB of fixed maps by USB cable, and 10 MB of changing maps from the phone](docs/images/map-space-en.svg)

**When you install, put the regions where you are most of the time on the watch as fixed maps:** [choose them on this page](https://nbuton.github.io/trail-ahead/) and copy the file by USB cable. The 10 MB from the phone stay free for your trips.

These 10 MB hold several areas at once: about 25 areas of 5 km around a point, or the Tour du Mont Blanc, the tour of the Queyras and the tour of the Vanoise glaciers together, with 5 km on each side of the route. [More examples](docs/user-guide.md#6-maps-for-a-trip)

## The code

- `watch/watches.json`: the names of the watches. `watch/app`: the map and the guidance. `watch/slope`: the slope screen. `watch/tools`: making the maps and copying to the watch.
- `web`: the page that puts regions into the map file.
- `phone/app`: the Android app. `phone/test`: checks on a computer.
- [Build it yourself](docs/build.md)
- [How it works, and how to change it](docs/how-it-works.md)

## Licence

The code is under the [GNU General Public License, version 3](LICENSE): you may use, change and share it, and versions that you distribute must stay open source under the same licence.
The map data has its own licence, below.

## Data

© OpenStreetMap contributors and Overture Maps Foundation (ODbL). Heights: Copernicus DEM.
