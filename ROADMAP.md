# MultiGridPlay Roadmap

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](ROADMAP.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](docs/tr/ROADMAP.md)

MultiGridPlay ships in focused, incremental releases. Minor updates (`v0.1.1`, `v0.1.2`, ...) bundle 3–4 cohesive improvements at a time, leading up to broader milestones (`v0.2.0` and beyond).

Planned items below are tracked transparently through GitHub Issues and Milestones.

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

## Planned Backlog (`v0.1.x` → `v0.2.0`)

Priorities for upcoming releases are selected from this backlog and scheduled via GitHub Milestones.

### Layout & Canvas
- [ ] Per-slot pinch-to-zoom and pan
- [ ] Per-slot 90° rotation and horizontal/vertical mirror flip
- [ ] 6-slot / 9-slot (3×3) grid for tablets and high-end devices

### Audio Controls
- [ ] Master Mute and Master Volume control
- [ ] Audio track selector (multi-audio containers) and audio delay offset (`±ms`)

### Playback, Gestures & Synchronization
- [ ] Frame-by-frame stepping (`-1` / `+1` frame)
- [ ] A–B segment loop repeat
- [ ] Global playback speed sync
- [ ] Touch gestures (double-tap left/right to seek) and Touch Lock

### Files, Sessions & Usability
- [ ] Open directly from the Android Share sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
- [ ] Per-slot playlist queue and shuffle mode
- [ ] Save and restore grid presets with volume and timestamps (via persistable SAF URIs)
- [ ] Resume last playback position per video

### Subtitles, Tools & Diagnostics
- [ ] Single-slot or full-grid frame snapshot export
- [ ] Optional per-slot brightness and visual adjustments
- [ ] Optional background audio playback toggle
- [ ] Optional offline side-by-side MP4 collage export (Media3 Transformer)
- [ ] Optional technical stats overlay (resolution, FPS, HW/SW decoder indicator)

---

[← Back to README](README.md)
