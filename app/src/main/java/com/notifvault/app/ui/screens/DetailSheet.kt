package com.notifvault.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.notifvault.app.ui.theme.MonoFontFamily
import com.notifvault.app.ui.theme.formatOtpSpaced
import com.notifvault.app.util.EntityExtractor
import com.notifvault.app.util.NotificationClassifier
import com.notifvault.app.util.ScamAssessment
import com.notifvault.app.util.ScamRisk
import com.notifvault.app.util.SignalKind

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
    onSaveNote: (String?) -> Unit = {},
    onSetReminder: (Long?) -> Unit = {},
    onFindSimilar: (text: String, packages: Set<String>, signalKind: SignalKind?) -> Unit = { _, _, _ -> },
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
    val entities = remember(record.id, record.title, record.body, record.subText) {
        EntityExtractor.extract(record)
    }
    val primaryDomain = remember(entities.urls) {
        entities.urls.firstOrNull()?.let(EntityExtractor::extractDomain)?.takeIf { it.isNotBlank() }
    }
    val trustKey = remember(record.packageName, record.sender, record.conversationTitle) {
        NotificationClassifier.trustKeyFor(record)
    }

    var pendingRiskyUrl by remember { mutableStateOf<String?>(null) }
    var selectedPhone by remember { mutableStateOf<String?>(null) }
    var selectedEmail by remember { mutableStateOf<String?>(null) }
    var showOverflow by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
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
                    if (record.sender != null || record.conversationTitle != null) add(record.appLabel)
                    record.conversationTitle?.takeIf { it != record.sender }?.let { add(it) }
                    add(TimeFormat.full(record.postedAt))
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Pill(
                        text = signalKind.label,
                        container = colors.accentTintSurface,
                        content = colors.accentTintContent,
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    )
                    if (!record.note.isNullOrBlank()) {
                        Pill(
                            text = "Note",
                            container = colors.cardSurfaceElevated,
                            content = colors.accentTintContent,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        )
                    }
                    if (record.remindAt != null) {
                        Pill(
                            text = "Reminder",
                            container = colors.accentTintSurface,
                            content = colors.accentTintContent,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        )
                    }
                    if (record.starred) {
                        Pill(
                            text = "Starred",
                            container = colors.accentTintSurface,
                            content = colors.accentTintContent,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        )
                    }
                }
            }

            if (scamAssessment.isFlagged) {
                ScamWarningCard(
                    assessment = scamAssessment,
                    hasActor = !(record.sender ?: record.conversationTitle).isNullOrBlank(),
                    onTrust = onTrustSender,
                )
            } else if (scamAssessment.isTrusted && scamAssessment.reasons.isNotEmpty()) {
                TrustedSenderBanner(
                    isAppTrusted = scamAssessment.isAppTrusted,
                    onUntrust = onUntrustSender,
                )
            }

            if (record.wasRevoked) {
                RevokedBanner(revokedAt = record.revokedAt)
            }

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
                        Text(text = record.body, style = MaterialTheme.typography.bodyMedium)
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
                                copyToClipboard(context, "OTP", otp, sensitive = true)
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
                            Text(
                                text = "Copy code ${formatOtpSpaced(otp)}",
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            if (!entities.isEmpty) {
                EntityActionsCard(
                    entities = entities,
                    assessment = scamAssessment,
                    onUrlClick = { rawUrl, isRisky ->
                        if (isRisky) {
                            pendingRiskyUrl = rawUrl
                        } else {
                            openSafeUrl(context, rawUrl)
                        }
                    },
                    onPhoneClick = { phone -> selectedPhone = phone },
                    onEmailClick = { email -> selectedEmail = email },
                )
            }

            PrivateNoteCard(
                recordId = record.id,
                note = record.note,
                onSaveNote = onSaveNote,
            )

            RemindMeCard(
                recordId = record.id,
                remindAt = record.remindAt,
                onSetReminder = onSetReminder,
            )

            FindSimilarCard(
                record = record,
                signalKind = signalKind,
                primaryDomain = primaryDomain,
                onFindSimilar = { text, packages, kind ->
                    onDismiss()
                    onFindSimilar(text, packages, kind)
                },
            )

            if (record.actions.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Original notification actions",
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

            TechnicalDetailsCard(record = record, trustKey = trustKey)

            HorizontalDivider(color = colors.hairlineBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DetailActionButton(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    label = "Open",
                    testTag = "detail_open_button",
                    onClick = onOpenApp,
                )
                DetailActionButton(
                    icon = Icons.Filled.ContentCopy,
                    label = "Copy",
                    testTag = "detail_copy_button",
                    onClick = {
                        val copyText = listOf(record.title, record.body)
                            .filter { it.isNotBlank() }
                            .joinToString("\n")
                            .ifBlank { record.appLabel }
                        copyToClipboard(
                            context = context,
                            label = record.appLabel,
                            text = copyText,
                            sensitive = otp != null ||
                                signalKind == SignalKind.SECURITY ||
                                signalKind == SignalKind.FINANCE ||
                                scamAssessment.isFlagged,
                        )
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    },
                )
                DetailActionButton(
                    icon = Icons.Filled.Share,
                    label = "Share",
                    testTag = "detail_share_button",
                    onClick = {
                        val payload = EntityExtractor.formatShareText(record, scamAssessment)
                        shareNotificationText(context, payload)
                    },
                )
                DetailActionButton(
                    icon = if (record.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                    label = if (record.starred) "Starred" else "Star",
                    tint = if (record.starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    testTag = "detail_star_button",
                    onClick = onToggleStar,
                )
                Box {
                    DetailActionButton(
                        icon = Icons.Filled.MoreHoriz,
                        label = "More",
                        testTag = "detail_more_button",
                        onClick = { showOverflow = true },
                    )
                    DropdownMenu(
                        expanded = showOverflow,
                        onDismissRequest = { showOverflow = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (record.isRead) "Mark as unread" else "Mark as read") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (record.isRead) Icons.Filled.MarkEmailUnread else Icons.Filled.DoneAll,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                showOverflow = false
                                onToggleRead()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = colors.dangerContent) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = colors.dangerContent,
                                )
                            },
                            onClick = {
                                showOverflow = false
                                onDelete()
                            },
                        )
                    }
                }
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

    pendingRiskyUrl?.let { rawUrl ->
        val urlReasons = remember(rawUrl, scamAssessment) {
            if (scamAssessment.isFlagged && scamAssessment.reasons.isNotEmpty()) {
                scamAssessment.reasons
            } else {
                EntityExtractor.urlRiskReasons(rawUrl)
            }
        }
        RiskyLinkDialog(
            url = rawUrl,
            reasons = urlReasons,
            onDismiss = { pendingRiskyUrl = null },
            onOpenAnyway = {
                openSafeUrl(context, rawUrl)
            },
        )
    }

    selectedPhone?.let { phone ->
        PhoneActionsDialog(
            phone = phone,
            isRisky = scamAssessment.isFlagged,
            suggestedName = record.sender ?: record.conversationTitle,
            onDismiss = { selectedPhone = null },
        )
    }

    selectedEmail?.let { email ->
        EmailActionsDialog(
            email = email,
            isRisky = scamAssessment.isFlagged,
            onDismiss = { selectedEmail = null },
        )
    }
}

@Composable
private fun ScamWarningCard(
    assessment: ScamAssessment,
    hasActor: Boolean,
    onTrust: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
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
                    text = if (assessment.risk == ScamRisk.HIGH) {
                        "Scam Guard · High risk"
                    } else {
                        "Scam Guard · Suspicious alert"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.dangerContent,
                )
            }
            assessment.reasons.forEach { reason ->
                Text(
                    text = "• $reason",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            if (assessment.detectedUrls.isNotEmpty()) {
                val defanged = remember(assessment.detectedUrls) {
                    assessment.detectedUrls.joinToString(", ", transform = EntityExtractor::defangUrl)
                }
                Text(
                    text = "Defanged link: $defanged",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = colors.dangerContent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onTrust,
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.dangerBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.dangerContent),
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
                Text(if (hasActor) "Trust this sender" else "Trust this app (all alerts)")
            }
        }
    }
}

@Composable
private fun TrustedSenderBanner(
    isAppTrusted: Boolean,
    onUntrust: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("trusted_sender_banner"),
        shape = RoundedCornerShape(14.dp),
        color = colors.accentTintSurface,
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
                    tint = colors.accentTintContent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isAppTrusted) "App on your safe list" else "Sender on your safe list",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accentTintContent,
                )
            }
            TextButton(
                onClick = onUntrust,
                modifier = Modifier.testTag("untrust_sender_button"),
            ) {
                Text("Re-check")
            }
        }
    }
}

@Composable
private fun RevokedBanner(revokedAt: Long?) {
    val colors = LocalNoticifaiColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("revoked_detail_banner"),
        shape = RoundedCornerShape(16.dp),
        color = colors.accentTintSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.RestoreFromTrash,
                contentDescription = null,
                tint = colors.accentTintContent,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Recovered",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentTintContent,
                )
                val timestamp = revokedAt?.let { "Cleared ${TimeFormat.full(it)}. " }.orEmpty()
                Text(
                    text = "${timestamp}Original message was kept locally before the app removed or replaced it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint)
        }
    }
}
