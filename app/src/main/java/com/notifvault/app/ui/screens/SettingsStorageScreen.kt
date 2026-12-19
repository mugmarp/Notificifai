package com.notifvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.SectionCard
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsStorageScreen(
    viewModel: VaultViewModel,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onBack: () -> Unit,
) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current

    var showClearDialog by remember { mutableStateOf(false) }
    var retention by remember(settings.retentionDays) {
        mutableFloatStateOf(
            if (settings.retentionDays <= 0) 91f else settings.retentionDays.coerceIn(1, 90).toFloat(),
        )
    }
    var maxCap by remember(settings.maxStored) {
        mutableFloatStateOf(
            if (settings.maxStored <= 0) 10_500f else settings.maxStored.coerceIn(500, 10_000).toFloat(),
        )
    }

    SettingsSubscreenScaffold(
        title = "Storage & Data",
        subtitle = "Automatic cleanup, exports, and local database controls",
        onBack = onBack,
    ) {
        SectionCard(
            title = "Retention",
            subtitle = "Old notifications are pruned automatically on a schedule",
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill(
                    text = "${settings.totalStored} stored locally",
                    container = colors.accentTintSurface,
                    content = colors.accentTintContent,
                    borderColor = colors.hairlineBorder,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val sliderDay = retention.roundToInt().coerceIn(1, 91)
                val snappedDays = if (sliderDay >= 91) 0 else sliderDay
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Keep for", style = MaterialTheme.typography.bodyLarge)
                    Pill(
                        text = if (snappedDays <= 0) "Forever" else "$snappedDays days",
                        container = colors.accentTintSurface,
                        content = colors.accentTintContent,
                    )
                }
                Slider(
                    value = retention,
                    onValueChange = { retention = it },
                    onValueChangeFinished = {
                        val raw = retention.roundToInt().coerceIn(1, 91)
                        val snapped = if (raw >= 91) 0 else raw
                        retention = raw.toFloat()
                        viewModel.setRetentionDays(snapped)
                    },
                    valueRange = 1f..91f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = colors.cardSurfaceElevated,
                    ),
                    modifier = Modifier.testTag("retention_days_slider"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        7 to "7 days",
                        30 to "30 days",
                        90 to "90 days",
                        0 to "Forever",
                    ).forEach { (days, label) ->
                        PresetChip(
                            label = label,
                            selected = snappedDays == days,
                            onClick = {
                                retention = if (days <= 0) 91f else days.toFloat()
                                viewModel.setRetentionDays(days)
                            },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val rawCap = ((maxCap / 500f).roundToInt() * 500).coerceIn(500, 10_500)
                val snappedCap = if (rawCap >= 10_500) 0 else rawCap
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Max stored", style = MaterialTheme.typography.bodyLarge)
                    Pill(
                        text = if (snappedCap <= 0) "Unlimited" else "$snappedCap",
                        container = colors.accentTintSurface,
                        content = colors.accentTintContent,
                    )
                }
                Slider(
                    value = maxCap,
                    onValueChange = { maxCap = it },
                    onValueChangeFinished = {
                        val raw = ((maxCap / 500f).roundToInt() * 500).coerceIn(500, 10_500)
                        val snapped = if (raw >= 10_500) 0 else raw
                        maxCap = raw.toFloat()
                        viewModel.setMaxStored(snapped)
                    },
                    valueRange = 500f..10_500f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = colors.cardSurfaceElevated,
                    ),
                    modifier = Modifier.testTag("max_stored_slider"),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        1000 to "1,000",
                        5000 to "5,000",
                        10_000 to "10,000",
                        0 to "Unlimited",
                    ).forEach { (cap, label) ->
                        PresetChip(
                            label = label,
                            selected = snappedCap == cap,
                            onClick = {
                                maxCap = if (cap <= 0) 10_500f else cap.toFloat()
                                viewModel.setMaxStored(cap)
                            },
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { viewModel.runSweepNow() },
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.hairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("clean_up_now_button"),
            ) { Text("Clean up now") }
        }

        SectionCard(
            title = "Export and backup",
            subtitle = "You choose where the file is saved. Exported CSV/JSON files are unencrypted copies.",
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onExportCsv,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_csv_button"),
                ) { Text("Export CSV") }
                OutlinedButton(
                    onClick = onExportJson,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, colors.hairlineBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_json_button"),
                ) { Text("Export JSON") }
            }
        }

        SectionCard(
            title = "Danger zone",
            subtitle = "Permanently wipe the local encrypted database",
        ) {
            Button(
                onClick = { showClearDialog = true },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.dangerSurface,
                    contentColor = colors.dangerContent,
                ),
                border = BorderStroke(1.dp, colors.dangerBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("delete_all_button"),
            ) { Text("Delete all stored notifications") }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Delete everything?") },
            text = {
                Text("All ${settings.totalStored} stored notifications will be permanently removed.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAll()
                        showClearDialog = false
                    },
                ) {
                    Text("Delete", color = colors.dangerContent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.accentTintSurface,
            selectedLabelColor = colors.accentTintContent,
            containerColor = colors.cardSurfaceElevated,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.hairlineBorder,
            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
        ),
    )
}
