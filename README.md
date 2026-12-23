# MultiGridPlay

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](README.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](docs/tr/README.md)

[![CI](https://github.com/LexixQ/MultiGridPlay/actions/workflows/ci.yml/badge.svg)](https://github.com/LexixQ/MultiGridPlay/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84.svg)](https://developer.android.com/)
[![Offline Only](https://img.shields.io/badge/Network-100%25%20Offline-22C55E.svg)](#privacy--architecture)

**Play 1, 2, 3, or 4 local videos simultaneously on Android with mixed audio — completely offline, ad-free, and open source.**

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

## Features (`v0.1.2`)

- **Flexible & Asymmetric Layouts (`1` / `2` / `3` / `4`):**
  - `1` — Single fullscreen slot
  - `2` — Dual split (top/bottom or side-by-side)
  - `3` — Triple equal split **or** asymmetric **1 large + 2 small** focus layout
  - `4` — 2×2 quad grid **or** asymmetric **1 large + 3 small** focus layout
  - Auto-adapts on portrait/landscape rotation, with one-tap layout style cycling.
- **Draggable Split Dividers:** Drag any split handle in real time to customize pane ratios (e.g. `70/30`), and double-tap a handle to reset to default proportions.
- **Zero-Reload Slot Swap:** Tap `⇄` in any slot's top bar or long-press any slot, then tap another slot to swap positions instantly without pausing or restarting playback.
- **Seamless Layout & Rotation Changes:** All 4 slots stay mounted in a single `ConstraintLayout` (`TextureView`-backed `PlayerView`), so switching layouts or rotating the phone never reloads or interrupts active playback.
- **Independent Per-Slot Controls (tap any video to toggle):**
  - Play / Pause and timeline seekbar
  - Independent volume slider (`0%`–`200%` with per-slot software **Volume Boost** up to `+12 dB` soft-limited) and Mute toggle with volume memory
  - **One-tap Audio Solo (`🎧`):** listen exclusively to one slot while silencing others, then toggle back to restore every slot's exact previous volume
  - **Per-slot subtitles (`CC`):** select embedded subtitle tracks or load external `.srt`, `.ass`, `.ssa`, `.vtt`, or `.ttml` files independently without resetting playback position
  - Loop toggle (enabled by default for continuous playback)
  - Playback speed (`0.5x`, `1x`, `1.25x`, `1.5x`, `2x`)
  - Aspect mode toggle (`Fit` / `Crop Fill`)
  - Swap slot position (`⇄`), Solo maximize, replace, or clear video
- **Global Top Bar & Master Seek Bar:** Multi-video picker (automatically expands layout when selecting 2, 3, or 4 clips), Play All, Pause All, Restart All (`00:00`), toggleable **Master Seek Bar** with synchronized scrubbing and `±5s` / `±10s` jumps, **Multi-Cam Reference Offset Lock** (capture live time offsets between cameras, fine-tune in `±0.2s` / `±1s` steps, and seek/play/restart in lockstep), Immersive Fullscreen mode, and an in-app privacy summary.
- **Decoder Fallback:** `DefaultRenderersFactory.setEnableDecoderFallback(true)` falls back to software decoding automatically if concurrent high-resolution streams exceed device hardware codec limits.
- **Automatic Localization:** English (default) and Turkish (`tr`) based on system language.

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
uses-permission: name='android.permission.ACCESS_NETWORK_STATE'
permission: dev.lexix.multigridplay.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
uses-permission: name='dev.lexix.multigridplay.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
```
*(Note: `ACCESS_NETWORK_STATE` is merged by AndroidX Media3's bandwidth observer and cannot open sockets or transmit data without `INTERNET`; `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` is AndroidX's internal signature-level local broadcast permission.)*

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
