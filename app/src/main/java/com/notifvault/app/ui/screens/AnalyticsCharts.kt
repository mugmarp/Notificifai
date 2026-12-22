package com.notifvault.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notifvault.app.ui.AnalyticsState
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.MonoFontFamily
import com.notifvault.app.util.SignalKind
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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

/**
 * Noticifai's signature 24-hour radial Rhythm Dial:
 * 24 crisp watch-face spokes scaled by notification density per hour.
 * Tapping any spoke selects that hour and updates the center tabular readout.
 */
@Composable
internal fun RhythmDial(
    hourly: IntArray,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNoticifaiColors.current
    val primary = MaterialTheme.colorScheme.primary
    val railColor = colors.hairlineBorder
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant

    val peakEntry = remember(hourly) {
        hourly.withIndex().filter { it.value > 0 }.maxByOrNull { it.value }
    }
    val maxVal = (peakEntry?.value ?: 1).coerceAtLeast(1)
    var selectedHour by remember(hourly) { mutableStateOf<Int?>(null) }

    val focusHour = selectedHour ?: peakEntry?.index
    val focusCount = focusHour?.let { hourly.getOrElse(it) { 0 } } ?: 0
    val focusTag = when {
        selectedHour != null -> "SELECTED"
        peakEntry != null -> "PEAK"
        else -> "IDLE"
    }

    val summary = if (peakEntry != null) {
        "24-hour rhythm dial. Peak at %02d:00 with ${peakEntry.value} notifications.".format(peakEntry.index)
    } else {
        "24-hour rhythm dial. No notifications recorded."
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(236.dp)
                .semantics { contentDescription = summary }
                .testTag("insights_rhythm_dial")
                .pointerInput(hourly) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val distSq = dx * dx + dy * dy
                        val innerLimit = (size.width * 0.2f)
                        if (distSq < innerLimit * innerLimit) {
                            selectedHour = null
                            return@detectTapGestures
                        }
                        // Angle clockwise starting from 12 o'clock (hour 0).
                        val deg = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI) + 90.0 + 360.0) % 360.0
                        val hour = (((deg + 7.5) / 15.0).toInt()) % 24
                        selectedHour = if (selectedHour == hour) null else hour
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                val innerR = radius * 0.48f
                val maxOuterR = radius * 0.84f
                val idleOuterR = radius * 0.56f

                // Subtle perimeter bezel rings.
                drawCircle(
                    color = railColor.copy(alpha = 0.7f),
                    radius = maxOuterR + 4.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = railColor,
                    radius = innerR - 4.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                for (h in 0 until 24) {
                    val count = hourly.getOrElse(h) { 0 }
                    val angleRad = ((h * 15.0) - 90.0) * PI / 180.0
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()
                    val isSelected = selectedHour == h
                    val isPeak = peakEntry?.index == h && selectedHour == null

                    val endR = if (count > 0) {
                        innerR + (maxOuterR - innerR) * (count.toFloat() / maxVal.toFloat()).coerceAtLeast(0.14f)
                    } else {
                        idleOuterR
                    }

                    val spokeColor = when {
                        isSelected -> primary
                        isPeak -> primary
                        count > 0 -> primary.copy(alpha = 0.45f)
                        h % 6 == 0 -> mutedColor.copy(alpha = 0.45f)
                        else -> railColor
                    }
                    val strokeW = when {
                        isSelected || isPeak -> 6.dp.toPx()
                        count > 0 -> 4.dp.toPx()
                        else -> 2.dp.toPx()
                    }
                    drawLine(
                        color = spokeColor,
                        start = Offset(center.x + innerR * cosA, center.y + innerR * sinA),
                        end = Offset(center.x + endR * cosA, center.y + endR * sinA),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }

            // Cardinal 24h watch-face labels.
            Text(
                text = "00",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = mutedColor,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            Text(
                text = "12",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = mutedColor,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            Text(
                text = "18",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = mutedColor,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            Text(
                text = "06",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                color = mutedColor,
                modifier = Modifier.align(Alignment.CenterEnd),
            )

            // Center tabular readout.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = focusTag,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        letterSpacing = 1.1.sp,
                    ),
                    color = if (focusCount > 0) primary else mutedColor,
                )
                Text(
                    text = focusHour?.let { "%02d:00".format(it) } ?: "--:--",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (focusCount == 1) "1 alert" else "$focusCount alerts",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    color = mutedColor,
                )
            }
        }

        Text(
            text = if (selectedHour != null) "Tap center to reset to peak hour" else "Tap any spoke to inspect an hour",
            style = MaterialTheme.typography.labelSmall,
            color = mutedColor,
        )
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
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.52f)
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

/**
 * Single proportional segmented ribbon showing signal vs noise at a glance
 * (replaces 4 repeated horizontal progress bars).
 */
@Composable
internal fun SignalNoiseRibbon(
    total: Int,
    counts: Map<SignalKind, Int>,
) {
    val colors = LocalNoticifaiColors.current
    val safeTotal = total.coerceAtLeast(1)
    val msgCount = counts[SignalKind.MESSAGE] ?: 0
    val secCount = counts[SignalKind.SECURITY] ?: 0
    val finCount = counts[SignalKind.FINANCE] ?: 0
    val delCount = counts[SignalKind.DELIVERY] ?: 0
    val genCount = counts[SignalKind.GENERAL] ?: 0
    val promoCount = counts[SignalKind.PROMO] ?: 0
    val signalPct = (((msgCount + secCount + finCount + delCount).toFloat() / safeTotal) * 100f).roundToInt()

    val segments = listOf(
        Triple(SignalKind.MESSAGE.label, msgCount, MaterialTheme.colorScheme.primary),
        Triple(SignalKind.SECURITY.label, secCount, MaterialTheme.colorScheme.tertiary),
        Triple(SignalKind.FINANCE.label, finCount, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)),
        Triple(SignalKind.DELIVERY.label, delCount, MaterialTheme.colorScheme.secondary),
        Triple(SignalKind.GENERAL.label, genCount, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)),
        Triple(SignalKind.PROMO.label, promoCount, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Actionable signal",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accentTintSurface)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "$signalPct% signal",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = colors.accentTintContent,
                )
            }
        }

        // Segmented proportional bar.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(colors.cardSurfaceElevated),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            segments.filter { it.second > 0 }.forEach { (_, count, swatch) ->
                Box(
                    modifier = Modifier
                        .weight(count.toFloat())
                        .fillMaxHeight()
                        .background(swatch),
                )
            }
        }

        // Crisp 2x2 tabular legend.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            segments.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { (label, count, swatch) ->
                        val pct = ((count.toFloat() / safeTotal) * 100f).roundToInt()
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(swatch),
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$count ($pct%)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun analyticsWindowLabel(windowDays: Int): String = when (windowDays) {
    1 -> "Today"
    -1 -> "Yesterday"
    0 -> "All time"
    else -> "Last ${windowDays}d"
}

internal fun analyticsWindowSubtitle(windowDays: Int): String = when (windowDays) {
    1 -> "Today · Offline summary"
    -1 -> "Yesterday · Offline summary"
    0 -> "All time · Offline summary"
    else -> "Last $windowDays days · Offline summary"
}

internal fun buildRecapShareText(
    state: AnalyticsState,
    peakHour: Int?,
): String = buildString {
    appendLine("Noticifai · ${analyticsWindowLabel(state.windowDays)} Recap")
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
