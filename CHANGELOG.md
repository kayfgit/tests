# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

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

[Unreleased]: https://github.com/kayfgit/tests/compare/v1.1.0...HEAD
[1.1.0]: https://github.com/kayfgit/tests/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/kayfgit/tests/releases/tag/v1.0.0
