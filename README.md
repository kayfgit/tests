# Blackboard

**TL;DR**

- An Android app that is just a black board: pick a chalk color and draw with your finger.
- Two fingers move, zoom and turn the board, and the zoom never runs out. A hand button lets one
  finger move the board, undo takes back strokes, and a home button finds your way back.
- No ads, no menus, no accounts, no internet. It asks for no permissions at all.
- To install it, download the APK from the [Releases](../../releases) page and open it on your phone.

![The board with its toolbar, and with the tools hidden](docs/screenshot.png)

## Using it

| Do this | To |
| --- | --- |
| Drag one finger | Draw |
| Tap | Make a dot |
| Tap a color at the bottom | Pick up that chalk (black works as an eraser) |
| Tap the hand (left of the colors) | Make one finger move the board instead of drawing; tap again or pick a color to draw again |
| Tap undo (right of the colors) | Take back the last stroke; keep tapping to go further back |
| Tap the house | Go back to the middle of the board, unzoomed and upright |
| Tap the arrow above the toolbar | Hide or show the tools |
| Drag two fingers | Move the board |
| Pinch / spread two fingers | Zoom out / in, with no limit |
| Twist two fingers | Rotate the board, freely |

The drawing lives in memory: it survives rotating the phone or using split screen, and is gone
when the app is closed or Android removes it from memory.

## Installing

1. Open the latest [release](../../releases) on your phone and download `Blackboard-x.y.z.apk`.
2. Open the file. Android asks you to allow installing apps from your browser or file manager once.

Requires Android 8.0 (API 26) or newer.

## How it works

- **Kotlin, plain Android views, no libraries.** The app has zero runtime dependencies, which keeps
  the APK around 40 KB and means nothing in it can show ads or go online.
- **Infinite zoom.** The camera stores its position as `BigDecimal`s and its zoom as `log2(scale)`,
  so neither runs out of range. Each stroke stores an exact anchor point plus small float offsets in
  the units of the zoom it was drawn at; rendering subtracts exact positions first and only then
  converts to doubles, so a stroke drawn at 2^5000x is as sharp as one drawn at 1x.
- **Crisp at extreme magnification.** Strokes near the screen are drawn through the canvas matrix.
  Strokes magnified so much that float coordinates would lose precision are clipped in double
  precision to the screen first (`StrokeLayout`), and a screen entirely inside a stroke is just
  filled. Zooming into an *old* stroke's edge by more than about 10^14 times relative to when it
  was drawn may show a pixel of drift; strokes drawn at the current zoom are always exact.
- **Gestures** live in `BoardController`, which is free of Android types and fully unit-tested.

| File | What it does |
| --- | --- |
| `MainActivity.kt` | Full-screen window with the board and the color strip |
| `BoardView.kt` | Forwards touches to the controller and draws |
| `BoardController.kt` | One finger draws (or pans with the hand); two fingers pan, zoom and rotate |
| `Board.kt` | Strokes, camera, tool and color; undo and home |
| `Camera.kt` / `BigMath.kt` | Exact, unbounded screen-to-world maths |
| `Stroke.kt` | Stroke storage and building from touch samples |
| `StrokeLayout.kt` / `Geometry.kt` | Culling and precise clipping for rendering |
| `BoardRenderer.kt` | Paints strokes on the canvas |
| `ToolbarView.kt` | Hand, chalk colors and undo, sized to fit the screen |
| `RoundButton.kt` | The round buttons used everywhere |
| `Chalk.kt` | The chalk colors and their spoken names |

## Developing

Needs JDK 21 and the Android SDK (platform 36).

```sh
./gradlew ktlintFormat        # format
./gradlew ktlintCheck lintDebug   # formatter check + Android Lint
./gradlew testDebugUnitTest   # all tests (JVM + Robolectric with real rendering)
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

Kotlin compiles with warnings as errors, so the build is also the type check. CI runs all of the
above on every push and pull request and keeps the APK as a build artifact.

### Signing and releases

Release builds are signed with the key named in `.env` (git-ignored) or in environment variables:

```sh
BLACKBOARD_KEYSTORE_PATH=keystore/release.jks
BLACKBOARD_KEYSTORE_PASSWORD=...
BLACKBOARD_KEY_ALIAS=blackboard
BLACKBOARD_KEY_PASSWORD=...
```

Without them, the release APK is signed with the debug key so it still installs.

To publish a release: bump `versionCode`/`versionName` in `app/build.gradle.kts`, move the
`Unreleased` notes in `CHANGELOG.md` under the new version, then push a tag `vX.Y.Z`. The Release
workflow tests, builds and signs the APK and publishes it with that version's changelog section.
It needs the repository secrets `BLACKBOARD_KEYSTORE_BASE64` (the keystore, base64-encoded),
`BLACKBOARD_KEYSTORE_PASSWORD`, `BLACKBOARD_KEY_ALIAS` and `BLACKBOARD_KEY_PASSWORD`.

Keep a backup of the keystore: Android only installs an update over an existing install if it is
signed with the same key.
