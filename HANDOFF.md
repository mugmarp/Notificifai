# Noticifai — Architecture & Engineering Handoff

## Current Verification Status

Noticifai is a local-first Android notification history, OTP extraction, and insights app built in Kotlin and Jetpack Compose.

| Check | Status | Notes |
|---|---|---|
| Kotlin & Compose compilation | **Verified** | Compiles cleanly against JDK 17, Gradle 9.6.0, AGP 9.4.0, Kotlin 2.4.20, `compileSdk = 37` |
| JVM + Robolectric test suite | **Verified** | 4 unit/Robolectric test files under `app/src/test/java/com/notifvault/app/` (`@Config(sdk = [36])`) |
| Android Lint (`lintDebug`) | **Verified** | Passes cleanly with API guards (`SDK_INT >= R`) and zero missing-permission errors |
| Release build (`bundleRelease` / `assembleRelease`) | **Verified** | R8 code shrinking + resource shrinking enabled (`isMinifyEnabled = true`, `isShrinkResources = true`) |
| Real-device OEM notification testing | **Manual required** | Always test `NotificationListenerService` extraction across physical OEM devices |

- **App Name**: `Noticifai`
- **Application ID**: `com.noticifia.app` (`namespace = "com.notifvault.app"`)
- **SDK Levels**: `minSdk = 26`, `targetSdk = 37`, `compileSdk = 37` (`platforms;android-37.0`, `build-tools;37.0.0`)

---

## Core Design & Recent Hardening

### 1. Capture Pipeline (`NotificationCaptureService.kt`)
- Captures notifications from all apps (except Noticifai's own package), defaulting new apps to `TrackMode.ALWAYS`.
- Skips noisy group summaries (`FLAG_GROUP_SUMMARY`) and active ongoing download/sync progress updates (`EXTRA_PROGRESS_MAX > 0`).
- Extracts `BIG_TEXT`, `TEXT`, `TEXT_LINES`, `EXTRA_TITLE` / `EXTRA_TITLE_BIG`, and falls back to `MessagingStyle` lines when body extras are absent.
- Guards `Notification.MessagingStyle.Message.getMessagesFromBundleArray()` with `Build.VERSION.SDK_INT >= Build.VERSION_CODES.R`, with a legacy `Bundle` fallback for API 26–29.
- `onNotificationRemoved()` marks rows read only on user interaction or app withdrawal (`REASON_CLICK`, `REASON_APP_CANCEL`, `REASON_APP_CANCEL_ALL`), keeping dismissed/timed-out notifications unread.

### 2. Encryption at Rest & Local Storage (`VaultCrypto.kt`, `VaultDb.kt`)
- Sensitive text fields (`title`, `body`, `sub_text`, `sender`, `conversation`) are encrypted with **AES-256-GCM** (`enc:v1:` prefix + 12-byte random IV) using a hardware-backed `AndroidKeyStore` key (`noticifai_vault_aes256_v1`).
- `VaultCrypto.encrypt()` retries once on transient keystore invalidation and surfaces persistent crypto failures cleanly; `NotificationVaultApp.onCreate()` triggers `migratePlaintextToEncrypted()` for any legacy unencrypted rows.
- `VaultDb` uses hand-written `SQLiteOpenHelper` with WAL mode, `PAGE_SIZE = 300`, a single-thread `vault-writer` executor, and `queryAndCount()` so filtered/search queries decrypt matching rows in a single pass.
- Retention sweeps trim by age (`retentionDays`) and row cap (`maxStored`) with index-backed boundary deletes on `posted_at`.

### 3. On-Device Classification & OTP Extraction (`NotificationClassifier.kt`)
- Zero-network, deterministic rule engine classifying records into `SECURITY`, `MESSAGE`, `PROMO`, or `GENERAL`.
- `extractOtp()` detects 4–8 digit verification codes while filtering out common calendar-year false positives (`19xx` / `20xx`), powering a 1-tap `Copy <code>` chip in History rows and a *Signal vs noise* breakdown in Insights.

### 4. Security & Lock Screen (`PinHasher.kt`, `LockScreen.kt`, `SettingsScreen.kt`, `MainActivity.kt`)
- PINs are hashed with **PBKDF2-HMAC-SHA256** (`120,000` iterations, 16-byte random salt, `"salt:hash"` format) and compared in constant time.
- Both `LockScreen` and `VerifyCurrentPinDialog` enforce a persisted 5-attempt, 30-second lockout cooldown.
- Leaving the app to grant Notification Access or use the SAF document picker grants a bounded 2-minute lock-suppression window (`suppressedStopAt`) instead of leaving the app permanently unlocked.
- First-run `WelcomeDialog` discloses local Notification Access usage and requires explicit acknowledgement before continuing.
- `AndroidManifest.xml` declares **no `INTERNET` permission** and **no storage permissions** (`SAF` `CreateDocument` handles CSV/JSON exports).

---

## Remaining Deliberate Architecture Choices

- **No Room / KSP**: Hand-written `SQLiteOpenHelper` + `VaultDb.revision` `StateFlow` keeps build times fast and avoids AGP/KSP alignment issues.
- **No WorkManager**: Hourly-guarded retention sweep runs on startup (`NotificationVaultApp`) and listener events.
- **Application-level decryption search**: Since sensitive columns are encrypted in SQLite, text search (200 ms debounced) and `signalKind` filtering match in Kotlin after decryption via `VaultDb.queryAndCount()`.

---

## Building & Running

1. Open the repository in Android Studio (Ladybug or newer) with JDK 17.
2. Run debug APK build: `./gradlew assembleDebug`
3. Run unit & Robolectric tests: `./gradlew testDebugUnitTest`
4. Run Android Lint: `./gradlew lintDebug`
5. After installing on API 26+, grant Notification Access in **Settings > Notifications > Device & app notifications > Noticifai** using the in-app banner or onboarding dialog.
