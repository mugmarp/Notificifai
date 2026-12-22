package com.notifvault.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.AppIcon
import com.notifvault.app.ui.components.EmptyState
import com.notifvault.app.ui.components.LocalDockBottomPadding
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.TimeFormat
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.MonoFontFamily

/**
 * Local follow-up reminders manager grouped into Overdue and Upcoming alerts.
 * Keeps the 4-tab bottom dock clean while giving every reminder one-tap Snooze or Done.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    viewModel: VaultViewModel,
    onBack: () -> Unit,
    onOpenRecordId: (Long) -> Unit,
) {
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val uiRevision by viewModel.uiRevision.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current
    val dockPadding = LocalDockBottomPadding.current +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LaunchedEffect(uiRevision) {
        viewModel.refreshReminders()
    }

    var now by remember(reminders, uiRevision) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(reminders, uiRevision) {
        while (true) {
            val nextUpcoming = reminders
                .mapNotNull { it.remindAt }
                .filter { it >= now }
                .minOrNull() ?: break
            val waitMs = (nextUpcoming - System.currentTimeMillis() + 250L).coerceIn(1_000L, 30_000L)
            kotlinx.coroutines.delay(waitMs)
            now = System.currentTimeMillis()
        }
    }
    val (overdue, upcoming) = remember(reminders, now) {
        reminders.partition { (it.remindAt ?: Long.MAX_VALUE) < now }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("reminders_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Reminders",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = "Lock-screen-safe local follow-ups",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (reminders.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Alarm,
                title = "No follow-up reminders",
                message = "Open any saved notification and tap \"Remind me later\" to schedule a private local alert.",
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 8.dp,
                    bottom = dockPadding + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (overdue.isNotEmpty()) {
                    item(key = "header_overdue") {
                        Text(
                            text = "Overdue (${overdue.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.dangerContent,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    items(items = overdue, key = { "overdue_${it.id}" }) { record ->
                        ReminderItemCard(
                            record = record,
                            isOverdue = true,
                            onOpen = { onOpenRecordId(record.id) },
                            onSnooze = {
                                val next = System.currentTimeMillis() + 60L * 60L * 1000L
                                viewModel.setReminder(record, next)
                                Toast.makeText(context, "Snoozed 1 hour", Toast.LENGTH_SHORT).show()
                            },
                            onDone = {
                                viewModel.setReminder(record, null)
                                Toast.makeText(context, "Reminder cleared", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }

                if (upcoming.isNotEmpty()) {
                    item(key = "header_upcoming") {
                        Text(
                            text = "Upcoming (${upcoming.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = 4.dp,
                                end = 4.dp,
                                top = if (overdue.isNotEmpty()) 8.dp else 2.dp,
                                bottom = 2.dp,
                            ),
                        )
                    }
                    items(items = upcoming, key = { "upcoming_${it.id}" }) { record ->
                        ReminderItemCard(
                            record = record,
                            isOverdue = false,
                            onOpen = { onOpenRecordId(record.id) },
                            onSnooze = {
                                val next = (record.remindAt ?: System.currentTimeMillis()) + 60L * 60L * 1000L
                                viewModel.setReminder(record, next)
                                Toast.makeText(context, "Pushed back 1 hour", Toast.LENGTH_SHORT).show()
                            },
                            onDone = {
                                viewModel.setReminder(record, null)
                                Toast.makeText(context, "Reminder cleared", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderItemCard(
    record: NotificationRecord,
    isOverdue: Boolean,
    onOpen: () -> Unit,
    onSnooze: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    val borderColor = if (isOverdue) colors.dangerBorder else colors.hairlineBorder
    val container = if (isOverdue) colors.dangerSurface.copy(alpha = 0.5f) else colors.cardSurface

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(18.dp),
        color = container,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reminder_item_${record.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppIcon(packageName = record.packageName, label = record.appLabel, size = 38.dp)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = record.sender ?: record.conversationTitle ?: record.appLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isOverdue) {
                            Pill(
                                text = "Overdue",
                                container = colors.dangerSurface,
                                content = colors.dangerContent,
                                borderColor = colors.dangerBorder,
                            )
                        }
                    }
                    Text(
                        text = record.remindAt?.let(TimeFormat::full).orEmpty(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = if (isOverdue) colors.dangerContent else colors.accentTintContent,
                    )
                }
            }

            val preview = listOf(record.title, record.body)
                .filter { it.isNotBlank() }
                .joinToString(" — ")
            if (preview.isNotBlank()) {
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onSnooze,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reminder_snooze_${record.id}"),
                ) {
                    Icon(Icons.Filled.Snooze, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("+1h")
                }
                OutlinedButton(
                    onClick = onDone,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reminder_done_${record.id}"),
                ) {
                    Icon(Icons.Filled.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Done")
                }
            }
        }
    }
}
