# Architecture & Design Document
## Noticifai (`com.noticifia.app`)

---

## 1. Architectural Overview

```
┌────────────────────────────────────────────────────────────────────┐
│                          UI Layer (Compose)                        │
│  MainActivity (Lock Gate, WelcomeDialog, 4-Tab NavigationBar)      │
│  HistoryScreen · AppRulesScreen · AnalyticsScreen · SettingsScreen │
│                             ↓ collects StateFlows                  │
│                     VaultViewModel (AndroidViewModel)              │
└────────────────────────────────────────────────────────────────────┘
                                  ↓ calls
┌────────────────────────────────────────────────────────────────────┐
│                      Domain & Data Layer                           │
│  VaultDb (SQLiteOpenHelper + WAL) · VaultCrypto (AES-256-GCM)      │
│  SettingsStore (SharedPreferences) · AppCatalog · Exporter         │
│  NotificationClassifier (Offline signal & OTP rules)               │
└────────────────────────────────────────────────────────────────────┘
                                  ↑ writes
┌────────────────────────────────────────────────────────────────────┐
│                        System Integration                          │
│  NotificationCaptureService (NotificationListenerService)          │
│  CaptureBus (StateFlow connectivity & session capture counter)     │
└────────────────────────────────────────────────────────────────────┘
```

---

## 2. Layer Details

### 2.1 Capture Layer (`service/NotificationCaptureService.kt`)
- Receives `onNotificationPosted()` and `onNotificationRemoved()` on the main thread and offloads work to `CoroutineScope(SupervisorJob() + Dispatchers.IO)`.
- Filters out own package (`com.noticifia.app`), `FLAG_GROUP_SUMMARY`, active progress-bar updates (`EXTRA_PROGRESS_MAX > 0`), `TrackMode`, `ignoreKeywords`, and unchanged re-posts via a bounded 1,000-entry `seenContent` LRU map.
- Uses `Notification.MessagingStyle.Message.getMessagesFromBundleArray()` behind `Build.VERSION.SDK_INT >= Build.VERSION_CODES.R`, falling back to direct `Bundle` parsing on API 26–29.
- Marks records read only on `REASON_CLICK`, `REASON_APP_CANCEL`, or `REASON_APP_CANCEL_ALL`.

### 2.2 Encryption & Storage (`util/VaultCrypto.kt`, `data/VaultDb.kt`)
- **AES-256-GCM Field Encryption**:
  - `VaultCrypto` encrypts `title`, `body`, `sub_text`, `sender`, and `conversation` with `"AES/GCM/NoPadding"`, prepending `"enc:v1:"` + Base64(12-byte IV || ciphertext+128-bit GCM tag).
  - Production keys live in `AndroidKeyStore` under alias `noticifai_vault_aes256_v1`; tests inject an in-memory AES-256 `KeyProvider`.
  - Transient `GeneralSecurityException` clears the cached key handle and retries once before surfacing the error.
- **SQLite (`VaultDb`)**:
  - Single table `notifications` with indexes on `posted_at DESC`, `(package_name, posted_at DESC)`, and `(starred, posted_at DESC)`.
  - Writes run serially through a daemon single-thread executor (`vault-writer`), updating `VaultDb.revision: StateFlow<Long>`.
  - `queryAndCount()` uses SQL `LIMIT/OFFSET` + `SELECT COUNT(*)` when no text/signal filter is set, and falls back to a **single decrypted pass** when `filter.text` or `filter.signalKind` is active.

### 2.3 Preferences & Security (`data/SettingsStore.kt`, `util/PinHasher.kt`)
- `SettingsStore` uses synchronous `SharedPreferences` (`notification_vault_settings`) with a `rulesLock` guard around serialized per-app rules (`TrackMode` defaults to `TrackMode.ALWAYS`).
- `PinHasher` derives 256-bit hashes with `PBKDF2WithHmacSHA256` (`120,000` iterations, 16-byte `SecureRandom` salt, `"salt:hash"` encoding) and performs constant-time comparison while clearing char buffers in `finally`.
- Failed PIN attempts (`lockFailedAttempts`, `lockoutUntilMillis`) persist across process restarts and enforce a 30-second cooldown after 5 wrong guesses on both `LockScreen` and `VerifyCurrentPinDialog`.

### 2.4 Classification (`util/NotificationClassifier.kt`)
- Pure Kotlin rule engine with zero external dependencies or network access.
- Classifies records into `SECURITY`, `MESSAGE`, `PROMO`, or `GENERAL`.
- Extracts 4–8 digit verification codes while filtering 4-digit calendar years (`19xx` / `20xx`).

### 2.5 UI & Navigation (`ui/MainActivity.kt`, `ui/VaultViewModel.kt`, `ui/screens/*`)
- Uses Jetpack `NavigationBar` + `NavHost` across 4 destinations: `history`, `apps`, `insights`, and `settings`.
- `MainActivity` (`FragmentActivity` for `BiometricPrompt`) gates access behind `LockScreen` whenever `appLockEnabled && (hasPin || biometricUnlockEnabled)` and `unlocked == false`.
- Launching Notification Access or SAF document pickers sets `pendingExternalFlow` with a bounded 120-second `suppressedStopAt` grace window so legitimate system flows don't unexpectedly re-lock mid-action while abandoned sessions lock on return.
- `VaultViewModel` debounces reloads cleanly (`reloadLock` `Mutex`), computes analytics (cancelling stale in-flight `analyticsJob`s), and serves `recordsForExport()` honoring all active History filters.

---

## 3. Build & Manifest Posture

| Property | Value |
|---|---|
| `applicationId` | `com.noticifia.app` |
| `namespace` | `com.notifvault.app` |
| `minSdk` / `targetSdk` / `compileSdk` | `26` / `37` / `37` |
| Release shrinking | `isMinifyEnabled = true`, `isShrinkResources = true` |
| Network & Backup | No `INTERNET` permission; `allowBackup = false`; SAF exports only |
| Dependencies | Pure AndroidX / Material 3 + Compose (no third-party analytics or network libraries) |
