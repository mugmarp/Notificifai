package com.notifvault.app.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.InsertChartOutlined
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.notifvault.app.ui.AnalyticsState
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.AppIcon
import com.notifvault.app.ui.components.EmptyState
import com.notifvault.app.ui.components.SectionCard
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import kotlin.math.roundToInt

/**
 * Where the noise is coming from: which apps notify you most, when, and what Scam Guard caught.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: VaultViewModel,
    onOpenFlagged: (windowDays: Int) -> Unit = {},
) {
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val dbRevision by viewModel.dbRevision.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current

    LaunchedEffect(dbRevision, settings.hiddenPackages, settings.trustedSenders) {
        viewModel.refreshAnalytics(analytics.windowDays)
    }

    val state = analytics
    val peakHour = state.hourly.withIndex()
        .filter { it.value > 0 }
        .maxByOrNull { it.value }
        ?.index
    val maxAppCount = state.topApps.firstOrNull()?.count?.coerceAtLeast(1) ?: 1

    Scaffold(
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
                            text = "Last ${state.windowDays} days · Offline summary",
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(7, 30, 90).forEach { days ->
                    val selected = state.windowDays == days
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.refreshAnalytics(days) },
                        shape = CircleShape,
                        label = { Text("${days}d") },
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
                        modifier = Modifier.testTag("insights_window_${days}d"),
                    )
                }
            }

            if (state.totalInWindow == 0) {
                EmptyState(
                    icon = Icons.Filled.InsertChartOutlined,
                    title = "Nothing to report yet",
                    message = "Once notifications have been captured for a while, this " +
                        "screen shows your busiest hours, top apps, and Scam Guard alerts.",
                )
                return@Column
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 6.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hero") {
                    InsightsHeroCard(
                        state = state,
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InsightStatCard(
                            value = peakHour?.let { "%02d:00".format(it) } ?: "-",
                            caption = "Busiest time",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        InsightStatCard(
                            value = state.busiestWeekday ?: "-",
                            caption = "Busiest day",
                            accent = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        InsightStatCard(
                            value = state.flaggedCount.toString(),
                            caption = if (state.flaggedCount > 0) "Flagged · View" else "Flagged alerts",
                            accent = if (state.flaggedCount > 0) {
                                colors.dangerContent
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            borderColor = if (state.flaggedCount > 0) {
                                colors.dangerBorder
                            } else {
                                colors.hairlineBorder
                            },
                            containerColor = if (state.flaggedCount > 0) {
                                colors.dangerSurface
                            } else {
                                colors.cardSurface
                            },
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
                                                "${state.flaggedCount} flagged alerts in last ${state.windowDays} days. Open in History."
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                    }
                }

                item(key = "hourly") {
                    SectionCard(
                        title = "By hour of day",
                        subtitle = "When notifications arrive across a typical day",
                    ) {
                        HourHistogram(hourly = state.hourly)
                    }
                }

                if (state.daily.isNotEmpty()) {
                    item(key = "daily") {
                        SectionCard(
                            title = "By day",
                            subtitle = "Total captured per day, oldest first",
                        ) {
                            DailyBars(
                                daily = state.daily,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = state.daily.first().first,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = state.daily.last().first,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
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
                            SignalBreakdown(
                                total = state.totalInWindow,
                                counts = state.signalCounts,
                            )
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
                                "Top ${state.topApps.size} by notifications sent"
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
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppIcon(
                                    packageName = app.packageName,
                                    label = app.appLabel,
                                    size = 34.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$sharePct% of notifications",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = app.count.toString(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            LimeProgressBar(progress = app.count.toFloat() / maxAppCount)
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
    peakHour: Int?,
    onShareRecap: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    val avgPerDay = state.totalInWindow.toFloat() / state.windowDays.coerceAtLeast(1)
    val perDayLabel = if (avgPerDay < 1f) "<1/day" else "~${avgPerDay.roundToInt()}/day"
    val busiestApp = state.topApps.firstOrNull()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights_hero_card"),
        shape = RoundedCornerShape(22.dp),
        color = colors.electricLime,
        contentColor = colors.onElectricLime,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "YOUR ${state.windowDays}-DAY RECAP",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = colors.onElectricLime.copy(alpha = 0.8f),
                )
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = colors.onElectricLime.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${state.totalInWindow} notifications",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onElectricLime,
                )
                val summaryLine = buildString {
                    append("${state.activeAppCount} active apps · $perDayLabel")
                    if (busiestApp != null) append(" · Top: ${busiestApp.appLabel}")
                    if (peakHour != null) append(" · Peak %02d:00".format(peakHour))
                }
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onElectricLime.copy(alpha = 0.85f),
                )
            }

            Button(
                onClick = onShareRecap,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.onElectricLime,
                    contentColor = colors.electricLime,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("share_recap_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(16.dp),
                )
                Text(
                    text = "Share my recap",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun InsightStatCard(
    value: String,
    caption: String,
    accent: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalNoticifaiColors.current.cardSurface,
    borderColor: Color = LocalNoticifaiColors.current.hairlineBorder,
    onClick: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            content = content,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            content = content,
        )
    }
}
