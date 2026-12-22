package com.notifvault.app.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.InsertChartOutlined
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.notifvault.app.ui.AnalyticsState
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.AppIcon
import com.notifvault.app.ui.components.EmptyState
import com.notifvault.app.ui.components.LocalDockBottomPadding
import com.notifvault.app.ui.components.SectionCard
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

private val WINDOW_OPTIONS = listOf(
    1 to "Today",
    -1 to "Yesterday",
    7 to "7d",
    30 to "30d",
    0 to "All",
)

/**
 * Where the noise is coming from: radial 24-hour rhythm, proportional signal ribbon,
 * loudest apps, and Scam Guard / recovered counts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: VaultViewModel,
    onOpenFlagged: (windowDays: Int) -> Unit = {},
    onOpenRevoked: (windowDays: Int) -> Unit = {},
    onOpenHub: () -> Unit = {},
) {
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val uiRevision by viewModel.uiRevision.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dockPadding = LocalDockBottomPadding.current +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val initialPage = WINDOW_OPTIONS.indexOfFirst { it.first == analytics.windowDays }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage) { WINDOW_OPTIONS.size }
    val chipRowState = rememberLazyListState()

    val activeWindowDays = WINDOW_OPTIONS[pagerState.settledPage].first
    LaunchedEffect(pagerState.settledPage) {
        chipRowState.animateScrollToItem(pagerState.settledPage)
        viewModel.refreshAnalytics(activeWindowDays)
    }
    LaunchedEffect(uiRevision, settings.hiddenPackages, settings.trustedSenders) {
        viewModel.refreshAnalytics(activeWindowDays)
    }

    val state = analytics

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text(
                            text = "Insights",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = analyticsWindowSubtitle(activeWindowDays),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
            LazyRow(
                state = chipRowState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(WINDOW_OPTIONS) { index, (days, label) ->
                    val selected = pagerState.currentPage == index
                    val tagSuffix = when (days) {
                        1 -> "today"
                        -1 -> "yesterday"
                        0 -> "all"
                        else -> "${days}d"
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        shape = CircleShape,
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = colors.cardSurface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.hairlineBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("insights_window_$tagSuffix"),
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("insights_pager"),
                beyondViewportPageCount = 0,
            ) { pageIndex ->
                val pageDays = WINDOW_OPTIONS[pageIndex].first
                if (state.windowDays != pageDays) {
                    Box(modifier = Modifier.fillMaxSize())
                    return@HorizontalPager
                }

                if (state.totalInWindow == 0) {
                    EmptyState(
                        icon = Icons.Filled.InsertChartOutlined,
                        title = "Nothing to report yet",
                        message = "Once notifications have been captured for this window, this " +
                            "screen shows your 24-hour rhythm, top apps, and Scam Guard alerts.",
                    )
                    return@HorizontalPager
                }

                val peakHour = state.hourly.withIndex()
                    .filter { it.value > 0 }
                    .maxByOrNull { it.value }
                    ?.index
                val maxAppCount = state.topApps.firstOrNull()?.count?.coerceAtLeast(1) ?: 1
                val daySpan = when (state.windowDays) {
                    1, -1 -> 1
                    0 -> state.daily.size.coerceAtLeast(1)
                    else -> state.windowDays.coerceAtLeast(1)
                }
                val avgPerDay = state.totalInWindow.toFloat() / daySpan
                val paceLabel = if (avgPerDay < 1f) "<1/d" else "~${avgPerDay.roundToInt()}/d"

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        end = 14.dp,
                        top = 6.dp,
                        bottom = dockPadding + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                item(key = "hero") {
                    InsightsHeroCard(
                        state = state,
                        paceLabel = paceLabel,
                        peakHour = peakHour,
                        onShareRecap = {
                            val shareText = buildRecapShareText(state, peakHour)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, "Share Noticifai recap"))
                            }.onFailure {
                                Toast.makeText(context, "No share target found", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }

                item(key = "metrics") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            InsightSpecTile(
                                value = paceLabel,
                                label = "Pace / day",
                                accent = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            InsightSpecTile(
                                value = peakHour?.let { "%02d:00".format(it) } ?: "--:--",
                                label = "Peak hour",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            InsightSpecTile(
                                value = state.revokedCount.toString(),
                                label = if (state.revokedCount > 0) "Recovered · View" else "Recovered",
                                accent = if (state.revokedCount > 0) colors.accentTintContent else MaterialTheme.colorScheme.onSurfaceVariant,
                                borderColor = if (state.revokedCount > 0) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                } else {
                                    colors.hairlineBorder
                                },
                                onClick = if (state.revokedCount > 0) {
                                    { onOpenRevoked(state.windowDays) }
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("insights_recovered_tile"),
                            )
                            InsightSpecTile(
                                value = state.flaggedCount.toString(),
                                label = if (state.flaggedCount > 0) "Flagged · View" else "Flagged",
                                accent = if (state.flaggedCount > 0) colors.dangerContent else MaterialTheme.colorScheme.onSurfaceVariant,
                                borderColor = if (state.flaggedCount > 0) colors.dangerBorder else colors.hairlineBorder,
                                containerColor = if (state.flaggedCount > 0) colors.dangerSurface else colors.cardSurface,
                                onClick = if (state.flaggedCount > 0) {
                                    { onOpenFlagged(state.windowDays) }
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("insights_flagged_tile")
                                    .then(
                                        if (state.flaggedCount > 0) {
                                            Modifier.semantics {
                                                contentDescription =
                                                    "${state.flaggedCount} flagged alerts. Open in History."
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )
                        }
                    }
                }

                item(key = "hubEntry") {
                    Surface(
                        onClick = onOpenHub,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .testTag("insights_open_hub_card"),
                        shape = RoundedCornerShape(18.dp),
                        color = colors.cardSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.accentTintSurface)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                        RoundedCornerShape(12.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Links & Entities Hub",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Audit domains, contacts, and OTP codes offline",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Open Links & Entities Hub",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item(key = "rhythmDial") {
                    SectionCard(
                        title = "24-hour rhythm",
                        subtitle = "Hourly arrival density on a local watch dial",
                    ) {
                        RhythmDial(hourly = state.hourly)
                    }
                }

                if (state.signalCounts.isNotEmpty()) {
                    item(key = "signals") {
                        SectionCard(
                            title = "Signal vs noise",
                            subtitle = if (state.quietCount > 0) {
                                "${state.quietCount} arrived during quiet hours"
                            } else {
                                "On-device classification across this window"
                            },
                        ) {
                            SignalNoiseRibbon(
                                total = state.totalInWindow,
                                counts = state.signalCounts,
                            )
                        }
                    }
                }

                if (state.daily.size > 1) {
                    item(key = "daily") {
                        SectionCard(
                            title = "Daily cadence",
                            subtitle = "Total captured per day, oldest first",
                        ) {
                            DailyBars(
                                daily = state.daily,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(84.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = state.daily.first().first,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = state.daily.last().first,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item(key = "loudestHeader") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 2.dp, end = 2.dp, top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Loudest apps",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (state.topApps.isEmpty()) {
                                "No data in this window."
                            } else {
                                "Top ${state.topApps.size} by share of alerts"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                items(items = state.topApps, key = { it.packageName }) { app ->
                    val sharePct = ((app.count.toFloat() / state.totalInWindow.coerceAtLeast(1)) * 100f)
                        .roundToInt()
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = colors.cardSurface,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppIcon(
                                packageName = app.packageName,
                                label = app.appLabel,
                                size = 36.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = app.appLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${app.count} · $sharePct%",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = MonoFontFamily,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                AccentProgressBar(progress = app.count.toFloat() / maxAppCount)
                            }
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun InsightsHeroCard(
    state: AnalyticsState,
    paceLabel: String,
    peakHour: Int?,
    onShareRecap: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    val busiestApp = state.topApps.firstOrNull()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights_hero_card"),
        shape = RoundedCornerShape(22.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.hairlineBorder),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${analyticsWindowLabel(state.windowDays).uppercase()} RECAP",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        letterSpacing = 1.1.sp,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(colors.accentTintSurface)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${state.totalInWindow}",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val summaryLine = buildString {
                    append("${state.activeAppCount} active apps · $paceLabel")
                    if (busiestApp != null) append(" · Top: ${busiestApp.appLabel}")
                    if (peakHour != null) append(" · Peak %02d:00".format(peakHour))
                }
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedButton(
                onClick = onShareRecap,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("share_recap_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(16.dp),
                )
                Text(
                    text = "Share recap",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentTintContent,
                )
            }
        }
    }
}

@Composable
private fun InsightSpecTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalNoticifaiColors.current.cardSurface,
    borderColor: Color = LocalNoticifaiColors.current.hairlineBorder,
    onClick: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            content = content,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            content = content,
        )
    }
}
