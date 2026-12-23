# Changelog

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](CHANGELOG.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](docs/tr/CHANGELOG.md)

All notable changes to **MultiGridPlay** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.2.2] - 2026-12-24

### Added
- **Per-Slot Stereo L/R Balance / Panning:** Route any slot's stereo audio to the Left channel, Right channel, or anywhere in between inside `AudioTuneDialog` (`L` / `C` / `R` presets + slider with center detent), processed live in `VolumeBoostAudioProcessor` while remaining bit-exact pass-through when centered and unboosted.
- **Sleep Timer with 10-Second Fade-Out:** Set `15` / `30` / `45` / `60 min` or custom (`1–480 min`) sleep timers (`SleepTimerDialog`, `SleepTimerState`) with a live top-bar countdown badge, smooth linear 10-second audio fade-out (including screen-off Background Audio), and automatic pause of all slots.
- **In-App Screen Orientation Lock:** Switch between `Auto`, `Portrait`, and `Landscape` lock from Settings, `⋯ Tools`, or a pinnable top-bar shortcut without changing system auto-rotate.
- **Auto-Restore Last Session:** Automatically snapshots your active grid, split ratios, audio balance, sync lock, playlists, and timestamps on exit (`LastSessionStore`) and restores readable clips paused on next startup (toggleable in Settings, with one-tap clear).
- **Reorderable Top-Bar Shortcuts:** Customize both which shortcuts appear in the top bar AND their exact left-to-right order (`▲` / `▼` arrows + Reset Default Bar in Settings).
- **Offline Backup Export / Import:** Export and restore settings, custom toolbar layout, timeline bookmarks, resume timestamps, and last-session snapshot to a single local UTF-8 file via Android SAF (`AppBackupCodec`).
- **R8 Code & Resource Shrinking + Safe Low-RAM Guard:** Enabled `isMinifyEnabled = true` and `isShrinkResources = true` with tailored `proguard-rules.pro` rules, plus a non-disruptive `onTrimMemory` guard that saves resume timestamps and releases decoders only for hidden, paused slots.
- **6 New In-App UI Languages (8 Total):** Added German (`de`), Spanish (`es`), French (`fr`), Russian (`ru`), Brazilian Portuguese (`pt-rBR`), and Japanese (`ja`) alongside English and Turkish, plus Android 13+ per-app language picker support (`locales_config.xml`).
- Unit test suite expanded to 39 tests (`V022FeaturesTest` covering stereo PCM16 channel isolation, sleep timer fade curve, orientation/toolbar reordering, and offline backup round-trip).

### Changed
- Replaced manual named Workspace Presets dialog with automatic Last Session persistence and consolidated session/resume controls inside Settings.

## [0.2.1] - 2026-12-23

### Added
- **Streamlined Customizable Top Bar & `⋯ Tools` Menu:** Secondary tools are neatly grouped into a labeled `⋯ Tools` drawer (`ToolsDrawerDialog`) while users can pin or unpin individual top-bar shortcuts from Settings.
- **In-App Settings & Live Accent Themes:** Configure double-tap seek duration (`5s` / `10s` / `15s`), startup grid layout (`1`–`9`), subtitle font size (`Small`–`XL`), default loop behavior, and live accent theme (`Nothing Red`, `Monochrome`, `Blue`, `Emerald`, `Material You`) without restarting playback (`AppSettingsStore`, `SettingsDialog`, `ThemeAccentHelper`).
- **Opt-In Headset Disconnect Auto-Pause & Media Buttons:** Toggleable `ACTION_AUDIO_BECOMING_NOISY` auto-pause and platform `MediaSession` lockscreen/headset controls (`MediaButtonController`).
- **Opt-In Smart Audio Ducking:** Designate any slot as Audio Lead inside its Audio & Sync dialog; subsampled live PCM RMS metering (`VolumeBoostAudioProcessor`) smoothly ducks non-lead slots to `25%` during speech and releases smoothly afterward (`AudioDuckingEnvelope`).
- **Split-Wipe Before/After Comparison Mode:** Stack Slot 1 & Slot 2 full-frame with a live draggable vertical curtain (`dividerWipe` + `clipBounds`) for side-by-side comparison.
- **Folder Auto-Fill (`OpenDocumentTree`) & Timeline Bookmarks:** Pick any folder via Android SAF to auto-fill the grid in name order or shuffled (`FolderVideoScanner`), and save/jump to multi-slot timestamp bookmarks (`BookmarkStore`, `BookmarksDialog`).
- **Expanded Speed Range (`0.25x`–`4x`):** Added `0.25x`, `0.75x`, `3x`, and `4x` steps for both per-slot and Global Speed Sync.
- **Foldable Hinge Support & Hardware Keyboard Shortcuts:** Hinge-aware dual split alignment via `androidx.window:window:1.3.0` (`FoldableHingeCalculator`) and full keyboard/D-Pad controls (`Space`, `←`/`→`, `Shift+←`/`→`, `M`, `F`, `L`, `C`, `S`, `R`, `[`/`]`, `1/2/3/4/6/9`).
- **F-Droid / IzzyOnDroid Fastlane Metadata:** Added complete `fastlane/metadata/android/en-US` and `tr-TR` listings, changelogs, and screenshots.
- Unit test suite expanded to 35 tests (`MultiPlayerStateTest`, `SyncAndAudioFeaturesTest`, `V020FeaturesTest`, `V021FeaturesTest`).

## [0.2.0] - 2026-12-23

### Added
- **Pinch-to-Zoom & Pan + 90° Rotation & Mirror Flip:** Per-slot `1.0x`–`4.0x` pinch zoom with clamped drag pan, 90° step rotation, horizontal/vertical mirror flip, and one-tap transform reset (`VideoTransformState`).
- **6-Slot & 9-Slot Grids:** Expanded persistent slot engine from 4 to 9 slots with `SIX_PORTRAIT` (2×3), `SIX_LANDSCAPE` (3×2, auto-adapting on rotation), and `NINE` (3×3), all supporting live draggable split dividers and zero-reload swap.
- **Master Mute, Master Volume & Global Speed Sync:** Top-bar Master Mute toggle, Master Volume slider (`0%`–`100%`) scaling all slots, and one-tap Global Speed Sync (`0.5x`–`2x`) in the master bar.
- **Multi-Audio Track Selector & Live `±ms` Audio Sync Delay:** Per-slot audio track picker (`TrackSelectionOverride`) and live `-2000ms`..`+2000ms` audio-video sync offset via custom `MediaCodecVideoRenderer` presentation timing (`AudioTuneDialog`).
- **Frame-by-Frame Stepping & A–B Segment Loop:** Exact `-1f` / `+1f` frame stepping (`SeekParameters.EXACT`) and 3-state A–B loop repeat per slot.
- **Double-Tap Seek Gestures & Touch Lock:** Double-tap left/right (`-5s` / `+5s`) with animated HUD feedback, center double-tap play/pause or zoom reset, and a full-screen Touch Lock shield unlocked by hold or double-tap.
- **Android Share Sheet Integration:** Open 1–9 videos directly from Gallery or file managers via `ACTION_SEND`, `ACTION_SEND_MULTIPLE`, and `ACTION_VIEW`.
- **Per-Slot Playlist Queue & Shuffle:** Queue multiple videos per slot with automatic advancement, shuffle mode, prev/next navigation, and item removal (`PlaylistDialog`).
- **Workspace Presets & Auto-Resume:** Persistable SAF URI permissions powering complete session save/load (`WorkspacePresetStore`) and automatic per-video resume timestamps (`PlaybackResumeStore`).
- **Optional Background / Screen-Off Audio:** Opt-in `mediaPlayback` foreground service (`BackgroundAudioService`) allowing mixed multi-video audio to keep playing when switching apps or turning off the screen.
- **Offline Grid MP4 Collage Export:** Hardware-encoded offline MP4 grid export using Jetpack Media3 `Transformer`, `Composition`, and `VideoCompositorSettings` saved via Android's document creator (`CollageExporter`).
- Unit test suite expanded to 28 tests (`MultiPlayerStateTest`, `SyncAndAudioFeaturesTest`, `V020FeaturesTest`).

## [0.1.2] - 2026-12-23

### Added
- **One-tap Audio Solo:** Tap the headphones icon in any slot's header to listen exclusively to that slot while preserving every other slot's saved volume and mute state; tap again or tap the top-bar badge to restore all levels. Automatically follows slot swaps and clears when the solo slot is hidden or closed.
- **Per-slot Software Volume Boost (`100%`–`200%`):** Custom Media3 `VolumeBoostAudioProcessor` (`BaseAudioProcessor`) attached to each slot's `DefaultAudioSink` with up to `+12 dB` gain and C1-continuous soft-knee limiting to boost quiet recordings without harsh digital clipping or `AudioEffect` HAL quirks. Includes amber visual feedback and a `100%` detent on the volume slider.
- **Master Seek & Synchronized Jump Bar:** Toggleable bottom timeline bar scrubbing all visible loaded videos together with quick `-10s`, `-5s`, `+5s`, and `+10s` jumps.
- **Multi-Cam Reference Offset Lock:** Capture live playback time offsets between 2–4 videos relative to a reference slot, fine-tune non-reference cameras in `±0.2s` / `±1.0s` steps (`SyncOffsetDialog`), and play/pause, scrub, jump, or restart to the earliest synchronized start in lockstep with cooldown-guarded drift recovery.
- Unit test suite expanded to 20 tests (`MultiPlayerStateTest` + `SyncAndAudioFeaturesTest`).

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
