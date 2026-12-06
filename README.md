# Blackboard

**TL;DR**

- An Android app that is just a black board: pick a chalk color and draw with your finger.
- Two fingers move, zoom and turn the board, and the zoom never runs out. A hand button lets one
  finger move the board, undo takes things back, and a home button finds your way back.
- Pick your chalk's thickness, type text, or write in print and let it turn into text.
- Your board is kept on your phone between launches, and nothing ever leaves it.
- No ads, no menus, no accounts, no internet, even for reading handwriting. It asks for no permissions at all.
- To install it, download the APK from the [Releases](../../releases) page and open it on your phone.

![The board with drawings, typed text and handwriting turned into text](docs/screenshot.png)

## Using it

| Do this | To |
| --- | --- |
| Drag one finger | Draw |
| Tap | Make a dot |
| Tap a color at the bottom | Pick up that chalk (black works as an eraser, and puts the text tool down) |
| Tap the color you're holding | Show or hide the thickness slider; slide to make chalk thinner or thicker |
| Tap the T (left of the colors) | Turn the text tool on or off |
| With the text tool: tap | Type there; tap Done or the board to place it |
| With the text tool: tap text | Edit it; delete everything to remove it |
| With the text tool: write in print | After a second's pause, the writing turns into text |
| Tap the hand (left of the colors) | Make one finger move the board instead of drawing; tap again or pick a color to draw again |
| Tap undo (right of the colors) | Take back the last change; keep tapping to go further back |
| Tap the house | Go back to the middle of the board, unzoomed and upright |
| Tap the arrow above the toolbar | Hide or show the tools |
| Drag two fingers | Move the board |
| Pinch / spread two fingers | Zoom out / in, with no limit |
| Twist two fingers | Rotate the board, freely |

The board stays still when you turn the phone; only the buttons turn to face you.

The board is saved on the phone as you go and when you leave the app, and opens where you left
off, undo included (the last 1000 steps). It is stored in the app's private storage: no other app
can read it, it is not backed up to any cloud, and uninstalling the app deletes it.

The first time you open the app, a short welcome walks through the features. Skip it any time.

![The welcome, pointing out the chalks](docs/welcome.png)

### About handwriting

Reading handwriting happens on the phone with a small built-in model, so it works offline.
It reads printed letters, digits and simple punctuation (`. , ' - ? !`); joined-up (cursive)
writing won't read well. Upper or lower case for letters like o/O and s/S is decided by their size
next to the other letters. If a word comes out wrong, tap it to fix it with the keyboard, or undo
to get your writing back.

## Installing

1. Open the latest [release](../../releases) on your phone and download `Blackboard-x.y.z.apk`.
2. Open the file. Android asks you to allow installing apps from your browser or file manager once.

Requires Android 8.0 (API 26) or newer.

## How it works

- **Kotlin, plain Android views, no libraries.** The app has zero runtime dependencies, which keeps
  the app small (about 280 KB, mostly the handwriting model) and means nothing in it can show
  ads or go online.
- **Infinite zoom.** The camera stores its position as `BigDecimal`s and its zoom as `log2(scale)`,
  so neither runs out of range. Each stroke stores an exact anchor point plus small float offsets in
  the units of the zoom it was drawn at; rendering subtracts exact positions first and only then
  converts to doubles, so a stroke drawn at 2^5000x is as sharp as one drawn at 1x.
- **Crisp at extreme magnification.** Strokes near the screen are drawn through the canvas matrix.
  Strokes magnified so much that float coordinates would lose precision are clipped in double
  precision to the screen first (`StrokeLayout`), and a screen entirely inside a stroke is just
  filled. Zooming into an *old* stroke's edge by more than about 10^14 times relative to when it
  was drawn may show a pixel of drift; strokes drawn at the current zoom are always exact.
- **Text** is stored like strokes (exact anchor, size in the units of its zoom). Close up, it is
  drawn from the font's outlines, flattened and clipped in double precision like strokes.
- **Handwriting** is read by a small convolutional network (120k weights, float16) run with plain
  loops in `HandwritingNet`. `Recognizer` splits the writing into lines and characters, and fixes
  up case, digits in numbers, punctuation and spaces. The model and the scripts that trained it are
  in [`tools/handwriting`](tools/handwriting/README.md), with accuracy figures.
- **Turning icons**: the activity is portrait-only; an orientation listener (with hysteresis)
  turns the buttons, and text written sideways is placed upright for the writer.
- **Saving** (`BoardStore`, `BoardFile`): a compact binary file in the app's private storage,
  written atomically on a background thread 1.5 s after the last change and when the app is left.
  Items are stored once and referred to by index, so undo steps survive. Unreadable files are set
  aside, never overwritten; a history that doesn't match the drawing is dropped, never the drawing.
- **Gestures** live in `BoardController`, which is free of Android types and fully unit-tested.

| File | What it does |
| --- | --- |
| `MainActivity.kt` | Full-screen window: board, tools, thickness slider, turning icons, handwriting, saving, welcome |
| `BoardView.kt` | Forwards touches to the controller and draws |
| `BoardController.kt` | One finger draws (or pans with the hand); two fingers pan, zoom and rotate |
| `Board.kt` | Items, camera, tool, color and thickness; undo and home |
| `Item.kt` / `TextStyle.kt` | Text items and how text looks |
| `TextEditor.kt` | Typing and editing text in place |
| `ThicknessView.kt` | The thickness slider |
| `Turn.kt` | Which way is up for the icons |
| `BoardStore.kt` / `BoardFile.kt` | The saved board's format, and saving it safely |
| `WelcomeView.kt` / `WelcomeArt.kt` | The first-launch welcome and its little animations |
| `HandwritingNet.kt` / `Recognizer.kt` | Reading handwriting |
| `Camera.kt` / `BigMath.kt` | Exact, unbounded screen-to-world maths |
| `Stroke.kt` | Stroke storage and building from touch samples |
| `StrokeLayout.kt` / `Geometry.kt` | Culling and precise clipping for rendering |
| `BoardRenderer.kt` | Paints strokes and text on the canvas |
| `ToolbarView.kt` | Hand, text, chalk colors and undo, sized to fit the screen |
| `ControlsLayout.kt` | Holds the buttons and makes taps just beside them count |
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
above on every push and pull request and keeps the APK as a build artifact. It also checks the
Python tools in `tools/handwriting` with ruff (format and lint), mypy and pytest.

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
