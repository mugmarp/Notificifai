package com.notifvault.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.EmptyState
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.TimeFormat
import com.notifvault.app.ui.components.VaultSearchField
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.util.SignalKind
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: VaultViewModel,
    accessGranted: Boolean,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
) {
    val records by viewModel.records.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val packages by viewModel.packagesInVault.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val matchCount by viewModel.matchCount.collectAsStateWithLifecycle()
    val todayCount by viewModel.todayCount.collectAsStateWithLifecycle()
    val revokedCount by viewModel.revokedCount.collectAsStateWithLifecycle()
    val hasMore by viewModel.hasMore.collectAsStateWithLifecycle()
    val paging by viewModel.paging.collectAsStateWithLifecycle()
    val activeDateLabel by viewModel.activeDateLabel.collectAsStateWithLifecycle()
    val filterJumpEvent by viewModel.filterJumpEvent.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current

    var searchText by rememberSaveable { mutableStateOf(filter.text) }
    var showAppFilter by remember { mutableStateOf(false) }
    var showDateFilter by remember { mutableStateOf(false) }
    var showAskSheet by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<NotificationRecord?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    // Debounce search text without re-firing unchanged queries on tab return.
    LaunchedEffect(searchText) {
        if (searchText == filter.text) return@LaunchedEffect
        if (searchText.isEmpty()) {
            viewModel.setSearchText("")
        } else {
            delay(200L)
            viewModel.setSearchText(searchText)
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

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.cardSurfaceElevated, RoundedCornerShape(10.dp))
                                .border(1.dp, colors.hairlineBorder, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = "Noticifai",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
                actions = {
                    val statusText = when {
                        !accessGranted -> "Off"
                        !settings.masterEnabled -> "Paused"
                        else -> "• Saving"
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
            VaultSearchField(
                value = searchText,
                onValueChange = { searchText = it },
                placeholder = "Search notifications, senders, apps",
                testTag = "history_search_input",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                trailingAction = {
                    IconButton(
                        onClick = { showAskSheet = true },
                        modifier = Modifier.testTag("ask_noticifai_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentTintSurface, RoundedCornerShape(10.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                    RoundedCornerShape(10.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Ask Noticifai",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
            )

            FilterChipRow(
                filter = filter,
                activeDateLabel = activeDateLabel,
                onClearAll = {
                    searchText = ""
                    viewModel.clearFilter()
                },
                onToggleUnread = { viewModel.setOnlyUnread(!filter.onlyUnread) },
                onToggleStarred = { viewModel.setOnlyStarred(!filter.onlyStarred) },
                onToggleSecurity = { viewModel.toggleSignalFilter(SignalKind.SECURITY) },
                onToggleMessages = { viewModel.toggleSignalFilter(SignalKind.MESSAGE) },
                onTogglePromos = { viewModel.toggleSignalFilter(SignalKind.PROMO) },
                onToggleFlagged = { viewModel.setOnlyFlagged(!filter.onlyFlagged) },
                onToggleRevoked = { viewModel.setOnlyRevoked(!filter.onlyRevoked) },
                onToggleHideQuiet = { viewModel.setHideQuietHours(!filter.hideQuietHours) },
                onOpenApps = { showAppFilter = true },
                onOpenDates = { showDateFilter = true },
            )

            when {
                !accessGranted && visibleRecords.isEmpty() && !filter.isActive -> EmptyState(
                    icon = Icons.Filled.Inbox,
                    title = "Not connected yet",
                    message = "Turn on notification access using the banner at the top, " +
                        "then notifications will start appearing here.",
                )

                visibleRecords.isEmpty() -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        HistoryHeroSummary(
                            todayCount = todayCount,
                            totalStored = settings.totalStored,
                            matchCount = matchCount,
                            filterActive = filter.isActive,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                        EmptyState(
                            icon = if (filter.isActive) Icons.Filled.Search else Icons.Filled.Inbox,
                            title = if (filter.isActive) "No matches" else "Nothing captured yet",
                            message = if (filter.isActive) {
                                "Try a different search, or tap All to clear filters."
                            } else {
                                "Every notification your phone receives will be saved here " +
                                    "and kept until you delete it."
                            },
                        )
                    }
                }

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 4.dp,
                        bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "hero") {
                        HistoryHeroSummary(
                            todayCount = todayCount,
                            totalStored = settings.totalStored,
                            matchCount = matchCount,
                            filterActive = filter.isActive,
                            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                        )
                    }

                    if (revokedCount > 0 && !filter.isActive) {
                        item(key = "recoveredBanner") {
                            RecoveredMessagesCard(
                                count = revokedCount,
                                onClick = { viewModel.showRevokedOnly() },
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                    }

                    itemsIndexed(
                        items = visibleRecords,
                        key = { _, record -> record.id },
                    ) { index, record ->
                        val header = TimeFormat.dayHeader(record.postedAt)
                        val prevHeader = visibleRecords.getOrNull(index - 1)
                            ?.let { TimeFormat.dayHeader(it.postedAt) }
                        if (index == 0 || header != prevHeader) {
                            Text(
                                text = header.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(
                                    top = if (index == 0) 2.dp else 10.dp,
                                    bottom = 2.dp,
                                    start = 2.dp,
                                ),
                            )
                        }
                        NotificationRow(
                            record = record,
                            trustedSenders = settings.trustedSenders,
                            onClick = { detail = record },
                            onToggleStar = { viewModel.toggleStar(record) },
                        )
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
        )
    }

    if (showAskSheet) {
        AskSheet(
            onAsk = { viewModel.askOffline(it) },
            onOpenRecord = { rec ->
                showAskSheet = false
                detail = rec
            },
            onApplyFilter = { suggested, dateLabel ->
                viewModel.applyAssistantFilter(suggested, dateLabel)
            },
            onDismiss = { showAskSheet = false },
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

@Composable
private fun HistoryHeroSummary(
    todayCount: Int,
    totalStored: Int,
    matchCount: Int,
    filterActive: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val noun = if (todayCount == 1) "notification" else "notifications"
        val headline = buildAnnotatedString {
            append("$todayCount $noun\n")
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                append("kept today.")
            }
        }
        Text(
            text = headline,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (filterActive) {
                "$matchCount matching · $totalStored stored total"
            } else {
                "$totalStored stored locally"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
