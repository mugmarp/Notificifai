package com.notifvault.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.EmptyState
import com.notifvault.app.ui.components.LocalDockBottomPadding
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.TimeFormat
import com.notifvault.app.ui.components.VaultSearchField
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.MonoFontFamily
import com.notifvault.app.util.SearchQueryParser
import com.notifvault.app.util.SignalKind
import kotlinx.coroutines.delay

private enum class HistoryLens(val chipIndex: Int, val label: String) {
    ALL(0, "All"),
    MESSAGES(1, "Messages"),
    OTP(2, "OTP"),
    FINANCE(3, "Finance"),
    ORDERS(4, "Orders"),
    FLAGGED(5, "Flagged"),
    RECOVERED(6, "Recovered"),
    PROMOS(7, "Promos"),
}

private fun currentLensOf(filter: HistoryFilter): HistoryLens = when {
    filter.signalKind == SignalKind.MESSAGE -> HistoryLens.MESSAGES
    filter.signalKind == SignalKind.SECURITY -> HistoryLens.OTP
    filter.signalKind == SignalKind.FINANCE -> HistoryLens.FINANCE
    filter.signalKind == SignalKind.DELIVERY -> HistoryLens.ORDERS
    filter.onlyFlagged -> HistoryLens.FLAGGED
    filter.onlyRevoked -> HistoryLens.RECOVERED
    filter.signalKind == SignalKind.PROMO -> HistoryLens.PROMOS
    else -> HistoryLens.ALL
}

private sealed interface HistoryListEntry {
    val key: Any

    data class Header(val title: String, val index: Int, val isFirst: Boolean) : HistoryListEntry {
        override val key: String = "hdr_${index}_$title"
    }

    data class Row(
        val record: NotificationRecord,
        val isFirstInGroup: Boolean,
        val isLastInGroup: Boolean,
    ) : HistoryListEntry {
        override val key: Long = record.id
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: VaultViewModel,
    accessGranted: Boolean,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onOpenHub: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
) {
    val records by viewModel.records.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val packages by viewModel.packagesInVault.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val matchCount by viewModel.matchCount.collectAsStateWithLifecycle()
    val todayCount by viewModel.todayCount.collectAsStateWithLifecycle()
    val todayHourly by viewModel.todayHourly.collectAsStateWithLifecycle()
    val revokedCount by viewModel.revokedCount.collectAsStateWithLifecycle()
    val reminderCount by viewModel.reminderCount.collectAsStateWithLifecycle()
    val decryptFailureCount by viewModel.decryptFailureCount.collectAsStateWithLifecycle()
    val hasMore by viewModel.hasMore.collectAsStateWithLifecycle()
    val paging by viewModel.paging.collectAsStateWithLifecycle()
    val activeDateLabel by viewModel.activeDateLabel.collectAsStateWithLifecycle()
    val filterJumpEvent by viewModel.filterJumpEvent.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current
    val dockPadding = LocalDockBottomPadding.current +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var searchText by rememberSaveable { mutableStateOf(filter.text) }
    var searchFocused by remember { mutableStateOf(false) }
    var showAppFilter by remember { mutableStateOf(false) }
    var showDateFilter by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<NotificationRecord?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val chipRowState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val activeLens = currentLensOf(filter)
    val activeChips = remember(filter, activeDateLabel) {
        SearchQueryParser.activeChips(filter, activeDateLabel)
    }
    val tokenSuggestions = remember(searchText) {
        SearchQueryParser.suggestionsFor(searchText)
    }
    val showSearchTools = searchFocused || searchText.isNotBlank() || activeChips.isNotEmpty() || filter.isActive

    fun applyLens(lens: HistoryLens) {
        when (lens) {
            HistoryLens.ALL -> viewModel.setPrimaryLens()
            HistoryLens.MESSAGES -> viewModel.setPrimaryLens(signalKind = SignalKind.MESSAGE)
            HistoryLens.OTP -> viewModel.setPrimaryLens(signalKind = SignalKind.SECURITY)
            HistoryLens.FINANCE -> viewModel.setPrimaryLens(signalKind = SignalKind.FINANCE)
            HistoryLens.ORDERS -> viewModel.setPrimaryLens(signalKind = SignalKind.DELIVERY)
            HistoryLens.FLAGGED -> viewModel.setPrimaryLens(onlyFlagged = true)
            HistoryLens.RECOVERED -> viewModel.setPrimaryLens(onlyRevoked = true)
            HistoryLens.PROMOS -> viewModel.setPrimaryLens(signalKind = SignalKind.PROMO)
        }
    }

    fun stepLens(delta: Int) {
        val all = HistoryLens.entries
        val nextIndex = (activeLens.ordinal + delta).coerceIn(0, all.lastIndex)
        if (nextIndex != activeLens.ordinal) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            applyLens(all[nextIndex])
        }
    }

    fun commitSearchInput(raw: String, onlyCompleted: Boolean) {
        val parsed = SearchQueryParser.parse(
            input = raw,
            base = filter,
            onlyCompleted = onlyCompleted,
        )
        if (parsed.recognizedCount > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            searchText = parsed.remainingText
            val liveQuery = if (onlyCompleted) {
                SearchQueryParser.stripTrailingIncompleteToken(parsed.remainingText)
            } else {
                parsed.remainingText
            }
            viewModel.updateSearchFilter(
                next = parsed.filterPatch.copy(text = liveQuery),
                dateLabel = parsed.dateLabel,
                hasDatePatch = parsed.hasDatePatch,
            )
        } else {
            val liveQuery = if (onlyCompleted) {
                SearchQueryParser.stripTrailingIncompleteToken(raw)
            } else {
                raw
            }
            if (liveQuery != filter.text) {
                viewModel.setSearchText(liveQuery)
            }
        }
    }

    LaunchedEffect(activeLens) {
        chipRowState.animateScrollToItem(activeLens.chipIndex)
    }

    // Keep the text input in sync when filter.text is cleared externally.
    LaunchedEffect(filter.text) {
        if (filter.text.isEmpty() && searchText.isNotEmpty() && !searchText.contains(':')) {
            searchText = ""
        }
    }

    // Debounce search text and materialize completed structured tokens into chips.
    LaunchedEffect(searchText) {
        if (searchText == filter.text) return@LaunchedEffect
        if (searchText.isEmpty()) {
            viewModel.setSearchText("")
        } else {
            delay(180L)
            commitSearchInput(searchText, onlyCompleted = true)
        }
    }

    LaunchedEffect(filterJumpEvent) {
        if (filterJumpEvent > 0) {
            searchText = filter.text
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(listState, hasMore) {
        if (!hasMore) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                val total = listState.layoutInfo.totalItemsCount
                if (total > 0 && lastVisible >= total - 5) viewModel.loadMore()
            }
    }

    val visibleRecords = records
    val groupedEntries = remember(visibleRecords) {
        if (visibleRecords.isEmpty()) return@remember emptyList()
        val now = System.currentTimeMillis()
        val headers = visibleRecords.map { TimeFormat.dayHeader(it.postedAt, now) }
        buildList(visibleRecords.size + 4) {
            visibleRecords.forEachIndexed { index, record ->
                val header = headers[index]
                val isFirst = index == 0 || header != headers[index - 1]
                val isLast = index == visibleRecords.lastIndex || header != headers[index + 1]
                if (isFirst) {
                    add(HistoryListEntry.Header(header, index = index, isFirst = index == 0))
                }
                add(HistoryListEntry.Row(record, isFirstInGroup = isFirst, isLastInGroup = isLast))
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(colors.cardSurfaceElevated, RoundedCornerShape(9.dp))
                                .border(1.dp, colors.hairlineBorder, RoundedCornerShape(9.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Text(
                            text = "Noticifai",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    val statusText = when {
                        !accessGranted -> "Off"
                        !settings.masterEnabled -> "Paused"
                        else -> "Live"
                    }
                    val statusActive = accessGranted && settings.masterEnabled
                    Pill(
                        text = statusText,
                        container = if (statusActive) colors.accentTintSurface else colors.dangerSurface,
                        content = if (statusActive) colors.accentTintContent else colors.dangerContent,
                        borderColor = if (statusActive) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        } else {
                            colors.dangerBorder
                        },
                        modifier = Modifier.padding(end = 2.dp),
                    )
                    IconButton(
                        onClick = onOpenHub,
                        modifier = Modifier.testTag("open_vault_hub_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = "Links & Entities hub",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setOnlyStarred(!filter.onlyStarred) },
                        modifier = Modifier.testTag("quick_starred_button"),
                    ) {
                        Icon(
                            imageVector = if (filter.onlyStarred) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = if (filter.onlyStarred) "Show all" else "Show starred",
                            tint = if (filter.onlyStarred) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("history_more_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More options",
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(if (reminderCount > 0) "Reminders ($reminderCount)" else "Reminders")
                                },
                                onClick = {
                                    showMenu = false
                                    onOpenReminders()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export CSV") },
                                onClick = {
                                    showMenu = false
                                    onExportCsv()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Export JSON") },
                                onClick = {
                                    showMenu = false
                                    onExportJson()
                                },
                            )
                            if (settings.totalStored > 0) {
                                DropdownMenuItem(
                                    text = { Text("Mark all read") },
                                    onClick = {
                                        showMenu = false
                                        viewModel.markAllRead()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete all history") },
                                    onClick = {
                                        showMenu = false
                                        confirmClearAll = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (decryptFailureCount > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.dangerSurface,
                    border = BorderStroke(1.dp, colors.dangerBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("decrypt_warning_banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = colors.dangerContent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Some saved fields could not be decrypted ($decryptFailureCount). Your device keystore may have reset.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.dangerContent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            VaultSearchField(
                value = searchText,
                onValueChange = { searchText = it },
                placeholder = "Search text or tokens (type:otp, has:link)",
                testTag = "history_search_input",
                onSearch = { commitSearchInput(searchText, onlyCompleted = false) },
                onFocusChanged = { searchFocused = it },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )

            AnimatedVisibility(
                visible = searchFocused || searchText.isNotBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                SearchTokenSuggestionStrip(
                    suggestions = tokenSuggestions,
                    onPick = { suggestion ->
                        val lastWord = searchText.substringAfterLast(' ').lowercase()
                        val shouldReplaceLast = lastWord.isNotEmpty() && (
                            lastWord.contains(':') ||
                                suggestion.token.lowercase().startsWith(lastWord)
                            )
                        val baseText = if (shouldReplaceLast) {
                            if (searchText.contains(' ')) searchText.substringBeforeLast(' ') else ""
                        } else {
                            searchText.trimEnd()
                        }
                        if (suggestion.token.endsWith(":")) {
                            searchText = listOf(baseText, suggestion.token)
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                        } else {
                            commitSearchInput(
                                listOf(baseText, suggestion.token)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" "),
                                onlyCompleted = false,
                            )
                        }
                    },
                )
            }

            FilterChipRow(
                filter = filter,
                activeDateLabel = activeDateLabel,
                listState = chipRowState,
                onClearAll = {
                    searchText = ""
                    viewModel.clearFilter()
                },
                onToggleUnread = { viewModel.setOnlyUnread(!filter.onlyUnread) },
                onToggleStarred = { viewModel.setOnlyStarred(!filter.onlyStarred) },
                onToggleSecurity = {
                    applyLens(if (activeLens == HistoryLens.OTP) HistoryLens.ALL else HistoryLens.OTP)
                },
                onToggleFinance = {
                    applyLens(if (activeLens == HistoryLens.FINANCE) HistoryLens.ALL else HistoryLens.FINANCE)
                },
                onToggleDelivery = {
                    applyLens(if (activeLens == HistoryLens.ORDERS) HistoryLens.ALL else HistoryLens.ORDERS)
                },
                onToggleMessages = {
                    applyLens(if (activeLens == HistoryLens.MESSAGES) HistoryLens.ALL else HistoryLens.MESSAGES)
                },
                onTogglePromos = {
                    applyLens(if (activeLens == HistoryLens.PROMOS) HistoryLens.ALL else HistoryLens.PROMOS)
                },
                onToggleFlagged = {
                    applyLens(if (activeLens == HistoryLens.FLAGGED) HistoryLens.ALL else HistoryLens.FLAGGED)
                },
                onToggleRevoked = {
                    applyLens(if (activeLens == HistoryLens.RECOVERED) HistoryLens.ALL else HistoryLens.RECOVERED)
                },
                onToggleHideQuiet = { viewModel.setHideQuietHours(!filter.hideQuietHours) },
                onOpenApps = { showAppFilter = true },
                onOpenDates = { showDateFilter = true },
            )

            AnimatedVisibility(
                visible = showSearchTools,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ActiveSearchChipRow(
                        chips = activeChips,
                        onRemove = { chipId -> viewModel.removeSearchChip(chipId) },
                    )
                    if (searchFocused || searchText.isNotBlank() || filter.from != null) {
                        InlineDateScopeStrip(
                            activeDateLabel = activeDateLabel,
                            hasDateFilter = filter.from != null,
                            onPickDate = { token ->
                                val parsed = SearchQueryParser.parseDateToken(token) ?: return@InlineDateScopeStrip
                                viewModel.setDateRange(parsed.first, parsed.second, parsed.third)
                            },
                        )
                    }
                    if (filter.isActive) {
                        MatchingCaptionBar(
                            caption = remember(filter, activeDateLabel, matchCount) {
                                SearchQueryParser.matchingCaption(filter, activeDateLabel, matchCount)
                            },
                        )
                    }
                }
            }

            when {
                !accessGranted && visibleRecords.isEmpty() && !filter.isActive -> EmptyState(
                    icon = Icons.Filled.Inbox,
                    title = "Not connected yet",
                    message = "Turn on notification access using the banner at the top, " +
                        "then notifications will start appearing here.",
                )

                visibleRecords.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DailyPulseRibbon(
                            todayCount = todayCount,
                            totalStored = settings.totalStored,
                            matchCount = matchCount,
                            filterActive = filter.isActive,
                            todayHourly = todayHourly,
                            activeLens = activeLens,
                            onStepLens = ::stepLens,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                        EmptyState(
                            icon = if (filter.isActive) Icons.Filled.Search else Icons.Filled.Inbox,
                            title = if (filter.isActive) "Nothing found" else "Nothing captured yet",
                            message = if (filter.isActive) {
                                "Try another keyword, broaden the date range, or clear your filters."
                            } else {
                                "Every notification your phone receives will be saved here " +
                                    "and kept until you delete it."
                            },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (filter.isActive) {
                            EmptyFilterRecoveryActions(
                                hasDateFilter = filter.from != null,
                                onExpandAllTime = { viewModel.setDateRange(null, null, null) },
                                onClearAll = {
                                    searchText = ""
                                    viewModel.clearFilter()
                                },
                            )
                        }
                    }
                }

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 14.dp,
                        top = 4.dp,
                        bottom = dockPadding + 16.dp,
                    ),
                ) {
                    item(key = "hero") {
                        DailyPulseRibbon(
                            todayCount = todayCount,
                            totalStored = settings.totalStored,
                            matchCount = matchCount,
                            filterActive = filter.isActive,
                            todayHourly = todayHourly,
                            activeLens = activeLens,
                            onStepLens = ::stepLens,
                            modifier = Modifier.padding(start = 2.dp, top = 2.dp, bottom = 8.dp),
                        )
                    }

                    if (revokedCount > 0 && !filter.isActive) {
                        item(key = "recoveredBanner") {
                            RecoveredMessagesCard(
                                count = revokedCount,
                                onClick = { viewModel.showRevokedOnly() },
                                modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
                            )
                        }
                    }

                    items(
                        items = groupedEntries,
                        key = { entry -> entry.key },
                    ) { entry ->
                        when (entry) {
                            is HistoryListEntry.Header -> Text(
                                text = entry.title.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    letterSpacing = 1.1.sp,
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    top = if (entry.isFirst) 2.dp else 12.dp,
                                    bottom = 6.dp,
                                    start = 4.dp,
                                ),
                            )
                            is HistoryListEntry.Row -> NotificationRow(
                                record = entry.record,
                                trustedSenders = settings.trustedSenders,
                                isFirstInGroup = entry.isFirstInGroup,
                                isLastInGroup = entry.isLastInGroup,
                                onClick = { detail = entry.record },
                                onToggleStar = { viewModel.toggleStar(entry.record) },
                                onToggleRead = { viewModel.toggleRead(entry.record) },
                            )
                        }
                    }

                    if (paging) {
                        item(key = "paging") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    } else if (hasMore) {
                        item(key = "loadMore") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(onClick = { viewModel.loadMore() }) {
                                    Text("Load more")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppFilter) {
        AppFilterSheet(
            packages = packages,
            selectedPackages = filter.packages,
            onTogglePackage = viewModel::togglePackageFilter,
            onClear = {
                viewModel.clearPackageFilter()
                showAppFilter = false
            },
            onDismiss = { showAppFilter = false },
        )
    }

    if (showDateFilter) {
        DateFilterSheet(
            currentFrom = filter.from,
            activeDateLabel = activeDateLabel,
            onSelectSpan = { shortLabel, spanMs ->
                if (spanMs == null) {
                    viewModel.setDateRange(null, null, null)
                } else {
                    val now = System.currentTimeMillis()
                    viewModel.setDateRange(now - spanMs, now, shortLabel)
                }
                showDateFilter = false
            },
            onSelectRange = { label, from, to ->
                viewModel.setDateRange(from, to, label)
                showDateFilter = false
            },
            onDismiss = { showDateFilter = false },
        )
    }

    detail?.let { record ->
        DetailSheet(
            record = record,
            trustedSenders = settings.trustedSenders,
            onDismiss = { detail = null },
            onToggleStar = {
                viewModel.toggleStar(record)
                detail = record.copy(starred = !record.starred)
            },
            onToggleRead = {
                viewModel.toggleRead(record)
                detail = record.copy(isRead = !record.isRead)
            },
            onOpenApp = {
                if (!viewModel.launchApp(record.packageName)) {
                    Toast.makeText(context, "Cannot open this app", Toast.LENGTH_SHORT).show()
                }
            },
            onDelete = {
                viewModel.delete(record)
                detail = null
            },
            onTrustSender = {
                viewModel.trustSender(record)
                Toast.makeText(context, "Added to safe senders", Toast.LENGTH_SHORT).show()
            },
            onUntrustSender = {
                viewModel.untrustSender(record)
                Toast.makeText(context, "Removed from safe senders", Toast.LENGTH_SHORT).show()
            },
            onSaveNote = { newNote ->
                val cleaned = newNote?.trim()?.ifBlank { null }
                viewModel.setNote(record, cleaned)
                detail = record.copy(note = cleaned)
                Toast.makeText(
                    context,
                    if (cleaned == null) "Note removed" else "Note saved encrypted",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onSetReminder = { remindAt ->
                viewModel.setReminder(record, remindAt)
                detail = record.copy(remindAt = remindAt)
                Toast.makeText(
                    context,
                    if (remindAt == null) "Reminder cleared" else "Reminder scheduled",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onFindSimilar = { text, packages, kind ->
                viewModel.applyQuickFilter(text = text, packages = packages, signalKind = kind)
            },
        )
    }

    if (confirmClearAll) {
        ConfirmClearAllSheet(
            totalStored = settings.totalStored,
            onConfirm = {
                viewModel.deleteAll()
                confirmClearAll = false
            },
            onDismiss = { confirmClearAll = false },
        )
    }

    LaunchedEffect(visibleRecords) {
        val open = detail ?: return@LaunchedEffect
        val refreshed = visibleRecords.firstOrNull { it.id == open.id }
        if (refreshed != null) {
            detail = refreshed
        }
    }
}

/**
 * Compact Daily Pulse Ribbon giving instant telemetry without eating above-the-fold space:
 * tabular "+N today", stored total (or match ratio), and a crisp 24-hour micro-sparkline.
 */
@Composable
private fun DailyPulseRibbon(
    todayCount: Int,
    totalStored: Int,
    matchCount: Int,
    filterActive: Boolean,
    todayHourly: IntArray,
    activeLens: HistoryLens,
    onStepLens: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNoticifaiColors.current
    val primary = MaterialTheme.colorScheme.primary
    val muted = colors.hairlineBorder
    val currentHour = remember(todayHourly, todayCount) { java.time.LocalTime.now().hour }
    var totalDrag by remember { mutableFloatStateOf(0f) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Daily pulse strip. Lens: ${activeLens.label}. Swipe left or right to switch lens."
            }
            .pointerInput(activeLens) {
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        totalDrag += dragAmount
                    },
                    onDragEnd = {
                        when {
                            totalDrag <= -56f -> onStepLens(+1)
                            totalDrag >= 56f -> onStepLens(-1)
                        }
                        totalDrag = 0f
                    },
                    onDragCancel = { totalDrag = 0f },
                )
            }
            .testTag("history_pulse_ribbon"),
        shape = RoundedCornerShape(14.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.hairlineBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(primary),
                    )
                    Text(
                        text = "+$todayCount",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = MonoFontFamily,
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.Bold,
                        color = primary,
                    )
                    Text(
                        text = if (filterActive) {
                            "today · $matchCount / $totalStored"
                        } else {
                            "today · $totalStored stored"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontSize = 11.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                // 24-hour micro-sparkline showing today's arrival cadence at a glance.
                Canvas(
                    modifier = Modifier
                        .width(72.dp)
                        .height(18.dp),
                ) {
                    val maxVal = (todayHourly.maxOrNull() ?: 0).coerceAtLeast(1)
                    val barCount = 24
                    val step = size.width / barCount
                    val barWidth = (step * 0.58f).coerceAtLeast(1.5f)
                    for (h in 0 until barCount) {
                        val count = todayHourly.getOrElse(h) { 0 }
                        val fraction = count.toFloat() / maxVal.toFloat()
                        val barHeight = if (count > 0) {
                            (size.height * fraction).coerceAtLeast(3f)
                        } else {
                            2f
                        }
                        val color = when {
                            h == currentHour && count > 0 -> primary
                            count > 0 -> primary.copy(alpha = 0.55f)
                            h <= currentHour -> muted
                            else -> muted.copy(alpha = 0.35f)
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x = h * step, y = size.height - barHeight),
                            size = Size(width = barWidth, height = barHeight),
                            cornerRadius = CornerRadius(1.5f, 1.5f),
                        )
                    }
                }
            }

            // Compact lens pager dots signaling swipe-to-switch-lens right on the pulse strip.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    HistoryLens.entries.forEach { lens ->
                        val active = lens == activeLens
                        Box(
                            modifier = Modifier
                                .height(3.dp)
                                .width(if (active) 16.dp else 5.dp)
                                .clip(CircleShape)
                                .background(if (active) primary else muted),
                        )
                    }
                }
                Text(
                    text = "Swipe · ${activeLens.label}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
