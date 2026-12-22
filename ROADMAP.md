# MultiGridPlay Roadmap

MultiGridPlay ships focused, incremental releases. Minor patch releases (`v0.1.1`, `v0.1.2`, ...) bundle 3–4 cohesive improvements at a time, leading up to broader feature milestones (`v0.2.0` and beyond).

Every planned item below is intended to be tracked transparently via GitHub Issues and Milestones.

---

## `v0.1.0` — Initial Public Release (Current)
- [x] Symmetric grid layouts: `1`, `2` (vertical/horizontal), `3` (vertical/horizontal), and `4` (2×2)
- [x] Automatic orientation adaptation + manual flip for `2` and `3` layouts
- [x] Simultaneous multi-video playback with mixed audio (`handleAudioFocus = false`)
- [x] Per-slot independent play/pause, timeline scrubbing, volume slider (`0%`–`100%`), mute memory, loop, playback speed (`0.5x`–`2x`), fit/crop resize, and solo maximize
- [x] Global Play All, Pause All, Restart All (`00:00`), Multi-Picker, and Immersive Fullscreen mode
- [x] Hardware-to-software decoder fallback for concurrent high-res playback
- [x] Zero `INTERNET` / `CAMERA` / `RECORD_AUDIO` / broad storage permissions (SAF-only) + automated CI permission gate
- [x] English (default) & Turkish (`tr`) localization

---

## Planned Batches (`v0.1.x` → `v0.2.0` Candidates)

Feature priorities for upcoming batches (`v0.1.1`, `v0.1.2`, `v0.2.0`) will be selected and scheduled via GitHub Milestones.

### Layout & Canvas
- [ ] Asymmetric focus layouts (`1 large + 2 small`, `1 large + 3 small`)
- [ ] Draggable split dividers (custom proportions, e.g. 70/30)
- [ ] Drag-and-drop / one-tap slot swap
- [ ] Per-slot pinch-to-zoom & pan
- [ ] Per-slot 90° rotation & horizontal/vertical mirror flip
- [ ] 6-slot / 9-slot (3×3) grid for tablets and high-end devices

### Audio Controls
- [ ] One-tap **Audio Solo** (listen to one slot while muting all others, toggle back to restore levels)
- [ ] Master Mute & Master Volume control
- [ ] Software Volume Boost (`100%`–`200%`) for quiet recordings
- [ ] Audio track selector (multi-audio containers) & audio delay offset (`±ms`)

### Playback, Gestures & Synchronization
- [ ] Global synchronized seekbar & `±5s` / `±10s` jump for all active slots
- [ ] Multi-cam reference offset lock (sync clips recorded at different start times)
- [ ] Frame-by-frame stepping (`-1` / `+1` frame)
- [ ] A–B segment loop repeat
- [ ] Global playback speed sync
- [ ] Touch gestures (double-tap left/right to seek) & Touch Lock

### Files, Sessions & Usability
- [ ] Open directly from system Share sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
- [ ] Per-slot playlist queue & shuffle mode
- [ ] Save/restore grid workspaces & playback positions (using persistable SAF URIs — zero broad storage permission)
- [ ] Resume last playback position per clip

### Subtitles, Tools & Diagnostics
- [ ] Per-slot subtitle support (embedded / external `.srt` & `.ass`)
- [ ] Single-slot or full-grid frame snapshot export
- [ ] Optional per-slot brightness / visual adjustment
- [ ] Optional background audio playback toggle
- [ ] Optional offline side-by-side MP4 collage export (Media3 Transformer)
- [ ] Optional technical overlay (resolution, FPS, HW/SW decoder indicator)
