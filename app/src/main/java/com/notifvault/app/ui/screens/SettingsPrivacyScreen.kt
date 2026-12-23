package com.notifvault.app.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.SectionCard
import com.notifvault.app.ui.components.SettingRow
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsPrivacyScreen(
    viewModel: VaultViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val biometricsAvailable = remember { viewModel.hasBiometricsAvailable() }

    var showPinDialog by remember { mutableStateOf(false) }
    var pendingPinAction by remember { mutableStateOf<PinAuthAction?>(null) }

    fun confirmWithBiometrics(title: String, onConfirmed: () -> Unit) {
        val host = context as? FragmentActivity ?: return
        val prompt = BiometricPrompt(
            host,
            ContextCompat.getMainExecutor(host),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onConfirmed()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("Confirm it's you to change app lock protection")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(info)
    }

    SettingsSubscreenScaffold(
        title = "Privacy & Security",
        subtitle = "App lock, PIN protection, and Scam Guard safe list",
        onBack = onBack,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.accentTintSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = colors.accentTintContent,
                    modifier = Modifier.size(22.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "100% offline & encrypted",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentTintContent,
                    )
                    Text(
                        text = "No internet permission. Backups disabled. Notification text is encrypted at rest with AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        SectionCard(
            title = "App Lock",
            subtitle = "Screenshots and Recents previews are hidden while enabled",
        ) {
            SettingRow(
                title = "App lock",
                subtitle = "Require a PIN or biometrics to open Noticifai",
                trailing = {
                    Switch(
                        checked = settings.appLockEnabled,
                        onCheckedChange = { enabled ->
                            when {
                                enabled && !settings.hasPin && !settings.biometricUnlockEnabled ->
                                    showPinDialog = true
                                !enabled && settings.hasPin ->
                                    pendingPinAction = PinAuthAction.DISABLE_LOCK
                                !enabled && !settings.hasPin && settings.biometricUnlockEnabled ->
                                    confirmWithBiometrics("Turn off app lock?") {
                                        viewModel.setAppLockEnabled(false)
                                    }
                                else -> viewModel.setAppLockEnabled(enabled)
                            }
                        },
                        modifier = Modifier.testTag("app_lock_switch"),
                    )
                },
            )
            SettingRow(
                title = "Biometric unlock",
                subtitle = if (biometricsAvailable) {
                    "Use your fingerprint, face, or screen lock"
                } else {
                    "No biometrics or screen lock set up on this device"
                },
                trailing = {
                    Switch(
                        checked = settings.biometricUnlockEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled && !settings.hasPin && settings.appLockEnabled) {
                                confirmWithBiometrics("Turn off biometric unlock?") {
                                    viewModel.setBiometricEnabled(false)
                                    viewModel.setAppLockEnabled(false)
                                }
                            } else {
                                viewModel.setBiometricEnabled(enabled)
                            }
                        },
                        enabled = biometricsAvailable,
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
            val lockActive = settings.appLockEnabled &&
                (settings.hasPin || settings.biometricUnlockEnabled)
            SettingRow(
                title = "Block screenshots & Recents",
                subtitle = if (lockActive) {
                    "Always on while App Lock is enabled"
                } else {
                    "Prevent screenshots and hide previews in Recents"
                },
                trailing = {
                    Switch(
                        checked = lockActive || settings.blockScreenshots,
                        onCheckedChange = viewModel::setBlockScreenshots,
                        enabled = !lockActive,
                        modifier = Modifier.testTag("block_screenshots_switch"),
                    )
                },
            )
        }

        SectionCard(
            title = "Trusted senders",
            subtitle = "Senders and apps you exempted from Scam Guard alerts",
        ) {
            val entries = remember(settings.trustedSenders) {
                settings.trustedSenders.sorted()
            }
            if (entries.isEmpty()) {
                Text(
                    text = "No trusted senders or apps yet. You can add one from any flagged notification's detail sheet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                entries.forEach { key ->
                    val parts = key.split('|', limit = 2)
                    val pkg = parts.getOrNull(0).orEmpty()
                    val actor = parts.getOrNull(1).orEmpty()
                    val isWholeApp = actor == "*" || actor.isBlank()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.cardSurfaceElevated,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = colors.accentTintContent,
                                modifier = Modifier.size(18.dp),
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
                                        text = if (isWholeApp) pkg else actor,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isWholeApp) {
                                        Pill(
                                            text = "Whole app",
                                            container = colors.accentTintSurface,
                                            content = colors.accentTintContent,
                                        )
                                    }
                                }
                                if (!isWholeApp) {
                                    Text(
                                        text = pkg,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.removeTrustedKey(key) },
                                modifier = Modifier.testTag("remove_trusted_${pkg}_${key.hashCode().toUInt().toString(16)}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove trusted entry",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                if (entries.size > 1) {
                    OutlinedButton(
                        onClick = { viewModel.clearTrustedSenders() },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("clear_trusted_senders_button"),
                    ) { Text("Clear all trusted entries") }
                }
            }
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
                viewModel.saveNewPinInBackground(pin)
            },
        )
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
                    modifier = Modifier.testTag("pin_dialog_input"),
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
                modifier = Modifier.testTag("pin_dialog_confirm"),
            ) { Text(if (stage == 0) "Next" else "Save") }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (stage == 1) {
                        stage = 0
                        second = ""
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("pin_dialog_cancel"),
            ) { Text(if (stage == 0) "Cancel" else "Back") }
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
                        text = "Locked after too many failed attempts. Try again in ${cooldownSeconds}s.",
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
