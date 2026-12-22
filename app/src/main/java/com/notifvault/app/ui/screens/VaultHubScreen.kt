package com.notifvault.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notifvault.app.ui.VaultViewModel
import com.notifvault.app.ui.components.EmptyState
import com.notifvault.app.ui.components.LocalDockBottomPadding
import com.notifvault.app.ui.components.VaultSearchField
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.util.EmailGroup
import com.notifvault.app.util.LinkOccurrence
import com.notifvault.app.util.PhoneGroup
import kotlinx.coroutines.launch

private enum class HubTab(val label: String) {
    Links("Links"),
    Contacts("Contacts"),
    Codes("Codes"),
}

private enum class LinkSafetyFilter(val label: String, val tag: String) {
    ALL("All", "all"),
    FLAGGED("Flagged", "flagged"),
    SAFE("Safe", "safe"),
}

/**
 * Zero-permission offline security hub derived directly from the encrypted SQLite vault:
 * domain-grouped links with Scam Guard audit, phone/email contacts, and OTP code archive.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultHubScreen(
    viewModel: VaultViewModel,
    onBack: () -> Unit,
    onOpenRecordId: (Long) -> Unit,
    onOpenReminders: () -> Unit = {},
) {
    val artifacts by viewModel.artifacts.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val uiRevision by viewModel.uiRevision.collectAsStateWithLifecycle()
    val colors = LocalNoticifaiColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dockPadding = LocalDockBottomPadding.current +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LaunchedEffect(uiRevision, settings.hiddenPackages, settings.trustedSenders) {
        viewModel.refreshArtifacts()
    }

    val pagerState = rememberPagerState(initialPage = 0) { HubTab.entries.size }
    var linkFilter by remember { mutableStateOf(LinkSafetyFilter.ALL) }
    var linkQuery by remember { mutableStateOf("") }
    var contactQuery by remember { mutableStateOf("") }
    var otpQuery by remember { mutableStateOf("") }
    val expandedDomains = remember { mutableStateMapOf<String, Boolean>() }

    var pendingRiskyLink by remember { mutableStateOf<LinkOccurrence?>(null) }
    var activePhone by remember { mutableStateOf<PhoneGroup?>(null) }
    var activeEmail by remember { mutableStateOf<EmailGroup?>(null) }

    val filteredDomains = remember(artifacts.domainGroups, linkFilter, linkQuery) {
        val q = linkQuery.trim().lowercase()
        artifacts.domainGroups.mapNotNull { group ->
            val matchingOccurrences = group.occurrences.filter { occ ->
                val safetyOk = when (linkFilter) {
                    LinkSafetyFilter.ALL -> true
                    LinkSafetyFilter.FLAGGED -> occ.isRisky
                    LinkSafetyFilter.SAFE -> !occ.isRisky
                }
                val queryOk = q.isEmpty() ||
                    occ.domain.lowercase().contains(q) ||
                    occ.url.lowercase().contains(q) ||
                    occ.sourceLabel.lowercase().contains(q)
                safetyOk && queryOk
            }
            if (matchingOccurrences.isEmpty()) {
                null
            } else {
                group.copy(
                    occurrences = matchingOccurrences,
                    latestAt = matchingOccurrences.maxOf { it.postedAt },
                    riskyCount = matchingOccurrences.count { it.isRisky },
                )
            }
        }
    }

    val filteredPhones = remember(artifacts.phones, contactQuery) {
        val q = contactQuery.trim().lowercase()
        if (q.isEmpty()) {
            artifacts.phones
        } else {
            artifacts.phones.filter {
                it.display.lowercase().contains(q) ||
                    it.normalized.contains(q) ||
                    it.latestSource.lowercase().contains(q)
            }
        }
    }

    val filteredEmails = remember(artifacts.emails, contactQuery) {
        val q = contactQuery.trim().lowercase()
        if (q.isEmpty()) {
            artifacts.emails
        } else {
            artifacts.emails.filter {
                it.email.lowercase().contains(q) ||
                    it.latestSource.lowercase().contains(q)
            }
        }
    }

    val filteredCodes = remember(artifacts.codes, otpQuery) {
        val q = otpQuery.trim().lowercase()
        if (q.isEmpty()) {
            artifacts.codes
        } else {
            artifacts.codes.filter {
                it.code.lowercase().contains(q) ||
                    it.sourceLabel.lowercase().contains(q)
            }
        }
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
                        modifier = Modifier.testTag("hub_back_button"),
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
                            text = "Links & Entities",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                                text = "Indexed offline from your encrypted vault",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenReminders,
                        modifier = Modifier.testTag("hub_open_reminders_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Alarm,
                            contentDescription = "Open reminders",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HubStatTile(
                    value = artifacts.totalLinks,
                    label = "Links",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    testTag = "hub_stat_links",
                )
                HubStatTile(
                    value = artifacts.uniqueDomains,
                    label = "Domains",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    testTag = "hub_stat_domains",
                )
                HubStatTile(
                    value = artifacts.flaggedLinks,
                    label = "Flagged",
                    accent = if (artifacts.flaggedLinks > 0) {
                        colors.dangerContent
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    containerColor = if (artifacts.flaggedLinks > 0) {
                        colors.dangerSurface
                    } else {
                        colors.cardSurface
                    },
                    borderColor = if (artifacts.flaggedLinks > 0) {
                        colors.dangerBorder
                    } else {
                        colors.hairlineBorder
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "hub_stat_flagged",
                )
                HubStatTile(
                    value = artifacts.codes.size,
                    label = "Codes",
                    accent = colors.accentTintContent,
                    modifier = Modifier.weight(1f),
                    testTag = "hub_stat_codes",
                )
            }

            // Segmented pill strip synchronized with HorizontalPager
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                shape = CircleShape,
                color = colors.cardSurface,
                border = BorderStroke(1.dp, colors.hairlineBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HubTab.entries.forEachIndexed { index, tab ->
                        val selected = pagerState.currentPage == index
                        val count = when (tab) {
                            HubTab.Links -> artifacts.totalLinks
                            HubTab.Contacts -> artifacts.phones.size + artifacts.emails.size
                            HubTab.Codes -> artifacts.codes.size
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary else colors.cardSurface,
                                )
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary,
                                            CircleShape,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .semantics {
                                    role = Role.Tab
                                    this.selected = selected
                                }
                                .clickable { scope.launch { pagerState.animateScrollToPage(index) } }
                                .testTag("hub_tab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (count > 0) "${tab.label} · $count" else tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (!artifacts.isLoaded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("hub_loading"),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp),
                    )
                }
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("hub_pager"),
                ) { pageIndex ->
                    when (HubTab.entries[pageIndex]) {
                        HubTab.Links -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                VaultSearchField(
                                    value = linkQuery,
                                    onValueChange = { linkQuery = it },
                                    placeholder = "Filter domains, URLs, or senders",
                                    testTag = "hub_links_search",
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(LinkSafetyFilter.entries) { filter ->
                                        val selected = linkFilter == filter
                                        val isDanger = filter == LinkSafetyFilter.FLAGGED && artifacts.flaggedLinks > 0
                                        FilterChip(
                                            selected = selected,
                                            onClick = { linkFilter = filter },
                                            shape = CircleShape,
                                            label = {
                                                val suffix = when (filter) {
                                                    LinkSafetyFilter.ALL -> ""
                                                    LinkSafetyFilter.FLAGGED -> if (artifacts.flaggedLinks > 0) " (${artifacts.flaggedLinks})" else ""
                                                    LinkSafetyFilter.SAFE -> ""
                                                }
                                                Text("${filter.label}$suffix")
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = if (isDanger) {
                                                    colors.dangerSurface
                                                } else {
                                                    MaterialTheme.colorScheme.primary
                                                },
                                                selectedLabelColor = if (isDanger) {
                                                    colors.dangerContent
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                },
                                                containerColor = colors.cardSurface,
                                                labelColor = if (isDanger) {
                                                    colors.dangerContent
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selected,
                                                borderColor = if (isDanger) colors.dangerBorder else colors.hairlineBorder,
                                                selectedBorderColor = if (isDanger) colors.dangerContent else MaterialTheme.colorScheme.primary,
                                            ),
                                            modifier = Modifier.testTag("hub_link_filter_${filter.tag}"),
                                        )
                                    }
                                }

                                if (filteredDomains.isEmpty()) {
                                    EmptyState(
                                        icon = Icons.Filled.Link,
                                        title = if (artifacts.totalLinks == 0) {
                                            "No links captured yet"
                                        } else {
                                            "No matching links"
                                        },
                                        message = if (artifacts.totalLinks == 0) {
                                            "URLs from incoming notifications are automatically grouped by domain and audited by Scam Guard offline."
                                        } else {
                                            "Try clearing the search query or switching safety filters."
                                        },
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 14.dp,
                                            end = 14.dp,
                                            top = 6.dp,
                                            bottom = dockPadding + 16.dp,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(
                                            items = filteredDomains,
                                            key = { it.domain },
                                        ) { group ->
                                            val defaultExpanded = group.hasRisky || filteredDomains.size == 1
                                            val isExpanded = expandedDomains[group.domain] ?: defaultExpanded
                                            DomainGroupCard(
                                                group = group,
                                                expanded = isExpanded,
                                                onToggleExpand = {
                                                    expandedDomains[group.domain] = !isExpanded
                                                },
                                                onLinkClick = { occ ->
                                                    if (occ.isRisky) {
                                                        pendingRiskyLink = occ
                                                    } else {
                                                        openSafeUrl(context, occ.url)
                                                    }
                                                },
                                                onOpenRecordId = onOpenRecordId,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HubTab.Contacts -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                VaultSearchField(
                                    value = contactQuery,
                                    onValueChange = { contactQuery = it },
                                    placeholder = "Search phone numbers, emails, or sources",
                                    testTag = "hub_contacts_search",
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                                )
                                if (filteredPhones.isEmpty() && filteredEmails.isEmpty()) {
                                    EmptyState(
                                        icon = Icons.Filled.Contacts,
                                        title = if (artifacts.phones.isEmpty() && artifacts.emails.isEmpty()) {
                                            "No contacts detected yet"
                                        } else {
                                            "No matching contacts"
                                        },
                                        message = "Phone numbers and email addresses found in captured notifications appear here with quick safe actions.",
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 14.dp,
                                            end = 14.dp,
                                            top = 6.dp,
                                            bottom = dockPadding + 16.dp,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (filteredPhones.isNotEmpty()) {
                                            item(key = "header_phones") {
                                                Text(
                                                    text = "Phone numbers (${filteredPhones.size})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                                )
                                            }
                                            items(
                                                items = filteredPhones,
                                                key = { "phone_${it.normalized}" },
                                            ) { phone ->
                                                ContactPhoneRow(
                                                    group = phone,
                                                    onClick = { activePhone = phone },
                                                    onOpenRecordId = onOpenRecordId,
                                                )
                                            }
                                        }
                                        if (filteredEmails.isNotEmpty()) {
                                            item(key = "header_emails") {
                                                Text(
                                                    text = "Email addresses (${filteredEmails.size})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(
                                                        start = 4.dp,
                                                        end = 4.dp,
                                                        top = if (filteredPhones.isNotEmpty()) 8.dp else 4.dp,
                                                        bottom = 4.dp,
                                                    ),
                                                )
                                            }
                                            items(
                                                items = filteredEmails,
                                                key = { "email_${it.email.lowercase()}" },
                                            ) { email ->
                                                ContactEmailRow(
                                                    group = email,
                                                    onClick = { activeEmail = email },
                                                    onOpenRecordId = onOpenRecordId,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HubTab.Codes -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                VaultSearchField(
                                    value = otpQuery,
                                    onValueChange = { otpQuery = it },
                                    placeholder = "Search OTP codes or senders",
                                    testTag = "hub_otp_search",
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                                )
                                if (filteredCodes.isEmpty()) {
                                    EmptyState(
                                        icon = Icons.Filled.Password,
                                        title = if (artifacts.codes.isEmpty()) {
                                            "No OTP codes stored"
                                        } else {
                                            "No matching codes"
                                        },
                                        message = "One-time verification codes captured offline appear here for quick encrypted lookup and secure copying.",
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 14.dp,
                                            end = 14.dp,
                                            top = 6.dp,
                                            bottom = dockPadding + 16.dp,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(
                                            items = filteredCodes,
                                            key = { "otp_${it.recordId}_${it.code}" },
                                        ) { entry ->
                                            OtpArchiveRow(
                                                entry = entry,
                                                onOpenRecordId = onOpenRecordId,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRiskyLink?.let { occ ->
        RiskyLinkDialog(
            url = occ.url,
            reasons = occ.reasons,
            onDismiss = { pendingRiskyLink = null },
            onOpenAnyway = { openSafeUrl(context, occ.url) },
        )
    }

    activePhone?.let { phone ->
        PhoneActionsDialog(
            phone = phone.display,
            isRisky = phone.hasRisky,
            suggestedName = phone.latestSource,
            onDismiss = { activePhone = null },
        )
    }

    activeEmail?.let { email ->
        EmailActionsDialog(
            email = email.email,
            isRisky = email.hasRisky,
            onDismiss = { activeEmail = null },
        )
    }
}
