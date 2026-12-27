package com.betermux.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.WarpRadius

data class FileContextAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val dividerBefore: Boolean = false,
    val isDanger: Boolean = false,
)

/**
 * Unified bottom-anchored action sheet shared by [RightFileDrawer] and
 * `FileManagerActivity`. Rendered as an in-window overlay (matching `WarpModalCard`)
 * so dismissal never ghosts across separate dialog windows, with a pinned Cancel
 * button and explicit [navigationBarsPadding] so destructive actions are never clipped.
 */
@Composable
fun FileActionSheet(
    title: String,
    actions: List<FileContextAction>,
    onAction: (FileContextAction) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
) {
    BackHandler(enabled = true) { onDismiss() }

    val palette = LocalWarpPalette.current
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.85f)
        .coerceIn(260.dp, 640.dp)
    val maxScrollHeight = (maxSheetHeight - 108.dp).coerceAtLeast(140.dp)
    val sheetShape = RoundedCornerShape(
        topStart = WarpRadius.xl,
        topEnd = WarpRadius.xl,
        bottomStart = 0.dp,
        bottomEnd = 0.dp,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Non-overlapping dismiss scrim above the sheet.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .clip(sheetShape)
                .background(palette.surfaceElevated, sheetShape)
                .border(1.dp, palette.borderSubtle, sheetShape)
                .navigationBarsPadding(),
        ) {
            // Drag handle indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(WarpRadius.pill))
                        .background(palette.borderStrong),
                )
            }

            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(color = palette.borderSubtle)

            // Scrollable action rows
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxScrollHeight)
                    .testTag("file_action_sheet_list"),
            ) {
                items(actions, key = { it.id }) { action ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (action.dividerBefore) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                                color = palette.borderSubtle,
                            )
                        }
                        val contentColor = if (action.isDanger) palette.error else palette.textPrimary
                        val iconTint = if (action.isDanger) palette.error else palette.textSecondary
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("file_action_${action.id}")
                                .clickable(role = Role.Button) {
                                    onAction(action)
                                }
                                .padding(horizontal = 20.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = action.label,
                                fontSize = 14.sp,
                                fontWeight = if (action.isDanger) FontWeight.Medium else FontWeight.Normal,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.borderSubtle)

            // Pinned Cancel footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Cancel",
                        color = palette.textSecondary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}
