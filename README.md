<div align="center">
  <img src="docs/assets/logo.png" alt="Lock-In OS App Logo" width="112" />

  <h1>Lock-In OS</h1>

  <p>
    <strong>Native Android adaptive study engine, multi-modal detection lab, and scholarship execution companion.</strong><br />
    Built for zero-friction daily deep work across Mathematics, Physics, English Speaking, and Academic Writing.
  </p>

  <p>
    <a href="https://github.com/alfar1zi/lockin-scholar/releases/latest">
      <img src="https://img.shields.io/github/v/release/alfar1zi/lockin-scholar?color=4A6B5D&label=Latest%20Release&style=for-the-badge" alt="Latest Release" />
    </a>
    <a href="https://github.com/alfar1zi/lockin-scholar/actions/workflows/release-apk.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/alfar1zi/lockin-scholar/release-apk.yml?label=Release%20CI&style=for-the-badge&color=4E6E80" alt="Release CI" />
    </a>
    <img src="https://img.shields.io/badge/Kotlin-2.0%20%7C%20Compose-4A6B5D?style=for-the-badge" alt="Kotlin and Compose" />
    <img src="https://img.shields.io/badge/Android-API%2026%2B-7D6652?style=for-the-badge" alt="Android API 26+" />
    <img src="https://img.shields.io/badge/Unit%20Tests-44%20Passing-4A6B5D?style=for-the-badge" alt="44 Unit Tests Passing" />
  </p>
</div>

---

## Interface Highlights

Curated views from Android 15 (API 35) showing the **Warm Sage & Linen** light theme (default), **Deep Moss** night mode, calm Pomodoro phase ring, Speaking Lab, 8-factor Academic Writing audit, and BKT cognitive mastery map.

<div align="center">
<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/today-light.png" alt="Today Dashboard Light" width="230" /><br />
      <strong>Today &amp; Live BKT Guidance</strong><br />
      <sub>Warm Sage &amp; Linen (Light Default)</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/today-dark.png" alt="Today Dashboard Dark" width="230" /><br />
      <strong>Night Study Mode</strong><br />
      <sub>Deep Moss 1:1 Low-Glare Mapping</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/focus-pomodoro.png" alt="Pomodoro Focus Ring" width="230" /><br />
      <strong>Calm Pomodoro Ring</strong><br />
      <sub>7dp Stroke, Tabular Nums, 500ms Phase Shift</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/speaking-lab.png" alt="Speaking Lab and Oral DSP" width="230" /><br />
      <strong>Speaking &amp; Oral Math Lab</strong><br />
      <sub>On-Device DSP, Stumble &amp; Filler Detection</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/writing-audit.png" alt="8-Factor Academic Writing Audit" width="230" /><br />
      <strong>8-Factor Writing Audit</strong><br />
      <sub>IELTS Task 2 &amp; Research Essay Diagnostics</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/bkt-mastery.png" alt="BKT Cognitive Mastery Map" width="230" /><br />
      <strong>BKT &amp; Retention Map</strong><br />
      <sub>Mastery Probabilities &amp; Weakness Engine</sub>
    </td>
  </tr>
</table>
</div>

---

## System Architecture

Lock-In OS runs **100% on-device** for all core detection, adaptive modeling, and focus blocking. Network access is isolated strictly to GitHub Releases auto-update, GitHub portfolio sync, and optional scholarship feed refresh.

```mermaid
flowchart TB
    subgraph UI["Presentation Layer (Jetpack Compose + Warm Sage Theme)"]
        Today["TodayScreen (Guidance & Update Banner)"]
        Focus["FocusScreen (Pomodoro + Speaking + Writing)"]
        Mastery["MasteryScreen (Math/Physics + Scratchpad OCR)"]
        Scholar["ScholarshipsScreen (Eligibility & Docs)"]
        Recap["RecapScreen (BKT Map, Backup & Version)"]
    end

    subgraph VM["Reactive State Layer"]
        MainVM["MainViewModel (StateFlow combine + Session Guards)"]
    end

    subgraph Domain["On-Device Detection & Adaptive Engines"]
        BKT["AdaptiveLearningEngine (BKT + FSRS + Prereq Graph)"]
        Diag["DiagnosticAssessmentEngine (6-Step Placement)"]
        DSP["OralDspAnalyzer + SpeakingEvaluationEngine (8 Factors)"]
        Writing["AcademicWritingEvaluator (8 Sub-Skills)"]
        MathEval["AnswerEvaluator (AST Parser) + ScratchpadAnalyzer (ML Kit OCR)"]
        Weak["WeaknessAndAdaptiveEngine (Cross-Skill Synergy)"]
    end

    subgraph Data["Zero-Data-Loss Local Persistence"]
        Room[("Room SQLite (11 Tables, Exported Schema, Explicit Migrations)")]
        Prefs[("DataStore Preferences")]
        Files[("App Storage (WAV Recordings, PDFs, Pre-Update Backups)")]
    end

    subgraph Platform["Android & External Services"]
        Updater["AppUpdateManager (GitHub Releases + SHA-256 + WAL Checkpoint)"]
        Backup["CloudAccountBackupManager (Portable JSON Snapshot)"]
        Blocker["AppBlockerAccessibilityService + FocusTimerForegroundService"]
        ASR["EnglishSpeechTranscriber (en-US ASR) + OralAudioRecorder"]
    end

    Today & Focus & Mastery & Scholar & Recap --> MainVM
    MainVM --> BKT & Diag & DSP & Writing & MathEval & Weak
    MainVM --> Room & Prefs & Files
    MainVM --> Updater & Backup & Blocker & ASR
    Updater --> Room & Backup
```

---

## Adaptive Learning & Detection Loop

New learners start with a **6-step diagnostic placement** across Math, Physics, English Speaking, and Academic Writing so the system measures real starting baselines instead of assuming competence.

```mermaid
flowchart LR
    Start["First Launch"] --> Diag["6-Step Diagnostic Placement"]
    Diag --> BKT["BKT Mastery + FSRS Retention Model"]
    BKT --> Gate{"Prerequisite Met?"}

    Gate -- "No (Mastery < 42%)" --> Bridge["Route to Foundation Node + Zero-Start Hints"]
    Gate -- "Yes" --> Practice["Targeted Multi-Modal Practice"]

    subgraph Modalities["On-Device Practice & Detection"]
        M1["Math & Physics: 3-Level Hint Ladder + Scratchpad OCR + AST Eval"]
        M2["Speaking Lab: Oral DSP Anti-Drift + Stumble/Filler + 8-Factor Audit"]
        M3["Academic Writing: 8 Sub-Skills (Complex Clauses, Register, Hedging)"]
    end

    Bridge --> Modalities
    Practice --> Modalities
    Modalities --> Tag["Specific Error Tagging & Weakness Diagnosis"]
    Tag --> Synergy["Cross-Skill Synergy & Next-Day Schedule"]
    Synergy --> BKT
```

---

## Zero-Data-Loss Auto-Update & Release Pipeline

Every release published via Git tag is built and signed in GitHub Actions with a permanent release keystore matching local builds, then verified by the app before touching Android's Package Installer.

```mermaid
sequenceDiagram
    autonumber
    participant Dev as Developer
    participant CI as GitHub Actions
    participant GH as GitHub Releases
    participant App as Lock-In OS (Android)
    participant OS as Android PackageInstaller

    Dev->>CI: git tag v2.x.y && git push origin v2.x.y
    CI->>CI: Run 44 unit tests (testDebugUnitTest)
    CI->>CI: Compute monotonic versionCode (major*10000 + minor*100 + patch)
    CI->>CI: Build & sign Release APK with permanent keystore secrets
    CI->>CI: Verify v2/v3 cert (reject debug key) & generate checksums.txt
    CI->>GH: Publish LockIn-OS-v2.x.y.apk + checksums.txt

    App->>GH: Silent check GET /repos/alfar1zi/lockin-scholar/releases/latest
    GH-->>App: Release metadata (tag_name, APK URL, checksums.txt URL)
    App->>App: SemVer compare (remote > installed) -> show calm Update Banner

    Note over App: Active Session Guard blocks install if Pomodoro or Recorder is running

    App->>GH: Stream APK to cache/updates/ & compute SHA-256
    App->>App: Verify ZIP magic bytes (PK 03 04) + exact SHA-256 match
    App->>App: Run PRAGMA wal_checkpoint(FULL) on Room SQLite
    App->>App: Save automatic pre_update_backup_vX.Y.Z.json snapshot
    App->>OS: Launch ACTION_VIEW via FileProvider (same signing cert)
    OS-->>App: In-place upgrade complete (all Room tables, BKT & files preserved)
```

### Data-Safety Invariants

| Protection Layer | Mechanism | What It Prevents |
| :--- | :--- | :--- |
| **Non-Destructive Room DB** | `exportSchema = true`, explicit `AppDatabase.MIGRATIONS`, zero `fallbackToDestructiveMigration()` | Silent wipe of BKT mastery, practice history, or schedules on schema upgrade |
| **Permanent Release Keystore** | Single 4096-bit RSA release cert mirrored to GitHub Actions Secrets | `INSTALL_FAILED_UPDATE_INCOMPATIBLE` signature mismatch |
| **Cryptographic Verification** | Streaming SHA-256 verified against `checksums.txt` + ZIP magic check | Partial, truncated, or tampered APK installation |
| **WAL Flush + Auto Snapshot** | `PRAGMA wal_checkpoint(FULL)` + atomic `pre_update_backup_*.json` | Uncommitted SQLite WAL frames or unrecoverable edge-case loss |
| **Active Session Guard** | Update install blocked while `timer.isRunning` or `oralMeter.isRecording` | Killing an ongoing Pomodoro block or losing an unsaved voice recording |

---

## Design System: Warm Sage & Linen

Designed specifically for long multi-hour study sessions without harsh white glare or red timer anxiety.

| Token Role | Light Mode (Default) | Dark Mode (Night 1:1) | Usage |
| :--- | :--- | :--- | :--- |
| **Canvas** | `#F4F5F0` | `#161A17` | Low-glare Warm Alabaster / Deep Moss background |
| **Card Surface** | `#FAFBF8` | `#1E2420` | Soft Linen containers with crisp 1dp border (`#DCE0D5` / `#2D3530`) |
| **Track / Nested** | `#EAECE4` | `#272F2A` | Timer track, secondary controls, muted inputs |
| **Focus Ring & CTA** | `#4A6B5D` | `#7BA190` | Deep Calm Sage active focus state and primary buttons |
| **Short Break Ring** | `#4E6E80` | `#7A9EB3` | Muted Slate Blue 5-minute rest transition |
| **Long Break Ring** | `#7D6652` | `#B0947D` | Warm Clay extended rest transition |
| **Destructive** | `#A8544E` | `#D07A74` | Dusty Terracotta delete / danger actions |

- **Calm category coding**: Single muted label with a 6dp dot indicator instead of multi-colored noisy cards.
- **Tabular numerals**: Timer digits enforce `tnum` font features so horizontal width never jitters each second.
- **No flashing completion alerts**: Ring transitions smoothly over 500ms (`EmilEaseInOut`) between Focus, Short Break, and Long Break.

---

## Core Engines & Modules

| Module | File | Responsibility |
| :--- | :--- | :--- |
| **BKT & FSRS Engine** | [`AdaptiveLearningEngine.kt`](app/src/main/java/com/lockin/app/domain/AdaptiveLearningEngine.kt) | Bayesian mastery tracking, spaced-review forgetting curve, prerequisite gating |
| **Diagnostic Engine** | [`DiagnosticAssessmentEngine.kt`](app/src/main/java/com/lockin/app/domain/DiagnosticAssessmentEngine.kt) | 6-step baseline placement across Math, Physics, Speaking, and Writing |
| **Oral DSP Analyzer** | [`OralDspAnalyzer.kt`](app/src/main/java/com/lockin/app/domain/OralDspAnalyzer.kt) | Adaptive noise floor, AC hum rejection, pause, stumble, and vocal cadence analysis |
| **Speaking Evaluator** | [`SpeakingEvaluationEngine.kt`](app/src/main/java/com/lockin/app/domain/SpeakingEvaluationEngine.kt) | 8-factor Speaking audit (fillers, transitions, structure, fluency) + IELTS Band estimate |
| **Writing Evaluator** | [`AcademicWritingEvaluator.kt`](app/src/main/java/com/lockin/app/domain/AcademicWritingEvaluator.kt) | 8-factor academic prose audit (complex clauses, hedging, register, cohesion, lexical diversity) |
| **Math/Physics Evaluator** | [`AnswerEvaluator.kt`](app/src/main/java/com/lockin/app/domain/AnswerEvaluator.kt) | Recursive-descent arithmetic parser, semantic logic check, 10x decimal slip & sign-error diagnosis |
| **Scratchpad OCR** | [`ScratchpadAnalyzer.kt`](app/src/main/java/com/lockin/app/domain/ScratchpadAnalyzer.kt) | Chronological eraser replay, dot rendering, ML Kit OCR math normalization |
| **Auto-Update Service** | [`AppUpdateManager.kt`](app/src/main/java/com/lockin/app/service/AppUpdateManager.kt) | GitHub Releases SemVer checker, SHA-256 verifier, WAL flush, pre-update backup, installer launcher |
| **Portable Backup** | [`CloudAccountBackupManager.kt`](app/src/main/java/com/lockin/app/service/CloudAccountBackupManager.kt) | Full Room + DataStore JSON export and atomic transactional restore |

---

## Project Structure

```text
.
├── .github/workflows/
│   └── release-apk.yml          # CI: unit tests, permanent signing, checksums.txt, GitHub Release
├── app/
│   ├── schemas/                 # Exported Room schema JSONs for safe future migrations
│   └── src/
│       ├── main/
│       │   ├── assets/          # Verified scholarship, curriculum, and schedule seed bundle
│       │   └── java/com/lockin/app/
│       │       ├── data/        # Room entities, DAOs, AppDatabase, DataStore preferences
│       │       ├── di/          # Koin dependency graph
│       │       ├── domain/      # Pure Kotlin detection, BKT/FSRS, DSP, Writing, Math engines
│       │       ├── service/     # Auto-updater, AudioRecorder, ASR, Blocker, Timer, Backup
│       │       └── ui/          # Compose screens, Warm Sage theme, interactive dialogs
│       └── test/                # 44 JUnit tests covering all detection, BKT, and updater invariants
└── docs/
    ├── assets/                  # Real app launcher logo
    └── screenshots/             # Selected Android 15 UI showcase screens
```

---

## Build & Release Workflow

### Local Development

```bash
# Run full 44-test verification suite
./gradlew testDebugUnitTest --no-daemon

# Build signed Release APK (reads signing env vars or ~/.lockin-signing/signing.properties)
./gradlew assembleRelease --no-daemon
```

### Publishing a New Auto-Update Release

1. Commit your verified changes on `main`.
2. Push a SemVer tag:
   ```bash
   git tag -a v2.1.0 -m "Lock-In OS v2.1.0"
   git push origin v2.1.0
   ```
3. GitHub Actions automatically runs all unit tests, builds the signed Release APK with `versionCode = 20100`, verifies the release certificate, uploads `LockIn-OS-v2.1.0.apk` + `checksums.txt`, and publishes the GitHub Release.
4. Every installed Lock-In OS app detects the new tag on launch (or via **Recap -> Cek Update**) and updates safely in place without losing progress.

> **Security note:** Keystores (`.jks`), `signing.properties`, and `local.properties` are strictly gitignored. CI signing relies exclusively on encrypted repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
