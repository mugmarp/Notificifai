# Testing Strategy
## Noticifai (`com.noticifia.app`)

---

## 1. Current Automated Test Suite

Tests run on the JVM using **JUnit 4 (`4.13.2`)**, **AndroidX Test Core (`1.6.1`)**, and **Robolectric (`4.16.1`)** configured in `app/build.gradle.kts`:

```kotlin
testOptions {
    unitTests {
        isIncludeAndroidResources = true
    }
}
```

### Test Files (`app/src/test/java/com/notifvault/app/`)
| File | Coverage |
|---|---|
| `ExporterAndModelsTest.kt` | CSV/JSON formatting & escaping, `HistoryFilter.isActive`, `TrackMode.fromName`, `NotificationRecord.searchableText()` |
| `PinHasherTest.kt` | 120k-iter PBKDF2 hash format, salted uniqueness, verify acceptance/rejection, empty/corrupt Base64 input safety |
| `VaultCryptoAndClassifierTest.kt` | AES-256-GCM round-trip, random IVs, legacy plaintext pass-through, corrupted ciphertext handling, OTP extraction (with year filtering), `SignalKind` classification |
| `SettingsStoreAndVaultDbTest.kt` | `@Config(sdk = [36])` Robolectric suite verifying `SettingsStore` rules/keywords/wrapping quiet hours/lockout persistence, raw SQLite ciphertext verification, flag preservation on re-post, literal `%`/`_` search, `queryAndCount()`, `migratePlaintextToEncrypted()`, `markAllRead()`, `sweep()`, and `excludedPackages` analytics |

`VaultDb.createForTest(context, crypto, dbName = null)` creates an isolated in-memory database with an injected AES-256 `VaultCrypto` key for fast deterministic testing without `AndroidKeyStore`.

---

## 2. Running Tests & Lint Locally

```bash
# Run all unit & Robolectric tests
./gradlew testDebugUnitTest --no-daemon

# Run a single test class
./gradlew testDebugUnitTest --tests "com.notifvault.app.SettingsStoreAndVaultDbTest"

# Run Android Lint checks
./gradlew lintDebug --no-daemon
```

HTML test output is generated under `app/build/reports/tests/testDebugUnitTest/` and Lint output under `app/build/reports/lint-results-debug.html`.

---

## 3. CI Execution (`.github/workflows/build.yml`)

Every push to `main`/`develop` and every pull request targeting `main` runs three parallel jobs:
- `build`: `./gradlew assembleDebug --no-daemon` -> uploads `app-debug-apk`
- `test`: `./gradlew testDebugUnitTest --no-daemon` -> uploads `test-report`
- `lint`: `./gradlew lintDebug --no-daemon` -> uploads `lint-report`

---

## 4. Manual Device Checklist (Pre-Release)

| Area | Verification |
|---|---|
| First launch | Verify `WelcomeDialog` privacy disclosure requires explicit action; tapping *Grant Access* opens system settings |
| Capture | Verify SMS, chat, OTP, and promo alerts arrive in History; verify group summaries & ongoing downloads are skipped |
| Encryption at rest | Verify raw `notifications` columns store `enc:v1:` ciphertext in `com.noticifia.app` debug DB |
| Filters & OTP chip | Verify debounced search, `OTP / Security` and `Messages` chips, 1-tap `Copy <otp>`, and *Mark all read* |
| Lock & lockout | Verify 5 wrong PIN attempts trigger 30 s cooldown in both `LockScreen` and Settings PIN verification |
| Insights | Verify `7d` / `30d` / `90d` windows, hidden app exclusion, and *Signal vs noise* bars |
| SAF Export | Verify CSV and JSON export succeed via system document picker |
| Release build | Install signed `noticifai-release-signed.apk` from Release workflow and smoke-test cold start with R8 shrinking enabled |
