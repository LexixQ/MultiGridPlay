# MultiGridPlay Roadmap

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](ROADMAP.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](docs/tr/ROADMAP.md)

MultiGridPlay ships in focused, incremental releases. Minor updates (`v0.1.1`, `v0.1.2`, ...) bundle 3–4 cohesive improvements at a time, leading up to broader milestones (`v0.2.0` and beyond).

Planned items below are tracked transparently through GitHub Issues and Milestones.

---

## `v0.2.2` — Stereo L/R Pan, Sleep Timer, Orientation Lock, Auto-Restore, R8, Offline Backup & 8 Languages (Shipped)
- [x] Per-slot **Stereo L/R Balance / Panning** inside `VolumeBoostAudioProcessor` (`L` / `C` / `R` chips + slider) for dual-stream headphone listening
- [x] **Sleep Timer** (`15` / `30` / `45` / `60 min` + custom) with live top-bar countdown badge and smooth 10-second linear audio fade-out
- [x] **In-App Screen Orientation Lock** (`Auto` / `Portrait` / `Landscape`) from Settings, `⋯ Tools`, or pinnable top-bar shortcut
- [x] **Auto-Restore Last Session** replacing manual named presets — automatically saves active grid/audio/positions on exit and restores paused on next startup
- [x] **Customizable Top-Bar Button Order** (`▲` / `▼` reorder + pin toggles + reset default bar inside Settings)
- [x] **R8 Code & Resource Shrinking** (`isMinifyEnabled = true`, `isShrinkResources = true`) and non-disruptive `onTrimMemory` low-RAM guard for hidden paused slots
- [x] **Offline Backup Export / Import** via Android SAF (`AppBackupCodec` covering settings, toolbar order/pins, bookmarks, resume map, and last session)
- [x] **8 In-App UI Languages** (`en`, `tr`, `de`, `es`, `fr`, `ru`, `pt-rBR`, `ja`) with Android 13+ `locales_config.xml` support

---

## `v0.2.1` — Customizable Toolbar, Settings, Smart Ducking, Split-Wipe, Foldables & Fastlane (Shipped)
- [x] Streamlined top bar with consolidated `⋯ Tools` menu and customizable pinned shortcuts
- [x] In-app Settings dialog (accent themes including Material You, double-tap seek step, startup layout, subtitle size, default loop)
- [x] Opt-in headset disconnect auto-pause (`ACTION_AUDIO_BECOMING_NOISY`) and lockscreen/headset media buttons (`MediaSession`)
- [x] Opt-in Smart Audio Ducking (lead slot smoothly lowers other slots while speaking)
- [x] Split-Wipe before/after curtain comparison mode for Slot 1 & Slot 2
- [x] SAF Folder auto-fill (`OpenDocumentTree`, ordered or shuffled), Timeline Bookmarks, and expanded `0.25x`–`4x` playback speed range
- [x] Foldable hinge-aware dual split (`Jetpack WindowManager`) and hardware keyboard / D-Pad shortcuts
- [x] F-Droid / IzzyOnDroid Fastlane metadata (`en-US` & `tr-TR` listings, changelogs, and screenshots)

---

## `v0.2.0` — Pro Grid, Gestures, Playlists, Presets, Background Audio & Collage Export (Shipped)
- [x] Per-slot pinch-to-zoom (`1x`–`4x`) & drag pan, 90° rotation, and horizontal/vertical mirror flip
- [x] 6-slot (`2×3` / `3×2`) and 9-slot (`3×3`) grid layouts with draggable dividers
- [x] Master Mute & Master Volume (`0%`–`100%`) plus Global Speed Sync across all visible slots
- [x] Multi-audio track selector and real-time `±ms` audio sync delay (`-2000ms` to `+2000ms`)
- [x] Frame-by-frame stepping (`-1f` / `+1f`), A–B segment loop, double-tap `±5s` gestures, and Touch Lock
- [x] Android Share Sheet integration (`ACTION_SEND` / `ACTION_SEND_MULTIPLE` / `ACTION_VIEW`)
- [x] Per-slot playlist queues with auto-advance, shuffle, prev/next, and item management
- [x] Workspace Presets (full session save/restore) and automatic per-video Resume position
- [x] Optional Background / Screen-Off Audio playback (`mediaPlayback` foreground service)
- [x] Offline grid MP4 collage export powered by Jetpack Media3 Transformer (`VideoCompositorSettings`)

---

## `v0.1.2` — Audio Solo, Volume Boost, Master Seek & Multi-Cam Sync (Shipped)
- [x] One-tap **Audio Solo** per slot (silence other slots without losing their saved volume/mute state, plus 1-tap release pill in the top bar)
- [x] Per-slot software **Volume Boost (`100%`–`200%`)** via custom Media3 `BaseAudioProcessor` (`+12 dB` soft-knee limiter, bit-exact pass-through at `<= 100%`)
- [x] Toggleable **Master Seek Bar** with synchronized timeline scrubbing and `±5s` / `±10s` jumps across all visible slots
- [x] **Multi-Cam Reference Offset Lock** capturing live time deltas between cameras with `±0.2s` / `±1s` fine-tuning, lockstep play/pause/seek/restart, and drift guard

---

## `v0.1.1` — Layouts, Resizing, Swap & Subtitles (Shipped)
- [x] Asymmetric focus layouts (`1 large + 2 small` and `1 large + 3 small`, auto-adapting on portrait/landscape rotation)
- [x] Draggable split dividers for custom proportions (e.g. `70/30`) with double-tap reset
- [x] Zero-reload slot swap via top-bar `⇄` button or long-press
- [x] Per-slot subtitle support (embedded container tracks + external `.srt`, `.ass`, `.ssa`, `.vtt`, `.ttml` via SAF)

---

## `v0.1.0` — Initial Release (Shipped)
- [x] Symmetric split layouts: `1`, `2` (vertical/horizontal), `3` (vertical/horizontal), and `4` (2×2)
- [x] Automatic orientation adaptation and manual flip for `2` and `3` layouts
- [x] Simultaneous multi-video playback with mixed audio (`handleAudioFocus = false`)
- [x] Per-slot independent play/pause, seekbar, volume slider (`0%`–`100%`), mute memory, loop, speed (`0.5x`–`2x`), fit/fill resize, and solo maximize
- [x] Global Play All, Pause All, Restart All (`00:00`), Multi-Picker, and Immersive Fullscreen mode
- [x] Automatic hardware-to-software decoder fallback for concurrent high-resolution streams
- [x] Strictly offline architecture (no `INTERNET` or broad storage permissions) with automated CI verification
- [x] English (default) and Turkish (`tr`) localization

---

## Planned Backlog (`v0.2.x` → `v0.3.0`)

Priorities for upcoming releases are selected from this backlog and scheduled via GitHub Milestones.

### Community & Distribution
- [ ] Optional first-launch quick-tip card for discoverability of gestures and multi-audio controls
- [ ] Community F-Droid / IzzyOnDroid submission and reproducible build verification

---

[← Back to README](README.md)
