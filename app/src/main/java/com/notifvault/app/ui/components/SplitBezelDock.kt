package com.notifvault.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ManageSearch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notifvault.app.ui.theme.LocalNoticifaiColors

/** Bottom clearance reserved so scrollable screens never end behind the floating dock. */
val LocalDockBottomPadding = staticCompositionLocalOf<Dp> { 96.dp }

data class DockTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/**
 * Noticifai's signature split floating navigation dock:
 * - Sculpted 22.dp hardware-bezel capsule holding the 4 core tabs with recessed top indicator bars.
 * - Detached circular Quick Find orb placing local keyword & filter lookup one tap away on every tab.
 * - Vertical fade scrim underneath so scrolled entries dissolve gently behind the dock.
 */
@Composable
fun SplitBezelDock(
    items: List<DockTabItem>,
    onAskClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNoticifaiColors.current
    val bg = MaterialTheme.colorScheme.background
    val dockShape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.45f to bg.copy(alpha = 0.82f),
                    1f to bg.copy(alpha = 0.96f),
                ),
            )
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(62.dp),
                shape = dockShape,
                color = colors.cardSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, colors.hairlineBorder),
                shadowElevation = 10.dp,
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEach { item ->
                        DockTabButton(
                            item = item,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }

            Surface(
                onClick = onAskClick,
                shape = CircleShape,
                color = colors.accentTintSurface.copy(alpha = 0.96f),
                contentColor = colors.accentTintContent,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(62.dp)
                    .semantics { contentDescription = "Quick Find" }
                    .testTag("ask_noticifai_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.ManageSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTabButton(
    item: DockTabItem,
    modifier: Modifier = Modifier,
) {
    val iconColor by animateColorAsState(
        targetValue = if (item.selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "dockIconColor",
    )
    val labelColor by animateColorAsState(
        targetValue = if (item.selected) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "dockLabelColor",
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (item.selected) 22.dp else 0.dp,
        animationSpec = tween(200),
        label = "dockIndicatorWidth",
    )

    Surface(
        onClick = item.onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        contentColor = labelColor,
        modifier = modifier
            .semantics {
                role = Role.Tab
                selected = item.selected
            }
            .testTag("nav_${item.route}"),
    ) {
        Box(contentAlignment = Alignment.Center) {
        if (indicatorWidth > 0.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 5.dp)
                    .width(indicatorWidth)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = iconColor,
                modifier = Modifier.size(21.dp),
            )
            Text(
                text = item.label,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
        }
    }
}
