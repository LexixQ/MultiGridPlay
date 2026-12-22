# MultiGridPlay

[![CI](https://github.com/LexixQ/MultiGridPlay/actions/workflows/ci.yml/badge.svg)](https://github.com/LexixQ/MultiGridPlay/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84.svg)](https://developer.android.com/)
[![Zero Internet Permission](https://img.shields.io/badge/INTERNET%20Permission-None-22C55E.svg)](#privacy--zero-invasive-permissions)

**Play 1, 2, 3, or 4 local videos simultaneously on Android with mixed audio — 100% offline, open source, ad-free, and zero invasive permissions.**

Built for Android devices that do not ship an OEM "Multi Sound" feature (such as **Nothing OS**, Google Pixel, and stock AOSP ROMs), and designed to work smoothly across Android 8.0 through Android 15+.

---

## Why MultiGridPlay?

On stock Android and Nothing OS, opening two videos side-by-side in split-screen triggers Android's **Audio Focus** system: the second player requests exclusive focus and forces the first video to pause or mute. On Android 15, legacy `appops TAKE_AUDIO_FOCUS` workarounds also stopped working reliably due to `AudioService` hardening.

Meanwhile, most existing multi-video apps on commercial app stores are closed-source, ad-heavy, and silently granted `INTERNET` access alongside full gallery read permissions.

**MultiGridPlay** solves both problems cleanly:
- Each slot runs an independent **Jetpack Media3 (ExoPlayer)** instance with `handleAudioFocus = false`, letting Android's `AudioFlinger` mix all active video audio streams concurrently without pausing each other.
- Every video is opened exclusively through Android's **Storage Access Framework** (`OpenDocument` / `OpenMultipleDocuments`), with **no `INTERNET` permission** and **no broad storage/gallery scan permissions**.

---

## Features (`v0.1.0`)

- **Flexible Split Layouts (`1` / `2` / `3` / `4`):**
  - `1` — Single fullscreen view
  - `2` — Dual split (top/bottom in portrait, side-by-side in landscape, plus manual flip)
  - `3` — Triple split (3 equal rows in portrait, 3 equal side-by-side columns in landscape, plus manual flip)
  - `4` — 2×2 quad grid
- **Seamless Transitions & Rotation:** All 4 slots live in a persistent `ConstraintLayout` (`TextureView`-backed `PlayerView`), so switching layouts or rotating your phone never reloads or interrupts playing videos.
- **Simultaneous Mixed Audio:** Play up to 4 videos at once without one pausing or ducking another.
- **Independent Per-Slot Controls (tap any video to toggle):**
  - Play / Pause & timeline seekbar
  - Independent volume slider (`0%`–`100%`) & Mute toggle (remembers prior volume)
  - Loop toggle (enabled by default for continuous playback)
  - Playback speed (`0.5x`, `1x`, `1.25x`, `1.5x`, `2x`)
  - Aspect mode toggle (`Fit` / `Crop Fill`)
  - Solo maximize (expand any slot to fullscreen and restore back to your grid with one tap)
  - Replace or close slot
- **Global Top Bar:** Multi-video picker (auto-expands layout when picking 2, 3, or 4 clips), Play All, Pause All, Restart All (`00:00`), Immersive Fullscreen mode, and built-in Privacy summary dialog.
- **Hardware Decoder Resilience:** `DefaultRenderersFactory.setEnableDecoderFallback(true)` automatically falls back to software decoding if concurrent high-resolution streams exceed device hardware codec limits.
- **Localization:** English (default) and Turkish (`tr`), selected automatically by system language.

---

## Privacy & Zero Invasive Permissions

MultiGridPlay enforces a strict privacy boundary in `AndroidManifest.xml` and verifies it automatically in **CI on every build** via `aapt2 dump permissions`:

- `android.permission.INTERNET` — **Explicitly removed** (`tools:node="remove"`). The app cannot transmit a single byte over any network.
- `android.permission.CAMERA` & `RECORD_AUDIO` — **Explicitly removed**.
- `READ_MEDIA_VIDEO`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` — **Explicitly removed**. Read access is strictly scoped to files you manually pick via Android's system document picker.
- `android:allowBackup="false"` — Cloud backup disabled.
- `dependenciesInfo { includeInApk = false }` & `vcsInfo { include = false }` — No proprietary Play metadata blocks embedded in release APKs.

Expected output of `aapt2 dump permissions MultiGridPlay-v0.1.0.apk`:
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
2. Optionally verify the checksum against `SHA256SUMS.txt` attached to each release.
3. Install on Android 8.0+ (or track updates automatically using **Obtainium** by pointing it to `https://github.com/LexixQ/MultiGridPlay`).

---

## Building from Source

### Requirements
- JDK 21 (or JDK 17+)
- Android SDK Platform 35 (`compileSdk = 35`, `minSdk = 26`)

### Commands
```bash
# Run unit tests
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug

# Build debug APK
./gradlew assembleDebug
```

For signed release builds, provide signing credentials via environment variables (`SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) or an untracked `.local-keystore/keystore.properties` file, then run:
```bash
./gradlew assembleRelease
```

---

## Roadmap

MultiGridPlay is actively developed in small, focused batches (`v0.1.1`, `v0.1.2`, ..., `v0.2.0`). See [**ROADMAP.md**](ROADMAP.md) for the planned milestones and upcoming features, or browse open [Issues](https://github.com/LexixQ/MultiGridPlay/issues).

---

## Contributing

Bug reports, device compatibility reports (especially across different OEM skins and SoC decoder limits), translations, and pull requests are welcome. Please read [**CONTRIBUTING.md**](CONTRIBUTING.md) first.

---

## License

Copyright (C) 2026 **Lexix**.

MultiGridPlay is free software licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for full terms.
