# Changelog

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](CHANGELOG.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](docs/tr/CHANGELOG.md)

All notable changes to **MultiGridPlay** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.1] - 2026-12-22

### Added
- **Asymmetric focus layouts:** `1 large + 2 small` (`TRIPLE_FOCUS_TOP` / `TRIPLE_FOCUS_LEFT`) and `1 large + 3 small` (`QUAD_FOCUS_TOP` / `QUAD_FOCUS_LEFT`) accessible via the layout variant button, with automatic portrait/landscape adaptation.
- **Draggable split dividers:** Live touch-draggable divider handles across all 2-, 3-, and 4-slot layouts with safe ratio clamping and double-tap reset to default proportions.
- **Zero-reload slot swap:** Swap any two slots via the per-slot `⇄` control or long-press; transfers active `ExoPlayer` instances between `PlayerView`s without pausing, reloading, or losing playback position/audio/subtitle state.
- **Per-slot subtitles (`CC`):** Select embedded subtitle tracks or load external `.srt`, `.ass`, `.ssa`, `.vtt`, and `.ttml` files independently per slot via Android's document picker while preserving current playback position.
- Unit tests expanded to 13 cases covering asymmetric cycling, divider ratio clamping/reset, slot swapping, and subtitle MIME resolution.

## [0.1.0] - 2026-12-22

### Added
- Multi-slot local video playback supporting **1**, **2** (vertical/horizontal), **3** (vertical/horizontal), and **4** (2×2) layouts inside a single persistent `ConstraintLayout`.
- Simultaneous mixed audio playback across all active slots using independent Jetpack Media3 `ExoPlayer` instances with `handleAudioFocus = false`.
- Per-slot overlay controls for play/pause, timeline seeking, independent volume (`0%`–`100%`), mute toggle with volume memory, loop, playback speed (`0.5x`–`2x`), fit/fill resize, solo maximize, replace, and close.
- Global top bar with layout switcher, vertical/horizontal flip for 2 and 3 layouts, multi-video picker (`OpenMultipleDocuments`), Play All, Pause All, Restart All (`00:00`), Immersive Fullscreen mode, and privacy overview.
- Automatic hardware-to-software decoder fallback (`DefaultRenderersFactory.setEnableDecoderFallback(true)`) for concurrent high-resolution playback.
- Offline-only manifest with no `INTERNET` or broad storage permissions, enforced via automated CI `aapt2` verification.
- English (default) and Turkish (`tr`) localization.
- JUnit 4 unit test suite covering layout transitions, solo focus, multi-file assignment, volume/mute clamping, speed cycling, and timestamp formatting.

---

[← Back to README](README.md)
