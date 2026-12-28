# How it works, and how to change it

See also [Installation](install.md) and [Build it yourself](build.md).

## Two data screens
- "Offline map" ("Carte hors ligne" in French, `OFFLINEMAP.PRG`): the map and the guidance along a GPX.
- "Slope" ("Pente", `PENTE.PRG`): the profile of the whole route, with a dot where you are, what is left, and the climbing done out of the total. From 200 m before a
  climb until its top it shows that climb: gradient, length, climbing, what is left. A tap shows the other view for 15 seconds, and
  the field's menu can fix one view.
  Under the profile are up to three values, chosen in the same menu: pace, average pace, speed, distance, heart rate, time or altitude.
  At first they are pace, distance and heart rate.

The Forerunner 165 allows only two custom screens in one activity (found on the watch), so there is one slope screen. The code for both is in `watch/app/` and
`watch/slope/`, with the route code in `watch/app/shared/`.

## Different watches
`watch/watches.json` gives the file name of each watch, and the two `manifest.xml` list the ones that can be built; [Supported watches](watches.md) says what was tried. The drawings were made on a screen 390 pixels wide:
`dp()` in `MapField.mc` turns those pixels into the ones of the watch. Screens with 64 colours get their own palette (`FEW` in `tools/style.py`). The Forerunner 255 and 255S
allow half as many instructions per call, so `work()` in `shared/Clock.mc` gives them less to do at a time; too much and the watch stops the field.
To add a watch, put it in the manifest and in `watches.json`, and try it in the simulator. The map uses 130 to 145 KB of memory and more in dense cities, the slope about 30 KB.

## Send a GPX from an Android phone
1. Install "Watch routes" on the phone (source in `phone/`), and download the maps in it.
2. Share a GPX to "Watch routes", choose one in the app, let it find a simple way between two places, or draw one with gpx.studio in it.
3. Open the activity on the watch and go to the map screen. It looks for a route about every 15 seconds, and once a minute during a run.

The watch keeps one route: a new one replaces it. The phone remembers what the watch keeps, so a deleted or unticked route goes there too, at the next contact before a run. The switches in the app say whether the map, the slope screen or both get it.
The watch asks the app through Garmin Connect at http://127.0.0.1:22223, so nothing goes over the internet.
`phone/tools/build.sh` builds the app; `phone/test/Fake.java` plays the phone for the watch simulator, started with `phone/test/run.sh`.
Keep the key that you sign the app with: updates of the app need it.

## The map in the phone app
Each route is shown on the same packed maps, without internet. `Cells.java` reads and unpacks them, `MapPainter.java` holds the colours and line widths and
draws them, and `MapView.java` puts the route on top, still in the list and with moving and zooming on its own screen (`MapActivity.java`).
In the list, only one route at a time shows its details (`RouteCard.java`).

## Simple routes
The packed maps hold lines for drawing, not a network. `Router.java` ties them together where they share an end, at the junctions of the `.geo` files and where two maps
overlap, square by square around the search. It leaves out motorways and trunk roads. The maps know nothing about access, so private ways can be part of a route.
`phone/test/run.sh Find` draws a way or tries many pairs of places; `phone/test/run.sh Same` shows whether a change alters what the watch gets.
Addresses come from [IGN's geocoding service](https://geoservices.ign.fr/documentation/services/services-geoplateforme/geocodage), only when "Search for the address" is tapped.

## Guidance
The phone compares the route with the paths of the packed maps (`Ways.java`, `Forks.java`) and sends the places where you can go wrong.
From 100 m before such a fork the watch draws all its paths with the right one in pink, and the map zooms in. The map for that zoom is drawn on the spare bitmap up to 100 m earlier (`Guide.change()`, `MapRenderer.plan()`), so that it is there at once. On a wrong path it warns.

The map does not know every path in a forest. So the card names the real direction ("slightly left"), and counts the paths only as the
known ones. Sharp bends of the route are shown from 40 m, also where the map has no junction. The vibrations differ for left and right by their length and number (`Vibes.mc`). And the watch warns
when the distance to the route grows clearly beyond its usual value (18 m with good GPS, 25 m otherwise), whatever the map says.
Forks need the maps of the area on the phone when the GPX is added.

## Zones and departments
The departments in `my-sets.json` are built into the map app, by cable; the watch tells the phone app which (`/fixed`, once each time that the activity is opened). Without that file, `sets.json` builds none: that is the map of the release. The rest of France is on the phone. There you make zones, around a
point or along a GPX with a margin, and they travel over Bluetooth while the map screen is open. The watch has about 10 MB for them.

The paths of the tools here are in `watch/`. Strips of 25 km across the border (`tools/borders.py`) are for the phone too.
For a whole country, `tools/whole.py CODE seconds jobs` makes the maps in pieces, `tools/places.py CODE` the towns for the search, and `tools/countries.py` the files for
[garmin-maps](https://github.com/nbuton/garmin-maps), from where the app downloads them (`Countries.java`, `DownloadService.java`).

Maps are compressed without loss (`tools/codec.py`) and unpacked on the watch while drawing (`app/source/Unpacker.mc`).
The codes in `tools/steps.json` are part of the watch app: never change them without packing and sending everything again.

The maps of France: `tools/departments.py` and `tools/france.py`, then `python3 tools/countries.py ../../garmin-maps FR France work/maps/*.map`.

## Switching the map off
Use "Show map" in the settings of the field. The route and the guidance stay. A tap on the screen brings the map back.

## On the watch
- Tap the map to go to the next zoom: 300 m, 600 m, 1.2 km, 2.4 km, 5 km, 10 km, and round again. If the watch
  tells where it was tapped, − and + appear: then the left third zooms out and the right third zooms in.
- Field menu: Zoom + and Zoom − first, for use without touch, then route, map turning with you, over how many metres, day or night colours, vibration, automatic zoom at forks.

## Build another department into the watch app
In the folder `watch/`:
1. `python3 tools/fetch.py --name Aisne --near 49.564,3.624`
2. `python3 tools/pack.py --name Aisne --center 49.564,3.624 --out maps/02.map` (the file name is the department's number)
3. Add the number to `my-sets.json`, a copy of `sets.json` that stays out of git, and double-click `Update maps.command`.

Python needs pyarrow, shapely, numpy, rasterio, contourpy and scipy.

Map data: © OpenStreetMap contributors, Overture Maps Foundation (ODbL). Heights: Copernicus DEM.
Keep `developer_key.der`: the watch only accepts updates signed with the same key.

## Areas that are too large

The watch gives the app 10 MB for received maps. A larger area can still be chosen, alone: the watch keeps the overview
of all of it and the detailed parts nearest to you and along the route, and exchanges far parts for near ones as you move, while the
phone is near.

## The map page

`web/` is a page without a server part. `tools/templates.py` compiles the map app with empty places instead of maps, for every watch and in a few sizes, because each place costs
about 18 bytes of the watch's memory. In the browser, `web/mapfile.js` puts the chosen `.map` files of garmin-maps into those places and signs the file with
a key that it makes and keeps there. The result has the same content as what Garmin's compiler makes from the same maps. After every change of the watch app,
make the templates again; the page and `templates/` are in the branch `gh-pages`.

Five watches (Venu 2, 2 Plus, 2S, Sq 2 and Sq 2 Music) keep the list of places in the app's own memory, so they get at most 31 MB. For 11 of the 24 watches,
these five included, Garmin's files don't give a limit for the size of an app; the others allow 64 MB.

## Several departments in the watch, by cable

`my-sets.json`, or else `sets.json`, lists the map apps and their departments. Garmin allows 64 MB per app, about 48 MB of `.map` files, so a long list needs several apps. Each has its own id, which must never change, and its own data field on the watch.

1. Put the `.map` files of the departments in the `maps` folder.
2. Double-click `Update maps.command`. It builds every app (about a minute and 8 GB of memory for the map) and copies them to the watch. `"Update maps.command" carte` does only one.

Many Garmin watches allow only two Connect IQ fields in one activity. Two work together on the Forerunner 165.
