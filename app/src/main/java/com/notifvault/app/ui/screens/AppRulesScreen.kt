package com.notifvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.notifvault.app.data.InstalledApp
import com.notifvault.app.data.TrackMode
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.AppIcon
import com.notifvault.app.ui.components.EmptyState
import com.notifvault.app.ui.components.LocalDockBottomPadding
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.VaultSearchField
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.MonoFontFamily

private enum class AppCategoryFilter(val label: String) {
    ALL("All"),
    USER("Your apps"),
    SYSTEM("System"),
    CUSTOM("Custom"),
    HIDDEN("Hidden"),
}

private enum class AppSortOrder(val label: String) {
    MOST("Most"),
    NAME("A–Z"),
    LEAST("Least");

    fun next(): AppSortOrder = entries[(ordinal + 1) % entries.size]
}

/**
 * Per-app capture control: choose which apps are recorded, and how strictly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRulesScreen(viewModel: VaultViewModel) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    val rules by viewModel.appRules.collectAsStateWithLifecycle()
    val appTotals by viewModel.appTotals.collectAsStateWithLifecycle()
    val uiRevision by viewModel.uiRevision.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val scope = rememberCoroutineScope()
    val dockPadding = LocalDockBottomPadding.current +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Full PackageManager scan runs once; live notification arrivals only refresh DB counts.
    LaunchedEffect(Unit) {
        viewModel.refreshApps()
    }
    LaunchedEffect(uiRevision) {
        if (uiRevision > 0L) viewModel.refreshAppTotals()
    }

    var query by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(AppSortOrder.MOST) }
    val categories = AppCategoryFilter.entries
    val pagerState = rememberPagerState(initialPage = 0) { categories.size }
    val chipRowState = rememberLazyListState()

    LaunchedEffect(pagerState.settledPage) {
        // Offset by 1 because item 0 is the sort cycler chip.
        chipRowState.animateScrollToItem((pagerState.settledPage + 1).coerceAtLeast(0))
    }

    val customCount = remember(rules, settings.hiddenPackages) {
        (rules.filterValues { it != TrackMode.ALWAYS }.keys + settings.hiddenPackages).size
    }
    val maxAlerts = remember(appTotals) {
        (appTotals.values.maxOrNull() ?: 0).coerceAtLeast(1)
    }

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
                            text = "Apps",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (customCount > 0) {
                                "${apps.size} installed · $customCount customized"
                            } else {
                                "Choose what gets recorded"
                            },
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
                .padding(padding),
        ) {
            VaultSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search apps or packages",
                testTag = "apps_search_input",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )

            LazyRow(
                state = chipRowState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "sort") {
                    FilterChip(
                        selected = true,
                        onClick = { sortOrder = sortOrder.next() },
                        shape = CircleShape,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                text = sortOrder.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentTintSurface,
                            selectedLabelColor = colors.accentTintContent,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = true,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        ),
                        modifier = Modifier
                            .semantics { contentDescription = "Sort apps: ${sortOrder.label}. Tap to cycle." }
                            .testTag("apps_sort_cycler"),
                    )
                }
                itemsIndexed(categories) { index, option ->
                    val selected = pagerState.currentPage == index
                    FilterChip(
                        selected = selected,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        shape = CircleShape,
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = colors.cardSurface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.hairlineBorder,
                            selectedBorderColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("apps_filter_${option.name.lowercase()}"),
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("apps_pager"),
                beyondViewportPageCount = 0,
            ) { pageIndex ->
                val pageCategory = categories[pageIndex]
                val filtered = remember(apps, query, pageCategory, rules, settings.hiddenPackages, appTotals, sortOrder) {
                    val base = apps.asSequence()
                        .filter { app ->
                            when (pageCategory) {
                                AppCategoryFilter.ALL -> true
                                AppCategoryFilter.USER -> !app.isSystem
                                AppCategoryFilter.SYSTEM -> app.isSystem
                                AppCategoryFilter.CUSTOM ->
                                    (rules[app.packageName] ?: TrackMode.ALWAYS) != TrackMode.ALWAYS ||
                                        app.packageName in settings.hiddenPackages
                                AppCategoryFilter.HIDDEN -> app.packageName in settings.hiddenPackages
                            }
                        }
                        .filter { app ->
                            query.isBlank() ||
                                app.label.contains(query, ignoreCase = true) ||
                                app.packageName.contains(query, ignoreCase = true)
                        }
                    val comparator = when (sortOrder) {
                        AppSortOrder.MOST -> compareByDescending<InstalledApp> { appTotals[it.packageName] ?: 0 }
                            .thenBy { it.isSystem }
                            .thenBy { it.label.lowercase() }
                        AppSortOrder.NAME -> compareBy<InstalledApp> { it.label.lowercase() }
                        AppSortOrder.LEAST -> compareBy<InstalledApp> { appTotals[it.packageName] ?: 0 }
                            .thenBy { it.label.lowercase() }
                    }
                    base.sortedWith(comparator).toList()
                }

                if (filtered.isEmpty()) {
                    EmptyState(
                        icon = Icons.Filled.Apps,
                        title = "No apps match",
                        message = if (pageCategory != AppCategoryFilter.ALL) {
                            "Swipe or switch to All apps, or clear your search."
                        } else {
                            "Try a different search term."
                        },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            end = 14.dp,
                            top = 4.dp,
                            bottom = dockPadding + 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(items = filtered, key = { it.packageName }) { app ->
                            val count = appTotals[app.packageName] ?: 0
                            AppRuleRow(
                                app = app,
                                alertCount = count,
                                noiseFraction = count.toFloat() / maxAlerts.toFloat(),
                                mode = rules[app.packageName] ?: TrackMode.ALWAYS,
                                hidden = app.packageName in settings.hiddenPackages,
                                onModeChange = { mode ->
                                    viewModel.setAppMode(app.packageName, mode)
                                },
                                onToggleHidden = { viewModel.toggleHidden(app.packageName) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRuleRow(
    app: InstalledApp,
    alertCount: Int,
    noiseFraction: Float,
    mode: TrackMode,
    hidden: Boolean,
    onModeChange: (TrackMode) -> Unit,
    onToggleHidden: () -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val (modeLabel, modeBg, modeFg, modeBorder) = when (mode) {
        TrackMode.ALWAYS -> Quad(
            "Always",
            colors.cardSurfaceElevated,
            MaterialTheme.colorScheme.onSurface,
            colors.hairlineBorder,
        )
        TrackMode.UNREAD_ONLY -> Quad(
            "No ongoing",
            colors.accentTintSurface,
            colors.accentTintContent,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
        )
        TrackMode.NEVER -> Quad(
            "Never",
            colors.dangerSurface,
            colors.dangerContent,
            colors.dangerBorder,
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_rule_${app.packageName}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardSurface),
        border = BorderStroke(1.dp, colors.hairlineBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(packageName = app.packageName, label = app.label, size = 42.dp)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (app.isSystem) {
                        Pill(
                            text = "Sys",
                            container = colors.cardSurfaceElevated,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                            borderColor = colors.hairlineBorder,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (alertCount > 0) {
                        Text(
                            text = "$alertCount",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontFeatureSettings = "tnum",
                                fontSize = 11.sp,
                            ),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (alertCount > 0) {
                    Box(
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(colors.cardSurfaceElevated),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(noiseFraction.coerceIn(0.05f, 1f))
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)),
                        )
                    }
                }
            }

            Box {
                Surface(
                    onClick = { menuExpanded = true },
                    shape = CircleShape,
                    color = modeBg,
                    contentColor = modeFg,
                    border = BorderStroke(1.dp, modeBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { contentDescription = "Capture mode for ${app.label}: $modeLabel" }
                        .testTag("mode_pill_${app.packageName}"),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = modeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    listOf(
                        Triple(TrackMode.ALWAYS, "Always", "Record every notification"),
                        Triple(TrackMode.UNREAD_ONLY, "Skip ongoing", "Ignore persistent alerts (downloads, media, etc.)"),
                        Triple(TrackMode.NEVER, "Never", "Do not store anything"),
                    ).forEach { (value, title, subtitle) ->
                        DropdownMenuItem(
                            modifier = Modifier.testTag("mode_option_${app.packageName}_${value.name}"),
                            text = {
                                Column {
                                    Text(title, fontWeight = FontWeight.Medium)
                                    Text(
                                        subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            trailingIcon = if (mode == value) {
                                { Icon(Icons.Filled.Check, contentDescription = null) }
                            } else null,
                            onClick = {
                                menuExpanded = false
                                onModeChange(value)
                            },
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleHidden,
                modifier = Modifier.testTag("hide_toggle_${app.packageName}"),
            ) {
                Icon(
                    imageVector = if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (hidden) "Show in History" else "Hide from History",
                    tint = if (hidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
