package com.notifvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.LocalDockBottomPadding
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.SectionCard
import com.notifvault.app.ui.components.SettingRow
import com.notifvault.app.ui.theme.LocalNoticifaiColors

object SettingsRoute {
    const val CAPTURE = "settings/capture"
    const val PRIVACY = "settings/privacy"
    const val STORAGE = "settings/storage"
    const val APPEARANCE = "settings/appearance"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: VaultViewModel,
    accessGranted: Boolean,
    onOpenCapture: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAppearance: () -> Unit,
) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current

    val captureSummary = buildString {
        append(
            when {
                !accessGranted -> "Access off"
                !settings.masterEnabled -> "Paused"
                else -> "Saving"
            },
        )
        append(if (settings.quietHoursEnabled) " · Quiet on" else " · Quiet off")
        val kwCount = settings.ignoreKeywords.size
        if (kwCount > 0) append(" · $kwCount ${if (kwCount == 1) "keyword" else "keywords"}")
    }

    val privacySummary = buildString {
        val lockActive = settings.appLockEnabled && (settings.hasPin || settings.biometricUnlockEnabled)
        append(if (lockActive) "Lock on" else "Lock off")
        if (settings.biometricUnlockEnabled) append(" · Biometrics")
        val trustedCount = settings.trustedSenders.size
        if (trustedCount > 0) append(" · $trustedCount trusted")
    }

    val retentionLabel = if (settings.retentionDays <= 0) "Forever" else "${settings.retentionDays}d"
    val capLabel = if (settings.maxStored <= 0) "Unlimited" else "${settings.maxStored}"
    val storageSummary = "${settings.totalStored} stored · $retentionLabel / $capLabel"
    val appearanceSummary = when {
        settings.useDynamicColor -> "Dynamic wallpaper"
        settings.pitchBlackMode -> "OLED Pitch Black"
        else -> "Abyssal Ink · Obsidian Blue"
    }
    val dockPadding = LocalDockBottomPadding.current +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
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
            SectionCard(
                title = "Capture",
                subtitle = "Pause or resume recording without changing your rules",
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
                    val isSaving = accessGranted && settings.masterEnabled
                    Pill(
                        text = when {
                            !accessGranted -> "Access off"
                            settings.masterEnabled -> "• Saving"
                            else -> "Paused"
                        },
                        container = if (isSaving) colors.cardSurfaceElevated else colors.dangerSurface,
                        content = if (isSaving) MaterialTheme.colorScheme.onSurface else colors.dangerContent,
                        borderColor = if (isSaving) colors.hairlineBorder else colors.dangerBorder,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsCategoryRow(
                    icon = Icons.Filled.Tune,
                    title = "Capture & Filters",
                    subtitle = captureSummary,
                    testTag = "settings_category_capture",
                    onClick = onOpenCapture,
                )
                SettingsCategoryRow(
                    icon = Icons.Filled.Lock,
                    title = "Privacy & Security",
                    subtitle = privacySummary,
                    testTag = "settings_category_privacy",
                    onClick = onOpenPrivacy,
                )
                SettingsCategoryRow(
                    icon = Icons.Filled.Storage,
                    title = "Storage & Data",
                    subtitle = storageSummary,
                    testTag = "settings_category_storage",
                    onClick = onOpenStorage,
                )
                SettingsCategoryRow(
                    icon = Icons.Filled.Palette,
                    title = "Appearance & About",
                    subtitle = appearanceSummary,
                    testTag = "settings_category_appearance",
                    onClick = onOpenAppearance,
                )
            }

            Text(
                text = "Noticifai · AES-256-GCM encrypted SQLite database on this device.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            )
            Spacer(modifier = Modifier.height(dockPadding))
        }
    }
}

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentTintSurface, RoundedCornerShape(12.dp))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                        RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentTintContent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSubscreenScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dockPadding = LocalDockBottomPadding.current +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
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
                        modifier = Modifier.testTag("settings_back_button"),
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
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
            content()
            Spacer(modifier = Modifier.height(dockPadding))
        }
    }
}
