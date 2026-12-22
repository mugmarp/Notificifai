package com.notifvault.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.components.TimeFormat
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.MonoFontFamily
import com.notifvault.app.util.EntityExtractor
import com.notifvault.app.util.ExtractedEntities
import com.notifvault.app.util.ScamAssessment
import com.notifvault.app.util.SignalKind

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntityActionsCard(
    entities: ExtractedEntities,
    assessment: ScamAssessment,
    onFindDomain: (String) -> Unit,
    onUrlClick: (String, Boolean) -> Unit,
    onPhoneClick: (String) -> Unit,
    onEmailClick: (String) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalNoticifaiColors.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_entities_card"),
        shape = RoundedCornerShape(18.dp),
        color = colors.cardSurfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (assessment.isFlagged) colors.dangerBorder else colors.hairlineBorder,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (assessment.isFlagged) Icons.Filled.WarningAmber else Icons.Filled.Link,
                    contentDescription = null,
                    tint = if (assessment.isFlagged) colors.dangerContent else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (assessment.isFlagged) {
                        "Detected details · Safety gated"
                    } else {
                        "Detected details"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (assessment.isFlagged) colors.dangerContent else MaterialTheme.colorScheme.onSurface,
                )
            }

            if (entities.urls.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    entities.urls.forEachIndexed { idx, url ->
                        val risky = EntityExtractor.isUrlRisky(url, assessment)
                        val displayText = if (risky) {
                            EntityExtractor.defangUrl(url)
                        } else {
                            EntityExtractor.extractDomain(url)
                        }
                        Surface(
                            onClick = { onUrlClick(url, risky) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (risky) colors.dangerSurface else colors.accentTintSurface,
                            border = BorderStroke(
                                1.dp,
                                if (risky) colors.dangerBorder else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("entity_url_chip_$idx"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (risky) Icons.Filled.WarningAmber else Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    tint = if (risky) colors.dangerContent else colors.accentTintContent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (risky) "Review suspicious link" else displayText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (risky) colors.dangerContent else colors.accentTintContent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (risky) displayText else url,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = if (risky) MonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                                        ),
                                        color = if (risky) {
                                            colors.dangerContent.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val copied = if (risky) EntityExtractor.defangUrl(url) else url
                                        copyToClipboard(context, "Link", copied, sensitive = risky)
                                        Toast.makeText(
                                            context,
                                            if (risky) "Copied safely (defanged)" else "Link copied",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    modifier = Modifier.testTag("entity_url_copy_$idx"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = if (risky) "Copy defanged link" else "Copy link",
                                        tint = if (risky) colors.dangerContent else colors.accentTintContent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (entities.phones.isNotEmpty() || entities.emails.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    entities.phones.forEachIndexed { idx, phone ->
                        EntityPillChip(
                            icon = Icons.Filled.Phone,
                            label = phone,
                            isRisky = assessment.isFlagged,
                            testTag = "entity_phone_chip_$idx",
                            onClick = { onPhoneClick(phone) },
                        )
                    }
                    entities.emails.forEachIndexed { idx, email ->
                        EntityPillChip(
                            icon = Icons.Filled.Email,
                            label = email,
                            isRisky = assessment.isFlagged,
                            testTag = "entity_email_chip_$idx",
                            onClick = { onEmailClick(email) },
                        )
                    }
                }
            }

            if (entities.urls.size == 1 && !EntityExtractor.isUrlRisky(entities.urls.first(), assessment)) {
                val domain = EntityExtractor.extractDomain(entities.urls.first())
                if (domain.isNotBlank()) {
                    TextButton(
                        onClick = { onFindDomain(domain) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("entity_find_domain_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FilterList,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp),
                        )
                        Text("Find alerts mentioning $domain")
                    }
                }
            }
        }
    }
}

@Composable
private fun EntityPillChip(
    icon: ImageVector,
    label: String,
    isRisky: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isRisky) colors.dangerSurface else colors.cardSurface,
        border = BorderStroke(1.dp, if (isRisky) colors.dangerBorder else colors.hairlineBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isRisky) colors.dangerContent else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isRisky) colors.dangerContent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PrivateNoteCard(
    note: String?,
    onSaveNote: (String?) -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    var editing by remember(note) { mutableStateOf(false) }
    var draft by remember(note, editing) { mutableStateOf(note.orEmpty()) }
    val hasNote = !note.isNullOrBlank()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_note_card"),
        shape = RoundedCornerShape(18.dp),
        color = colors.cardSurfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasNote || editing) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                colors.hairlineBorder
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                editing -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Private note (encrypted)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        IconButton(
                            onClick = { editing = false },
                            modifier = Modifier.testTag("note_cancel_icon_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel editing", modifier = Modifier.size(18.dp))
                        }
                    }

                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 1000) draft = it },
                        placeholder = { Text("Add context, reference number, or follow-up…") },
                        minLines = 2,
                        maxLines = 5,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = colors.hairlineBorder,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_note_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (hasNote) {
                            TextButton(
                                onClick = {
                                    onSaveNote(null)
                                    editing = false
                                },
                                colors = ButtonDefaults.textButtonColors(contentColor = colors.dangerContent),
                                modifier = Modifier.testTag("note_delete_button"),
                            ) {
                                Text("Remove")
                            }
                        }
                        TextButton(
                            onClick = { editing = false },
                            modifier = Modifier.testTag("note_cancel_button"),
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onSaveNote(draft.trim().ifBlank { null })
                                editing = false
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("note_save_button"),
                        ) {
                            Text("Save note")
                        }
                    }
                }

                hasNote -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.StickyNote2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Private note",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentTintContent,
                            )
                            Text(
                                text = note.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        IconButton(
                            onClick = { editing = true },
                            modifier = Modifier.testTag("note_edit_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit note",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                else -> {
                    Surface(
                        onClick = { editing = true },
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("note_add_button"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NoteAdd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Add private note",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "Encrypted on this device & searchable offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FindSimilarCard(
    record: NotificationRecord,
    signalKind: SignalKind,
    primaryDomain: String?,
    onFindSimilar: (text: String, packages: Set<String>, signalKind: SignalKind?) -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    val actor = (record.sender ?: record.conversationTitle)?.takeIf { it.isNotBlank() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Find similar",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (actor != null) {
                SimilarChip(
                    label = "From $actor",
                    testTag = "find_similar_sender",
                    onClick = { onFindSimilar(actor, emptySet(), null) },
                )
            }
            SimilarChip(
                label = "From ${record.appLabel}",
                testTag = "find_similar_app",
                onClick = { onFindSimilar("", setOf(record.packageName), null) },
            )
            if (!primaryDomain.isNullOrBlank()) {
                SimilarChip(
                    label = "Domain $primaryDomain",
                    testTag = "find_similar_domain",
                    onClick = { onFindSimilar(primaryDomain, emptySet(), null) },
                )
            }
            SimilarChip(
                label = "All ${signalKind.label}",
                testTag = "find_similar_kind",
                onClick = { onFindSimilar("", emptySet(), signalKind) },
            )
        }
    }
}

@Composable
private fun SimilarChip(
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = colors.cardSurfaceElevated,
        border = BorderStroke(1.dp, colors.hairlineBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.FilterList,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun TechnicalDetailsCard(
    record: NotificationRecord,
    trustKey: String,
) {
    val context = LocalContext.current
    val colors = LocalNoticifaiColors.current
    var expanded by remember(record.id) { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "tech_details_chevron",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_technical_card"),
        shape = RoundedCornerShape(16.dp),
        color = colors.cardSurfaceElevated,
        border = BorderStroke(1.dp, colors.hairlineBorder),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("detail_technical_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Technical details",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Free",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentTintContent,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse technical details" else "Expand technical details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = colors.hairlineBorder)
                    MetadataRow("Package", record.packageName)
                    MetadataRow("Posted", TimeFormat.full(record.postedAt))
                    record.channelId?.let { MetadataRow("Channel ID", it) }
                    record.category?.let { MetadataRow("Category", it) }
                    record.groupKey?.let { MetadataRow("Group key", it) }
                    MetadataRow("Notification key", record.key)
                    MetadataRow(
                        "Flags",
                        buildList {
                            if (record.isOngoing) add("Ongoing")
                            add(if (record.isClearable) "Clearable" else "Persistent")
                            if (record.duringQuietHours) add("Quiet hours")
                            if (record.hasImage) add("Has image")
                            if (record.remoteInputCount > 0) add("${record.remoteInputCount} reply input")
                        }.joinToString(" · "),
                    )
                    if (record.wasRevoked) {
                        MetadataRow(
                            "Cleared at",
                            record.revokedAt?.let(TimeFormat::full) ?: "Recorded",
                        )
                    }
                    MetadataRow("Trust key", trustKey)
                    MetadataRow("Storage", "AES-256-GCM encrypted SQLite")

                    OutlinedButton(
                        onClick = {
                            val text = EntityExtractor.formatTechnicalDetails(record, trustKey)
                            copyToClipboard(context, "Technical details", text, sensitive = true)
                            Toast.makeText(context, "Technical details copied", Toast.LENGTH_SHORT).show()
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("detail_copy_technical_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(15.dp),
                        )
                        Text("Copy metadata")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun RiskyLinkDialog(
    url: String,
    reasons: List<String>,
    onDismiss: () -> Unit,
    onOpenAnyway: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalNoticifaiColors.current
    val defanged = remember(url) { EntityExtractor.defangUrl(url) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.cardSurface,
        icon = {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = colors.dangerContent,
            )
        },
        title = {
            Text(
                text = "Suspicious link blocked",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.dangerSurface,
                    border = BorderStroke(1.dp, colors.dangerBorder),
                ) {
                    Text(
                        text = defanged,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = colors.dangerContent,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                if (reasons.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        reasons.forEach { reason ->
                            Text(
                                text = "• $reason",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Text(
                        text = "This link contains patterns commonly used in phishing or shortened redirects.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            copyToClipboard(context, "Defanged link", defanged, sensitive = false)
                            Toast.makeText(context, "Copied defanged link", Toast.LENGTH_SHORT).show()
                        },
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Copy safe")
                    }
                    OutlinedButton(
                        onClick = {
                            copyToClipboard(context, "Link", url, sensitive = true)
                            Toast.makeText(context, "Raw link copied", Toast.LENGTH_SHORT).show()
                        },
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Copy raw")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.testTag("risky_link_stay_safe_button"),
            ) {
                Text("Keep closed")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onOpenAnyway()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.dangerContent),
                modifier = Modifier.testTag("risky_link_open_anyway_button"),
            ) {
                Text("Open anyway")
            }
        },
    )
}

@Composable
internal fun PhoneActionsDialog(
    phone: String,
    isRisky: Boolean,
    suggestedName: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalNoticifaiColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.cardSurface,
        icon = {
            Icon(
                imageVector = if (isRisky) Icons.Filled.WarningAmber else Icons.Filled.Phone,
                contentDescription = null,
                tint = if (isRisky) colors.dangerContent else MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(phone, fontFamily = MonoFontFamily) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isRisky) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.dangerSurface,
                        border = BorderStroke(1.dp, colors.dangerBorder),
                    ) {
                        Text(
                            text = "Scam Guard flagged this alert. Verify this number independently before calling or texting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.dangerContent,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                DialogActionRow(Icons.Filled.Call, "Open in dialer") {
                    onDismiss()
                    launchExternalIntent(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                }
                DialogActionRow(Icons.AutoMirrored.Filled.Chat, "Send SMS") {
                    onDismiss()
                    launchExternalIntent(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")))
                }
                DialogActionRow(Icons.Filled.PersonAdd, "Save to contacts") {
                    onDismiss()
                    val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
                        type = ContactsContract.RawContacts.CONTENT_TYPE
                        putExtra(ContactsContract.Intents.Insert.PHONE, phone)
                        suggestedName?.takeIf { it.isNotBlank() }?.let {
                            putExtra(ContactsContract.Intents.Insert.NAME, it)
                        }
                    }
                    launchExternalIntent(context, intent)
                }
                DialogActionRow(Icons.Filled.ContentCopy, "Copy number") {
                    copyToClipboard(context, "Phone", phone, sensitive = isRisky)
                    Toast.makeText(context, "Number copied", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
internal fun EmailActionsDialog(
    email: String,
    isRisky: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalNoticifaiColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = colors.cardSurface,
        icon = {
            Icon(
                imageVector = if (isRisky) Icons.Filled.WarningAmber else Icons.Filled.Email,
                contentDescription = null,
                tint = if (isRisky) colors.dangerContent else MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(email, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isRisky) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.dangerSurface,
                        border = BorderStroke(1.dp, colors.dangerBorder),
                    ) {
                        Text(
                            text = "Scam Guard flagged this alert. Double-check the address before replying.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.dangerContent,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                DialogActionRow(Icons.Filled.Email, "Compose email") {
                    onDismiss()
                    launchExternalIntent(context, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")))
                }
                DialogActionRow(Icons.Filled.ContentCopy, "Copy email address") {
                    copyToClipboard(context, "Email", email, sensitive = isRisky)
                    Toast.makeText(context, "Email copied", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun DialogActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = colors.cardSurfaceElevated,
        border = BorderStroke(1.dp, colors.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

internal fun launchExternalIntent(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, "No app available to handle this action", Toast.LENGTH_SHORT).show()
        }
}

internal fun shareNotificationText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    launchExternalIntent(context, Intent.createChooser(send, "Share notification"))
}
