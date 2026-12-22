# Security & Privacy Policy

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](SECURITY.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](docs/tr/SECURITY.md)

## Security & Privacy Model

MultiGridPlay is designed as a **100% offline** local media player with a minimal permission footprint:

- **Zero network capability:** `android.permission.INTERNET` is explicitly absent from the merged manifest and verified automatically on every CI build and release with `aapt2 dump permissions`.
- **Scoped read-only file access:** Files are opened only when explicitly selected by the user through Android's system document picker (Storage Access Framework); broad gallery or external storage permissions are never requested.
- **No cloud backups:** `android:allowBackup="false"` prevents automatic backup extraction of app state.
- **Clean release binaries:** Release APKs exclude Google Play dependency metadata (`dependenciesInfo.includeInApk = false`) and VCS metadata (`vcsInfo.include = false`), and are published alongside `SHA256SUMS.txt`.

## Supported Versions

Security and stability fixes are applied to the latest release on the `main` branch.

## Reporting a Vulnerability

If you discover a security issue, unintended permission addition, or crash vulnerability:

1. **Do not** open a public issue with exploit details.
2. Report it privately using **GitHub Security Advisories** (`Security > Advisories > Report a vulnerability`) on `LexixQ/MultiGridPlay`.
3. Include steps to reproduce, Android version, and affected app version.

---

[← Back to README](README.md)
