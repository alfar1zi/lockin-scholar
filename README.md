# Lock-In OS

Native Android study, adaptive testing, and scholarship preparation companion built with Kotlin, Jetpack Compose, Room, DataStore, and on-device signal processing.

## Key Capabilities

- **Calm Warm Sage & Linen UI**: Low-glare light mode default (`#F4F5F0` / `#4A6B5D`) paired 1:1 with Deep Moss night mode (`#161A17` / `#7BA190`), tabular-nums Pomodoro ring, and smooth phase transitions.
- **Adaptive Learning Engine (BKT + FSRS)**: 6-step initial diagnostic placement, Bayesian Knowledge Tracing mastery per skill, forgetting-curve spaced review queue, and prerequisite gating across Math, Physics, Speaking, and Academic Writing.
- **On-Device Detection Engines**:
  - Real-time oral DSP analyzer with anti-drift noise tracking, AC hum rejection, stumble/filler cadence detection, and 8-factor Speaking evaluation.
  - Interactive math/physics scratchpad with chronological eraser replay, ML Kit OCR math normalization, and recursive-descent symbolic arithmetic checking.
  - 8-factor Academic Writing evaluator for IELTS Task 2 and Research statements.
- **Zero-Data-Loss Auto-Update (GitHub Releases)**:
  - Automatically checks `releases/latest` on `alfar1zi/lockin-scholar`.
  - Verifies ZIP/APK magic bytes and SHA-256 against `checksums.txt` before opening Android's Package Installer.
  - Runs `PRAGMA wal_checkpoint(FULL)` and saves an automatic pre-update JSON snapshot so Room tables and DataStore preferences stay intact.
  - Blocks installation while a Pomodoro timer or Speaking recording is active.

## Releasing a New Version

1. Commit your changes on `main`.
2. Create and push a SemVer tag:
   ```bash
   git tag -a v2.1.0 -m "Lock-In OS v2.1.0"
   git push origin v2.1.0
   ```
3. GitHub Actions runs all unit tests, computes a monotonic `versionCode` (`major * 10000 + minor * 100 + patch`), signs the Release APK with the permanent repository signing secrets, generates `checksums.txt`, and publishes the GitHub Release.
4. Installed copies of Lock-In OS automatically detect the new release and offer a safe in-place update.

## Local Build & Verification

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

Release signing reads `LOCKIN_KEYSTORE_PATH`, `LOCKIN_KEYSTORE_PASSWORD`, `LOCKIN_KEY_ALIAS`, and `LOCKIN_KEY_PASSWORD` from environment variables (or `~/.lockin-signing/signing.properties` locally). Never commit keystores or signing credentials.
