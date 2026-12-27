**English** · [Français](install.fr.md)

# Installation

It takes about 15 minutes, without any programming.

**You need:**

- A Garmin **Forerunner 165**. The files are made for this watch only, not for the Forerunner 165 Music or other models.
- An **Android** phone (Android 8 or later) with Garmin Connect, already paired with the watch. There is no iPhone version.
- A computer and the USB cable of the watch, once for the installation.

**Which files?**

| I want | On the watch | On the phone |
|---|---|---|
| **Only the map** | `OFFLINEMAP.PRG` | `WatchRoutes.apk` |
| **Only the slope** | `PENTE.PRG` | `WatchRoutes.apk` |
| **Both** | both files | both files |

You can start with one and add the other later. The Forerunner 165 seems to allow two custom data screens per activity, so both fit.

## 1. Put the screens on the watch

On the computer, download what you chose:

- Map: [OFFLINEMAP.PRG](https://github.com/nbuton/trail-ahead/releases/latest/download/OFFLINEMAP.PRG)
- Slope: [PENTE.PRG](https://github.com/nbuton/trail-ahead/releases/latest/download/PENTE.PRG)

Then connect the watch with its cable, and copy the files:

**Windows**

1. Open File Explorer. The watch is under "This PC".
2. Open its storage, then the folder `GARMIN`, then `Apps`.
3. Copy the files there.

**Mac**

1. A Mac does not show the watch by itself. Install the free app [OpenMTP](https://openmtp.ganeshrvel.com/).
2. Close Garmin Express and other programs that use the watch, then open OpenMTP.
3. In the storage of the watch, open the folder `GARMIN`, then `Apps`, and copy the files there.

Unplug the watch. It installs the files by itself, and then **hides them**: it is normal not to see them in the folder any more.

## 2. Put the app on the phone

On the phone, download [WatchRoutes.apk](https://github.com/nbuton/trail-ahead/releases/latest/download/WatchRoutes.apk) (0.7 MB): it sends routes and maps to the watch, and downloads the maps when you ask for them.

Open the downloaded file to install it. Android asks whether your browser may install apps: allow it. It may also warn that it does not know the developer, because the app doesn't come from the Play Store.
[From 2027, Android plans extra steps](https://developer.android.com/developer-verification) for such apps.

You then have the app **Watch routes**.

## 3. Add the screens to your activity

On the watch, once for each activity (Run, Hike…):

1. Hold **UP** → **Activities & Apps** → your activity → its settings → **Data Screens** → **Add New** → **Custom Data**.
2. Take the layout with **one field**, then **Connect IQ Fields** → **Offline Map**.
3. The same again for **Slope ahead**.

More details are in the [user guide](user-guide.md#1-add-the-screens-to-an-activity).

## 4. Send your first map

At first the map screen is empty. The maps go to the phone first, once, and from there you send the places that you need to the watch.

1. In **Watch routes**, open **Maps** and tap **Download France** (900 MB, over Wi-Fi if you can), or **Other countries**. You can close the app meanwhile. For only the slope you don't need any maps, if your GPX files contain heights.
2. Tap **Add**, then **Around a point**. Choose a place and a distance. Begin with a small one: the transfer takes 2 to 3 minutes per MB.
3. Keep the phone near, with Garmin Connect connected. Open the activity on the watch, without starting it, and stay on the map screen until the app says **On the watch**.

There is room for 9.6 MB at a time. For routes, navigation and everything else, see the [user guide](user-guide.md).

## Update

Download the new files and do steps 1 and 2 again, over the old ones. Your routes and map areas stay in the phone app.

**Coming from version 1.7 or older of the phone app?** The separate app "Cartes de France (montre)" is not needed any more. In **Watch routes**, open **Maps** → **Maps on the phone** → **Take over the maps**: nothing is downloaded again. Then uninstall the old app with the button that appears.

If you built the map yourself with your own departments, don't put `OFFLINEMAP.PRG` from the release over it: it contains no departments.

## Remove

- **Watch:** remove "Offline Map" and "Slope ahead" with Garmin Express on a computer, or with the Connect IQ Store app.
- **Phone:** uninstall "Watch routes" and "Cartes de France (montre)" like any app.

## Problems

| Problem | What to try |
|---|---|
| The computer does not show the watch | Unlock the watch, unplug it and plug it in again. Use the original cable: some only charge. |
| "Offline Map" is not in the list on the watch | Check that you copied the file to `GARMIN/Apps`, that the watch is a Forerunner 165 (not the Music), and restart it. |
| Android refuses to install over an app that is there | It has another signature, for example because you built it yourself. Uninstall it first; its routes are then lost. |
| The map stays empty | Send a map area (step 4). Before the GPS fix, the watch shows the first area that it has. |

Other problems are in the [user guide](user-guide.md#9-when-something-does-not-work).
