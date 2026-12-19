package com.notifvault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notifvault.app.ui.AnalyticsState
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.util.SignalKind

@Composable
internal fun AccentProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = MaterialTheme.colorScheme.primary,
) {
    val colors = LocalNoticifaiColors.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(colors.cardSurfaceElevated)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
            },
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(fillColor),
            )
        }
    }
}

@Composable
internal fun HourHistogram(hourly: IntArray) {
    val colors = LocalNoticifaiColors.current
    val peakEntry = hourly.withIndex().filter { it.value > 0 }.maxByOrNull { it.value }
    val max = peakEntry?.value ?: 1
    val summary = if (peakEntry != null) {
        "Hourly activity chart. Peak at %02d:00 with ${peakEntry.value} notifications.".format(peakEntry.index)
    } else {
        "Hourly activity chart. No notifications recorded."
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .clearAndSetSemantics { contentDescription = summary },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        hourly.forEachIndexed { hour, count ->
            val barColor = when {
                count <= 0 -> colors.hairlineBorder
                count == max -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((86 * (count.toFloat() / max)).dp.coerceAtLeast(2.dp))
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(barColor),
                )
                if (hour % 6 == 0) {
                    Text(
                        text = "%02d".format(hour),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(text = " ", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun DailyBars(
    daily: List<Pair<String, Int>>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNoticifaiColors.current
    val peakEntry = daily.maxByOrNull { it.second }?.takeIf { it.second > 0 }
    val max = peakEntry?.second ?: 1
    val summary = if (peakEntry != null) {
        "Daily activity chart across ${daily.size} days. Peak on ${peakEntry.first} with ${peakEntry.second} notifications."
    } else {
        "Daily activity chart across ${daily.size} days. No notifications recorded."
    }

    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = summary },
        horizontalArrangement = Arrangement.spacedBy(if (daily.size > 31) 1.dp else 2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        daily.forEach { (_, count) ->
            val barColor = when {
                count <= 0 -> colors.hairlineBorder
                count == max -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(
                        if (count == 0) 0.03f
                        else (count.toFloat() / max).coerceIn(0.06f, 1f),
                    )
                    .clip(RoundedCornerShape(3.dp))
                    .background(barColor),
            )
        }
    }
}

@Composable
internal fun SignalBreakdown(
    total: Int,
    counts: Map<SignalKind, Int>,
) {
    val safeTotal = total.coerceAtLeast(1).toFloat()
    val ordered = listOf(
        SignalKind.MESSAGE,
        SignalKind.SECURITY,
        SignalKind.GENERAL,
        SignalKind.PROMO,
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ordered.forEach { kind ->
            val count = counts[kind] ?: 0
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(text = kind.label, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                AccentProgressBar(progress = count / safeTotal)
            }
        }
    }
}

internal fun buildRecapShareText(
    state: AnalyticsState,
    peakHour: Int?,
): String = buildString {
    appendLine("Noticifai · ${state.windowDays}-Day Notification Recap")
    appendLine("Total captured: ${state.totalInWindow} across ${state.activeAppCount} apps")
    peakHour?.let { appendLine("Busiest time: %02d:00".format(it)) }
    state.busiestWeekday?.let { appendLine("Busiest day: $it") }
    if (state.topApps.isNotEmpty()) {
        val topSummary = state.topApps.take(3).joinToString(", ") { "${it.appLabel} (${it.count})" }
        appendLine("Loudest apps: $topSummary")
    }
    if (state.flaggedCount > 0) {
        appendLine("Scam Guard alerts flagged locally: ${state.flaggedCount}")
    }
    append("Tracked 100% offline with Noticifai.")
}
