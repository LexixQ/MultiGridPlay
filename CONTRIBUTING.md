# Contributing to MultiGridPlay

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](CONTRIBUTING.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](docs/tr/CONTRIBUTING.md)

Contributions, bug reports, device compatibility notes, and translations are welcome!

## Design Principles

Please keep these core invariants intact in every pull request:

1. **Strictly Offline:** MultiGridPlay must never introduce `android.permission.INTERNET`, analytics, telemetry, or ad SDKs.
2. **Scoped File Access:** Local files should be opened through Android's Storage Access Framework (`OpenDocument`, `OpenMultipleDocuments`, or Share Intents) rather than requesting broad storage permissions.
3. **Simultaneous Mixed Audio:** Every `ExoPlayer` instance must keep `handleAudioFocus = false` so active slots never pause or duck each other.
4. **Testable Pure State:** Keep layout math, slot state transitions, audio clamping, and formatting inside pure Kotlin models under `dev.lexix.multigridplay.model` with JUnit 4 coverage.

## Development Workflow

1. Fork the repository and create a branch from `main` (for example, `feat/audio-solo` or `fix/seekbar-sync`).
2. Follow [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `refactor:`, `docs:`, `test:`, `chore:`).
3. Verify locally before opening a pull request:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
4. Open a Pull Request describing the change, how it was tested, and verify that all CI checks (tests, lint, and the automated `aapt2` permission check) pass.

## Reporting Issues & Suggesting Features

- For bugs, use the **Bug Report** template and include your Android version, device/ROM (e.g. Nothing OS 3.2, Pixel Android 15), layout mode, and video resolution/codec if relevant.
- For new ideas, use the **Feature Request** template or comment on an existing item in [ROADMAP.md](ROADMAP.md).

## License

By contributing to MultiGridPlay, you agree that your contributions will be licensed under the **GNU General Public License v3.0** (see [LICENSE](LICENSE)).

---

[← Back to README](README.md)
