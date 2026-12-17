# Noticifai — Project Documentation Index

This directory contains the specification, architecture, implementation guide, build/CI workflows, testing strategy, and API reference for the **Noticifai** Android application (`com.noticifia.app`).

---

## Documents

| Document | Description | Audience |
|---|---|---|
| [SRS.md](SRS.md) | **Software Requirements Specification** — Functional & non-functional requirements, data model, acceptance criteria | Product, Engineering, QA |
| [ARCHITECTURE.md](ARCHITECTURE.md) | **Architecture & Design** — Layered architecture, encryption model, concurrency, navigation, security | Engineering, Architecture |
| [IMPLEMENTATION.md](IMPLEMENTATION.md) | **Implementation Guide** — Project structure, algorithms, R8/Gradle setup, code patterns | Engineering |
| [BUILD_DEPLOY.md](BUILD_DEPLOY.md) | **Build & Deployment** — Local builds, GitHub Actions CI/CD (debug, release APK/AAB, tagged releases), signing | DevOps, Engineering |
| [TESTING.md](TESTING.md) | **Testing Strategy** — JUnit 4 + Robolectric test suite, CI execution, manual release checklist | QA, Engineering |
| [API.md](API.md) | **API & Interface Reference** — Data models, `VaultDb`, `VaultCrypto`, `NotificationClassifier`, `SettingsStore`, `VaultViewModel` | Engineering |

---

## Quick Start

### 1. Build Locally
```bash
chmod +x gradlew
./gradlew assembleDebug
# Debug APK: app/build/outputs/apk/debug/app-debug.apk
```

### 2. Run Tests & Lint
```bash
# Unit & Robolectric JVM tests
./gradlew testDebugUnitTest

# Android Lint
./gradlew lintDebug
```

### 3. GitHub Actions CI/CD
Workflows in `.github/workflows/`:
- `build.yml` — Runs on pushes to `main`/`develop` and PRs to `main`:
  - Builds Debug APK (`app-debug-apk`)
  - Runs unit tests (`test-report`)
  - Runs Android Lint (`lint-report`)
- `release.yml` — Runs on `v*` tag pushes or manual `workflow_dispatch`:
  - Builds **Release APK** (`app-release-apk`) and **Release AAB** (`app-release-aab`) as separate jobs/artifacts plus R8 mapping (`release-mapping`)
  - Publishes a confirmed, tagged GitHub Release only on `v*` tags or when `confirm_release=true` with `release_tag`

Required repository secrets for signed release builds:
- `KEYSTORE_BASE64`
- `KEY_ALIAS`
- `KEYSTORE_PASSWORD`
- `KEY_PASSWORD`

---

## Key Technical Decisions

| Decision | Rationale |
|---|---|
| **AES-256-GCM field encryption (`VaultCrypto`)** | Encrypts sensitive notification text at rest with an `AndroidKeyStore` key without native SQLCipher binary overhead |
| **On-device classifier (`NotificationClassifier`)** | Categorizes security/OTP alerts, messages, promos, and extracts OTPs locally with zero network access |
| **No `INTERNET` permission** | Enforced in `AndroidManifest.xml`; physically prevents telemetry or exfiltration |
| **No Room / KSP** | Hand-written `SQLiteOpenHelper` + `StateFlow` revision bus avoids annotation-processing overhead |
| **`SharedPreferences` (`SettingsStore`)** | Fast synchronous reads on the hot `NotificationListenerService` path; PINs stored with 120k-iter PBKDF2 |
| **SAF (`CreateDocument`) export** | Exports CSV/JSON cleanly with zero broad storage permissions |
| **R8 shrinking on `release`** | `isMinifyEnabled = true` and `isShrinkResources = true` minimize release APK/AAB size |

---

## Current Roadmap

- Reply-from-history support (`RemoteInput` action execution)
- Media thumbnail persistence for `BigPictureStyle` alerts
- Optional SQLite FTS index if stored volumes expand well past 10k rows
