**English** · [Français](user-guide.fr.md)

# User guide

How to use Trail Ahead once the screens are on the watch and the app is on the phone. To install them, see [Installation](install.md).

This guide is for the map 0.7.8, the slope screen 0.3.0 and the Android app 1.9.1. It describes the buttons and menus of the Forerunner 165; on the [other watches](watches.md) they can differ. The names of buttons follow the language of the watch and of the phone.

**Contents:** [Your first run](#your-first-run) · [Add the screens](#1-add-the-screens-to-an-activity) · [Send a route](#2-send-a-route-to-the-watch) · [The map](#3-the-map-screen) · [Navigation](#4-navigation) ([is it on?](#is-navigation-on), [turn a route off](#turn-a-route-off)) · [The slope screen](#5-the-slope-screen) · [Map areas](#6-maps-for-a-trip) · [The phone app](#7-the-phone-app) · [All settings](#8-all-settings) · [Problems](#9-when-something-does-not-work)

## Your first run

1. Add the "Offline Map" and "Slope ahead" screens to your activity (once, see [part 1](#1-add-the-screens-to-an-activity)).
2. In the phone app "Watch routes", tap **Add** and choose a GPX file.
3. Keep the phone near, with Garmin Connect connected to the watch. Open the activity on the watch, but don't start it yet.
4. Stay on the map screen until it says **Route received**. Then look at the slope screen until the profile is there.
5. Wait for the GPS, start the activity and run. **Navigation starts by itself**, and you no longer need the phone.

Without a GPX, the map works too: it shows where you are. Only navigation and the slope screen need a route.

## 1. Add the screens to an activity

On the watch:

1. Hold **UP**, then choose **Activities & Apps**, your activity (Run or Hike), and its settings.
2. Choose **Data Screens**, go to the end of the list and choose **Add New**, then **Custom Data**.
3. Take the layout with **one field**. The map and the profile need the whole screen.
4. As the field, choose **Connect IQ Fields**, then **Offline Map**.
5. The watch asks whether you want to change the settings of the field. You can say no: the usual settings are fine to begin with.
6. Do the same for **Slope ahead**.

The Forerunner 165 allows **two custom screens per activity**; other models may differ. If "Custom Data" is not offered, remove a custom screen first. Do this for every activity in which you want the screens.

During the activity, go from one screen to the other with **UP** and **DOWN**.

## 2. Send a route to the watch

**Get the route into the phone app**, in one of four ways:

- **Add** → **Simple route**: choose where you go, and the app finds the way. See [Simple route](#simple-route).
- **Add** → **Choose a GPX file**.
- In another app, such as Komoot, Strava, your mail or your files, share the GPX file to "Watch routes".
- **Add** → **Draw with gpx.studio**: draw a route on a map, then tap **Send to the watch** at the top. This needs internet.

A new route is chosen for the watch by itself. For an older one, open it in the list and tap **Put on the watch**.

**Then let the watch fetch it:**

1. The phone is near, and Garmin Connect is connected to the watch.
2. Open the activity on the watch and stay on the map screen. Before the start, the watch looks for a route about every 15 seconds.
3. The map shows the progress, then **Route received**, and the watch vibrates. The slope screen fetches the route separately.
4. In the app, the route now says **On the watch**.

It also works during a run, but the watch then looks only once a minute, or less if the phone did not answer.

**The watch holds one route at a time.** A new one takes the place of the old one. The others stay in the phone app.

### Simple route

For an everyday route from one place to another, on the maps in the phone.

1. **Start** is your position. To start somewhere else, tap it.
2. Choose the **End**: tap the map, or tap **End** to search for a town, coordinates or an address.
3. Choose **Quiet paths**, which avoids roads with traffic even if that is longer, or **Shortest**.
4. Look at the way, its length and its climb, then tap **Send to the watch**. The route joins your list like any other.

It works without internet. Only **Search for the address** needs it: the text you type then goes to the public service of IGN, for France only.
The two places can be up to 60 km apart in a straight line.

**The maps don't say which ways are private or closed**, so look at the route before you go. For a loop or a route through places of your choice, use gpx.studio.

## 3. The map screen

The map shows roads, paths, forests, water, contour lines and names. On a route, the way ahead is at the top. Without a route, or away from it, the map turns with you.

| On the screen | Meaning |
|---|---|
| Red arrow | You, and the direction you are going. It does not turn while you stand still |
| Red dot | You, before the direction is known: walk about 5 m |
| Grey dot | No GPS yet: this is not your position |
| Purple line with small arrows | Your route and its direction (pink at night) |
| Red line | Path |
| Brown line | Track |
| Thin light brown line | Contour line, with its height |
| Red circle with N | North |
| Purple label at the bottom | Distance left on the route |
| Line at the very bottom | Scale of the map |

**Am I going the right way?** On a route, look at the red arrow. It points **up** when you follow the route. If it points to the side or down, you are going elsewhere. At the start and after a stop, the arrow needs about 5 m of walking. If you keep going elsewhere for about 10 m, the map turns to your own direction.

**Zoom by touch.** Tap the map near the left or right edge. Once **−** and **+** are shown, a tap on the left third zooms out and a tap on the right third zooms in; the middle does nothing. If they never appear, each tap goes to the next zoom. There are six: about 300 m, 600 m, 1.2 km, 2.4 km, 5 km and 10 km across. Drawing the map again can take a few seconds.

**Without touch**, for example on the Forerunner 255, use **Zoom +** and **Zoom −** in the [settings of the field](#8-all-settings).

**Save battery.** Turn off **Show map** in the settings of the field. The screen turns black but keeps your route, the distance left and all directions. A tap on the screen brings the map back.

## 4. Navigation

There is nothing to switch on: when a route is on the watch, the map screen guides you along it. If you start in the middle of the route, or leave it and come back further on, it finds your place again.

![Route 40 m away, slightly left at a fork, and a turn to the left](images/map-guidance-en.png)

*Pictures from the watch simulator. From left to right: you are moving away from the route, a fork is near, a turn is near.*

### Is navigation on?

Look at the map screen before you start, outdoors and once the GPS is found. Navigation works when you see **both**:

- the **purple label** at the bottom with the distance left, and
- a **label at the top** with an arrow. It is blue when you are on the route. Far from the start it is red, such as "Off route: 2.4 km": that is normal, and its arrow points to the route.

| What you see instead | Meaning |
|---|---|
| **Waiting for GPS** | Navigation begins once the GPS is found |
| **Finding the route** | A few more seconds |
| No label at the top or bottom | No route is on: send one, or check **Route** in the settings of the map |

The settings of the map also show the name of the loaded route under **Route**. The vibrations begin only when you start the activity.

### Turn a route off

**On the watch**, for the map: open the [settings of the field](#8-all-settings) and press **Route** until it says **None**. The route stays on the watch: press again to bring it back. It stays off for the next runs too, until you bring it back or send another route.

**From the phone**, for the map and the slope screen: open the route in the app and untick **Map** and **Slope**. Then open the activity on the watch without starting it, with the phone near. The route disappears from both screens in turn. **Remove** does the same and also deletes the route from the phone.

### What you see on the way


- **Blue label at the top:** the direction and distance of the next turn or fork. After the last one, it shows the distance to the finish.
- **Drawing of a fork**, from 100 m before it: all paths that the map knows, with **yours in pink**. The map zooms in when the paths are close together.
- **"known path 1 of 2":** your path, counted from the left. There can be paths that the map does not know, so trust the direction first ("Slightly left").
- **Sharp bends** are drawn too, from 40 m before them.

### When you go wrong

| Message | Meaning |
|---|---|
| Orange: **Route 15 m away** | You are drifting away from the route, perhaps on a path that the map does not know. From about 12 m on it only appears; from about 18 m on it also vibrates. With poor GPS it can appear by mistake |
| Red: **Wrong path** | You took another path at the last fork |
| Red: **Wrong way** | You have followed the route in the wrong direction for 40 m |
| Red: **Off route: 60 m** | You are more than 40 m from the route |

The white arrow in the message points **back to the route**. The message disappears when you are back.

### What the vibrations mean

| Vibrations | Meaning |
|---|---|
| 1 long | **Left** at the next turn |
| 3 short and quick | **Right** at the next turn |
| 1 short | Straight on at the next junction, or you are back on the route |
| 4 medium | **Watch out:** you are moving away from the route, wrong path, or off route |

The watch vibrates only while the activity is running, so not before the start or during a pause. At a junction it vibrates about 60 m before, and once more just before it if several paths look alike. For a sharp bend without a junction it vibrates about 40 m before.

With the setting **Vibrate at turns** you choose all turns, junctions only, or none. When you change it, the watch lets you feel the vibration for left and then the one for right.

## 5. The slope screen

It needs a route on the watch, and changes between two views by itself.

![The whole route, and one climb](images/slope-en.png)

*Pictures from the watch simulator, with made-up values.*

- **Whole route** (left): what is left to climb and the distance to the finish, the profile with a dot where you are, and how far the next climb or its top is. The bar along the lower edge fills up with the climbing done, out of the total. What you have done is grey on the profile.
- **Climb** (right), from 200 m before a climb until its top: the large number is the gradient of the **next 100 m**, with what is left to climb and the distance to the top beside it. Before the climb begins, you see how far it is instead. Under the profile of the climb are its average gradient, its length and its steepest part. The bar shows how much of this climb is done.

On a route without climbs, you see the distance left, and the bar shows the distance done. Away from the route, the upper edge says in red how far it is.

A tap shows the other view for 15 seconds. The watch vibrates twice 200 m before a climb. A climb counts from 10 m of height and 3 % on average.

**Colours of the gradient**

| Blue | Green | Yellow | Orange | Red | Purple |
|---|---|---|---|---|---|
| downhill | flat, below 3 % | 3 to 6 % | 6 to 10 % | 10 to 15 % | 15 % and more |

**Values under the profile.** There is room for up to three, chosen in the [settings of the field](#8-all-settings): pace, average pace (ø), speed, distance, heart rate, time or altitude. At first they are pace, distance and heart rate. With **None** for all three, the profile gets more room.

## 6. Maps for a trip

The watch has two separate spaces for maps:

- **Fixed maps**, about 60 MB, by USB cable: the regions where you are most of the time. [Choose them here](https://nbuton.github.io/trail-ahead/), preferably when you install. You can [add or change them later](install.md#change-your-fixed-maps-later).
- **Changing maps**, 10 MB, from the phone: several areas at once, around points or along GPX routes, which you change when you like. This part is about them.

![About 60 MB of fixed maps by USB cable, and 10 MB of changing maps from the phone](images/map-space-en.svg)

**What fits in these 10 MB?** More than it seems, because you can have several areas at once, for example:

- **About 25 areas of 5 km around a point.** That is 20 to 39 depending on the region, and 10 to 16 in Paris and just around it.
- **Or several multi-day hikes in the Alps**, with 5 km on each side of the GPX route:

| Area along the route | Size |
|---|---|
| Tour du Mont Blanc | 3.8 MB |
| Tour of the Queyras | 2.1 MB |
| Tour of the Vanoise glaciers | 1.2 MB |
| **All three together** | **7.1 MB** |

That leaves 2.5 MB, or about 6 areas of 5 km around a point. With 3 km on each side, the Tour de l'Oisans fits too: 8.5 MB for the four. *Sizes measured with the maps of the app, on approximate routes; the app shows the exact size of yours before you send it.*

**First, once: maps on the phone.** Open **Maps** and tap **Download France** (900 MB, over Wi-Fi if you can). For other countries, tap **Other countries**, or later **Maps on the phone**. The download goes on when you close the app, and continues where it was if it breaks off. After that you need no internet.

Without maps on the phone, GPX routes still work, but without a map behind them and without drawings of the forks. So download the maps before you add a route.

**Then, for each trip:**

1. In the app, open **Maps** and tap **Add**.
2. Choose one:
   - **Around a point:** a town, coordinates or your position, then a distance from 5 to 40 km.
   - **Along a route:** one of your GPX routes, then a margin of 1 to 20 km on each side. You also find it as **Map area** in the details of a route.
3. Every choice shows its size and the room that would be left. Tap the one you want.
4. Open the activity on the watch, and stay on the map screen with the phone near until the app says **On the watch**.

**Do this at home, before the trip.** The transfer is slow: about 7 kB per second was measured, so 2 to 3 minutes per MB. The app shows the time left. If you stop halfway, it continues the next time.

**The list of your fixed maps** is at the end of the **Maps** page. It comes from the watch: open the app, then the map screen of the watch near the phone, and wait about 30 seconds. This needs the map 0.7.5 or later. The app leaves these regions out of your areas, to save room. So if you remove a fixed region, make the areas that touch it again.

There is room for **9.6 MB** of areas. To make room, tap the bin next to an area. It also disappears from the watch the next time the watch is connected.

**Other countries, and making room on the phone.** **Maps** → **Maps on the phone** lists France, the other countries and what is on the phone. The arrow downloads a country, the bin deletes it. Ready now: Germany, Belgium, Luxembourg, Switzerland, Italy and Spain. The French overseas territories are separate downloads, most of them only a few MB: Guadeloupe, Martinique, French Guiana, Réunion, Mayotte, Saint Martin, Saint Barthélemy, Saint Pierre and Miquelon, New Caledonia, French Polynesia, and Wallis and Futuna. "Regions along the French border" holds 25 km beyond the border, enough for the Tour du Mont Blanc; you don't need it for a country that you download whole. The search for a town also finds places in the countries on the phone.

If you delete a country, the areas that are complete on the watch stay there. To send others from it, download it again.

## 7. The phone app

![A route, the large map, a simple route, and the Maps page](images/phone-app-en.png)

*From left to right: a route on the Routes page, the same route on the large map, a [simple route](#simple-route), and the Maps page.*

**Routes page.** Tap a route to open its details, and again to close them. Only one is open at a time. The details show the route on the map, its profile, the number of climbs and turns, and the lowest and highest points.

| Button | What it does |
|---|---|
| **Put on the watch** | Sends this route in place of the one on the watch |
| **Map** and **Slope** boxes | Choose which screen on the watch gets the route |
| **Send again** | Sends the route once more, for example after a rename |
| **Enlarge** | Opens the map on the whole screen |
| **Map area** | Makes a map area along this route |
| **Rename** | Changes the name, up to 24 characters |
| **Remove** | Deletes the route from the phone, and [from the watch](#turn-a-route-off) if it is there |

The boxes and "Send again" are there only for the route chosen for the watch.

**Enlarged map.** Move it with one finger, and zoom with two fingers or a double tap. The buttons on the right show the whole route again and change between a light and a dark map. Slide your finger along the profile to see the place on the map, its height and its gradient.

**What the app says**

| Words | Meaning |
|---|---|
| **Waiting for the watch** | Ready to send: open the activity on the watch |
| **Sending: 40 %** | Stay near the watch |
| **On the watch** | Done |
| **Not sent** | The box of this screen is off |
| **Waiting to be removed** | Open the activity on the watch without starting it, and the route is removed there |
| **Not seen yet** | The slope screen has never contacted the app: open it on the watch |

The app works without internet, except for gpx.studio, the search for an address and the download of maps. Routes go from the phone to the watch through Garmin Connect, on the phone itself.

## 8. All settings

**To open the settings of a screen:** hold **UP** → **Activities & Apps** → your activity → its settings → **Data Screens** → the screen → **Data Fields**. Choose **Connect IQ Fields** and the same field again. When the watch asks whether you want to change its settings, press **START** for yes. It is easiest to do this before the run. Each press on a line changes it to the next choice.

**Offline Map**

| Setting | What it does | At first |
|---|---|---|
| Zoom + / Zoom − | Zooms in or out without touch | 1.2 km |
| Route | The route to follow, or None | the last one received |
| Phone | Looks for a new route or map now, and shows the result | |
| Show map | Off: black screen with only the route and directions, to save battery | on |
| Turn map with me | Off: north is always at the top | on |
| Route ahead at the top | On a route, the map shows the way of the route upwards. Off: always your own direction | on |
| Zoom in at forks | Zooms in by itself where paths are close together | on |
| Colours | Automatic (dark after sunset), Day or Night | Automatic |
| Vibrate | All vibrations of the navigation | on |
| Vibrate at turns | All turns, Junctions only, or Off. The warnings off the route stay | All turns |

**Slope ahead**

| Setting | What it does | At first |
|---|---|---|
| View | Automatic, or always Whole route or Climb | Automatic |
| Value 1, 2, 3 | The values under the profile, or None | pace, distance, heart rate |
| Vibrate before a climb | Two vibrations 200 m before each climb | on |

## 9. When something does not work

| Problem | What to try |
|---|---|
| The app stays on **Waiting for the watch** | Check that Garmin Connect is connected to the watch and that the activity is open on the map screen. In the settings of the map, press **Phone** to look at once. If it still fails, leave the activity and open it again. |
| The settings of the map say **Phone: error -300** | The phone did not answer in time. This is no problem when the app has nothing to send: it stops listening about 5 minutes after the last transfer. If a route is waiting, open the app, check Garmin Connect and press **Phone** again. |
| The slope screen says **No GPX yet** | Stay on this screen for a minute with the phone near. In the app, check that the **Slope** box is on. |
| **No map here** | This place is not on the watch: send a [map area](#6-maps-for-a-trip). |
| The route is there, but no drawings of forks | The phone had no map of this place when you added the GPX. Install or download the map, then remove the GPX and add it again. |
| **Finding the route** | The watch is looking for your place on the route. Wait a few seconds. |
| No vibrations | Start the activity, and check **Vibrate** in the settings of the field and the vibrations of the watch itself. |
| The app says that another app uses the connection | Restart the phone and try again. |
| The app says that there is not enough room | Remove a map area first. |
| The field shows only a percentage, or a very small map | Use a layout with one field. |

**Keep in mind:** the map does not know every path, and GPS can be wrong by 10 m or more under trees. Don't rely on the watch alone for your safety.
