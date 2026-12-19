package com.notifvault.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * All user preferences, in one place.
 *
 * Backed by SharedPreferences rather than DataStore on purpose: every read here
 * happens on a hot path (the capture service checks the master switch and the
 * per-app rules for every notification that arrives), and SharedPreferences
 * keeps that synchronous and cheap.
 */
class SettingsStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    private val rulesLock = Any()

    @Volatile
    private var rulesCache: Map<String, TrackMode>? = null

    private val ignoreKeywordsLock = Any()

    @Volatile
    private var ignoreKeywordsLowerCache: List<String>? = null

    private val _masterEnabledFlow = MutableStateFlow(prefs.getBoolean(KEY_MASTER, true))
    /** Live stream of [masterEnabled] so in-app UI reacts to Quick Settings tile changes. */
    val masterEnabledFlow: StateFlow<Boolean> = _masterEnabledFlow.asStateFlow()

    // Held strongly as a field because SharedPreferences only keeps WeakReferences to listeners.
    private val masterPrefListener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
        if (key == KEY_MASTER) {
            _masterEnabledFlow.value = sp.getBoolean(KEY_MASTER, true)
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(masterPrefListener)
    }

    // ---------------------------------------------------------------- capture

    /** Master switch. When false nothing is captured at all. */
    var masterEnabled: Boolean
        get() = prefs.getBoolean(KEY_MASTER, true)
        set(value) {
            _masterEnabledFlow.value = value
            prefs.edit().putBoolean(KEY_MASTER, value).apply()
        }

    // ----------------------------------------------------------------- rules

    private fun loadRulesLocked(): Map<String, TrackMode> {
        rulesCache?.let { return it }
        val parsed = (prefs.getString(KEY_RULES, null) ?: "")
            .split('\n')
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val idx = line.lastIndexOf('|')
                if (idx <= 0) null
                else line.substring(0, idx) to TrackMode.fromName(line.substring(idx + 1))
            }
            .toMap()
        rulesCache = parsed
        return parsed
    }

    /** Per-app capture rules, stored as "packageName|TRACK_MODE" strings. */
    fun modeFor(packageName: String): TrackMode =
        (rulesCache ?: synchronized(rulesLock) { loadRulesLocked() })[packageName] ?: TrackMode.ALWAYS

    fun allRules(): Map<String, TrackMode> = synchronized(rulesLock) {
        loadRulesLocked()
    }

    fun setMode(packageName: String, mode: TrackMode) {
        synchronized(rulesLock) {
            val updated = loadRulesLocked().toMutableMap().apply { put(packageName, mode) }
            rulesCache = updated
            writeRules(updated)
        }
    }

    private fun writeRules(rules: Map<String, TrackMode>) {
        val encoded = rules.entries.joinToString("\n") { "${it.key}|${it.value.name}" }
        prefs.edit().putString(KEY_RULES, encoded).apply()
    }

    // --------------------------------------------------------------- filters

    /**
     * Keywords that cause a notification to be dropped before it is stored.
     * Compared case-insensitively against the full text of the notification.
     */
    private fun loadIgnoreKeywordsLowerLocked(): List<String> {
        ignoreKeywordsLowerCache?.let { return it }
        val normalized = (prefs.getStringSet(KEY_IGNORE_KEYWORDS, emptySet()) ?: emptySet())
            .asSequence()
            .filter { it.isNotBlank() }
            .map { it.lowercase() }
            .distinct()
            .toList()
        ignoreKeywordsLowerCache = normalized
        return normalized
    }

    var ignoreKeywords: Set<String>
        get() = prefs.getStringSet(KEY_IGNORE_KEYWORDS, emptySet())?.toSet().orEmpty()
        set(value) {
            synchronized(ignoreKeywordsLock) {
                val copy = value.toSet()
                ignoreKeywordsLowerCache = copy
                    .asSequence()
                    .filter { it.isNotBlank() }
                    .map { it.lowercase() }
                    .distinct()
                    .toList()
                prefs.edit().putStringSet(KEY_IGNORE_KEYWORDS, copy).apply()
            }
        }

    fun isIgnored(record: NotificationRecord): Boolean {
        val keywords = ignoreKeywordsLowerCache ?: synchronized(ignoreKeywordsLock) {
            loadIgnoreKeywordsLowerLocked()
        }
        if (keywords.isEmpty()) return false
        val haystack = record.searchableText().lowercase()
        return keywords.any { haystack.contains(it) }
    }

    /** Apps whose notifications are still captured but hidden from the main list. */
    var hiddenPackages: Set<String>
        get() = prefs.getStringSet(KEY_HIDDEN_PACKAGES, emptySet())?.toSet().orEmpty()
        set(value) = prefs.edit().putStringSet(KEY_HIDDEN_PACKAGES, value).apply()

    /** Sender/app keys manually marked safe by the user for offline Scam Guard. */
    var trustedSenders: Set<String>
        get() = prefs.getStringSet(KEY_TRUSTED_SENDERS, emptySet())?.toSet().orEmpty()
        set(value) = prefs.edit().putStringSet(KEY_TRUSTED_SENDERS, value.toSet()).apply()

    // ---------------------------------------------------------- quiet hours

    /**
     * Notifications arriving inside the quiet window are still stored, but are
     * tagged so the History screen can fold them away unless asked.
     */
    var quietHoursEnabled: Boolean
        get() = prefs.getBoolean(KEY_QUIET_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_QUIET_ENABLED, value).apply()

    /** Quiet window start, minutes since midnight. */
    var quietStartMinutes: Int
        get() = prefs.getInt(KEY_QUIET_START, 22 * 60)
        set(value) = prefs.edit().putInt(KEY_QUIET_START, value).apply()

    /** Quiet window end, minutes since midnight. */
    var quietEndMinutes: Int
        get() = prefs.getInt(KEY_QUIET_END, 7 * 60)
        set(value) = prefs.edit().putInt(KEY_QUIET_END, value).apply()

    fun isQuietNow(epochMillis: Long): Boolean {
        if (!quietHoursEnabled) return false
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = epochMillis }
        val minuteOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
            cal.get(java.util.Calendar.MINUTE)
        val start = quietStartMinutes
        val end = quietEndMinutes
        // A window that wraps past midnight (22:00 -> 07:00) is the normal case.
        return if (start <= end) minuteOfDay in start until end
        else minuteOfDay >= start || minuteOfDay < end
    }

    // ------------------------------------------------------------- retention

    /** Notifications older than this are deleted. 0 means keep forever. */
    var retentionDays: Int
        get() = prefs.getInt(KEY_RETENTION_DAYS, 30)
        set(value) = prefs.edit().putInt(KEY_RETENTION_DAYS, value).apply()

    /** Hard cap on stored rows, applied after the age-based cleanup. */
    var maxStored: Int
        get() = prefs.getInt(KEY_MAX_STORED, 5000)
        set(value) = prefs.edit().putInt(KEY_MAX_STORED, value).apply()

    // ------------------------------------------------------------------ lock

    var appLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCK_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_LOCK_ENABLED, value).apply()

    var biometricUnlockEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()

    /** PBKDF2 hash of the PIN, or an empty string when no PIN is set. */
    var pinHash: String
        get() = prefs.getString(KEY_PIN_HASH, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_PIN_HASH, value).apply()

    var lockFailedAttempts: Int
        get() = prefs.getInt(KEY_LOCK_FAILED_ATTEMPTS, 0)
        set(value) = prefs.edit().putInt(KEY_LOCK_FAILED_ATTEMPTS, value).apply()

    var lockoutUntilMillis: Long
        get() = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        set(value) = prefs.edit().putLong(KEY_LOCKOUT_UNTIL, value).apply()

    // ----------------------------------------------------------------- misc

    var hasSeenWelcome: Boolean
        get() = prefs.getBoolean(KEY_SEEN_WELCOME, false)
        set(value) = prefs.edit().putBoolean(KEY_SEEN_WELCOME, value).apply()

    var useDynamicColor: Boolean
        get() = prefs.getBoolean(KEY_USE_DYNAMIC_COLOR, false)
        set(value) = prefs.edit().putBoolean(KEY_USE_DYNAMIC_COLOR, value).apply()

    var pitchBlackMode: Boolean
        get() = prefs.getBoolean(KEY_PITCH_BLACK, false)
        set(value) = prefs.edit().putBoolean(KEY_PITCH_BLACK, value).apply()

    var blockScreenshots: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_SCREENSHOTS, false)
        set(value) = prefs.edit().putBoolean(KEY_BLOCK_SCREENSHOTS, value).apply()

    /** Last time the retention sweep ran, so it costs at most one query an hour. */
    var lastSweepAt: Long
        get() = prefs.getLong(KEY_LAST_SWEEP, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SWEEP, value).apply()

    /** True once legacy plaintext rows have been encrypted via AES-256-GCM. */
    var plaintextMigratedV1: Boolean
        get() = prefs.getBoolean(KEY_PLAINTEXT_MIGRATED_V1, false)
        set(value) = prefs.edit().putBoolean(KEY_PLAINTEXT_MIGRATED_V1, value).apply()

    companion object {
        private const val NAME = "notification_vault_settings"
        private const val KEY_MASTER = "master_enabled"
        private const val KEY_RULES = "app_rules"
        private const val KEY_IGNORE_KEYWORDS = "ignore_keywords"
        private const val KEY_HIDDEN_PACKAGES = "hidden_packages"
        private const val KEY_TRUSTED_SENDERS = "trusted_senders"
        private const val KEY_QUIET_ENABLED = "quiet_enabled"
        private const val KEY_QUIET_START = "quiet_start"
        private const val KEY_QUIET_END = "quiet_end"
        private const val KEY_RETENTION_DAYS = "retention_days"
        private const val KEY_MAX_STORED = "max_stored"
        private const val KEY_LOCK_ENABLED = "lock_enabled"
        private const val KEY_BIOMETRIC = "biometric"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_LOCK_FAILED_ATTEMPTS = "lock_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val KEY_SEEN_WELCOME = "seen_welcome"
        private const val KEY_USE_DYNAMIC_COLOR = "use_dynamic_color"
        private const val KEY_PITCH_BLACK = "pitch_black_mode"
        private const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
        private const val KEY_LAST_SWEEP = "last_sweep"
        private const val KEY_PLAINTEXT_MIGRATED_V1 = "plaintext_migrated_v1"

        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context).also { instance = it }
            }
    }
}
