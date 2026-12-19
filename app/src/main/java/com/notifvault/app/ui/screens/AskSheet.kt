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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notifvault.app.data.HistoryFilter
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.components.AppIcon
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.TimeFormat
import com.notifvault.app.ui.components.VaultSearchField
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.util.AssistantAnswer
import com.notifvault.app.util.LocalAssistant
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AskSheet(
    onAsk: suspend (String) -> AssistantAnswer,
    onOpenRecord: (NotificationRecord) -> Unit,
    onApplyFilter: (HistoryFilter, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<AssistantAnswer?>(null) }

    fun submit(rawQuery: String) {
        val trimmed = rawQuery.trim()
        query = trimmed
        keyboard?.hide()
        if (searching) return
        searching = true
        scope.launch {
            try {
                answer = onAsk(trimmed)
            } finally {
                searching = false
            }
        }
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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentTintSurface, RoundedCornerShape(12.dp))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                            RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ManageSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Quick Find",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Local keyword & filter lookup",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Pill(
                    text = "Local",
                    container = colors.accentTintSurface,
                    content = colors.accentTintContent,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VaultSearchField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "e.g. unread OTPs, recovered…",
                    testTag = "ask_query_input",
                    onSearch = { submit(query) },
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { submit(query) },
                    shape = RoundedCornerShape(16.dp),
                    enabled = !searching,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .testTag("ask_submit_button"),
                ) {
                    Text("Find", fontWeight = FontWeight.SemiBold)
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LocalAssistant.suggestions.forEach { prompt ->
                    FilterChip(
                        selected = query.equals(prompt, ignoreCase = true),
                        onClick = { submit(prompt) },
                        shape = CircleShape,
                        label = { Text(prompt) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentTintSurface,
                            selectedLabelColor = colors.accentTintContent,
                            containerColor = colors.cardSurfaceElevated,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = query.equals(prompt, ignoreCase = true),
                            borderColor = colors.hairlineBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        ),
                        modifier = Modifier.testTag("ask_suggestion_${prompt.lowercase().replace(' ', '_')}"),
                    )
                }
            }

            if (searching) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .testTag("ask_searching_bar"),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = colors.cardSurfaceElevated,
                    )
                    Text(
                        text = "Searching local encrypted vault…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            answer?.let { current ->
                AnswerCard(
                    answer = current,
                    onCopyOtp = { code ->
                        copyToClipboard(context, "OTP", code, sensitive = true)
                        Toast.makeText(context, "Copied $code", Toast.LENGTH_SHORT).show()
                    },
                    onOpenRecord = onOpenRecord,
                    onShowInHistory = { filter, label ->
                        onApplyFilter(filter, label)
                        onDismiss()
                    },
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
                        text = "Rule-based search on this device. No AI, no cloud, no internet permission.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnswerCard(
    answer: AssistantAnswer,
    onCopyOtp: (String) -> Unit,
    onOpenRecord: (NotificationRecord) -> Unit,
    onShowInHistory: (HistoryFilter, String?) -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ask_answer_card"),
        shape = RoundedCornerShape(20.dp),
        color = colors.cardSurfaceElevated,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = answer.headline,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = answer.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (answer.otps.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    answer.otps.forEach { otp ->
                        Surface(
                            onClick = { onCopyOtp(otp.code) },
                            shape = RoundedCornerShape(12.dp),
                            color = colors.accentTintSurface,
                            contentColor = colors.accentTintContent,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ask_otp_pill_${otp.code}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Filled.ContentCopy, null, Modifier.size(14.dp))
                                Text(
                                    text = "${com.notifvault.app.ui.theme.formatOtpSpaced(otp.code)} · ${otp.source}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = com.notifvault.app.ui.theme.MonoFontFamily,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            if (answer.matches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    answer.matches.forEach { rec ->
                        Surface(
                            onClick = { onOpenRecord(rec) },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.cardSurface,
                            border = BorderStroke(1.dp, colors.hairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ask_match_${rec.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AppIcon(
                                    packageName = rec.packageName,
                                    label = rec.appLabel,
                                    size = 34.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = rec.sender ?: rec.conversationTitle ?: rec.appLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (rec.wasRevoked) {
                                            Pill(
                                                text = "Recovered",
                                                container = colors.accentTintSurface,
                                                content = colors.accentTintContent,
                                            )
                                        }
                                    }
                                    val snippet = listOf(rec.title, rec.body)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                    if (snippet.isNotBlank()) {
                                        Text(
                                            text = snippet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    text = TimeFormat.relative(rec.postedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            answer.suggestedFilter?.let { filter ->
                OutlinedButton(
                    onClick = { onShowInHistory(filter, answer.dateLabel) },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ask_show_in_history"),
                ) {
                    Text(
                        text = "Show in History",
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentTintContent,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = colors.accentTintContent,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(16.dp),
                    )
                }
            }
        }
    }
}
