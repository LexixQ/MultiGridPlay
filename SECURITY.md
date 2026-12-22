# Security & Privacy Policy

## Privacy Architecture

MultiGridPlay is engineered as a **strictly offline** local video player:

- **No network capability:** `android.permission.INTERNET` is explicitly removed via `tools:node="remove"` in `AndroidManifest.xml` and verified on every CI build and release using `aapt2 dump permissions`.
- **No camera, microphone, or gallery scanning permissions:** Files are opened only when explicitly selected by the user through Android's system document picker (Storage Access Framework).
- **No backup leakage:** `android:allowBackup="false"` is enforced in the application manifest.
- **No hidden metadata blocks:** Release builds disable Play dependency info blocks (`dependenciesInfo.includeInApk = false`) and VCS metadata embedding (`vcsInfo.include = false`).

## Supported Versions

Security fixes are applied to the latest `0.1.x` release on the `main` branch.

## Reporting a Vulnerability

If you discover a security issue, permission leak, or crash vulnerability:

1. **Do not** open a public issue with exploit details.
2. Report it privately through **GitHub Security Advisories** on the `LexixQ/MultiGridPlay` repository (`Security > Advisories > Report a vulnerability`).
3. Include steps to reproduce, Android version, and affected app version.
