# How to contribute

*[Português](CONTRIBUTING.md)*

All help is welcome: reporting a bug, trying another car, improving the text or sending code. Write in English or Portuguese.

## Report a bug

Open an Issue with the phone model, the Android and Android Auto versions, the car or head unit, and what happened. A photo of the screen helps. Cover addresses and names before sending it.

## Send code

1. For a large change, open an Issue first so we can agree on the approach.
2. Fork the project and create a branch.
3. Run `./gradlew assembleDebug lintDebug`.
4. Test in the [simulator](https://developer.android.com/training/cars/testing/dhu), by day and by night, full screen and split.
5. Open the Pull Request saying what changed, with a picture if the screen changed.

## Where things are

The code is Java 17, in `app/src/main/java/io/github/thyagodantas/mydashauto`.

| Part | Classes |
| --- | --- |
| Entry point in the car | `DashCarService`, `DashSession`, `DashboardScreen` |
| 3D scene | `CarRenderer`, `Scenery`, shaders in `assets` |
| Panel and menu | `Dashboard`, `NavMenu`, `Brush` |
| Search and places | `SearchScreen`, `PlaceSearch`, `Places` |
| Route | `Navigator`, `Trip`, `Route`, `MediaAccess` |
| Music | `MediaHub` |
| GPS, street and weather | `Telemetry`, `Streets`, `MapTile`, `Outside` |

## What to keep

- Nothing covers the car, and no text spills out of its card.
- The screen is for someone driving: few things, large type, no distraction.
- No account, no ads and no service that needs a key.
- Any new data sent out must be listed in the Privacy section of the README.
- 3D models only under a license that allows redistribution, with the author in [CREDITS.md](CREDITS.md).

By contributing, you agree to publish your code under the [MIT](LICENSE) license.
