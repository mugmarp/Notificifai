package com.notifvault.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notifvault.app.ui.components.Pill
import com.notifvault.app.ui.components.TimeFormat
import com.notifvault.app.ui.theme.LocalNoticifaiColors
import com.notifvault.app.ui.theme.MonoFontFamily
import com.notifvault.app.ui.theme.formatOtpSpaced
import com.notifvault.app.util.DomainGroup
import com.notifvault.app.util.EmailGroup
import com.notifvault.app.util.EntityExtractor
import com.notifvault.app.util.LinkOccurrence
import com.notifvault.app.util.OtpEntry
import com.notifvault.app.util.PhoneGroup

@Composable
internal fun HubStatTile(
    value: Int,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalNoticifaiColors.current.cardSurface,
    borderColor: Color = LocalNoticifaiColors.current.hairlineBorder,
    testTag: String,
) {
    Surface(
        modifier = modifier
            .testTag(testTag)
            .semantics { contentDescription = "$value $label" },
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MonoFontFamily,
                    fontFeatureSettings = "tnum",
                ),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun DomainGroupCard(
    group: DomainGroup,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onLinkClick: (LinkOccurrence) -> Unit,
    onOpenRecordId: (Long) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalNoticifaiColors.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "domain_chevron",
    )

    val borderColor = if (group.hasRisky) colors.dangerBorder else colors.hairlineBorder
    val containerColor = if (group.hasRisky) colors.dangerSurface.copy(alpha = 0.5f) else colors.cardSurface

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hub_domain_card_${group.domain}"),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .clickable(onClick = onToggleExpand)
                    .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
                    .testTag("hub_domain_toggle_${group.domain}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (group.hasRisky) colors.dangerSurface else colors.accentTintSurface,
                        )
                        .border(
                            1.dp,
                            if (group.hasRisky) colors.dangerBorder else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (group.hasRisky) Icons.Filled.WarningAmber else Icons.Filled.Language,
                        contentDescription = null,
                        tint = if (group.hasRisky) colors.dangerContent else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = group.domain,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (group.hasRisky) colors.dangerContent else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${group.occurrences.size} link${if (group.occurrences.size == 1) "" else "s"} · ${TimeFormat.relative(group.latestAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (group.hasRisky) {
                    Pill(
                        text = if (group.riskyCount == 1) "Risky" else "${group.riskyCount} risky",
                        container = colors.dangerSurface,
                        content = colors.dangerContent,
                        borderColor = colors.dangerBorder,
                    )
                }

                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse ${group.domain}" else "Expand ${group.domain}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 8.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HorizontalDivider(color = borderColor.copy(alpha = 0.7f))
                    group.occurrences.forEachIndexed { idx, occ ->
                        val displayUrl = remember(occ.url, occ.isRisky) {
                            if (occ.isRisky) EntityExtractor.defangUrl(occ.url) else occ.url
                        }
                        Surface(
                            onClick = { onLinkClick(occ) },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.cardSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (occ.isRisky) colors.dangerBorder.copy(alpha = 0.75f) else colors.hairlineBorder,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("hub_link_item_${group.domain}_$idx"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (occ.isRisky) {
                                        Icons.Filled.WarningAmber
                                    } else {
                                        Icons.AutoMirrored.Filled.OpenInNew
                                    },
                                    contentDescription = null,
                                    tint = if (occ.isRisky) colors.dangerContent else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = displayUrl,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = if (occ.isRisky) MonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
                                        ),
                                        color = if (occ.isRisky) colors.dangerContent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${occ.sourceLabel} · ${TimeFormat.relative(occ.postedAt)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val copied = if (occ.isRisky) EntityExtractor.defangUrl(occ.url) else occ.url
                                        copyToClipboard(context, "Link", copied, sensitive = occ.isRisky)
                                        Toast.makeText(
                                            context,
                                            if (occ.isRisky) "Copied safely (defanged)" else "Link copied",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    modifier = Modifier.testTag("hub_link_copy_${group.domain}_$idx"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = if (occ.isRisky) "Copy defanged link" else "Copy link",
                                        tint = if (occ.isRisky) colors.dangerContent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onOpenRecordId(occ.recordId) },
                                    modifier = Modifier.testTag("hub_link_alert_${group.domain}_$idx"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                        contentDescription = "View source alert",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp),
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

@Composable
internal fun ContactPhoneRow(
    group: PhoneGroup,
    onClick: () -> Unit,
    onOpenRecordId: (Long) -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (group.hasRisky) colors.dangerSurface.copy(alpha = 0.5f) else colors.cardSurface,
        border = BorderStroke(1.dp, if (group.hasRisky) colors.dangerBorder else colors.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .testTag("hub_phone_row_${group.normalized}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (group.hasRisky) colors.dangerSurface else colors.accentTintSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (group.hasRisky) Icons.Filled.WarningAmber else Icons.Filled.Phone,
                    contentDescription = null,
                    tint = if (group.hasRisky) colors.dangerContent else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = group.display,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.SemiBold,
                        color = if (group.hasRisky) colors.dangerContent else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (group.count > 1) {
                        Pill(
                            text = "${group.count}×",
                            container = colors.cardSurfaceElevated,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                            borderColor = colors.hairlineBorder,
                        )
                    }
                }
                Text(
                    text = "${group.latestSource} · ${TimeFormat.relative(group.latestAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = { onOpenRecordId(group.latestRecordId) },
                modifier = Modifier.testTag("hub_phone_alert_${group.normalized}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = "View source alert",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
internal fun ContactEmailRow(
    group: EmailGroup,
    onClick: () -> Unit,
    onOpenRecordId: (Long) -> Unit,
) {
    val colors = LocalNoticifaiColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (group.hasRisky) colors.dangerSurface.copy(alpha = 0.5f) else colors.cardSurface,
        border = BorderStroke(1.dp, if (group.hasRisky) colors.dangerBorder else colors.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .testTag("hub_email_row_${group.email}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (group.hasRisky) colors.dangerSurface else colors.accentTintSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (group.hasRisky) Icons.Filled.WarningAmber else Icons.Filled.Email,
                    contentDescription = null,
                    tint = if (group.hasRisky) colors.dangerContent else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = group.email,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (group.hasRisky) colors.dangerContent else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (group.count > 1) {
                        Pill(
                            text = "${group.count}×",
                            container = colors.cardSurfaceElevated,
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                            borderColor = colors.hairlineBorder,
                        )
                    }
                }
                Text(
                    text = "${group.latestSource} · ${TimeFormat.relative(group.latestAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = { onOpenRecordId(group.latestRecordId) },
                modifier = Modifier.testTag("hub_email_alert_${group.email}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = "View source alert",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
internal fun OtpArchiveRow(
    entry: OtpEntry,
    onOpenRecordId: (Long) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalNoticifaiColors.current
    val copyOtp = {
        copyToClipboard(context, "OTP", entry.code, sensitive = true)
        Toast.makeText(context, "Code copied securely", Toast.LENGTH_SHORT).show()
    }

    Surface(
        onClick = copyOtp,
        shape = RoundedCornerShape(16.dp),
        color = colors.cardSurface,
        border = BorderStroke(1.dp, colors.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag("hub_otp_row_${entry.recordId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.accentTintSurface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Password,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = formatOtpSpaced(entry.code),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontFeatureSettings = "tnum",
                    ),
                    fontWeight = FontWeight.Bold,
                    color = colors.accentTintContent,
                    maxLines = 1,
                )
                Text(
                    text = "${entry.sourceLabel} · ${TimeFormat.relative(entry.postedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = copyOtp,
                modifier = Modifier.testTag("hub_otp_copy_${entry.recordId}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copy verification code",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(
                onClick = { onOpenRecordId(entry.recordId) },
                modifier = Modifier.testTag("hub_otp_alert_${entry.recordId}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = "View source alert",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

internal fun openSafeUrl(context: android.content.Context, url: String) {
    val normalized = EntityExtractor.normalizeUrlForIntent(url)
    val parsed = Uri.parse(normalized)
    val scheme = parsed.scheme?.lowercase(java.util.Locale.ROOT)
    if (scheme != "http" && scheme != "https") {
        Toast.makeText(context, "Unsupported link scheme", Toast.LENGTH_SHORT).show()
        return
    }
    launchExternalIntent(context, Intent(Intent.ACTION_VIEW, parsed))
}
