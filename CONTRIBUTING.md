# Contributing to MultiGridPlay

Thank you for your interest in contributing to **MultiGridPlay**!

## Core Project Invariants (Non-Negotiable)

Every pull request must preserve these privacy and reliability invariants:

1. **Zero Network Access:** Never add `android.permission.INTERNET` or any analytics, telemetry, crash-reporting, or ad SDK.
2. **Zero Broad Storage / Invasive Permissions:** Never add `CAMERA`, `RECORD_AUDIO`, `READ_MEDIA_VIDEO`, `READ_EXTERNAL_STORAGE`, or `WRITE_EXTERNAL_STORAGE`. All user file access must go through Android's Storage Access Framework (`OpenDocument` / `OpenMultipleDocuments` / Share Intents).
3. **Pure Logic Testability:** Keep layout, state transitions, audio/volume math, and formatting in pure Kotlin models under `dev.lexix.multigridplay.model` with JUnit 4 coverage.
4. **No Regressions on Simultaneous Audio:** Every `ExoPlayer` instance must keep `handleAudioFocus = false` so concurrent playback never pauses or ducks sibling slots.

## Development Workflow

1. Fork the repository and create a topic branch from `main` (e.g. `feat/audio-solo` or `fix/seekbar-jitter`).
2. Follow [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `refactor:`, `docs:`, `test:`, `chore:`).
3. Run all local checks before opening a pull request:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
4. Open a Pull Request describing the user-facing change, how you tested it, and confirm all CI checks (including the automated `aapt2` permission gate) pass.

## Reporting Bugs & Suggesting Features

- Use the **Bug Report** template and include your Android version, device model/ROM (e.g. Nothing OS 3.2, Pixel Android 15), layout mode, and video resolution/codec if relevant.
- Use the **Feature Request** template or comment on existing Roadmap issues.

## License

By contributing to MultiGridPlay, you agree that your contributions will be licensed under the **GNU General Public License v3.0** (see [LICENSE](LICENSE)).
