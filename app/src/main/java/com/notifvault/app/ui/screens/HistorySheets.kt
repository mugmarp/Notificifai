package com.notifvault.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.components.AppIcon
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.TimeFormat
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.util.NotificationClassifier
import com.notifvault.app.util.ScamRisk

private const val SHEET_DAY_MS = 24 * 60 * 60 * 1000L

internal fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppFilterSheet(
    packages: List<Pair<String, String>>,
    selectedPackages: Set<String>,
    onTogglePackage: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Filter by app",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (selectedPackages.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("Clear") }
                }
            }
            if (packages.isEmpty()) {
                Text(
                    text = "No apps in the vault yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    packages.forEach { (pkg, label) ->
                        val selected = pkg in selectedPackages
                        Surface(
                            onClick = { onTogglePackage(pkg) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) colors.limeTintSurface else colors.cardSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else colors.hairlineBorder,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppIcon(packageName = pkg, label = label, size = 36.dp)
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) colors.limeTintContent else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = { onTogglePackage(pkg) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateFilterSheet(
    currentFrom: Long?,
    activeDateLabel: String?,
    onSelectSpan: (label: String?, spanMs: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Filter by date",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            val options = listOf<Triple<String, String?, Long?>>(
                Triple("Last hour", "Last 1h", 60L * 60L * 1000L),
                Triple("Last 24 hours", "Last 24h", SHEET_DAY_MS),
                Triple("Last 7 days", "Last 7d", 7 * SHEET_DAY_MS),
                Triple("Last 30 days", "Last 30d", 30 * SHEET_DAY_MS),
                Triple("Any time", null, null),
            )
            options.forEach { (title, shortLabel, spanMs) ->
                val selected = if (spanMs == null) {
                    currentFrom == null
                } else {
                    currentFrom != null && activeDateLabel == shortLabel
                }
                Surface(
                    onClick = { onSelectSpan(shortLabel, spanMs) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) colors.limeTintSurface else colors.cardSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else colors.hairlineBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) colors.limeTintContent else MaterialTheme.colorScheme.onSurface,
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = colors.limeTintContent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ConfirmClearAllSheet(
    totalStored: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Delete all history?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "This permanently removes all $totalStored stored notifications. " +
                    "It cannot be undone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = onConfirm,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.dangerSurface,
                        contentColor = colors.dangerContent,
                    ),
                    border = BorderStroke(1.dp, colors.dangerBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) { Text("Delete all") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DetailSheet(
    record: NotificationRecord,
    trustedSenders: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleRead: () -> Unit,
    onOpenApp: () -> Unit,
    onDelete: () -> Unit,
    onTrustSender: () -> Unit,
    onUntrustSender: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalNoticifaiColors.current
    val signalKind = remember(record.id, record.title, record.body, record.category) {
        NotificationClassifier.classify(record)
    }
    val otp = remember(record.id, record.title, record.body) {
        NotificationClassifier.extractOtp(record)
    }
    val scamAssessment = remember(
        record.id,
        record.title,
        record.body,
        record.subText,
        trustedSenders,
    ) {
        NotificationClassifier.assessRisk(record, trustedSenders)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.cardSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Centered identity header inspired by the detail reference concept
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AppIcon(packageName = record.packageName, label = record.appLabel, size = 56.dp)
                Text(
                    text = record.sender ?: record.conversationTitle ?: record.appLabel,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                val subtitle = buildList {
                    if (record.sender != null || record.conversationTitle != null) {
                        add(record.appLabel)
                    }
                    record.conversationTitle?.takeIf { it != record.sender }?.let { add(it) }
                    add(TimeFormat.full(record.postedAt))
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Pill(
                    text = signalKind.label,
                    container = colors.limeTintSurface,
                    content = colors.limeTintContent,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                )
            }

            if (scamAssessment.isFlagged) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scam_warning_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = colors.dangerSurface,
                    border = BorderStroke(1.dp, colors.dangerBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = colors.dangerContent,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = if (scamAssessment.risk == ScamRisk.HIGH) {
                                    "Scam Guard · High risk"
                                } else {
                                    "Scam Guard · Suspicious alert"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.dangerContent,
                            )
                        }
                        scamAssessment.reasons.forEach { reason ->
                            Text(
                                text = "• $reason",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        if (scamAssessment.detectedUrls.isNotEmpty()) {
                            Text(
                                text = "Link: ${scamAssessment.detectedUrls.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.dangerContent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val hasActor = !(record.sender ?: record.conversationTitle).isNullOrBlank()
                        OutlinedButton(
                            onClick = onTrustSender,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, colors.dangerBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = colors.dangerContent,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("trust_sender_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(16.dp),
                            )
                            Text(if (hasActor) "Trust this sender" else "Trust this app")
                        }
                    }
                }
            } else if (scamAssessment.isTrusted && scamAssessment.reasons.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trusted_sender_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.limeTintSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = colors.limeTintContent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Sender on your safe list",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.limeTintContent,
                            )
                        }
                        TextButton(
                            onClick = onUntrustSender,
                            modifier = Modifier.testTag("untrust_sender_button"),
                        ) {
                            Text("Re-check")
                        }
                    }
                }
            }

            // Message content surface
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = colors.cardSurfaceElevated,
                border = BorderStroke(1.dp, colors.hairlineBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (record.title.isNotBlank()) {
                        Text(
                            text = record.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (record.body.isNotBlank()) {
                        Text(
                            text = record.body,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (record.subText?.isNotBlank() == true) {
                        Text(
                            text = record.subText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (otp != null) {
                        Button(
                            onClick = {
                                copyToClipboard(context, "OTP", otp)
                                Toast.makeText(context, "Copied $otp", Toast.LENGTH_SHORT).show()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .heightIn(min = 48.dp)
                                .testTag("detail_copy_otp_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(16.dp),
                            )
                            Text("Copy code $otp")
                        }
                    }
                }
            }

            if (record.actions.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Notification actions",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        record.actions.split(", ")
                            .filter { it.isNotBlank() }
                            .forEach {
                                Pill(
                                    text = it,
                                    container = colors.cardSurfaceElevated,
                                    content = MaterialTheme.colorScheme.onSurface,
                                    borderColor = colors.hairlineBorder,
                                )
                            }
                    }
                }
            }

            if (record.channelId != null || record.category != null) {
                Text(
                    text = listOfNotNull(
                        record.channelId?.let { "Channel: $it" },
                        record.category?.let { "Category: $it" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(color = colors.hairlineBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DetailActionButton(
                    icon = Icons.Filled.ContentCopy,
                    label = "Copy",
                    testTag = "detail_copy_button",
                    onClick = {
                        val copyText = listOf(record.title, record.body)
                            .filter { it.isNotBlank() }
                            .joinToString("\n")
                            .ifBlank { record.appLabel }
                        copyToClipboard(context, record.appLabel, copyText)
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    },
                )
                DetailActionButton(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    label = "Open",
                    testTag = "detail_open_button",
                    onClick = onOpenApp,
                )
                DetailActionButton(
                    icon = if (record.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                    label = if (record.starred) "Starred" else "Star",
                    tint = if (record.starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    testTag = "detail_star_button",
                    onClick = onToggleStar,
                )
                DetailActionButton(
                    icon = if (record.isRead) Icons.Filled.MarkEmailUnread else Icons.Filled.DoneAll,
                    label = if (record.isRead) "Unread" else "Read",
                    testTag = "detail_read_button",
                    onClick = onToggleRead,
                )
                DetailActionButton(
                    icon = Icons.Filled.Delete,
                    label = "Delete",
                    tint = colors.dangerContent,
                    testTag = "detail_delete_button",
                    onClick = onDelete,
                )
            }

            Surface(
                color = colors.cardSurfaceElevated,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, colors.hairlineBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Stored on this device only. Noticifai has no internet permission.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailActionButton(
    icon: ImageVector,
    label: String,
    testTag: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
            )
        }
    }
}
