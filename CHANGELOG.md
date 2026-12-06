# Changelog

All notable changes to this project are documented here.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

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

[Unreleased]: https://github.com/kayfgit/tests/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/kayfgit/tests/releases/tag/v1.0.0
