# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.3.1] - 2026-12-06

**TL;DR**

- Writing turns into text even if you move the board straight after.
- Swiping up from the bottom of the screen to leave the app no longer draws a line.
- Buttons are much easier to hit: a tap near one presses it instead of leaving a dot.

### Fixed

- Handwriting moved away from right after writing wasn't turned into text until the next stroke,
  and then both at once. Reading now happens a second after the last finger lifts, whatever it
  did, and text read while the board moves still lands where it was written.
- Swiping up from the bottom edge (the system's home gesture) drew a line: in full screen Android
  also hands that swipe to the app. Touches that start in the system's gesture strip at the
  bottom edge are now ignored.
- Taps in the gaps of the toolbar, on its edges or just beside a button (including home and hide)
  drew a dot on the board. A tap within 14dp of a button now presses the nearest one. A second
  finger near the toolbar during a pinch still zooms.

## [1.3.0] - 2026-12-06

**TL;DR**

- Your board is now kept on your phone: close the app, come back, and everything is where you left it, even undo.
- It never leaves the phone: no account, no cloud, no backups, and still no permissions.
- New people get a short, skippable welcome that shows each feature on the real buttons.

### Added

- The board is saved on the phone: drawings, text, where you were looking, the chalk and its
  thickness, whether the tools are hidden, and the last 1000 undo steps. It saves a moment after
  you stop drawing and whenever you leave the app, in the background, and opens right where you
  left off.
- Saving can't damage your board: each save fully replaces the last or not at all. If a saved
  board can't be read, it is kept aside (never overwritten) and the app opens on a fresh board.
- A welcome on first launch: five short steps with a small chalk animation each, spotlighting the
  buttons they explain. Next (or a tap anywhere) moves on; Skip or Back ends it; it shows once.
  It works with screen readers, and with animations turned off.

### Changed

- The app now opens in drawing mode; the last chalk, thickness and view are restored.

## [1.2.1] - 2026-12-06

### Fixed

- Erasing right after typing or writing text could undo itself: with the text tool still on, the
  eraser's strokes were read as handwriting a second later and replaced by invisible black text,
  so the erased text showed again. Picking the eraser now puts the text tool down (placing what
  you were typing in its own color and reading any waiting handwriting first), and turning the
  text tool on while holding the eraser picks up white chalk.

## [1.2.0] - 2026-12-06

**TL;DR**

- Choose how thick your chalk is: tap the color you're holding and slide.
- Type text anywhere on the board, or write in print and watch it turn into neat text, all without internet.
- Turning the phone sideways no longer throws the board around: the board stays put and only the icons turn to face you.
- Still no ads, no internet and no permissions.

### Added

- Chalk thickness: tapping the color you are already holding opens a small slider (thin on the
  left, thick on the right, finer steps at the thin end). The color button shows the thickness as
  a dot. Tapping the board closes the slider without drawing. Works with screen readers.
- Text tool (the "T" left of the colors):
  - Tap anywhere to type there, with the keyboard; Done or a tap on the board places the text.
  - Tap existing text to edit it; delete all of it to remove it.
  - Picking a color while typing recolors the text; thicker chalk types bigger text.
  - Text is sharp at any zoom, turns with the board, and every change can be undone.
- Handwriting to text: with the text tool on, write in print; a second after you stop, the writing
  becomes typed text in the same place, size and color. Leaving the text tool reads it right away.
  Undo brings the handwriting back. Recognition runs entirely on the phone.
- Text typed or written with the phone sideways is placed upright for you.

### Changed

- The screen no longer rotates with the phone. The board stays still and the buttons turn
  smoothly to stay upright, like a camera app.
- Undo now covers text added, edited, removed and recognized, as well as strokes.
- The APK is about 280 KB, most of it the handwriting model.

## [1.1.0] - 2026-12-06

**TL;DR**

- New hand button left of the colors: while it's on, your finger moves the board instead of drawing.
- New undo button right of the colors: takes back your last stroke, and can keep going back.
- The tools can be hidden for a clean board, and a home button jumps back to where the board starts.
- Fixed: on narrow phones the colors used to run off the edges of the screen.

### Added

- Hand tool: one finger pans the board without drawing; two fingers still zoom and rotate.
  Picking a color puts the hand down again.
- Undo: takes back the last stroke (drawing or erasing), all the way back to an empty board.
  It is greyed out when there is nothing to undo.
- Hide/show button for the tools, above the right end of the toolbar. When hidden, only that
  button stays on screen.
- Home button: back to the middle of the board (0, 0) at the starting zoom, upright.
- Screen-reader names for every button and color.
- The tool, color and hidden/shown state survive the activity being recreated, like the drawing.

### Fixed

- The color strip was 386dp wide, wider than 360dp phones; the toolbar now shrinks its buttons to fit.
- The toolbar and buttons now stay clear of a side navigation bar or cutout in landscape.

## [1.0.0] - 2026-12-06

**TL;DR**

- First version: a black board you draw on with your finger, in one of nine chalk colors.
- Two fingers move, zoom and turn the board. Zoom has no practical limit in or out, so you can always zoom in and draw smaller.
- No ads, no menus, no internet: the app asks for no permissions at all and is about 40 KB.

### Added

- Full-screen black drawing board: one finger draws, a tap leaves a dot.
- Strip of nine chalk colors at the bottom; black works as an eraser.
- Two-finger pan, pinch-zoom and free rotation, all at once, keeping the board fixed under your fingers.
- Unlimited zoom: positions are exact decimals and zoom is a power of two, so drawing keeps working
  far beyond what floating-point numbers can hold (tested at 2^5000x). Very magnified strokes are
  cut down to what is on screen so their edges stay crisp.
- The drawing survives rotating the phone, resizing and split screen.
- No permissions, no network code, no backups of any kind.
- Tests for every feature (JVM and Robolectric with real rendering), ktlint, Android Lint, Kotlin
  warnings as errors, GitHub Actions CI, and a tag-triggered release workflow that publishes the
  signed APK with these notes.

[Unreleased]: https://github.com/kayfgit/tests/compare/v1.3.1...HEAD
[1.3.1]: https://github.com/kayfgit/tests/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/kayfgit/tests/compare/v1.2.1...v1.3.0
[1.2.1]: https://github.com/kayfgit/tests/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/kayfgit/tests/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/kayfgit/tests/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/kayfgit/tests/releases/tag/v1.0.0
