<p align="center"><img src="art/logo.svg" width="128" alt="MyDashAuto logo"></p>
<h1 align="center">MyDashAuto</h1>
<p align="center">Your car in 3D on the Android Auto screen.</p>
<p align="center"><a href="README.md">Português</a></p>

![Demo: the car spins, the headlights come on, the search opens and the drive begins](docs/demo.gif)

| Driving by day | Driving at night |
| --- | --- |
| ![Panel by day](docs/dia.jpg) | ![Panel at night, headlights on](docs/noite.jpg) |

Screens come from the app, with demo data. The interface is in Portuguese for now.

## What it does

- **3D car** you spin with a finger. Parked, it is a showroom; driving, the street goes by.
- **Headlights:** when Android Auto switches to night mode, the scene darkens and the lights come on.
- **Trip:** distance driven and, with a route, what is left, arrival time and next turn.
- **Navigation:** search a place, save it with a star and send the route to Waze or Google Maps. With the phone locked, tap the map app on the car's bar and the route starts there.
- **Music:** cover and controls for whatever is playing.
- **Weather and headlight reminders** on highways, in rain, in fog or after dark.

The only car so far is a black **2022 Chevrolet Tracker**.

## Install

You need Android 10 or newer and [adb](https://developer.android.com/tools/releases/platform-tools) on your computer. Download `MyDashAuto-1.0.0.apk` and `instalar.sh` from the [release page](https://github.com/thyagodantas/mydashauto/releases/latest). With the phone on a cable and USB debugging on, run this in the folder with both files:

```bash
sh instalar.sh MyDashAuto-1.0.0.apk
```

Then open MyDashAuto on the phone and allow location, notifications and media control. Use the script for every update: real cars refuse an app installed with plain `adb install` or by opening the APK on the phone. Google may change that rule at any time. To try it without a car, use the [Desktop Head Unit](https://developer.android.com/training/cars/testing/dhu).

### Build it yourself

With JDK 17 and the Android SDK:

```bash
./gradlew assembleDebug
scripts/instalar.sh
```

Your own build has a different signature. To switch between it and the released APK, uninstall the app first. That deletes the saved places.

## How it is built

Java 17, the Android for Cars App Library and OpenGL ES 3. No game engine, account, ads or server of its own.

- The 3D scene is drawn on the Surface that Android Auto provides; the panel is a Canvas layer on top.
- Music uses MediaSession. The Google Maps route is read from its notification. Waze shares neither distance nor arrival time, so the panel works them out with OSRM, without traffic.
- Street names come from OpenFreeMap vector tiles, search from Photon, weather from Open-Meteo and airport reports.

## Privacy

The app sends only: the map square you are in (about 2 km); your position rounded to about 10 km, for weather and search; the text you type in the search; and your position and destination to the OpenStreetMap route server while a destination is set in the panel. Addresses with a number, or not found, go to Android's address service with the region. Of your notifications, only those of Google Maps and Waze are read, and nothing is stored. Saved places stay on the phone.

## Contribute

Bug reports, ideas, tests in other cars and code are welcome, in English or Portuguese. See [CONTRIBUTING.en.md](CONTRIBUTING.en.md).

## License

Code under [MIT](LICENSE). The 3D model is by UZBEK 3D, under CC BY 4.0: see [CREDITS.md](CREDITS.md).

Use it responsibly: do not touch the screen while driving. Independent project, not affiliated with Google or Chevrolet.
