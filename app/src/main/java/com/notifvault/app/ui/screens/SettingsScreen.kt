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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.SectionCard
import com.notifvault.app.ui.components.SettingRow
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: VaultViewModel,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current

    val scope = rememberCoroutineScope()
    var keywordInput by remember { mutableStateOf("") }
    var showPinDialog by remember { mutableStateOf(false) }
    var pendingPinAction by remember { mutableStateOf<PinAuthAction?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }
    var retention by remember(settings.retentionDays) {
        mutableFloatStateOf(settings.retentionDays.toFloat())
    }
    var maxCap by remember(settings.maxStored) {
        mutableFloatStateOf(settings.maxStored.coerceIn(0, 10_000).toFloat())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Column {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Offline encrypted vault controls",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            // ------------------------------------------------------- capture

            SectionCard(
                title = "Capture",
                subtitle = "Turn recording on or off without changing your per-app rules",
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Pill(
                        text = "${settings.totalStored} stored",
                        container = colors.accentTintSurface,
                        content = colors.accentTintContent,
                        borderColor = colors.hairlineBorder,
                    )
                    Pill(
                        text = if (settings.masterEnabled) "• Saving" else "Paused",
                        container = if (settings.masterEnabled) colors.cardSurfaceElevated else colors.dangerSurface,
                        content = if (settings.masterEnabled) MaterialTheme.colorScheme.onSurface else colors.dangerContent,
                        borderColor = if (settings.masterEnabled) colors.hairlineBorder else colors.dangerBorder,
                    )
                }
            }

            // ---------------------------------------------------- appearance

            SectionCard(
                title = "Appearance",
                subtitle = "Choose between Noticifai's signature obsidian orange or your wallpaper palette",
            ) {
                SettingRow(
                    title = "Wallpaper dynamic colors",
                    subtitle = "Off uses Noticifai Obsidian & Ember Orange",
                    trailing = {
                        Switch(
                            checked = settings.useDynamicColor,
                            onCheckedChange = viewModel::setUseDynamicColor,
                            modifier = Modifier.testTag("dynamic_color_switch"),
                        )
                    },
                )
            }

            // ----------------------------------------------------- retention

            SectionCard(
                title = "Retention",
                subtitle = "Old notifications are pruned automatically on a schedule",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val snappedDays = retention.roundToInt().coerceIn(0, 90)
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
                    // Keep continuous float while dragging so the thumb never stutters; snap on release.
                    Slider(
                        value = retention,
                        onValueChange = { retention = it },
                        onValueChangeFinished = {
                            val snapped = retention.roundToInt().coerceIn(0, 90)
                            retention = snapped.toFloat()
                            viewModel.setRetentionDays(snapped)
                        },
                        valueRange = 0f..90f,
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
                                    retention = days.toFloat()
                                    viewModel.setRetentionDays(days)
                                },
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val snappedCap = ((maxCap / 500f).roundToInt() * 500).coerceIn(0, 10_000)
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
                            val snapped = ((maxCap / 500f).roundToInt() * 500).coerceIn(0, 10_000)
                            maxCap = snapped.toFloat()
                            viewModel.setMaxStored(snapped)
                        },
                        valueRange = 0f..10_000f,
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
                                    maxCap = cap.toFloat()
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

            // ---------------------------------------------------- quiet hours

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

            // ------------------------------------------------- ignore list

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

            // -------------------------------------------------------- privacy

            SectionCard(
                title = "Privacy & App Lock",
                subtitle = "Everything stays on this device. Zero internet permission.",
            ) {
                SettingRow(
                    title = "App lock",
                    subtitle = "Require a PIN or biometrics to open the app",
                    trailing = {
                        Switch(
                            checked = settings.appLockEnabled,
                            onCheckedChange = { enabled ->
                                when {
                                    enabled && !settings.hasPin && !settings.biometricUnlockEnabled ->
                                        showPinDialog = true
                                    !enabled && settings.hasPin ->
                                        pendingPinAction = PinAuthAction.DISABLE_LOCK
                                    else -> viewModel.setAppLockEnabled(enabled)
                                }
                            },
                            modifier = Modifier.testTag("app_lock_switch"),
                        )
                    },
                )
                SettingRow(
                    title = "Biometric unlock",
                    subtitle = if (viewModel.hasBiometricsAvailable()) {
                        "Use your fingerprint, face, or screen lock"
                    } else {
                        "No biometrics or screen lock set up on this device"
                    },
                    trailing = {
                        Switch(
                            checked = settings.biometricUnlockEnabled,
                            onCheckedChange = { enabled ->
                                if (!enabled && !settings.hasPin && settings.appLockEnabled) {
                                    viewModel.setBiometricEnabled(false)
                                    viewModel.setAppLockEnabled(false)
                                } else {
                                    viewModel.setBiometricEnabled(enabled)
                                }
                            },
                            enabled = viewModel.hasBiometricsAvailable(),
                            modifier = Modifier.testTag("biometric_unlock_switch"),
                        )
                    },
                )
                Button(
                    onClick = {
                        if (settings.hasPin) {
                            pendingPinAction = PinAuthAction.CHANGE_PIN
                        } else {
                            showPinDialog = true
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("manage_pin_button"),
                ) { Text(if (settings.hasPin) "Change PIN" else "Set PIN") }
                if (settings.hasPin) {
                    OutlinedButton(
                        onClick = { pendingPinAction = PinAuthAction.REMOVE_PIN },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("remove_pin_button"),
                    ) { Text("Remove PIN") }
                }
            }

            // ----------------------------------------------------------- data

            SectionCard(
                title = "Export and backup",
                subtitle = "You choose where the file is saved",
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

            Text(
                text = "Noticifai · AES-256-GCM encrypted SQLite database on this device.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            )
        }
    }

    pendingPinAction?.let { action ->
        VerifyCurrentPinDialog(
            title = when (action) {
                PinAuthAction.DISABLE_LOCK -> "Turn off app lock?"
                PinAuthAction.CHANGE_PIN -> "Verify current PIN"
                PinAuthAction.REMOVE_PIN -> "Remove PIN?"
            },
            verify = viewModel::verifyPin,
            remainingLockoutSeconds = viewModel::remainingLockoutSeconds,
            onFailedAttempt = viewModel::recordFailedPinAttempt,
            onDismiss = { pendingPinAction = null },
            onVerified = {
                pendingPinAction = null
                when (action) {
                    PinAuthAction.DISABLE_LOCK -> viewModel.setAppLockEnabled(false)
                    PinAuthAction.CHANGE_PIN -> showPinDialog = true
                    PinAuthAction.REMOVE_PIN -> viewModel.removePin()
                }
            },
        )
    }

    if (showPinDialog) {
        PinDialog(
            onDismiss = { showPinDialog = false },
            onConfirm = { pin ->
                showPinDialog = false
                scope.launch { viewModel.saveNewPin(pin) }
            },
        )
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

/** Two-step PIN entry. The PIN is hashed before it ever reaches storage. */
@Composable
private fun PinDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var stage by remember { mutableIntStateOf(0) } // 0 = choose, 1 = confirm

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(if (stage == 0) "Choose a PIN" else "Confirm your PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (stage == 0) {
                        "Use 4 to 8 digits. It is stored as a salted hash, never as plain text."
                    } else {
                        "Enter the same PIN again."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = if (stage == 0) first else second,
                    onValueChange = { value ->
                        val digits = value.filter(Char::isDigit).take(8)
                        if (stage == 0) first = digits else second = digits
                    },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                val mismatch = stage == 1 && first.isNotEmpty() && first != second
                if (mismatch) {
                    Text(
                        text = "Those do not match.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (stage == 0) {
                        if (first.length >= 4) stage = 1
                    } else if (first == second && second.isNotEmpty()) {
                        onConfirm(first)
                    }
                },
                enabled = if (stage == 0) first.length >= 4 else first == second,
            ) { Text(if (stage == 0) "Next" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = {
                if (stage == 1) {
                    stage = 0
                    second = ""
                } else {
                    onDismiss()
                }
            }) { Text(if (stage == 0) "Cancel" else "Back") }
        },
    )
}

private enum class PinAuthAction {
    DISABLE_LOCK,
    CHANGE_PIN,
    REMOVE_PIN,
}

@Composable
private fun VerifyCurrentPinDialog(
    title: String,
    verify: suspend (String) -> Boolean,
    remainingLockoutSeconds: () -> Int,
    onFailedAttempt: () -> Int,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var wrongPin by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var cooldownSeconds by remember { mutableIntStateOf(remainingLockoutSeconds()) }

    LaunchedEffect(cooldownSeconds) {
        if (cooldownSeconds > 0) {
            delay(1_000L)
            cooldownSeconds -= 1
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter your current PIN to confirm.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { value ->
                        if (cooldownSeconds == 0) {
                            input = value.filter(Char::isDigit).take(8)
                            wrongPin = false
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    enabled = cooldownSeconds == 0 && !checking,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                if (cooldownSeconds > 0) {
                    Text(
                        text = "Too many attempts. Try again in ${cooldownSeconds}s.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (wrongPin) {
                    Text(
                        text = "Incorrect PIN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (checking || cooldownSeconds > 0 || input.isEmpty()) return@TextButton
                    checking = true
                    val candidate = input
                    scope.launch {
                        val ok = verify(candidate)
                        checking = false
                        if (ok) {
                            cooldownSeconds = 0
                            onVerified()
                        } else {
                            cooldownSeconds = onFailedAttempt()
                            wrongPin = true
                            input = ""
                        }
                    }
                },
                enabled = input.length >= 4 && !checking && cooldownSeconds == 0,
            ) { Text("Confirm") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
