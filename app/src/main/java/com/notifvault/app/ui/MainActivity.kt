package com.notifvault.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.notifvault.app.data.NotificationRecord
import com.notifvault.app.ui.components.DockTabItem
import com.notifvault.app.ui.components.LocalDockBottomPadding
import com.notifvault.app.ui.components.SplitBezelDock
import com.notifvault.app.ui.screens.AnalyticsScreen
import com.notifvault.app.ui.screens.AppRulesScreen
import com.notifvault.app.ui.screens.AskSheet
import com.notifvault.app.ui.screens.DetailSheet
import com.notifvault.app.ui.screens.HistoryScreen
import com.notifvault.app.ui.screens.LockScreen
import com.notifvault.app.service.ReminderScheduler
import com.notifvault.app.ui.screens.RemindersScreen
import com.notifvault.app.ui.screens.SettingsAppearanceScreen
import com.notifvault.app.ui.screens.SettingsCaptureScreen
import com.notifvault.app.ui.screens.SettingsPrivacyScreen
import com.notifvault.app.ui.screens.SettingsRoute
import com.notifvault.app.ui.screens.SettingsScreen
import com.notifvault.app.ui.screens.SettingsStorageScreen
import com.notifvault.app.ui.screens.VaultHubScreen
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.NotificationVaultTheme
import com.notifvault.app.util.Exporter
import com.notifvault.app.util.NotificationAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {

    private val pendingOpenRecordId = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleReminderIntent(intent)
        enableEdgeToEdge()
        setContent {
            val viewModel: VaultViewModel = viewModel()
            val settings by viewModel.settingsState.collectAsStateWithLifecycle()
            NotificationVaultTheme(
                dynamicColor = settings.useDynamicColor,
                pitchBlack = settings.pitchBlackMode,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    VaultRoot(
                        viewModel = viewModel,
                        pendingOpenRecordId = pendingOpenRecordId,
                        onConsumeOpenRecordId = { pendingOpenRecordId.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(intent: Intent?) {
        val id = intent?.getLongExtra(ReminderScheduler.EXTRA_OPEN_RECORD_ID, -1L) ?: -1L
        if (id > 0L) {
            pendingOpenRecordId.value = id
            intent?.removeExtra(ReminderScheduler.EXTRA_OPEN_RECORD_ID)
        }
    }
}

private const val ROUTE_VAULT_HUB = "hub"
private const val ROUTE_REMINDERS = "reminders"

private enum class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    History("history", "History", Icons.Filled.Notifications),
    Apps("apps", "Apps", Icons.Filled.Apps),
    Insights("insights", "Insights", Icons.Filled.BarChart),
    Settings("settings", "Settings", Icons.Filled.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultRoot(
    viewModel: VaultViewModel,
    pendingOpenRecordId: StateFlow<Long?>,
    onConsumeOpenRecordId: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination

    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current

    // Re-read settings every time the app comes to the foreground: the user may
    // have granted notification access, or set a PIN, in system Settings.
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var accessGranted by remember { mutableStateOf(NotificationAccess.isGranted(context)) }
    var unlocked by rememberSaveable { mutableStateOf(false) }
    var pendingExternalFlow by rememberSaveable { mutableStateOf(false) }
    var suppressedStopAt by rememberSaveable { mutableLongStateOf(0L) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    accessGranted = NotificationAccess.isGranted(context)
                    if (suppressedStopAt > 0L &&
                        System.currentTimeMillis() - suppressedStopAt > 120_000L
                    ) {
                        unlocked = false
                    }
                    pendingExternalFlow = false
                    suppressedStopAt = 0L
                    viewModel.refreshSettings()
                }
                Lifecycle.Event.ON_STOP -> {
                    val changingConfig = (context as? FragmentActivity)?.isChangingConfigurations == true
                    if (!changingConfig) {
                        if (pendingExternalFlow) {
                            suppressedStopAt = System.currentTimeMillis()
                        } else {
                            unlocked = false
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val scope = rememberCoroutineScope()

    fun writeExport(context: Context, uri: Uri, format: Exporter.Format) {
        scope.launch {
            try {
                val records = viewModel.recordsForExport()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        Exporter.writeTo(records, format, stream)
                    } ?: error("Could not open the chosen file")
                }
                Toast.makeText(
                    context,
                    "Exported ${records.size} notifications",
                    Toast.LENGTH_SHORT,
                ).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Export failed: ${e.message ?: "unknown error"}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(Exporter.Format.CSV.mimeType),
    ) { uri ->
        pendingExternalFlow = false
        suppressedStopAt = 0L
        uri?.let { writeExport(context, it, Exporter.Format.CSV) }
    }

    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(Exporter.Format.JSON.mimeType),
    ) { uri ->
        pendingExternalFlow = false
        suppressedStopAt = 0L
        uri?.let { writeExport(context, it, Exporter.Format.JSON) }
    }

    fun startExport(format: Exporter.Format) {
        pendingExternalFlow = true
        val name = Exporter.fileName(format)
        when (format) {
            Exporter.Format.CSV -> csvLauncher.launch(name)
            Exporter.Format.JSON -> jsonLauncher.launch(name)
        }
    }

    // ------------------------------------------------------------------ lock

    LaunchedEffect(settings.appLockEnabled, settings.hasPin, settings.biometricUnlockEnabled) {
        if (!settings.appLockEnabled ||
            (!settings.hasPin && !settings.biometricUnlockEnabled)
        ) {
            unlocked = true
        }
    }

    // A lock with no PIN and no biometrics set would be impossible to get past,
    // so it only engages when there is a way in.
    val lockActive = settings.appLockEnabled &&
        (settings.hasPin || settings.biometricUnlockEnabled)

    // Prevent screenshots and Recents switcher thumbnails from leaking private notifications
    // or OTP codes whenever App Lock or the independent screenshot shield is enabled.
    val secureWindow = lockActive || settings.blockScreenshots
    val activity = context as? FragmentActivity
    DisposableEffect(activity, secureWindow) {
        val window = activity?.window
        if (window != null && secureWindow) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (window != null && secureWindow) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    if (lockActive && !unlocked) {
        LockScreen(
            viewModel = viewModel,
            hasPin = settings.hasPin,
            biometricEnabled = settings.biometricUnlockEnabled,
            onUnlocked = { unlocked = true },
        )
        return
    }

    if (!settings.hasSeenWelcome) {
        WelcomeDialog(
            accessGranted = accessGranted,
            onContinue = { viewModel.markWelcomeSeen() },
            onGrantAccess = {
                viewModel.markWelcomeSeen()
                pendingExternalFlow = true
                runCatching { context.startActivity(NotificationAccess.settingsIntent()) }
                    .onFailure { context.startActivity(NotificationAccess.appSettingsIntent(context)) }
            },
        )
    }

    // ---------------------------------------------------------------- layout

    var showAskSheet by remember { mutableStateOf(false) }
    var askDetail by remember { mutableStateOf<NotificationRecord?>(null) }
    val pendingRecordId by pendingOpenRecordId.collectAsStateWithLifecycle()
    LaunchedEffect(pendingRecordId) {
        val targetId = pendingRecordId ?: return@LaunchedEffect
        onConsumeOpenRecordId()
        val found = viewModel.findRecord(targetId)
        if (found != null) {
            askDetail = found
        } else {
            Toast.makeText(context, "Alert is no longer in vault", Toast.LENGTH_SHORT).show()
        }
    }

    val navigateToTab: (Tab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val dockItems = Tab.entries.map { tab ->
        val selected = currentRoute?.hierarchy?.any { dest ->
            dest.route == tab.route ||
                (tab == Tab.Settings && dest.route?.startsWith("${Tab.Settings.route}/") == true)
        } == true
        DockTabItem(
            route = tab.route,
            label = tab.label,
            icon = tab.icon,
            selected = selected,
            onClick = { navigateToTab(tab) },
        )
    }

    CompositionLocalProvider(LocalDockBottomPadding provides 96.dp) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!accessGranted) {
                    GrantAccessBanner(
                        onGrant = {
                            pendingExternalFlow = true
                            runCatching { context.startActivity(NotificationAccess.settingsIntent()) }
                                .onFailure { context.startActivity(NotificationAccess.appSettingsIntent(context)) }
                        },
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(bottom = 4.dp),
                    )
                }

                NavHost(
                    navController = navController,
                    startDestination = Tab.History.route,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(
                            if (!accessGranted) Modifier.consumeWindowInsets(WindowInsets.statusBars)
                            else Modifier,
                        ),
                ) {
                    composable(Tab.History.route) {
                        HistoryScreen(
                            viewModel = viewModel,
                            accessGranted = accessGranted,
                            onExportCsv = { startExport(Exporter.Format.CSV) },
                            onExportJson = { startExport(Exporter.Format.JSON) },
                            onOpenHub = { navController.navigate(ROUTE_VAULT_HUB) },
                            onOpenReminders = { navController.navigate(ROUTE_REMINDERS) },
                        )
                    }
                    composable(Tab.Apps.route) {
                        AppRulesScreen(viewModel = viewModel)
                    }
                    composable(Tab.Insights.route) {
                        AnalyticsScreen(
                            viewModel = viewModel,
                            onOpenFlagged = { windowDays ->
                                viewModel.showFlaggedOnly(windowDays)
                                navigateToTab(Tab.History)
                            },
                            onOpenRevoked = { windowDays ->
                                viewModel.showRevokedOnly(windowDays)
                                navigateToTab(Tab.History)
                            },
                            onOpenHub = { navController.navigate(ROUTE_VAULT_HUB) },
                        )
                    }
                    composable(ROUTE_VAULT_HUB) {
                        VaultHubScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenRecordId = { id ->
                                scope.launch {
                                    val found = viewModel.findRecord(id)
                                    if (found != null) {
                                        askDetail = found
                                    } else {
                                        Toast.makeText(context, "Alert is no longer in vault", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onOpenReminders = { navController.navigate(ROUTE_REMINDERS) },
                        )
                    }
                    composable(ROUTE_REMINDERS) {
                        RemindersScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenRecordId = { id ->
                                scope.launch {
                                    val found = viewModel.findRecord(id)
                                    if (found != null) {
                                        askDetail = found
                                    } else {
                                        Toast.makeText(context, "Alert is no longer in vault", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        )
                    }
                    composable(Tab.Settings.route) {
                        SettingsScreen(
                            viewModel = viewModel,
                            accessGranted = accessGranted,
                            onOpenCapture = { navController.navigate(SettingsRoute.CAPTURE) },
                            onOpenPrivacy = { navController.navigate(SettingsRoute.PRIVACY) },
                            onOpenStorage = { navController.navigate(SettingsRoute.STORAGE) },
                            onOpenAppearance = { navController.navigate(SettingsRoute.APPEARANCE) },
                        )
                    }
                    composable(SettingsRoute.CAPTURE) {
                        SettingsCaptureScreen(
                            viewModel = viewModel,
                            accessGranted = accessGranted,
                            onGrantAccess = {
                                pendingExternalFlow = true
                                runCatching { context.startActivity(NotificationAccess.settingsIntent()) }
                                    .onFailure { context.startActivity(NotificationAccess.appSettingsIntent(context)) }
                            },
                            onOpenApps = { navigateToTab(Tab.Apps) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(SettingsRoute.PRIVACY) {
                        SettingsPrivacyScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(SettingsRoute.STORAGE) {
                        SettingsStorageScreen(
                            viewModel = viewModel,
                            onExportCsv = { startExport(Exporter.Format.CSV) },
                            onExportJson = { startExport(Exporter.Format.JSON) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(SettingsRoute.APPEARANCE) {
                        SettingsAppearanceScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }

            SplitBezelDock(
                items = dockItems,
                onAskClick = { showAskSheet = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (showAskSheet) {
        AskSheet(
            onAsk = { viewModel.askOffline(it) },
            onOpenRecord = { rec ->
                showAskSheet = false
                askDetail = rec
            },
            onApplyFilter = { suggested, dateLabel ->
                showAskSheet = false
                viewModel.applyAssistantFilter(suggested, dateLabel)
                navigateToTab(Tab.History)
            },
            onDismiss = { showAskSheet = false },
        )
    }

    val uiRevision by viewModel.uiRevision.collectAsStateWithLifecycle()
    askDetail?.let { record ->
        LaunchedEffect(uiRevision, record.id) {
            if (uiRevision > 0L) {
                val refreshed = viewModel.findRecord(record.id)
                if (refreshed == null) {
                    askDetail = null
                } else if (refreshed != askDetail) {
                    askDetail = refreshed
                }
            }
        }
        DetailSheet(
            record = record,
            trustedSenders = settings.trustedSenders,
            onDismiss = { askDetail = null },
            onToggleStar = {
                viewModel.toggleStar(record)
                askDetail = record.copy(starred = !record.starred)
            },
            onToggleRead = {
                viewModel.toggleRead(record)
                askDetail = record.copy(isRead = !record.isRead)
            },
            onOpenApp = {
                if (!viewModel.launchApp(record.packageName)) {
                    Toast.makeText(context, "Cannot open this app", Toast.LENGTH_SHORT).show()
                }
            },
            onDelete = {
                viewModel.delete(record)
                askDetail = null
            },
            onTrustSender = {
                viewModel.trustSender(record)
                Toast.makeText(context, "Added to safe senders", Toast.LENGTH_SHORT).show()
            },
            onUntrustSender = {
                viewModel.untrustSender(record)
                Toast.makeText(context, "Removed from safe senders", Toast.LENGTH_SHORT).show()
            },
            onSaveNote = { newNote ->
                val cleaned = newNote?.trim()?.ifBlank { null }
                viewModel.setNote(record, cleaned)
                askDetail = record.copy(note = cleaned)
                Toast.makeText(
                    context,
                    if (cleaned == null) "Note removed" else "Note saved encrypted",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onSetReminder = { remindAt ->
                viewModel.setReminder(record, remindAt)
                askDetail = record.copy(remindAt = remindAt)
                Toast.makeText(
                    context,
                    if (remindAt == null) "Reminder cleared" else "Reminder scheduled",
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onFindSimilar = { text, packages, kind ->
                viewModel.applyQuickFilter(text = text, packages = packages, signalKind = kind)
                navigateToTab(Tab.History)
            },
        )
    }
}

/**
 * Shown across the top of the app until notification access is granted. Without
 * it the vault stays empty, so this needs to be unmissable.
 */
@Composable
private fun GrantAccessBanner(onGrant: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalNoticifaiColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            color = colors.dangerSurface,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, colors.dangerBorder),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = colors.dangerContent,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "Notification access is off",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "Nothing can be recorded until you turn it on. Android only " +
                        "allows you to do this from system Settings.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(
                    onClick = onGrant,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.dangerContent,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("grant_access_button"),
                ) { Text("Open notification access") }
            }
        }
    }
}

@Composable
private fun WelcomeDialog(
    accessGranted: Boolean,
    onContinue: () -> Unit,
    onGrantAccess: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        shape = RoundedCornerShape(28.dp),
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        icon = {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("How Noticifai handles your data") },
        text = {
            Text(
                text = "Noticifai uses Android Notification Access to read incoming " +
                    "notification titles, message text, sender names, and timestamps so " +
                    "you can search and review them later.\n\n" +
                    "Everything stays in a local database on this device. Noticifai " +
                    "has no internet permission, never uploads your data, and lets you " +
                    "exclude apps or delete history anytime.",
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = if (accessGranted) onContinue else onGrantAccess,
                shape = CircleShape,
                modifier = Modifier.testTag("welcome_confirm_button"),
            ) {
                Text(if (accessGranted) "Continue" else "Continue & Grant Access")
            }
        },
        dismissButton = if (!accessGranted) {
            {
                TextButton(
                    onClick = onContinue,
                    modifier = Modifier.testTag("welcome_later_button"),
                ) { Text("Later") }
            }
        } else null,
    )
}
