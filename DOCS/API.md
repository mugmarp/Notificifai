# API & Interface Reference
## Noticifai (`com.noticifia.app`, Kotlin namespace `com.notifvault.app`)

---

## 1. Public Data Models (`data/Models.kt`)

### 1.1 `TrackMode`
```kotlin
enum class TrackMode {
    ALWAYS,       // Default for all newly seen apps
    UNREAD_ONLY,  // Skips ongoing notifications
    NEVER;        // Drops all notifications from the app

    companion object {
        fun fromName(raw: String?): TrackMode
    }
}
```

### 1.2 `NotificationRecord`
```kotlin
data class NotificationRecord(
    val id: Long = 0,
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val body: String,
    val subText: String? = null,
    val sender: String? = null,
    val conversationTitle: String? = null,
    val groupKey: String? = null,
    val postedAt: Long,
    val isOngoing: Boolean = false,
    val isClearable: Boolean = true,
    val channelId: String? = null,
    val category: String? = null,
    val hasImage: Boolean = false,
    val actions: String = "",
    val remoteInputCount: Int = 0,
    val duringQuietHours: Boolean = false,
    val isRead: Boolean = false,
    val starred: Boolean = false,
) {
    fun searchableText(): String
}
```

### 1.3 `HistoryFilter`
```kotlin
data class HistoryFilter(
    val text: String = "",
    val packages: Set<String> = emptySet(),
    val excludedPackages: Set<String> = emptySet(),
    val from: Long? = null,
    val to: Long? = null,
    val onlyUnread: Boolean = false,
    val onlyStarred: Boolean = false,
    val hideQuietHours: Boolean = false,
    val signalKind: SignalKind? = null,
) {
    val isActive: Boolean
}
```

### 1.4 `AppCount` & `InstalledApp`
- `AppCount(packageName: String, appLabel: String, count: Int)` in `data/Models.kt`
- `InstalledApp(packageName: String, label: String, isSystem: Boolean)` in `data/AppCatalog.kt`

---

## 2. Storage, Encryption & Classification

### 2.1 `VaultCrypto` (`util/VaultCrypto.kt`)
```kotlin
class VaultCrypto(private val keyProvider: KeyProvider) {
    fun interface KeyProvider {
        fun getOrCreateKey(): SecretKey
    }

    fun encrypt(plaintext: String?): String?
    fun decrypt(stored: String?): String?
    fun isEncrypted(value: String?): Boolean

    companion object {
        fun forAndroidKeyStore(alias: String = "noticifai_vault_aes256_v1"): VaultCrypto
    }
}
```
- Uses `"AES/GCM/NoPadding"` with 12-byte IV, 128-bit GCM tag, and `"enc:v1:"` prefix.
- `encrypt()` clears cached key and retries once on `GeneralSecurityException`.

### 2.2 `VaultDb` (`data/VaultDb.kt`)
```kotlin
class VaultDb private constructor(...) : SQLiteOpenHelper(...) {
    val revision: StateFlow<Long>

    fun saveAsync(record: NotificationRecord)
    fun saveSync(record: NotificationRecord, preserveReadState: Boolean = true)
    fun setStarred(id: Long, value: Boolean)
    fun setRead(id: Long, value: Boolean)
    fun setReadForKey(sbnKey: String, read: Boolean)
    fun markAllRead()
    fun delete(id: Long)
    fun deleteAll()
    fun migratePlaintextToEncrypted()
    fun sweep(retentionDays: Int, maxStored: Int, now: Long): Int

    fun countAll(): Int
    fun query(filter: HistoryFilter, limit: Int = PAGE_SIZE, offset: Int = 0): List<NotificationRecord>
    fun queryAndCount(filter: HistoryFilter, limit: Int = PAGE_SIZE, offset: Int = 0): Pair<List<NotificationRecord>, Int>
    fun countMatching(filter: HistoryFilter): Int
    fun packagesInVault(): List<Pair<String, String>>
    fun distinctAppCount(since: Long, excludedPackages: Set<String> = emptySet()): Int
    fun topApps(since: Long, limit: Int = 20, excludedPackages: Set<String> = emptySet()): List<AppCount>
    fun hourlyHistogram(since: Long, excludedPackages: Set<String> = emptySet()): IntArray
    fun dailyCounts(since: Long, until: Long, excludedPackages: Set<String> = emptySet()): List<Pair<String, Int>>
    fun countBetween(from: Long, to: Long, excludedPackages: Set<String> = emptySet()): Int
    fun exportMatching(filter: HistoryFilter): List<NotificationRecord>

    companion object {
        const val PAGE_SIZE = 300
        fun get(context: Context): VaultDb
        @VisibleForTesting
        fun createForTest(context: Context, crypto: VaultCrypto, dbName: String? = null): VaultDb
    }
}
```
- Encrypts `title`, `body`, `sub_text`, `sender`, and `conversation` columns at rest.

### 2.3 `SettingsStore` (`data/SettingsStore.kt`)
Backed by `SharedPreferences` (`"notification_vault_settings"`):
- Properties: `masterEnabled`, `ignoreKeywords`, `hiddenPackages`, `quietHoursEnabled`, `quietStartMinutes`, `quietEndMinutes`, `retentionDays` (default `30`), `maxStored` (default `5000`), `appLockEnabled`, `biometricUnlockEnabled`, `pinHash`, `lockFailedAttempts`, `lockoutUntilMillis`, `hasSeenWelcome`, `lastSweepAt`.
- Methods: `modeFor(pkg)`, `allRules()`, `setMode(pkg, mode)`, `isIgnored(record)`, `isQuietNow(epochMillis)`.

### 2.4 `NotificationClassifier` (`util/NotificationClassifier.kt`)
```kotlin
enum class SignalKind(val label: String) {
    SECURITY("Security / OTP"),
    MESSAGE("Messages"),
    PROMO("Promos & Noise"),
    GENERAL("General Alerts"),
}

object NotificationClassifier {
    fun extractOtp(record: NotificationRecord): String?
    fun classify(record: NotificationRecord): SignalKind
}
```

### 2.5 `PinHasher`, `Exporter`, `NotificationAccess`, `AppCatalog`
- `PinHasher`: `hash(pin: String): String` (`"salt:hash"`, `120,000` PBKDF2-HMAC-SHA256 iterations, 16-byte salt), `verify(pin: String, stored: String): Boolean`.
- `Exporter`: `enum class Format(val extension: String, val mimeType: String) { CSV, JSON }`, `fileName(format: Format): String` (`noticifai_<timestamp>.<ext>`), `writeTo(records, format, out: OutputStream)`.
- `NotificationAccess`: `isGranted(context)`, `settingsIntent()`, `appSettingsIntent(context)`.
- `AppCatalog(context)`: `installedApps()`, `labelFor(pkg)`, `iconFor(pkg)`, `launch(pkg)`.

---

## 3. UI & Service API

### 3.1 `NotificationCaptureService` & `CaptureBus` (`service/NotificationCaptureService.kt`)
- `CaptureBus`: `connected: StateFlow<Boolean>`, `capturedCount: StateFlow<Int>`, `markConnected(value)`, `noteCaptured()`.
- `NotificationCaptureService`: extends `NotificationListenerService`, skipping `FLAG_GROUP_SUMMARY` and ongoing progress updates (`EXTRA_PROGRESS_MAX > 0`).

### 3.2 `VaultViewModel` (`ui/VaultViewModel.kt`)
- Exposed `StateFlow`s: `filter`, `records`, `hasMore`, `paging`, `matchCount`, `packagesInVault`, `isCapturing`, `capturedThisSession`, `dbRevision`, `settingsState`, `analytics`, `installedApps`, `appRules`.
- Actions: `loadMore()`, `refreshSettings()`, `refreshApps()`, `refreshAnalytics(days)`, filter setters (`setSearchText`, `togglePackageFilter`, `clearPackageFilter`, `setDateRange`, `setOnlyUnread`, `setOnlyStarred`, `setHideQuietHours`, `toggleSignalFilter`, `clearFilter`), record mutations (`toggleStar`, `toggleRead`, `markAllRead`, `delete`, `deleteAll`, `runSweepNow`), settings & lock controls (`saveNewPin`, `removePin`, `verifyPin`, `recordFailedPinAttempt`, `remainingLockoutSeconds`, `clearLockout`, `hasBiometricsAvailable`, `markWelcomeSeen`, `launchApp`, `recordsForExport`).

---

## 4. Database Schema Reference (`notifications`)

```sql
CREATE TABLE notifications (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    sbn_key          TEXT    NOT NULL UNIQUE,
    package_name     TEXT    NOT NULL,
    app_label        TEXT    NOT NULL,
    title            TEXT    NOT NULL DEFAULT '',
    body             TEXT    NOT NULL DEFAULT '',
    sub_text         TEXT,
    sender           TEXT,
    conversation     TEXT,
    group_key        TEXT,
    posted_at        INTEGER NOT NULL,
    is_ongoing       INTEGER NOT NULL DEFAULT 0,
    is_clearable     INTEGER NOT NULL DEFAULT 1,
    channel_id       TEXT,
    category         TEXT,
    has_image        INTEGER NOT NULL DEFAULT 0,
    actions          TEXT    NOT NULL DEFAULT '',
    remote_inputs    INTEGER NOT NULL DEFAULT 0,
    during_quiet     INTEGER NOT NULL DEFAULT 0,
    is_read          INTEGER NOT NULL DEFAULT 0,
    starred          INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX idx_posted_at ON notifications(posted_at DESC);
CREATE INDEX idx_package ON notifications(package_name, posted_at DESC);
CREATE INDEX idx_starred ON notifications(starred, posted_at DESC);
```

## 5. Manifest Permissions & Queries
- Declared `<queries>` for `android.intent.action.MAIN` + `android.intent.category.LAUNCHER`.
- Declared `BIND_NOTIFICATION_LISTENER_SERVICE` on `NotificationCaptureService`.
- **No `INTERNET` permission** and **no storage permissions**.
