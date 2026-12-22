package com.notifvault.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.components.AppIcon
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.TimeFormat
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.MonoFontFamily
import com.notifvault.app.ui.theme.formatOtpSpaced
import com.notifvault.app.util.NotificationClassifier
import com.notifvault.app.util.SignalKind

@Composable
internal fun FilterChipRow(
    filter: HistoryFilter,
    activeDateLabel: String?,
    listState: LazyListState = rememberLazyListState(),
    onClearAll: () -> Unit,
    onToggleUnread: () -> Unit,
    onToggleStarred: () -> Unit,
    onToggleSecurity: () -> Unit,
    onToggleFinance: () -> Unit,
    onToggleDelivery: () -> Unit,
    onToggleMessages: () -> Unit,
    onTogglePromos: () -> Unit,
    onToggleFlagged: () -> Unit,
    onToggleRevoked: () -> Unit,
    onToggleHideQuiet: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenDates: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all") {
            HistoryPillChip(
                selected = !filter.isActive,
                label = "All",
                onClick = onClearAll,
                testTag = "filter_all",
            )
        }
        item(key = "messages") {
            HistoryPillChip(
                selected = filter.signalKind == SignalKind.MESSAGE,
                label = "Messages",
                icon = Icons.AutoMirrored.Filled.Chat,
                onClick = onToggleMessages,
                testTag = "filter_messages",
            )
        }
        item(key = "otp") {
            HistoryPillChip(
                selected = filter.signalKind == SignalKind.SECURITY,
                label = "OTP",
                icon = Icons.Filled.Lock,
                onClick = onToggleSecurity,
                testTag = "filter_otp",
            )
        }
        item(key = "finance") {
            HistoryPillChip(
                selected = filter.signalKind == SignalKind.FINANCE,
                label = "Finance",
                icon = Icons.Filled.AccountBalance,
                onClick = onToggleFinance,
                testTag = "filter_finance",
            )
        }
        item(key = "delivery") {
            HistoryPillChip(
                selected = filter.signalKind == SignalKind.DELIVERY,
                label = "Orders",
                icon = Icons.Filled.LocalShipping,
                onClick = onToggleDelivery,
                testTag = "filter_delivery",
            )
        }
        item(key = "flagged") {
            HistoryPillChip(
                selected = filter.onlyFlagged,
                label = "Flagged",
                icon = Icons.Filled.WarningAmber,
                onClick = onToggleFlagged,
                testTag = "filter_flagged",
            )
        }
        item(key = "revoked") {
            HistoryPillChip(
                selected = filter.onlyRevoked,
                label = "Recovered",
                icon = Icons.Filled.RestoreFromTrash,
                onClick = onToggleRevoked,
                testTag = "filter_revoked",
            )
        }
        item(key = "promos") {
            HistoryPillChip(
                selected = filter.signalKind == SignalKind.PROMO,
                label = "Promos",
                icon = Icons.Filled.Campaign,
                onClick = onTogglePromos,
                testTag = "filter_promos",
            )
        }
        item(key = "unread") {
            HistoryPillChip(
                selected = filter.onlyUnread,
                label = "Unread",
                icon = Icons.Filled.DoneAll,
                onClick = onToggleUnread,
                testTag = "filter_unread",
            )
        }
        item(key = "starred") {
            HistoryPillChip(
                selected = filter.onlyStarred,
                label = "Starred",
                icon = Icons.Filled.Star,
                onClick = onToggleStarred,
                testTag = "filter_starred",
            )
        }
        item(key = "hide_quiet") {
            HistoryPillChip(
                selected = filter.hideQuietHours,
                label = "Hide quiet",
                icon = Icons.Filled.NightsStay,
                onClick = onToggleHideQuiet,
                testTag = "filter_hide_quiet",
            )
        }
        item(key = "apps") {
            HistoryPillChip(
                selected = filter.packages.isNotEmpty(),
                label = if (filter.packages.isEmpty()) "Apps" else "Apps (${filter.packages.size})",
                icon = Icons.Filled.Apps,
                onClick = onOpenApps,
                testTag = "filter_apps",
            )
        }
        item(key = "date") {
            HistoryPillChip(
                selected = filter.from != null,
                label = if (filter.from != null) activeDateLabel ?: "Date set" else "Date",
                icon = Icons.Filled.DateRange,
                onClick = onOpenDates,
                testTag = "filter_date",
            )
        }
        if (filter.isActive) {
            item(key = "clear") {
                FilterChip(
                    selected = false,
                    onClick = onClearAll,
                    shape = CircleShape,
                    label = { Text("Clear") },
                    leadingIcon = { Icon(Icons.Filled.Close, null, Modifier.size(16.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.dangerSurface,
                        labelColor = colors.dangerContent,
                        iconColor = colors.dangerContent,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = colors.dangerBorder,
                    ),
                    modifier = Modifier.testTag("filter_clear"),
                )
            }
        }
    }
}

@Composable
private fun HistoryPillChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    icon: ImageVector? = null,
) {
    val colors = LocalNoticifaiColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        label = { Text(label) },
        leadingIcon = icon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = colors.cardSurface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.hairlineBorder,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = Modifier.testTag(testTag),
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationRow(
    record: NotificationRecord,
    trustedSenders: Set<String> = emptySet(),
    isFirstInGroup: Boolean = false,
    isLastInGroup: Boolean = false,
    onClick: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleRead: () -> Unit = {},
) {
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val otp = remember(record.id, record.title, record.body) {
        NotificationClassifier.extractOtp(record)
    }
    val scamAssessment = remember(
        record.id,
        record.packageName,
        record.title,
        record.body,
        record.subText,
        record.sender,
        record.conversationTitle,
        trustedSenders,
    ) {
        NotificationClassifier.assessRisk(record, trustedSenders)
    }

    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { it * 0.28f },
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleRead()
                    false
                }
                else -> false
            }
        },
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        // Vertical precision timeline spine connecting notifications chronologically.
        TimelineSpineCell(
            isUnread = !record.isRead,
            isFlagged = scamAssessment.isFlagged,
            isRevoked = record.wasRevoked,
            isFirstInGroup = isFirstInGroup,
            isLastInGroup = isLastInGroup,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 8.dp),
        ) {
            SwipeToDismissBox(
                state = dismissState,
                enableDismissFromStartToEnd = false,
                enableDismissFromEndToStart = true,
                backgroundContent = {
                    val isEnd = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isEnd) colors.cardSurfaceElevated else Color.Transparent)
                            .border(
                                width = if (isEnd) 1.dp else 0.dp,
                                color = colors.hairlineBorder,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        if (isEnd) {
                            Text(
                                text = if (record.isRead) "Unread" else "Mark read",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = if (record.isRead) Icons.Filled.MarkEmailUnread else Icons.Filled.DoneAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
            ) {
                Card(
                    onClick = onClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notification_card_${record.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (record.isRead) colors.cardSurface else colors.cardSurfaceElevated,
                    ),
                    border = BorderStroke(
                        width = 1.dp,
                        color = when {
                            scamAssessment.isFlagged -> colors.dangerBorder
                            !record.isRead -> MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                            else -> colors.hairlineBorder
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val senderHeadline = record.sender ?: record.conversationTitle
                        if (!senderHeadline.isNullOrBlank()) {
                            SenderBadgeAvatar(
                                sender = senderHeadline,
                                packageName = record.packageName,
                                appLabel = record.appLabel,
                                ringColor = if (record.isRead) colors.cardSurface else colors.cardSurfaceElevated,
                            )
                        } else {
                            AppIcon(packageName = record.packageName, label = record.appLabel, size = 42.dp)
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val headline = senderHeadline ?: record.appLabel
                                    Text(
                                        text = headline,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (record.isRead) FontWeight.Medium else FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (record.hasImage) {
                                        Pill(
                                            text = "IMG",
                                            container = MaterialTheme.colorScheme.tertiaryContainer,
                                            content = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                    }
                                }
                                Text(
                                    text = TimeFormat.relative(record.postedAt),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = if (!record.isRead) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }

                            if (record.title.isNotBlank() &&
                                record.title != record.sender &&
                                record.title != record.conversationTitle
                            ) {
                                Text(
                                    text = record.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }

                            if (record.body.isNotBlank()) {
                                Text(
                                    text = record.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FlowRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (otp != null) {
                                        Surface(
                                            onClick = {
                                                copyToClipboard(context, "OTP", otp, sensitive = true)
                                                Toast.makeText(context, "Copied $otp", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = colors.accentTintSurface,
                                            contentColor = colors.accentTintContent,
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("copy_otp_${record.id}"),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(Icons.Filled.ContentCopy, null, Modifier.size(13.dp))
                                                Text(
                                                    text = formatOtpSpaced(otp),
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = MonoFontFamily,
                                                        letterSpacing = 0.8.sp,
                                                        fontFeatureSettings = "tnum",
                                                    ),
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                    if (scamAssessment.isFlagged) {
                                        Pill(
                                            text = "Scam risk",
                                            container = colors.dangerSurface,
                                            content = colors.dangerContent,
                                            borderColor = colors.dangerBorder,
                                            modifier = Modifier.testTag("scam_badge_${record.id}"),
                                        )
                                    }
                                    if (record.wasRevoked) {
                                        Pill(
                                            text = "Recovered",
                                            container = colors.accentTintSurface,
                                            content = colors.accentTintContent,
                                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                            modifier = Modifier.testTag("revoked_badge_${record.id}"),
                                        )
                                    }
                                    if (record.appLabel != (record.sender ?: record.conversationTitle)) {
                                        Text(
                                            text = record.appLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (record.duringQuietHours) {
                                        Icon(
                                            imageVector = Icons.Filled.NightsStay,
                                            contentDescription = "Arrived during quiet hours",
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (!record.note.isNullOrBlank()) {
                                        Icon(
                                            imageVector = Icons.Filled.StickyNote2,
                                            contentDescription = "Has private note",
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (record.remindAt != null) {
                                        Icon(
                                            imageVector = Icons.Filled.Alarm,
                                            contentDescription = "Reminder scheduled",
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onToggleStar,
                                    modifier = Modifier.testTag("star_toggle_${record.id}"),
                                ) {
                                    Icon(
                                        imageVector = if (record.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                                        contentDescription = if (record.starred) "Unstar" else "Star",
                                        modifier = Modifier.size(18.dp),
                                        tint = if (record.starred) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        },
                                    )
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
private fun TimelineSpineCell(
    isUnread: Boolean,
    isFlagged: Boolean,
    isRevoked: Boolean,
    isFirstInGroup: Boolean,
    isLastInGroup: Boolean,
) {
    val colors = LocalNoticifaiColors.current
    val railColor = colors.hairlineBorder
    Box(
        modifier = Modifier
            .width(18.dp)
            .fillMaxHeight()
            .padding(end = 6.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Upper rail segment connecting from previous notification.
        if (!isFirstInGroup) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .width(1.dp)
                    .height(26.dp)
                    .background(railColor),
            )
        }
        // Lower rail segment continuing to next notification.
        if (!isLastInGroup) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 26.dp)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(railColor),
            )
        }
        // Semantic node marker.
        Box(
            modifier = Modifier
                .padding(top = 21.dp)
                .size(10.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isFlagged -> Box(
                    modifier = Modifier
                        .size(8.dp)
                        .rotate(45f)
                        .background(colors.dangerContent, RoundedCornerShape(1.5.dp)),
                )
                isRevoked -> Box(
                    modifier = Modifier
                        .size(8.dp)
                        .rotate(45f)
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(1.5.dp))
                        .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(1.5.dp)),
                )
                isUnread -> Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                else -> Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), CircleShape),
                )
            }
        }
    }
}

private val senderAvatarTints = listOf(
    Color(0xFF1A4E5F),
    Color(0xFF2B4162),
    Color(0xFF3E456B),
    Color(0xFF5A3D5C),
    Color(0xFF1E4E68),
)

@Composable
private fun SenderBadgeAvatar(
    sender: String,
    packageName: String,
    appLabel: String,
    ringColor: Color,
) {
    val colors = LocalNoticifaiColors.current
    val tint = remember(sender) {
        senderAvatarTints[(sender.hashCode() and Int.MAX_VALUE) % senderAvatarTints.size]
    }
    Box(
        modifier = Modifier
            .size(46.dp)
            .clearAndSetSemantics {
                contentDescription = "$appLabel message from $sender"
            },
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(tint, RoundedCornerShape(14.dp))
                .border(1.dp, colors.hairlineBorder, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = sender.trim().take(1).uppercase().ifEmpty { "?" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ringColor, RoundedCornerShape(6.dp))
                .padding(1.5.dp),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(packageName = packageName, label = appLabel, size = 17.dp)
        }
    }
}
