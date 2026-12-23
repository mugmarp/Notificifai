package com.notifvault.app.ui

import android.app.Application
import android.content.ComponentName
import android.service.quicksettings.TileService
import androidx.biometric.BiometricManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notifvault.app.data.AppCatalog
import com.notifvault.app.data.AppCount
import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.InstalledApp
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.data.SettingsStore
import com.notifvault.app.data.TrackMode
import com.notifvault.app.data.VaultDb
import com.notifvault.app.service.CaptureBus
import com.notifvault.app.service.CaptureTileService
import com.notifvault.app.service.ReminderScheduler
import com.notifvault.app.util.AssistantAnswer
import com.notifvault.app.util.LocalAssistant
import com.notifvault.app.util.NotificationClassifier
import com.notifvault.app.util.PinHasher
import com.notifvault.app.util.SignalKind
import com.notifvault.app.util.VaultArtifactsAccumulator
import com.notifvault.app.util.VaultArtifactsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A snapshot of everything the Settings screen renders. */
data class SettingsState(
    val masterEnabled: Boolean = true,
    val retentionDays: Int = 30,
    val maxStored: Int = 5000,
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = 22 * 60,
    val quietEndMinutes: Int = 7 * 60,
    val ignoreKeywords: Set<String> = emptySet(),
    val hiddenPackages: Set<String> = emptySet(),
    val trustedSenders: Set<String> = emptySet(),
    val appLockEnabled: Boolean = false,
    val biometricUnlockEnabled: Boolean = false,
    val hasPin: Boolean = false,
    val hasSeenWelcome: Boolean = true,
    val useDynamicColor: Boolean = false,
    val pitchBlackMode: Boolean = false,
    val blockScreenshots: Boolean = false,
    val totalStored: Int = 0,
)

@OptIn(FlowPreview::class)
class VaultViewModel(app: Application) : AndroidViewModel(app) {

    private val db = VaultDb.get(app)
    private val settings = SettingsStore.get(app)
    private val catalog = AppCatalog(app)

    // ---------------------------------------------------------------- filter

    private val _filter = MutableStateFlow(
        HistoryFilter(
            excludedPackages = settings.hiddenPackages,
            trustedSenders = settings.trustedSenders,
        ),
    )
    val filter: StateFlow<HistoryFilter> = _filter.asStateFlow()

    private val _activeDateLabel = MutableStateFlow<String?>(null)
    val activeDateLabel: StateFlow<String?> = _activeDateLabel.asStateFlow()

    private val _filterJumpEvent = MutableStateFlow(0)
    /** Incremented when navigating into History with a pre-applied filter (e.g. from Insights). */
    val filterJumpEvent: StateFlow<Int> = _filterJumpEvent.asStateFlow()

    // --------------------------------------------------------------- paging

    private val _records = MutableStateFlow<List<NotificationRecord>>(emptyList())
    val records: StateFlow<List<NotificationRecord>> = _records.asStateFlow()

    private val _hasMore = MutableStateFlow(false)
    val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()

    private val _paging = MutableStateFlow(false)
    val paging: StateFlow<Boolean> = _paging.asStateFlow()

    /** How many rows are on screen, always a whole number of pages. */
    private var loadedSpan = VaultDb.PAGE_SIZE

    /** Serialises reloads, which the two collectors below can overlap. */
    private val reloadLock = Mutex()

    init {
        viewModelScope.launch {
            reloadFirstPage()
            refreshSummaryCounts()
        }
        viewModelScope.launch {
            // Coalesce notification bursts so rapid arrivals trigger one clean UI reload
            // instead of overlapping full scans and Keystore decryptions.
            db.revision.drop(1).debounce(250L).collect {
                reloadLock.withLock { reloadLoadedSpan() }
                refreshSummaryCounts()
            }
        }
        viewModelScope.launch {
            // A filter change invalidates every page already loaded.
            _filter.drop(1).collect { reloadFirstPage() }
        }
        viewModelScope.launch {
            // Keep the in-app master switch and status pill synced when toggled from Quick Settings.
            settings.masterEnabledFlow.drop(1).collect { enabled ->
                _settingsState.update { it.copy(masterEnabled = enabled) }
            }
        }
    }

    private suspend fun reloadFirstPage() {
        loadedSpan = VaultDb.PAGE_SIZE
        reloadLock.withLock { reloadLoadedSpan() }
    }

    private val _matchCount = MutableStateFlow(0)
    /** Total matching the current filter, ignoring what has been paged in. */
    val matchCount: StateFlow<Int> = _matchCount.asStateFlow()

    private val _todayCount = MutableStateFlow(0)
    /** Notifications captured since local midnight (excluding hidden apps). */
    val todayCount: StateFlow<Int> = _todayCount.asStateFlow()

    private val _revokedCount = MutableStateFlow(0)
    /** Notifications removed by their app or replaced with a deletion placeholder. */
    val revokedCount: StateFlow<Int> = _revokedCount.asStateFlow()

    private val _todayHourly = MutableStateFlow(IntArray(24))
    /** Hourly distribution since local midnight for History's compact Daily Pulse Ribbon. */
    val todayHourly: StateFlow<IntArray> = _todayHourly.asStateFlow()

    private val _reminderCount = MutableStateFlow(0)
    /** Total saved alerts with an active or overdue follow-up reminder. */
    val reminderCount: StateFlow<Int> = _reminderCount.asStateFlow()

    private val _reminders = MutableStateFlow<List<NotificationRecord>>(emptyList())
    /** Full list of reminders sorted earliest/overdue first for RemindersSheet. */
    val reminders: StateFlow<List<NotificationRecord>> = _reminders.asStateFlow()

    private val _decryptFailureCount = MutableStateFlow(0)
    /** Count of AES-GCM decryption failures observed in this session. */
    val decryptFailureCount: StateFlow<Int> = _decryptFailureCount.asStateFlow()

    private suspend fun refreshSummaryCounts() {
        val now = System.currentTimeMillis()
        val startOfToday = java.time.LocalDate.now()
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val excluded = settings.hiddenPackages
        val (total, today, revoked, hourly, reminderCnt) = withContext(Dispatchers.IO) {
            SummaryCounts(
                total = db.countAll(),
                today = db.countBetween(startOfToday, now, excluded),
                revoked = db.revokedCount(excluded),
                todayHourly = db.hourlyHistogram(startOfToday, excluded),
                reminderCount = db.reminderCount(),
            )
        }
        _settingsState.value = _settingsState.value.copy(totalStored = total)
        _todayCount.value = today
        _revokedCount.value = revoked
        _todayHourly.value = hourly
        _reminderCount.value = reminderCnt
        _decryptFailureCount.value = db.decryptFailureCount()
    }

    fun refreshReminders() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { db.allReminders() }
            _reminders.value = list
            _reminderCount.value = list.size
        }
    }

    /**
     * Reads the whole loaded span plus one probe row and computes the total
     * match count in a single pass so encrypted searches only decrypt once.
     */
    private suspend fun reloadLoadedSpan() {
        val f = _filter.value
        val (page, total) = withContext(Dispatchers.IO) {
            db.queryAndCount(f, limit = loadedSpan + 1)
        }
        _hasMore.value = page.size > loadedSpan
        _records.value = page.take(loadedSpan)
        _matchCount.value = total
        _decryptFailureCount.value = db.decryptFailureCount()
    }

    /** Called by the list as the user approaches the end. Safe to call often. */
    fun loadMore() {
        if (_paging.value || !_hasMore.value) return
        _paging.value = true
        viewModelScope.launch {
            try {
                reloadLock.withLock {
                    val current = _records.value
                    val f = _filter.value
                    if (current.isEmpty()) {
                        loadedSpan = VaultDb.PAGE_SIZE
                        reloadLoadedSpan()
                    } else {
                        val nextPage = withContext(Dispatchers.IO) {
                            db.query(f, limit = VaultDb.PAGE_SIZE + 1, offset = current.size)
                        }
                        val existingIds = current.mapTo(HashSet(current.size * 2)) { it.id }
                        val fresh = nextPage.take(VaultDb.PAGE_SIZE).filter { it.id !in existingIds }
                        loadedSpan += VaultDb.PAGE_SIZE
                        _hasMore.value = nextPage.size > VaultDb.PAGE_SIZE
                        if (fresh.isNotEmpty()) {
                            _records.value = current + fresh
                        }
                    }
                }
            } finally {
                _paging.value = false
            }
        }
    }

    /** Apps that have at least one notification in the vault, for the filter sheet. */
    @OptIn(FlowPreview::class)
    val packagesInVault: StateFlow<List<Pair<String, String>>> =
        db.revision
            .debounce(250L)
            .map { withContext(Dispatchers.IO) { db.packagesInVault() } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ------------------------------------------------------------------ lock

    val isCapturing: StateFlow<Boolean> = CaptureBus.connected
    val capturedThisSession: StateFlow<Int> = CaptureBus.capturedCount
    val dbRevision: StateFlow<Long> = db.revision

    @OptIn(FlowPreview::class)
    val uiRevision: StateFlow<Long> = db.revision
        .debounce(250L)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), db.revision.value)

    // -------------------------------------------------------------- settings

    private val _settingsState = MutableStateFlow(readSettings())
    val settingsState: StateFlow<SettingsState> = _settingsState.asStateFlow()

    init {
        refreshSettings()
    }

    /**
     * Preference-backed fields only, so this stays synchronous and can run from
     * a property initialiser. The stored-count is added by loadSettings().
     */
    private fun readSettings(): SettingsState = SettingsState(
        masterEnabled = settings.masterEnabled,
        retentionDays = settings.retentionDays,
        maxStored = settings.maxStored,
        quietHoursEnabled = settings.quietHoursEnabled,
        quietStartMinutes = settings.quietStartMinutes,
        quietEndMinutes = settings.quietEndMinutes,
        ignoreKeywords = settings.ignoreKeywords,
        hiddenPackages = settings.hiddenPackages,
        trustedSenders = settings.trustedSenders,
        appLockEnabled = settings.appLockEnabled,
        biometricUnlockEnabled = settings.biometricUnlockEnabled,
        hasPin = settings.pinHash.isNotEmpty(),
        hasSeenWelcome = settings.hasSeenWelcome,
        useDynamicColor = settings.useDynamicColor,
        pitchBlackMode = settings.pitchBlackMode,
        blockScreenshots = settings.blockScreenshots,
        totalStored = 0,
    )

    /** Re-reads settings and optionally refreshes DB summary counts. */
    private suspend fun loadSettings(refreshCounts: Boolean = true) {
        val snap = readSettings()
        val currentFilter = _filter.value
        if (currentFilter.excludedPackages != snap.hiddenPackages ||
            currentFilter.trustedSenders != snap.trustedSenders
        ) {
            _filter.value = currentFilter.copy(
                excludedPackages = snap.hiddenPackages,
                trustedSenders = snap.trustedSenders,
            )
        }
        _settingsState.value = snap.copy(totalStored = _settingsState.value.totalStored)
        if (refreshCounts) {
            refreshSummaryCounts()
        }
    }

    fun refreshSettings(refreshCounts: Boolean = true) {
        viewModelScope.launch { loadSettings(refreshCounts) }
    }

    // -------------------------------------------------------------- analytics

    private val _analytics = MutableStateFlow(AnalyticsState())
    val analytics: StateFlow<AnalyticsState> = _analytics.asStateFlow()
    private var analyticsJob: Job? = null

    fun refreshAnalytics(days: Int = 30) {
        analyticsJob?.cancel()
        analyticsJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            val excluded = settings.hiddenPackages
            val trusted = settings.trustedSenders
            _analytics.value = withContext(Dispatchers.IO) {
                val zone = java.time.ZoneId.systemDefault()
                val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                val (since, until, startDate, endDate) = when (days) {
                    1 -> {
                        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
                        WindowBounds(start, now, today, today)
                    }
                    -1 -> {
                        val yesterday = today.minusDays(1)
                        val start = yesterday.atStartOfDay(zone).toInstant().toEpochMilli()
                        val end = today.atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                        WindowBounds(start, end, yesterday, yesterday)
                    }
                    0 -> {
                        WindowBounds(0L, now, today.minusDays(29), today)
                    }
                    else -> {
                        val start = now - days * 24L * 60L * 60L * 1000L
                        WindowBounds(start, now, today.minusDays((days - 1).coerceAtLeast(0).toLong()), today)
                    }
                }
                val signalMap = SignalKind.entries.associateWith { 0 }.toMutableMap()
                val weekdayCounts = mutableMapOf<java.time.DayOfWeek, Int>()
                val hourly = IntArray(24)
                val rawDaily = mutableMapOf<String, Int>()
                val appCounts = mutableMapOf<String, Int>()
                val appLabels = mutableMapOf<String, String>()
                var total = 0
                var quiet = 0
                var flagged = 0
                var revoked = 0
                var earliestDate: java.time.LocalDate? = null

                db.forEachMatching(
                    HistoryFilter(
                        excludedPackages = excluded,
                        from = if (since > 0L) since else null,
                        to = until,
                    ),
                ) { rec ->
                    ensureActive()
                    total++
                    val kind = NotificationClassifier.classify(rec)
                    signalMap[kind] = (signalMap[kind] ?: 0) + 1
                    if (rec.duringQuietHours) quiet++
                    if (NotificationClassifier.assessRisk(rec, trusted).isFlagged) flagged++
                    if (rec.wasRevoked) revoked++

                    val zoned = java.time.Instant.ofEpochMilli(rec.postedAt).atZone(zone)
                    hourly[zoned.hour]++
                    val localDate = zoned.toLocalDate()
                    if (earliestDate == null || localDate.isBefore(earliestDate)) {
                        earliestDate = localDate
                    }
                    val dayKey = localDate.toString()
                    rawDaily[dayKey] = (rawDaily[dayKey] ?: 0) + 1
                    val dow = zoned.dayOfWeek
                    weekdayCounts[dow] = (weekdayCounts[dow] ?: 0) + 1

                    appCounts[rec.packageName] = (appCounts[rec.packageName] ?: 0) + 1
                    if (rec.appLabel.isNotBlank()) {
                        val existing = appLabels[rec.packageName]
                        if (existing == null || rec.appLabel > existing) {
                            appLabels[rec.packageName] = rec.appLabel
                        }
                    }
                }

                val effectiveStart = if (days == 0 && earliestDate != null && earliestDate!!.isAfter(today.minusDays(89))) {
                    earliestDate!!
                } else {
                    startDate
                }
                val filledDaily = buildList {
                    var cursor = effectiveStart
                    while (!cursor.isAfter(endDate)) {
                        val key = cursor.toString()
                        add(key to (rawDaily[key] ?: 0))
                        cursor = cursor.plusDays(1)
                    }
                }
                val topApps = appCounts.entries
                    .sortedByDescending { it.value }
                    .take(20)
                    .map { (pkg, count) ->
                        AppCount(pkg, appLabels[pkg] ?: pkg, count)
                    }
                val topWeekday = weekdayCounts.maxByOrNull { it.value }
                val busiestWeekday = topWeekday?.key?.getDisplayName(
                    java.time.format.TextStyle.SHORT,
                    java.util.Locale.getDefault(),
                )
                AnalyticsState(
                    windowDays = days,
                    topApps = topApps,
                    activeAppCount = appCounts.size,
                    hourly = hourly,
                    daily = filledDaily,
                    totalInWindow = total,
                    signalCounts = signalMap,
                    quietCount = quiet,
                    flaggedCount = flagged,
                    revokedCount = revoked,
                    busiestWeekday = busiestWeekday,
                    busiestWeekdayCount = topWeekday?.value ?: 0,
                )
            }
        }
    }

    // -------------------------------------------------------------- artifacts

    private val _artifacts = MutableStateFlow(VaultArtifactsState())
    val artifacts: StateFlow<VaultArtifactsState> = _artifacts.asStateFlow()
    private var artifactsJob: Job? = null
    private var lastArtifactsKey: Triple<Long, Set<String>, Set<String>>? = null

    /** Streams the encrypted vault to rebuild the zero-permission Links & Entities hub index. */
    fun refreshArtifacts(force: Boolean = false) {
        val excluded = settings.hiddenPackages
        val trusted = settings.trustedSenders
        val key = Triple(db.revision.value, excluded, trusted)
        if (!force && _artifacts.value.isLoaded && lastArtifactsKey == key) return
        artifactsJob?.cancel()
        artifactsJob = viewModelScope.launch {
            val built = withContext(Dispatchers.IO) {
                val acc = VaultArtifactsAccumulator(trustedSenders = trusted)
                db.forEachMatching(HistoryFilter(excludedPackages = excluded)) { rec ->
                    ensureActive()
                    acc.accept(rec)
                }
                acc.build()
            }
            lastArtifactsKey = key
            _artifacts.value = built
            _decryptFailureCount.value = db.decryptFailureCount()
        }
    }

    // ---------------------------------------------------------------- filter

    fun setSearchText(text: String) {
        _filter.value = _filter.value.copy(text = text)
    }

    fun togglePackageFilter(pkg: String) {
        val current = _filter.value.packages
        _filter.value = _filter.value.copy(
            packages = if (pkg in current) current - pkg else current + pkg,
        )
    }

    fun clearPackageFilter() {
        if (_filter.value.packages.isNotEmpty()) {
            _filter.value = _filter.value.copy(packages = emptySet())
        }
    }

    fun setDateRange(from: Long?, to: Long?, label: String? = null) {
        _activeDateLabel.value = if (from == null) null else label
        _filter.value = _filter.value.copy(from = from, to = to)
    }

    fun setOnlyUnread(value: Boolean) {
        _filter.value = _filter.value.copy(onlyUnread = value)
    }

    fun setOnlyStarred(value: Boolean) {
        _filter.value = _filter.value.copy(onlyStarred = value)
    }

    fun setHideQuietHours(value: Boolean) {
        _filter.value = _filter.value.copy(hideQuietHours = value)
    }

    fun toggleSignalFilter(kind: SignalKind) {
        val current = _filter.value.signalKind
        _filter.value = _filter.value.copy(signalKind = if (current == kind) null else kind)
    }

    fun setOnlyFlagged(value: Boolean) {
        _filter.value = _filter.value.copy(onlyFlagged = value)
    }

    fun setOnlyRevoked(value: Boolean) {
        _filter.value = _filter.value.copy(onlyRevoked = value)
    }

    /** Switches the mutually-exclusive History lens in a single query while preserving modifiers. */
    fun setPrimaryLens(
        signalKind: SignalKind? = null,
        onlyFlagged: Boolean = false,
        onlyRevoked: Boolean = false,
    ) {
        _filter.value = _filter.value.copy(
            signalKind = signalKind,
            onlyFlagged = onlyFlagged,
            onlyRevoked = onlyRevoked,
        )
    }

    private fun filterBoundsForWindow(windowDays: Int?): Triple<Long?, Long?, String?> {
        val now = System.currentTimeMillis()
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (windowDays) {
            null, 0 -> Triple(null, null, null)
            1 -> Triple(today.atStartOfDay(zone).toInstant().toEpochMilli(), now, "Today")
            -1 -> {
                val yesterday = today.minusDays(1)
                Triple(
                    yesterday.atStartOfDay(zone).toInstant().toEpochMilli(),
                    today.atStartOfDay(zone).toInstant().toEpochMilli() - 1L,
                    "Yesterday",
                )
            }
            else -> Triple(now - windowDays * 24L * 60L * 60L * 1000L, now, "Last ${windowDays}d")
        }
    }

    fun showRevokedOnly(windowDays: Int? = null) {
        val (from, to, label) = filterBoundsForWindow(windowDays)
        _activeDateLabel.value = label
        _filter.value = HistoryFilter(
            excludedPackages = settings.hiddenPackages,
            trustedSenders = settings.trustedSenders,
            from = from,
            to = to,
            onlyRevoked = true,
        )
        _filterJumpEvent.update { it + 1 }
    }

    fun showFlaggedOnly(windowDays: Int? = null) {
        val (from, to, label) = filterBoundsForWindow(windowDays)
        _activeDateLabel.value = label
        _filter.value = HistoryFilter(
            excludedPackages = settings.hiddenPackages,
            trustedSenders = settings.trustedSenders,
            from = from,
            to = to,
            onlyFlagged = true,
        )
        _filterJumpEvent.update { it + 1 }
    }

    fun applyAssistantFilter(filter: HistoryFilter, dateLabel: String?) {
        _activeDateLabel.value = if (filter.from == null) null else dateLabel
        _filter.value = filter.copy(
            excludedPackages = settings.hiddenPackages,
            trustedSenders = settings.trustedSenders,
        )
        _filterJumpEvent.update { it + 1 }
    }

    /** Applies a one-tap "Find similar" filter from DetailSheet and scrolls History to the top. */
    fun applyQuickFilter(
        text: String = "",
        packages: Set<String> = emptySet(),
        signalKind: SignalKind? = null,
    ) {
        _activeDateLabel.value = null
        _filter.value = HistoryFilter(
            text = text,
            packages = packages,
            signalKind = signalKind,
            excludedPackages = settings.hiddenPackages,
            trustedSenders = settings.trustedSenders,
        )
        _filterJumpEvent.update { it + 1 }
    }

    /** Applies a parsed structured search patch while preserving user exclusions and safe list. */
    fun updateSearchFilter(
        next: HistoryFilter,
        dateLabel: String? = _activeDateLabel.value,
        hasDatePatch: Boolean = false,
    ) {
        if (hasDatePatch) {
            _activeDateLabel.value = if (next.from == null) null else dateLabel
        }
        _filter.value = next.copy(
            excludedPackages = settings.hiddenPackages,
            trustedSenders = settings.trustedSenders,
        )
    }

    /** Removes a single interactive search chip from the active HistoryFilter. */
    fun removeSearchChip(chipId: String) {
        val next = com.notifvault.app.util.SearchQueryParser.removeChip(_filter.value, chipId)
        if (chipId == "date") {
            _activeDateLabel.value = null
        }
        _filter.value = next
    }

    suspend fun askOffline(query: String): AssistantAnswer = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (query.isBlank()) {
            return@withContext LocalAssistant.answer(
                query = query,
                records = emptyList(),
                trustedSenders = settings.trustedSenders,
                now = now,
            )
        }
        val preFilter = LocalAssistant.preFilterFor(
            query = query,
            excludedPackages = settings.hiddenPackages,
            now = now,
        )
        val candidates = db.exportMatching(preFilter)
        LocalAssistant.answer(
            query = query,
            records = candidates,
            trustedSenders = settings.trustedSenders,
            now = now,
        )
    }

    fun clearFilter() {
        _activeDateLabel.value = null
        _filter.value = HistoryFilter(
            excludedPackages = settings.hiddenPackages,
            trustedSenders = settings.trustedSenders,
        )
    }

    // ----------------------------------------------------------------- record

    fun toggleStar(record: NotificationRecord) {
        db.setStarred(record.id, !record.starred)
    }

    fun toggleRead(record: NotificationRecord) {
        db.setRead(record.id, !record.isRead)
    }

    fun setNote(record: NotificationRecord, note: String?) {
        db.setNote(record.id, note)
    }

    fun setReminder(record: NotificationRecord, remindAt: Long?) {
        val app = getApplication<Application>()
        db.setReminder(record.id, remindAt)
        if (remindAt == null) {
            ReminderScheduler.cancel(app, record.id)
        } else {
            ReminderScheduler.schedule(app, record.id, record.appLabel, remindAt)
        }
    }

    fun markAllRead() {
        db.markAllRead()
    }

    fun delete(record: NotificationRecord) {
        ReminderScheduler.cancel(getApplication(), record.id)
        db.delete(record.id)
    }

    fun deleteAll() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ids = withContext(Dispatchers.IO) {
                val removedIds = db.deleteAllAndRemovedReminderIds()
                db.resetDecryptFailureCount()
                removedIds
            }
            _decryptFailureCount.value = 0
            if (ids.isNotEmpty()) {
                ReminderScheduler.cancelAll(app, ids)
            }
        }
    }

    fun runSweepNow() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val removedIds = db.sweepAndRemovedReminderIds(
                    settings.retentionDays,
                    settings.maxStored,
                    System.currentTimeMillis(),
                )
                if (removedIds.isNotEmpty()) {
                    ReminderScheduler.cancelAll(app, removedIds)
                }
            }
            refreshSettings()
        }
    }

    // --------------------------------------------------------------- settings

    fun setMasterEnabled(value: Boolean) {
        update { settings.masterEnabled = value }
        val app = getApplication<Application>()
        runCatching {
            TileService.requestListeningState(app, ComponentName(app, CaptureTileService::class.java))
        }
    }

    fun setRetentionDays(value: Int) = update { settings.retentionDays = value }

    fun setMaxStored(value: Int) = update { settings.maxStored = value }

    fun setQuietHoursEnabled(value: Boolean) = update { settings.quietHoursEnabled = value }

    fun setQuietWindow(startMinutes: Int, endMinutes: Int) = update {
        settings.quietStartMinutes = startMinutes
        settings.quietEndMinutes = endMinutes
    }

    fun setAppMode(pkg: String, mode: TrackMode) {
        _appRules.value = _appRules.value + (pkg to mode)
        update { settings.setMode(pkg, mode) }
    }

    fun addIgnoreKeyword(keyword: String) = update {
        val trimmed = keyword.trim()
        if (trimmed.isNotEmpty()) settings.ignoreKeywords = settings.ignoreKeywords + trimmed
    }

    fun removeIgnoreKeyword(keyword: String) = update {
        settings.ignoreKeywords = settings.ignoreKeywords - keyword
    }

    fun toggleHidden(pkg: String) = update(refreshCounts = true) {
        val current = settings.hiddenPackages
        val next = if (pkg in current) current - pkg else current + pkg
        settings.hiddenPackages = next
        _filter.value = _filter.value.copy(excludedPackages = next)
    }

    fun trustSender(record: NotificationRecord) = update {
        val key = NotificationClassifier.trustKeyFor(record)
        settings.trustedSenders = settings.trustedSenders + key
    }

    fun untrustSender(record: NotificationRecord) = update {
        val current = settings.trustedSenders
        val key = NotificationClassifier.trustKeyFor(record)
        val appKey = NotificationClassifier.appTrustKeyFor(record.packageName)
        settings.trustedSenders = if (key in current) {
            current - key
        } else {
            current - appKey
        }
    }

    fun removeTrustedKey(key: String) = update {
        settings.trustedSenders = settings.trustedSenders - key
    }

    fun clearTrustedSenders() = update {
        settings.trustedSenders = emptySet()
    }

    fun setAppLockEnabled(value: Boolean) = update { settings.appLockEnabled = value }

    fun setBiometricEnabled(value: Boolean) = update {
        settings.biometricUnlockEnabled = value
    }

    suspend fun saveNewPin(pin: String) {
        val hash = withContext(Dispatchers.Default) { PinHasher.hash(pin) }
        update {
            settings.pinHash = hash
            settings.appLockEnabled = true
            settings.lockFailedAttempts = 0
            settings.lockoutUntilMillis = 0L
        }
    }

    /** Saves a new PIN inside [viewModelScope] so leaving the screen cannot cancel hashing. */
    fun saveNewPinInBackground(pin: String) {
        viewModelScope.launch { saveNewPin(pin) }
    }

    fun removePin() = update {
        settings.pinHash = ""
        settings.lockFailedAttempts = 0
        settings.lockoutUntilMillis = 0L
        if (!settings.biometricUnlockEnabled) {
            settings.appLockEnabled = false
        }
    }

    fun remainingLockoutSeconds(): Int {
        val diff = settings.lockoutUntilMillis - System.currentTimeMillis()
        if (diff <= 0L) return 0
        return ((diff + 999L) / 1000L).toInt()
    }

    fun recordFailedPinAttempt(): Int {
        val attempts = settings.lockFailedAttempts + 1
        settings.lockFailedAttempts = attempts
        if (attempts >= 5) {
            settings.lockoutUntilMillis = System.currentTimeMillis() + 30_000L
        }
        return remainingLockoutSeconds()
    }

    fun clearLockout() {
        settings.lockFailedAttempts = 0
        settings.lockoutUntilMillis = 0L
    }

    /** Checks a typed PIN against the stored PBKDF2 hash off the main thread. */
    suspend fun verifyPin(pin: String): Boolean = withContext(Dispatchers.Default) {
        val matched = settings.pinHash.isNotEmpty() && PinHasher.verify(pin, settings.pinHash)
        if (matched) clearLockout()
        matched
    }

    /** True when the device has a fingerprint, face, or device credential set up. */
    fun hasBiometricsAvailable(): Boolean =
        BiometricManager.from(getApplication()).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        ) == BiometricManager.BIOMETRIC_SUCCESS

    fun markWelcomeSeen() = update { settings.hasSeenWelcome = true }

    fun setUseDynamicColor(value: Boolean) = update { settings.useDynamicColor = value }

    fun setPitchBlackMode(value: Boolean) = update { settings.pitchBlackMode = value }

    fun setBlockScreenshots(value: Boolean) = update { settings.blockScreenshots = value }

    // ------------------------------------------------------------------ apps

    private val _installedApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val installedApps: StateFlow<List<InstalledApp>> = _installedApps.asStateFlow()

    private val _appRules = MutableStateFlow<Map<String, TrackMode>>(emptyMap())
    val appRules: StateFlow<Map<String, TrackMode>> = _appRules.asStateFlow()

    private val _appTotals = MutableStateFlow<Map<String, Int>>(emptyMap())
    val appTotals: StateFlow<Map<String, Int>> = _appTotals.asStateFlow()

    fun refreshApps() {
        viewModelScope.launch {
            val (apps, rules, totals) = withContext(Dispatchers.IO) {
                val launcherApps = catalog.installedApps()
                val knownPkgs = launcherApps.mapTo(HashSet()) { it.packageName }
                val vaultExtras = db.packagesInVault()
                    .filter { (pkg, _) -> pkg !in knownPkgs }
                    .map { (pkg, label) ->
                        InstalledApp(
                            packageName = pkg,
                            label = label.ifBlank { pkg },
                            isSystem = true,
                        )
                    }
                val combined = (launcherApps + vaultExtras).sortedBy { it.label.lowercase() }
                val counts = db.topApps(since = 0L, limit = 500, excludedPackages = emptySet())
                    .associate { it.packageName to it.count }
                Triple(combined, settings.allRules(), counts)
            }
            _installedApps.value = apps
            _appRules.value = rules
            _appTotals.value = totals
        }
    }

    fun refreshAppTotals() {
        viewModelScope.launch {
            val counts = withContext(Dispatchers.IO) {
                db.topApps(since = 0L, limit = 500, excludedPackages = emptySet())
                    .associate { it.packageName to it.count }
            }
            _appTotals.value = counts
        }
    }

    suspend fun findRecord(id: Long): NotificationRecord? = withContext(Dispatchers.IO) {
        db.recordById(id)
    }

    fun launchApp(pkg: String): Boolean = catalog.launch(pkg)

    /** Records for the export picker, honouring all active History filters. */
    suspend fun recordsForExport(): List<NotificationRecord> = withContext(Dispatchers.IO) {
        db.exportMatching(_filter.value)
    }

    private inline fun update(refreshCounts: Boolean = false, block: () -> Unit) {
        block()
        refreshSettings(refreshCounts)
    }
}

private data class SummaryCounts(
    val total: Int,
    val today: Int,
    val revoked: Int,
    val todayHourly: IntArray,
    val reminderCount: Int,
)

private data class WindowBounds(
    val since: Long,
    val until: Long,
    val startDate: java.time.LocalDate,
    val endDate: java.time.LocalDate,
)

/** Everything the Analytics screen draws. */
data class AnalyticsState(
    val windowDays: Int = 30,
    val topApps: List<AppCount> = emptyList(),
    val activeAppCount: Int = 0,
    val hourly: IntArray = IntArray(24),
    val daily: List<Pair<String, Int>> = emptyList(),
    val totalInWindow: Int = 0,
    val signalCounts: Map<SignalKind, Int> = emptyMap(),
    val quietCount: Int = 0,
    val flaggedCount: Int = 0,
    val revokedCount: Int = 0,
    val busiestWeekday: String? = null,
    val busiestWeekdayCount: Int = 0,
) {
    // IntArray gives no structural equality, so compare contents for the
    // Compose recomposition check.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AnalyticsState) return false
        return windowDays == other.windowDays &&
            topApps == other.topApps &&
            activeAppCount == other.activeAppCount &&
            hourly.contentEquals(other.hourly) &&
            daily == other.daily &&
            totalInWindow == other.totalInWindow &&
            signalCounts == other.signalCounts &&
            quietCount == other.quietCount &&
            flaggedCount == other.flaggedCount &&
            revokedCount == other.revokedCount &&
            busiestWeekday == other.busiestWeekday &&
            busiestWeekdayCount == other.busiestWeekdayCount
    }

    override fun hashCode(): Int {
        var result = windowDays
        result = 31 * result + topApps.hashCode()
        result = 31 * result + activeAppCount
        result = 31 * result + hourly.contentHashCode()
        result = 31 * result + daily.hashCode()
        result = 31 * result + totalInWindow
        result = 31 * result + signalCounts.hashCode()
        result = 31 * result + quietCount
        result = 31 * result + flaggedCount
        result = 31 * result + revokedCount
        result = 31 * result + (busiestWeekday?.hashCode() ?: 0)
        result = 31 * result + busiestWeekdayCount
        return result
    }
}
