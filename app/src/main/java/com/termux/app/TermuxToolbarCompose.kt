package com.termux.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betermux.compose.MenuItemDivider
import com.betermux.compose.outlinedMenuCard
import com.betermux.features.AntigravityQuotaManager
import com.betermux.theme.LocalWarpPalette
import com.termux.R
import kotlin.math.roundToInt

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
) {
    val palette = LocalWarpPalette.current
    var filesMenuOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(rightDrawerEnabled) {
        if (rightDrawerEnabled) {
            filesMenuOpen = false
        }
    }

    Row(
        modifier = Modifier
            .then(if (compact) Modifier.wrapContentWidth() else Modifier.fillMaxWidth())
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!compact) {
            ToolbarAction(
                icon = R.drawable.ic_tab_drawer,
                description = stringResource(R.string.toolbar_workspace_drawer),
                tint = palette.textPrimary,
                onClick = onDrawer,
            )
            Spacer(Modifier.weight(1f))
            AgyHeaderChip(onClick = onOpenAntigravityQuota)
        }
        ToolbarAction(
            icon = R.drawable.ic_keyboard,
            description = stringResource(R.string.toolbar_extra_keys),
            tint = palette.textPrimary,
            onClick = onKeys,
        )
        ToolbarAction(
            icon = R.drawable.ic_localhost,
            description = stringResource(R.string.toolbar_localhost),
            tint = palette.textPrimary,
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
                onClick = {
                    if (rightDrawerEnabled) {
                        onToggleRightDrawer()
                    } else {
                        filesMenuOpen = !filesMenuOpen
                    }
                },
            )
            DropdownMenu(
                expanded = filesMenuOpen && !rightDrawerEnabled,
                onDismissRequest = { filesMenuOpen = false },
                modifier = Modifier.outlinedMenuCard(),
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
                onClick = { moreMenuOpen = !moreMenuOpen },
            )
            DropdownMenu(
                expanded = moreMenuOpen,
                onDismissRequest = { moreMenuOpen = false },
                modifier = Modifier.outlinedMenuCard(),
            ) {
                OutlinedMenuItems(
                    items = listOf(
                        stringResource(R.string.menu_quick_commands) to onQuickCommands,
                        stringResource(R.string.menu_package_manager) to onPackageManager,
                        stringResource(R.string.menu_clear_terminal) to onClearTerminal,
                        stringResource(R.string.menu_speech_to_text) to onSpeechToText,
                        stringResource(R.string.menu_toggle_autocorrect) to onToggleAutocorrect,
                        stringResource(R.string.menu_tips_and_shortcuts) to onTipsAndShortcuts,
                        stringResource(R.string.action_open_settings) to onSettings,
                    ),
                    onDismiss = { moreMenuOpen = false },
                )
            }
        }
    }
}

@Composable
private fun AgyHeaderChip(onClick: () -> Unit) {
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val quotaState by AntigravityQuotaManager.state.collectAsState()
    if (!quotaState.isCliInstalled) return

    val budget = quotaState.budget
    val (label, tint) = when {
        !quotaState.isLoggedIn -> "AGY Login" to palette.warning
        budget == null -> "AGY" to palette.textSecondary
        budget.isDailyLimitReached -> "AGY Limit (${budget.targetDays}d)" to palette.error
        else -> {
            val leftPct = (budget.remainingTodayFraction * 100.0).roundToInt()
            val dailyPct = (budget.dailyBudgetFraction * 100.0).roundToInt()
            "AGY $leftPct%/$dailyPct% (${budget.targetDays}d)" to palette.success
        }
    }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .padding(end = 4.dp)
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(palette.surfaceElevated, shape)
            .border(1.dp, tint.copy(alpha = 0.55f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("agy_header_chip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = "Antigravity Quota",
            tint = accent,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun ToolbarAction(icon: Int, description: String, tint: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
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
