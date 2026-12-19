package com.notifvault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.SectionCard
import com.notifvault.app.ui.components.SettingRow
import com.notifvault.app.ui.theme.LocalNoticifaiColors

@Composable
fun SettingsAppearanceScreen(
    viewModel: VaultViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val inDarkMode = isSystemInDarkTheme()

    SettingsSubscreenScaffold(
        title = "Appearance & About",
        subtitle = "Theme palette and local architecture details",
        onBack = onBack,
    ) {
        SectionCard(
            title = "Theme",
            subtitle = "Choose between Noticifai Obsidian Blue or your wallpaper palette",
        ) {
            SettingRow(
                title = "Wallpaper dynamic colors",
                subtitle = "Off uses Noticifai Obsidian Blue",
                trailing = {
                    Switch(
                        checked = settings.useDynamicColor,
                        onCheckedChange = viewModel::setUseDynamicColor,
                        modifier = Modifier.testTag("dynamic_color_switch"),
                    )
                },
            )
            SettingRow(
                title = "OLED pitch black",
                subtitle = when {
                    settings.useDynamicColor -> "Turn off dynamic colors to use true #000000 dark mode"
                    !inDarkMode -> "Applies in dark mode · pure black base for OLED screens"
                    else -> "Pure black base for OLED screens"
                },
                trailing = {
                    Switch(
                        checked = settings.pitchBlackMode,
                        onCheckedChange = viewModel::setPitchBlackMode,
                        enabled = !settings.useDynamicColor,
                        modifier = Modifier.testTag("pitch_black_switch"),
                    )
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PaletteSwatch("Base", MaterialTheme.colorScheme.background, colors.hairlineBorder)
                PaletteSwatch("Card", colors.cardSurfaceElevated, colors.hairlineBorder)
                PaletteSwatch("Accent", MaterialTheme.colorScheme.primary, colors.hairlineBorder)
                PaletteSwatch("Alert", colors.dangerContent, colors.dangerBorder)
            }
        }

        SectionCard(
            title = "About Noticifai",
            subtitle = "Offline notification vault built for privacy",
        ) {
            AboutSpecRow("Network access", "None (no internet permission)")
            AboutSpecRow("Database encryption", "AES-256-GCM via Android Keystore")
            AboutSpecRow("PIN protection", "Salted PBKDF2-HMAC-SHA256")
            AboutSpecRow("Cloud backups", "Disabled")
        }
    }
}

@Composable
private fun PaletteSwatch(
    label: String,
    color: Color,
    border: Color,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(color, CircleShape)
                .border(1.dp, border, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AboutSpecRow(label: String, value: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
