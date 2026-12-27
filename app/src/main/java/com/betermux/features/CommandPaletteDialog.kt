package com.betermux.features

import android.app.Activity
import android.app.Dialog
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog as ComposeDialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.betermux.compose.BeTermuxComposeTheme
import com.betermux.compose.ComposeDialogHost
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.WarpRadius
import java.util.Locale
import kotlin.math.roundToInt

enum class CommandPaletteCategory(val label: String) {
    WORKSPACE("Workspace"),
    SESSION("Session"),
    QUICK_COMMAND("Command"),
    LOCALHOST("Localhost"),
    TOOL("Tool"),
}

data class CommandPaletteItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val category: CommandPaletteCategory,
    val keywords: String = "",
    val onExecute: () -> Unit,
) {
    companion object {
        /** Java-friendly factory wrapping a [Runnable] execution callback. */
        @JvmStatic
        @JvmOverloads
        fun create(
            id: String,
            title: String,
            category: CommandPaletteCategory,
            onExecute: Runnable,
            subtitle: String = "",
            keywords: String = "",
        ): CommandPaletteItem = CommandPaletteItem(
            id = id,
            title = title,
            subtitle = subtitle,
            category = category,
            keywords = keywords,
            onExecute = { onExecute.run() },
        )
    }
}

private fun isWordBoundary(text: String, index: Int): Boolean =
    index == 0 || !text[index - 1].isLetterOrDigit()

/**
 * Pure-JVM fuzzy matcher returning a higher score for stronger matches, `0` for a blank
 * query, and `null` when [target] does not match [query].
 */
internal fun scoreFuzzyMatch(query: String, target: String): Int? {
    val q = query.trim().lowercase(Locale.ROOT)
    if (q.isEmpty()) return 0
    if (target.isEmpty()) return null

    val t = target.lowercase(Locale.ROOT)

    // Exact match
    if (t == q) {
        return 1200 + q.length * 2
    }

    // Exact prefix match
    if (t.startsWith(q)) {
        val lengthPenalty = minOf(t.length - q.length, 100)
        return 900 + q.length * 2 - lengthPenalty
    }

    // Substring match (word-boundary preferred)
    val subIdx = t.indexOf(q)
    if (subIdx > 0) {
        val boundaryBonus = if (isWordBoundary(t, subIdx)) 120 else 0
        val positionPenalty = minOf(subIdx, 100)
        val lengthPenalty = minOf(t.length - q.length, 100)
        return 600 + boundaryBonus - positionPenalty - lengthPenalty
    }

    // Ordered subsequence match
    var ti = 0
    var prevMatch = -1
    var consecutive = 0
    var score = 100
    for (qi in q.indices) {
        val ch = q[qi]
        var found = -1
        while (ti < t.length) {
            if (t[ti] == ch) {
                found = ti
                ti++
                break
            }
            ti++
        }
        if (found == -1) return null

        score += 6
        if (isWordBoundary(t, found)) {
            score += 18
        }
        if (prevMatch >= 0) {
            val gap = found - prevMatch - 1
            if (gap == 0) {
                consecutive++
                score += 12 + consecutive * 4
            } else {
                consecutive = 0
                score -= minOf(gap, 20)
            }
        }
        prevMatch = found
    }

    return score.coerceIn(1, 399)
}

/**
 * Filters and ranks [items] against [query] across title, subtitle, category label, and
 * keywords. Highest score comes first; ties preserve original input order.
 */
internal fun filterAndRankPaletteItems(
    query: String,
    items: List<CommandPaletteItem>,
): List<CommandPaletteItem> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return items

    val scored = ArrayList<Pair<Int, CommandPaletteItem>>(items.size)
    for (item in items) {
        val titleScore = scoreFuzzyMatch(trimmed, item.title)?.plus(50)
        val subtitleScore = scoreFuzzyMatch(trimmed, item.subtitle)
        val keywordScore = scoreFuzzyMatch(trimmed, item.keywords)
        val categoryScore = scoreFuzzyMatch(trimmed, item.category.label)?.let { (it - 10).coerceAtLeast(1) }

        var best = -1
        if (titleScore != null && titleScore > best) best = titleScore
        if (subtitleScore != null && subtitleScore > best) best = subtitleScore
        if (keywordScore != null && keywordScore > best) best = keywordScore
        if (categoryScore != null && categoryScore > best) best = categoryScore

        if (best >= 0) {
            scored.add(best to item)
        }
    }

    return scored
        .sortedByDescending { it.first }
        .map { it.second }
}

/** Java-callable host for launching the Command Palette as a top-aligned modal dialog. */
object CommandPaletteHost {
    @JvmStatic
    fun show(
        activity: Activity,
        items: List<CommandPaletteItem>,
    ): Dialog? {
        val owner = ComposeDialogHost.findComponentActivity(activity) ?: return null
        if (owner.isFinishing || owner.isDestroyed || owner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
            return null
        }

        val dialog = Dialog(owner)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        val lifecycleObserver = object : DefaultLifecycleObserver {
            override fun onDestroy(lifecycleOwner: LifecycleOwner) {
                if (dialog.isShowing) dialog.dismiss()
            }
        }
        dialog.setOnDismissListener {
            owner.lifecycle.removeObserver(lifecycleObserver)
        }
        owner.lifecycle.addObserver(lifecycleObserver)

        val composeView = ComposeView(owner).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                BeTermuxComposeTheme(owner) {
                    CommandPaletteCard(
                        items = items,
                        onDismiss = dialog::dismiss,
                    )
                }
            }
        }

        dialog.setContentView(composeView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            setDimAmount(0.55f)
            val attrs = attributes
            attrs.y = (28f * owner.resources.displayMetrics.density).roundToInt()
            attributes = attrs
        }
        dialog.show()

        val dm = owner.resources.displayMetrics
        val zoomFactor = BeTermuxSettings.getUiZoomPercent(owner) / 100f
        val maxCardWidthPx = (560f * dm.density * zoomFactor).roundToInt()
        dialog.window?.setLayout(
            minOf((dm.widthPixels * 0.94f).roundToInt(), maxCardWidthPx),
            WindowManager.LayoutParams.WRAP_CONTENT,
        )
        return dialog
    }
}

/**
 * Top-aligned modal Command Palette with fuzzy search, auto-focused input, hardware
 * keyboard navigation (`Enter`, `Escape`, `Up`/`Down`), and category badges.
 */
@Composable
fun CommandPaletteDialog(
    items: List<CommandPaletteItem>,
    onDismiss: () -> Unit,
) {
    ComposeDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 24.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            CommandPaletteCard(
                items = items,
                onDismiss = onDismiss,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CommandPaletteCard(
    items: List<CommandPaletteItem>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalWarpPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(WarpRadius.lg),
        color = palette.surfaceElevated,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, palette.borderStrong),
    ) {
        CommandPaletteContent(
            items = items,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun CommandPaletteContent(
    items: List<CommandPaletteItem>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalWarpPalette.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    var selectedIndex by remember { mutableIntStateOf(0) }

    val filtered = remember(query, items) {
        filterAndRankPaletteItems(query, items)
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(filtered.size, query) {
        selectedIndex = 0
        if (filtered.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    val clampedSelection = if (filtered.isEmpty()) -1 else selectedIndex.coerceIn(0, filtered.lastIndex)

    fun executeItem(item: CommandPaletteItem) {
        onDismiss()
        item.onExecute()
    }

    fun executeSelected() {
        val target = filtered.getOrNull(clampedSelection) ?: return
        executeItem(target)
    }

    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val maxListHeight = (screenHeightDp * 0.56f).dp.coerceIn(180.dp, 440.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Escape -> {
                        onDismiss()
                        true
                    }
                    else -> false
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = "Search commands, sessions, tabs…",
                        color = palette.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { executeSelected() }),
                shape = RoundedCornerShape(WarpRadius.md),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = palette.borderSubtle,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Escape -> {
                                onDismiss()
                                true
                            }
                            Key.Enter, Key.NumPadEnter -> {
                                executeSelected()
                                true
                            }
                            Key.DirectionDown -> {
                                if (filtered.isNotEmpty()) {
                                    selectedIndex = (clampedSelection + 1).coerceAtMost(filtered.lastIndex)
                                }
                                true
                            }
                            Key.DirectionUp -> {
                                if (filtered.isNotEmpty()) {
                                    selectedIndex = (clampedSelection - 1).coerceAtLeast(0)
                                }
                                true
                            }
                            else -> false
                        }
                    },
            )
        }

        LaunchedEffect(clampedSelection) {
            if (clampedSelection in filtered.indices) {
                listState.scrollToItem(clampedSelection)
            }
        }

        HorizontalDivider(thickness = 1.dp, color = palette.borderSubtle)

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No matching commands",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxListHeight),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                itemsIndexed(
                    items = filtered,
                    key = { _, item -> item.id },
                ) { index, item ->
                    val isSelected = index == clampedSelection
                    CommandPaletteRow(
                        item = item,
                        selected = isSelected,
                        onClick = { executeItem(item) },
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = palette.borderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${filtered.size} ${if (filtered.size == 1) "match" else "matches"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
                Text(
                    text = "Enter to run  ·  Esc to close",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                )
            }
        }
    }
}

@Composable
private fun CommandPaletteRow(
    item: CommandPaletteItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalWarpPalette.current
    val rowShape = RoundedCornerShape(WarpRadius.sm)
    val rowBg = if (selected) palette.surfaceInteractive else Color.Transparent
    val rowBorder = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(rowShape)
            .background(rowBg, rowShape)
            .border(1.dp, rowBorder, rowShape)
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        CategoryBadge(category = item.category)
    }
}

@Composable
private fun CategoryBadge(category: CommandPaletteCategory) {
    val palette = LocalWarpPalette.current
    val accent = when (category) {
        CommandPaletteCategory.WORKSPACE -> MaterialTheme.colorScheme.primary
        CommandPaletteCategory.SESSION -> palette.info
        CommandPaletteCategory.QUICK_COMMAND -> palette.success
        CommandPaletteCategory.LOCALHOST -> palette.warning
        CommandPaletteCategory.TOOL -> palette.textSecondary
    }
    val shape = RoundedCornerShape(WarpRadius.sm)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(accent.copy(alpha = 0.14f), shape)
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = category.label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
        )
    }
}
