package com.notifvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.SectionCard
import com.notifvault.app.ui.components.SettingRow
import com.notifvault.app.ui.theme.LocalNoticifaiColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsCaptureScreen(
    viewModel: VaultViewModel,
    accessGranted: Boolean,
    onGrantAccess: () -> Unit,
    onOpenApps: () -> Unit,
    onBack: () -> Unit,
) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    var keywordInput by remember { mutableStateOf("") }

    SettingsSubscreenScaffold(
        title = "Capture & Filters",
        subtitle = "Control recording, quiet hours, and ignored words",
        onBack = onBack,
    ) {
        SectionCard(
            title = "Recording status",
            subtitle = "Turn capture on or off without changing per-app rules",
        ) {
            SettingRow(
                title = "Record notifications",
                subtitle = "Master switch for the whole app",
                trailing = {
                    Switch(
                        checked = settings.masterEnabled,
                        onCheckedChange = viewModel::setMasterEnabled,
                        modifier = Modifier.testTag("master_capture_switch"),
                    )
                },
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (accessGranted) colors.accentTintSurface else colors.dangerSurface,
                border = BorderStroke(
                    1.dp,
                    if (accessGranted) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else colors.dangerBorder,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (accessGranted) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                        contentDescription = null,
                        tint = if (accessGranted) colors.accentTintContent else colors.dangerContent,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (accessGranted) "Notification access granted" else "Notification access is off",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (accessGranted) colors.accentTintContent else colors.dangerContent,
                        )
                        Text(
                            text = if (accessGranted) {
                                "Noticifai can read incoming notifications locally"
                            } else {
                                "Required by Android to save alerts"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (!accessGranted) {
                OutlinedButton(
                    onClick = onGrantAccess,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.dangerBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_grant_access_button"),
                ) {
                    Text("Open notification access", color = colors.dangerContent)
                }
            }
            Surface(
                onClick = onOpenApps,
                shape = RoundedCornerShape(14.dp),
                color = colors.cardSurfaceElevated,
                border = BorderStroke(1.dp, colors.hairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_open_apps_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Apps,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Per-app rules", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Exclude apps or track unread alerts only",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = "Tip: Add the \"Noticifai Capture\" tile to Quick Settings to pause or resume recording from your notification shade.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard(
            title = "Quiet hours",
            subtitle = "Still recorded, but folded away in the History list",
        ) {
            SettingRow(
                title = "Enable quiet hours",
                trailing = {
                    Switch(
                        checked = settings.quietHoursEnabled,
                        onCheckedChange = viewModel::setQuietHoursEnabled,
                        modifier = Modifier.testTag("quiet_hours_switch"),
                    )
                },
            )
            if (settings.quietHoursEnabled) {
                QuietWindowRow(
                    label = "From",
                    minutes = settings.quietStartMinutes,
                    onChange = { viewModel.setQuietWindow(it, settings.quietEndMinutes) },
                )
                QuietWindowRow(
                    label = "Until",
                    minutes = settings.quietEndMinutes,
                    onChange = { viewModel.setQuietWindow(settings.quietStartMinutes, it) },
                )
            }
        }

        SectionCard(
            title = "Ignore keywords",
            subtitle = "Matching notifications are dropped and never stored",
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = keywordInput,
                    onValueChange = { keywordInput = it },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ignore_keyword_input"),
                    placeholder = { Text("e.g. sale, promo") },
                    singleLine = true,
                )
                Surface(
                    shape = CircleShape,
                    color = if (keywordInput.isNotBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        colors.cardSurfaceElevated
                    },
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                ) {
                    IconButton(
                        onClick = {
                            viewModel.addIgnoreKeyword(keywordInput)
                            keywordInput = ""
                        },
                        enabled = keywordInput.isNotBlank(),
                        modifier = Modifier.testTag("add_keyword_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add keyword",
                            tint = if (keywordInput.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
            if (settings.ignoreKeywords.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    settings.ignoreKeywords.sorted().forEach { keyword ->
                        InputChip(
                            selected = false,
                            onClick = { viewModel.removeIgnoreKeyword(keyword) },
                            shape = CircleShape,
                            label = { Text(keyword) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove $keyword",
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = InputChipDefaults.inputChipColors(
                                containerColor = colors.cardSurfaceElevated,
                            ),
                            border = InputChipDefaults.inputChipBorder(
                                enabled = true,
                                selected = false,
                                borderColor = colors.hairlineBorder,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** A 30-minute stepper, styled with circular 48.dp controls and a bordered time pill. */
@Composable
private fun QuietWindowRow(
    label: String,
    minutes: Int,
    onChange: (Int) -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.cardSurfaceElevated, CircleShape)
                    .border(1.dp, colors.hairlineBorder, CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Decrease $label time"
                    }
                    .clickable { onChange((minutes - 30 + 1440) % 1440) },
                contentAlignment = Alignment.Center,
            ) {
                Text("−", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Pill(
                text = "%02d:%02d".format(minutes / 60, minutes % 60),
                container = colors.accentTintSurface,
                content = colors.accentTintContent,
                borderColor = colors.hairlineBorder,
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.cardSurfaceElevated, CircleShape)
                    .border(1.dp, colors.hairlineBorder, CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Increase $label time"
                    }
                    .clickable { onChange((minutes + 30) % 1440) },
                contentAlignment = Alignment.Center,
            ) {
                Text("+", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}
