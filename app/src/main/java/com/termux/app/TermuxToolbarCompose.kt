package com.termux.app

import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betermux.compose.MenuItemDivider
import com.betermux.features.AntigravityQuotaManager
import com.betermux.features.AntigravityQuotaState
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.WarpDropdownMenu
import com.betermux.theme.WarpPalette
import com.termux.R
import kotlin.math.roundToInt

private data class AgyQuotaDisplay(
    val chipLabel: String,
    val menuLabel: String,
    val tint: Color,
)

private fun resolveAgyQuotaDisplay(
    quotaState: AntigravityQuotaState,
    palette: WarpPalette,
): AgyQuotaDisplay {
    val budget = quotaState.budget
    return when {
        !quotaState.isLoggedIn -> AgyQuotaDisplay(
            chipLabel = "AGY Login",
            menuLabel = "Antigravity Quota (Login)",
            tint = palette.warning,
        )
        budget == null -> AgyQuotaDisplay(
            chipLabel = "AGY",
            menuLabel = "Antigravity Quota",
            tint = palette.textSecondary,
        )
        budget.isDailyLimitReached -> AgyQuotaDisplay(
            chipLabel = "AGY Limit (${budget.targetDays}d)",
            menuLabel = "Antigravity Quota (Limit, ${budget.targetDays}d)",
            tint = palette.error,
        )
        else -> {
            val leftPct = (budget.remainingTodayFraction * 100.0).roundToInt()
            val dailyPct = (budget.dailyBudgetFraction * 100.0).roundToInt()
            AgyQuotaDisplay(
                chipLabel = "AGY $leftPct%/$dailyPct% (${budget.targetDays}d)",
                menuLabel = "Antigravity Quota ($leftPct%/$dailyPct%, ${budget.targetDays}d)",
                tint = palette.success,
            )
        }
    }
}

/**
 * Computes a zoom- and IME-aware maximum height for pop-out menus so Compose's
 * DropdownMenu positioner keeps the menu clear of the toolbar / status line.
 */
@Composable
internal fun rememberMaxMenuHeight(
    expanded: Boolean,
    clearance: Dp = 108.dp,
    minHeight: Dp = 96.dp,
    capHeight: Dp = 360.dp,
): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val displayMetrics = LocalContext.current.resources.displayMetrics
    return remember(expanded, view, density.density, configuration.screenHeightDp, configuration.orientation) {
        val rect = Rect()
        view.getWindowVisibleDisplayFrame(rect)
        val visiblePx = if (rect.height() > 0) {
            rect.height()
        } else {
            (configuration.screenHeightDp * displayMetrics.density).roundToInt()
        }
        val visibleHeightDp = (visiblePx / density.density).dp
        (visibleHeightDp - clearance).coerceAtLeast(minHeight).coerceAtMost(capHeight)
    }
}

@Composable
internal fun TerminalToolbar(
    compact: Boolean,
    filesOpen: Boolean,
    rightDrawerEnabled: Boolean,
    onDrawer: () -> Unit,
    onToggleRightDrawer: () -> Unit,
    onOpenProjectDir: () -> Unit,
    onOpenFileManager: () -> Unit,
    onLocalhost: () -> Unit,
    onKeys: () -> Unit,
    onQuickCommands: () -> Unit,
    onNewBrowserTab: () -> Unit,
    onPackageManager: () -> Unit,
    onClearTerminal: () -> Unit,
    onUploadImage: () -> Unit,
    onSpeechToText: () -> Unit,
    onToggleAutocorrect: () -> Unit,
    onTipsAndShortcuts: () -> Unit,
    onSettings: () -> Unit,
    onOpenAntigravityQuota: () -> Unit = {},
    onOpenCommandPalette: () -> Unit = {},
) {
    val palette = LocalWarpPalette.current
    val quotaState by AntigravityQuotaManager.state.collectAsState()
    var filesMenuOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    val actionWidth = if (compact) 40.dp else 48.dp
    val menuOffset = if (compact) DpOffset(0.dp, (-4).dp) else DpOffset(0.dp, 4.dp)
    val filesMenuMaxHeight = rememberMaxMenuHeight(expanded = filesMenuOpen)
    val moreMenuMaxHeight = rememberMaxMenuHeight(expanded = moreMenuOpen)

    LaunchedEffect(rightDrawerEnabled) {
        if (rightDrawerEnabled) {
            filesMenuOpen = false
        }
    }

    Row(
        modifier = Modifier
            .then(
                if (compact) {
                    Modifier.wrapContentWidth()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                },
            )
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!compact) {
            ToolbarAction(
                icon = R.drawable.ic_tab_drawer,
                description = stringResource(R.string.toolbar_workspace_drawer),
                tint = palette.textPrimary,
                actionWidth = actionWidth,
                onClick = onDrawer,
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd,
            ) {
                AgyHeaderChip(
                    onClick = onOpenAntigravityQuota,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
        }
        ToolbarAction(
            icon = R.drawable.ic_keyboard,
            description = stringResource(R.string.toolbar_extra_keys),
            tint = palette.textPrimary,
            actionWidth = actionWidth,
            onClick = onKeys,
        )
        ToolbarAction(
            icon = R.drawable.ic_localhost,
            description = stringResource(R.string.toolbar_localhost),
            tint = palette.textPrimary,
            actionWidth = actionWidth,
            onClick = onLocalhost,
        )

        val filesDescriptionRes = when {
            rightDrawerEnabled && filesOpen -> R.string.close_project_files_drawer
            rightDrawerEnabled -> R.string.open_project_files_drawer
            else -> R.string.files_menu_description
        }
        val filesIconRes = if (rightDrawerEnabled && filesOpen) {
            R.drawable.ic_folder_open
        } else {
            R.drawable.ic_folder
        }
        val filesTint = if (rightDrawerEnabled && filesOpen) {
            MaterialTheme.colorScheme.primary
        } else {
            palette.textPrimary
        }

        Box {
            ToolbarAction(
                icon = filesIconRes,
                description = stringResource(filesDescriptionRes),
                tint = filesTint,
                actionWidth = actionWidth,
                onClick = {
                    if (rightDrawerEnabled) {
                        onToggleRightDrawer()
                    } else {
                        filesMenuOpen = !filesMenuOpen
                    }
                },
            )
            WarpDropdownMenu(
                expanded = filesMenuOpen && !rightDrawerEnabled,
                onDismissRequest = { filesMenuOpen = false },
                modifier = Modifier.heightIn(max = filesMenuMaxHeight),
                offset = menuOffset,
            ) {
                OutlinedMenuItems(
                    items = listOf(
                        stringResource(R.string.menu_project_directory) to onOpenProjectDir,
                        stringResource(R.string.menu_file_manager) to onOpenFileManager,
                    ),
                    onDismiss = { filesMenuOpen = false },
                )
            }
        }

        Box {
            ToolbarAction(
                icon = R.drawable.ic_more_vert,
                description = stringResource(R.string.toolbar_more_options),
                tint = palette.textPrimary,
                actionWidth = actionWidth,
                onClick = { moreMenuOpen = !moreMenuOpen },
            )
            WarpDropdownMenu(
                expanded = moreMenuOpen,
                onDismissRequest = { moreMenuOpen = false },
                modifier = Modifier.heightIn(max = moreMenuMaxHeight),
                offset = menuOffset,
            ) {
                val moreItems = buildList {
                    add("Command Palette" to onOpenCommandPalette)
                    if (quotaState.isCliInstalled) {
                        val agyDisplay = resolveAgyQuotaDisplay(quotaState, palette)
                        add(agyDisplay.menuLabel to onOpenAntigravityQuota)
                    }
                    add(stringResource(R.string.menu_quick_commands) to onQuickCommands)
                    add(stringResource(R.string.menu_package_manager) to onPackageManager)
                    add(stringResource(R.string.menu_clear_terminal) to onClearTerminal)
                    add(stringResource(R.string.menu_speech_to_text) to onSpeechToText)
                    add(stringResource(R.string.menu_toggle_autocorrect) to onToggleAutocorrect)
                    add(stringResource(R.string.menu_tips_and_shortcuts) to onTipsAndShortcuts)
                    add(stringResource(R.string.action_open_settings) to onSettings)
                }
                OutlinedMenuItems(
                    items = moreItems,
                    onDismiss = { moreMenuOpen = false },
                )
            }
        }
    }
}

@Composable
internal fun AgyHeaderChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val quotaState by AntigravityQuotaManager.state.collectAsState()
    if (!quotaState.isCliInstalled) return

    val display = resolveAgyQuotaDisplay(quotaState, palette)
    val shape = RoundedCornerShape(8.dp)
    BoxWithConstraints(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(palette.surfaceElevated, shape)
            .border(1.dp, display.tint.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick)
            .testTag("agy_header_chip"),
        contentAlignment = Alignment.Center,
    ) {
        val iconOnly = maxWidth < 56.dp
        Row(
            modifier = Modifier.padding(
                horizontal = if (iconOnly) 6.dp else 8.dp,
                vertical = 4.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = "Antigravity Quota",
                tint = accent,
                modifier = Modifier.size(13.dp),
            )
            if (!iconOnly) {
                Text(
                    text = display.chipLabel,
                    color = display.tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun ToolbarAction(
    icon: Int,
    description: String,
    tint: Color,
    actionWidth: Dp = 48.dp,
    onClick: () -> Unit,
) {
    val buttonContent: @Composable () -> Unit = {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(width = actionWidth, height = 48.dp),
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = description,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    if (actionWidth < 48.dp) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            buttonContent()
        }
    } else {
        buttonContent()
    }
}

@Composable
internal fun OutlinedMenuItems(
    items: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
    leadingDivider: Boolean = false,
) {
    val palette = LocalWarpPalette.current
    items.forEachIndexed { index, (label, action) ->
        if (leadingDivider || index > 0) {
            MenuItemDivider()
        }
        DropdownMenuItem(
            text = {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
            },
            onClick = {
                onDismiss()
                action()
            },
        )
    }
}
