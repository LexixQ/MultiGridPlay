# MultiGridPlay

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](README.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](docs/tr/README.md)

[![CI](https://github.com/LexixQ/MultiGridPlay/actions/workflows/ci.yml/badge.svg)](https://github.com/LexixQ/MultiGridPlay/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84.svg)](https://developer.android.com/)
[![Offline Only](https://img.shields.io/badge/Network-100%25%20Offline-22C55E.svg)](#privacy--architecture)

**Play 1, 2, 3, 4, 6, or 9 local videos simultaneously on Android with mixed audio — completely offline, ad-free, and open source.**

Designed for Android devices without a built-in multi-sound feature (such as **Nothing OS**, Google Pixel, and AOSP-based ROMs) and compatible with Android 8.0 through Android 15+.

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/01-dual-controls.png" alt="Dual split with per-slot controls" width="220" />
  <img src="docs/screenshots/02-triple-asymmetric-focus.png" alt="Triple asymmetric 1+2 focus layout" width="220" />
  <img src="docs/screenshots/03-quad-grid.png" alt="2x2 quad grid with draggable dividers" width="220" />
</p>
<p align="center">
  <em>Dual split with per-slot controls &bull; Triple asymmetric focus (1+2) &bull; 2&times;2 quad grid</em>
</p>

<p align="center">
  <img src="docs/screenshots/04-triple-landscape.png" alt="Triple side-by-side landscape layout" width="668" />
</p>
<p align="center">
  <em>Triple side-by-side layout in landscape mode with draggable split dividers</em>
</p>

---

## Why MultiGridPlay?

On stock Android and Nothing OS, starting a second video triggers Android's **Audio Focus** policy and automatically pauses or mutes the first one. Starting with Android 15, older `appops TAKE_AUDIO_FOCUS` workarounds also became unreliable due to `AudioService` hardening.

**MultiGridPlay** handles multi-video playback natively inside a single lightweight app:
- Each slot runs an independent **Jetpack Media3 (ExoPlayer)** instance with `handleAudioFocus = false`, allowing Android's `AudioFlinger` to mix up to 4 audio streams simultaneously without interrupting one another.
- Videos are opened strictly via Android's **Storage Access Framework** (`OpenDocument` / `OpenMultipleDocuments`), with zero network permissions and no broad media-library scanning.

---

## Features (`v0.2.0`)

- **Flexible, Asymmetric & Large Grid Layouts (`1` / `2` / `3` / `4` / `6` / `9`):**
  - `1` — Single fullscreen slot
  - `2` — Dual split (top/bottom or side-by-side)
  - `3` — Triple equal split **or** asymmetric **1 large + 2 small** focus layout
  - `4` — 2×2 quad grid **or** asymmetric **1 large + 3 small** focus layout
  - `6` — 2×3 portrait / 3×2 landscape grid (auto-adapting on rotation)
  - `9` — 3×3 grid for tablets and high-end devices
  - All 2-, 3-, 4-, 6-, and 9-slot layouts support live **draggable split dividers** with double-tap reset and **zero-reload slot swap** (`⇄` or long-press).
- **Independent Per-Slot Video, Audio & Playlist Controls (tap any video to toggle):**
  - Play / Pause, timeline seekbar, **frame-by-frame stepping** (`-1f` / `+1f`), and **A–B segment loop**
  - **Double-tap gestures** (`-5s` left / `+5s` right / center play-pause or zoom reset), **pinch-to-zoom (`1x`–`4x`) & drag pan**, **90° rotation**, and **horizontal/vertical mirror flip**
  - Independent volume slider (`0%`–`200%` with per-slot software **Volume Boost** up to `+12 dB` soft-limited), Mute with volume memory, **one-tap Audio Solo (`🎧`)**, **multi-audio track selector**, and **live `±ms` audio sync delay** (`-2000ms` to `+2000ms`)
  - **Per-slot playlist queue** with auto-advance, shuffle, prev/next, and item management
  - **Per-slot subtitles (`CC`):** embedded tracks or external `.srt`, `.ass`, `.ssa`, `.vtt`, and `.ttml` files without resetting position
  - Loop toggle, playback speed (`0.5x`–`2x`), Fit/Fill aspect mode, Solo maximize, replace, and close
- **Global Top Bar & Master Bar:**
  - Multi-video picker & **Android Share Sheet integration** (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
  - Play All, Pause All, Restart All (`00:00`), **Master Mute & Master Volume (`0%`–`100%`)**, and **Global Speed Sync**
  - Toggleable **Master Seek Bar** (`±5s` / `±10s` synchronized jumps & scrubbing) and **Multi-Cam Reference Offset Lock** (`±0.2s` / `±1s` live fine-tuning and lockstep playback)
  - **Workspace Presets & Auto-Resume:** save and restore complete multi-slot sessions (layout, ratios, playlists, volumes, transforms, sync offsets, timestamps) and automatically resume videos from their last position
  - **Touch Lock** (child/pocket touch shield), **optional Background / Screen-Off Audio** (`mediaPlayback` foreground service), **offline MP4 collage export** (via Media3 Transformer), and Immersive Fullscreen mode
- **Decoder Fallback & Localization:** Automatic HW→SW codec fallback (`DefaultRenderersFactory.setEnableDecoderFallback(true)`) and automatic English / Turkish (`tr`) localization.

---

## Privacy & Architecture

MultiGridPlay is built to be **offline-first** and minimal by design:

- **No `INTERNET` permission:** Explicitly stripped at manifest merge time and enforced in CI on every commit via `aapt2 dump permissions`.
- **Scoped file access only:** Uses Android's system document picker instead of requesting broad storage or gallery permissions.
- **No ads, trackers, or cloud backups:** `android:allowBackup="false"`, with Google Play dependency blocks (`dependenciesInfo`) and VCS metadata (`vcsInfo`) excluded from release builds.
- **Reproducible CI Releases:** Signed release APKs are built cleanly in GitHub Actions and published with `SHA256SUMS.txt` and live `aapt2` permission dumps.

Expected output of `aapt2 dump permissions`:
```text
package: dev.lexix.multigridplay
uses-permission: name='android.permission.FOREGROUND_SERVICE'
uses-permission: name='android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK'
uses-permission: name='android.permission.ACCESS_NETWORK_STATE'
permission: dev.lexix.multigridplay.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
uses-permission: name='dev.lexix.multigridplay.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
```
*(Note: `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` are used solely when you explicitly toggle Background Audio on; `ACCESS_NETWORK_STATE` is merged by AndroidX Media3's bandwidth observer and cannot open sockets or transmit data without `INTERNET`; `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is AndroidX's internal signature-level local broadcast permission.)*

---

## Download & Install

1. Download the latest signed APK from [**GitHub Releases**](https://github.com/LexixQ/MultiGridPlay/releases).
2. Optionally verify integrity against the attached `SHA256SUMS.txt`.
3. Install on Android 8.0+ — or track updates automatically with **Obtainium** using `https://github.com/LexixQ/MultiGridPlay`.

---

## Building from Source

### Requirements
- JDK 21 (or JDK 17+)
- Android SDK Platform 35 (`compileSdk = 35`, `minSdk = 26`)

### Commands
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Run Android Lint
./gradlew lintDebug

# Build debug APK
./gradlew assembleDebug
```

For signed release builds, supply signing credentials via environment variables (`SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) or an untracked `.local-keystore/keystore.properties` file, then run:
```bash
./gradlew assembleRelease
```

---

## Documentation

- [**Roadmap**](ROADMAP.md) — Planned milestones and upcoming feature batches
- [**Changelog**](CHANGELOG.md) — Release history
- [**Contributing**](CONTRIBUTING.md) — Development workflow and guidelines
- [**Security Policy**](SECURITY.md) — Privacy model and vulnerability reporting

---

## License

Copyright (C) 2026 **Lexix**.

MultiGridPlay is free software licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE) for full terms.
