# Implementation Guide
## Noticifai (`com.noticifia.app`)

---

## 1. Project Structure

```
Noticifai/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/notifvault/app/
│       │   │   ├── NotificationVaultApp.kt          # Warm singletons, plaintext migration, launch sweep
│       │   │   ├── data/
│       │   │   │   ├── AppCatalog.kt                # PackageManager metadata & app launcher
│       │   │   │   ├── Models.kt                    # TrackMode, NotificationRecord, HistoryFilter, AppCount
│       │   │   │   ├── SettingsStore.kt             # Synchronous SharedPreferences store
│       │   │   │   └── VaultDb.kt                   # AES-encrypted SQLiteOpenHelper + WAL + revision Flow
│       │   │   ├── service/
│       │   │   │   └── NotificationCaptureService.kt # NotificationListenerService & CaptureBus
│       │   │   ├── ui/
│       │   │   │   ├── MainActivity.kt              # NavigationBar scaffold, LockScreen gate, WelcomeDialog, SAF export
│       │   │   │   ├── VaultViewModel.kt            # StateFlows, single-pass paging, analytics, PIN lock helpers
│       │   │   │   ├── components/Common.kt         # AppIcon, EmptyState, Pill, SectionCard, StatTile, TimeFormat
│       │   │   │   ├── theme/Theme.kt               # Dynamic / fallback Material 3 color scheme
│       │   │   │   └── screens/
│       │   │   │       ├── AnalyticsScreen.kt       # Insights: 2x2 tiles, hourly/daily charts, Signal vs noise
│       │   │   │       ├── AppRulesScreen.kt        # Per-app TrackMode & Hide-from-History controls
│       │   │   │       ├── HistoryScreen.kt         # Debounced search, signal chips, day headers, OTP copy, detail sheet
│       │   │   │       ├── LockScreen.kt            # Keypad + BiometricPrompt + persisted 30s lockout
│       │   │   │       └── SettingsScreen.kt        # Capture, retention, quiet hours, ignore list, VerifyCurrentPinDialog
│       │   │   └── util/
│       │   │       ├── Exporter.kt                  # Streaming CSV / JSON writer via SAF
│       │   │       ├── NotificationAccess.kt        # System notification listener setting helpers
│       │   │       ├── NotificationClassifier.kt    # Offline SignalKind classifier & OTP extractor
│       │   │       ├── PinHasher.kt                 # PBKDF2-HMAC-SHA256 (120k iterations)
│       │   │       └── VaultCrypto.kt               # AES-256-GCM encryption via AndroidKeyStore
│       │   └── res/
│       │       ├── drawable/                        # Adaptive foreground & banner drawables
│       │       ├── mipmap-anydpi-v26/               # Adaptive launcher icons
│       │       ├── values/                          # strings.xml ("Noticifai"), colors.xml, themes.xml
│       │       ├── values-night/                    # Dark launch theme & colors
│       │       └── xml/data_extraction_rules.xml
│       └── test/java/com/notifvault/app/
│           ├── ExporterAndModelsTest.kt
│           ├── PinHasherTest.kt
│           ├── SettingsStoreAndVaultDbTest.kt
│           └── VaultCryptoAndClassifierTest.kt
├── DOCS/
├── .github/workflows/
│   ├── build.yml                                    # Debug APK, unit tests, lint on push/PR
│   └── release.yml                                  # Separate Release APK & AAB + tagged confirmed releases
├── build.gradle.kts
├── settings.gradle.kts                              # rootProject.name = "Noticifai"
└── gradle/wrapper/gradle-wrapper.properties         # Gradle 9.6.0
```

---

## 2. Key Implementation Patterns

### 2.1 Application Initialization (`NotificationVaultApp.kt`)
- Initializes `SettingsStore`, `VaultDb`, and `AppCatalog` on startup.
- Launches an IO coroutine to call `db.migratePlaintextToEncrypted()` and run `db.sweep()` if more than 1 hour has elapsed since `lastSweepAt`.

### 2.2 Notification Extraction (`NotificationCaptureService.kt`)
- Skips Noticifai's own package, `Notification.FLAG_GROUP_SUMMARY`, and active progress notifications (`EXTRA_PROGRESS_MAX > 0` where `indeterminate || current < max`).
- Merges `EXTRA_BIG_TEXT`, `EXTRA_TEXT`, and `EXTRA_TEXT_LINES`, falling back to parsed `MessagingStyle` message text when needed.
- Guards `Notification.MessagingStyle.Message.getMessagesFromBundleArray()` with `Build.VERSION.SDK_INT >= Build.VERSION_CODES.R` so `lintDebug` passes with `minSdk = 26`.

### 2.3 Encrypted Querying & Paging (`VaultDb.kt`, `VaultViewModel.kt`, `HistoryScreen.kt`)
- Non-text filters (`packages`, `excludedPackages`, `from`, `to`, `onlyUnread`, `onlyStarred`, `hideQuietHours`) execute directly in indexed SQL (`LIMIT ? OFFSET ?` + `SELECT COUNT(*)`).
- When `filter.text` or `filter.signalKind` is active, `VaultDb.queryAndCount()` decrypts matching candidate rows once, evaluates `matchesContentFilter()`, collects the requested page, and totals matches in the same cursor loop.
- `HistoryScreen` debounces `searchText` changes by `200ms` (clearing immediately when empty) and copies OTPs/content via `android.content.ClipboardManager`.

### 2.4 Lock Screen & Settings Protection (`MainActivity.kt`, `LockScreen.kt`, `SettingsScreen.kt`)
- Launching system Notification Access settings or SAF file pickers sets `pendingExternalFlow = true` and starts a 120-second `suppressedStopAt` grace timer on `ON_STOP` (ignoring configuration changes).
- Both `LockScreen` and `VerifyCurrentPinDialog` enforce `VaultViewModel.recordFailedPinAttempt()` / `remainingLockoutSeconds()` so 5 wrong PIN entries trigger a 30-second lockout persisted in `SettingsStore`.

### 2.5 Gradle Configuration (`app/build.gradle.kts`)
- AGP `9.4.0`, Kotlin Compose plugin `2.4.20`, Compose BOM `2024.08.00`, `compileSdk = 37`, `minSdk = 26`, `targetSdk = 37`.
- `namespace = "com.notifvault.app"` (preserves source paths and `R` class); `applicationId = "com.noticifia.app"`.
- `release` build type enables `isMinifyEnabled = true` and `isShrinkResources = true`.
- `debug` build type uses `signingConfigs.getByName("debugConfig")` pointing to `${rootDir}/debug.keystore`.
