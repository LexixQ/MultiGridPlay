# Changelog

All notable changes to **MultiGridPlay** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.0] - 2026-12-22

### Added
- Multi-slot local video playback supporting **1**, **2** (vertical/horizontal), **3** (vertical/horizontal), and **4** (2×2) layouts in a single persistent `ConstraintLayout`.
- Simultaneous mixed audio playback across all active slots via independent Jetpack Media3 `ExoPlayer` instances with `handleAudioFocus = false`.
- Per-slot tap overlay with independent play/pause, timeline scrubbing, `0%`–`100%` volume slider, mute toggle with volume memory, loop toggle, playback speed (`0.5x`, `1x`, `1.25x`, `1.5x`, `2x`), fit/fill resize mode, solo maximize, replace, and close actions.
- Global top control bar with layout switcher, orientation flip for 2/3 layouts, multi-video system picker (`OpenMultipleDocuments`), Play All, Pause All, Restart All (`00:00`), Immersive Fullscreen mode, and Privacy info dialog.
- Automatic hardware-to-software decoder fallback (`DefaultRenderersFactory.setEnableDecoderFallback(true)`) for concurrent high-resolution streams.
- Strict zero-invasive-permissions manifest (no `INTERNET`, `CAMERA`, `RECORD_AUDIO`, or broad storage permissions) verified automatically in CI.
- English (default) and Turkish (`tr`) localization.
- JUnit 4 unit test suite covering layout transitions, solo focus, multi-file assignment, volume/mute clamping, speed cycling, and timestamp formatting.
