package com.betermux.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betermux.compose.MenuItemDivider
import com.betermux.compose.outlinedMenuCard
import com.betermux.features.GitStatusManager
import com.betermux.features.GitStatusSummary
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.rememberReduceMotion
import com.termux.shared.termux.TermuxConstants
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val StringSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() }
)

data class DrawerSessionItem(
    val handle: String,
    val title: String,
    val lastCommandSummary: String?,
    val isActive: Boolean,
    val isRunning: Boolean
)

data class WorkspaceDrawerItem(
    val id: String,
    val name: String,
    val rootPath: String,
    val sessionCount: Int,
    val sleepState: WorkspaceSleepState,
    val isActive: Boolean,
    val isDefault: Boolean,
    val progress: ProjectProgress = ProjectProgress.NONE,
    val isFavorite: Boolean = false
)

/**
 * Collapsible left-edge vertical navigation drawer presenting project workspaces
 * (with sleep/wake status and overflow actions), active terminal sessions,
 * quick-jump sessions from other workspaces, and overlay tools.
 */
@Composable
fun CollapsibleTabDrawer(
    visible: Boolean,
    sessions: List<DrawerSessionItem>,
    onDismiss: () -> Unit,
    onSelectSession: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onOpenDevBrowser: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenLocalhost: () -> Unit,
    onOpenQuickCommands: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAntigravityQuota: () -> Unit = {},
    modifier: Modifier = Modifier,
    workspaces: List<WorkspaceDrawerItem> = emptyList(),
    hibernationEnabled: Boolean = false,
    allWorkspaceSessions: Map<String, List<DrawerSessionItem>> = emptyMap(),
    onSelectWorkspace: (String) -> Unit = {},
    onAddWorkspace: (String, String) -> Unit = { _, _ -> },
    onToggleSleepWorkspace: (String) -> Unit = {},
    onKillWorkspaceSessions: (String) -> Unit = {},
    onRemoveWorkspace: (String, Boolean) -> Unit = { _, _ -> },
    onRenameWorkspace: (String, String) -> Unit = { _, _ -> },
    onSetWorkspaceProgress: (String, ProjectProgress) -> Unit = { _, _ -> },
    onToggleWorkspaceFavorite: (String) -> Unit = {}
) {
    BackHandler(enabled = visible) {
        onDismiss()
    }

    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val reduceMotion = rememberReduceMotion()
    // Dock as a side panel at medium+ window width (>=600dp); modal scrim overlay in compact.
    val docked = LocalConfiguration.current.screenWidthDp >= 600

    var showAddWorkspaceDialog by rememberSaveable { mutableStateOf(false) }
    var addWorkspaceName by rememberSaveable { mutableStateOf("") }
    var addWorkspacePath by rememberSaveable { mutableStateOf("") }
    var showFolderPicker by rememberSaveable { mutableStateOf(false) }
    var folderPickerInitialPath by rememberSaveable { mutableStateOf(TermuxConstants.TERMUX_HOME_DIR_PATH) }
    var workspacePendingRemoveId by rememberSaveable { mutableStateOf<String?>(null) }
    var workspacePendingRenameId by rememberSaveable { mutableStateOf<String?>(null) }
    var collapsedSections by rememberSaveable(stateSaver = StringSetSaver) {
        mutableStateOf(emptySet())
    }

    fun toggleSection(key: String) {
        collapsedSections = if (key in collapsedSections) {
            collapsedSections - key
        } else {
            collapsedSections + key
        }
    }

    val activeWorkspace = workspaces.firstOrNull { it.isActive }
    val activeRoot = activeWorkspace?.rootPath.orEmpty()
    var gitStatus by remember(activeRoot) { mutableStateOf<GitStatusSummary?>(null) }
    LaunchedEffect(activeRoot, visible) {
        if (visible && activeRoot.isNotBlank()) {
            gitStatus = GitStatusManager.getStatus(activeRoot)
        }
    }
    val scopedSessions = remember(workspaces, sessions, allWorkspaceSessions) {
        if (activeWorkspace != null && allWorkspaceSessions.containsKey(activeWorkspace.id)) {
            allWorkspaceSessions[activeWorkspace.id].orEmpty()
        } else {
            sessions
        }
    }
    val otherWorkspaceSessions = remember(workspaces, allWorkspaceSessions) {
        workspaces.filter { !it.isActive }.mapNotNull { ws ->
            val list = allWorkspaceSessions[ws.id].orEmpty()
            if (list.isEmpty()) null else ws to list
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (docked) {
                        // Docked: taps outside the panel fall through to the terminal.
                        Modifier
                    } else {
                        Modifier
                            .background(palette.background.copy(alpha = 0.62f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                    }
                )
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .animateEnterExit(
                        enter = if (reduceMotion) EnterTransition.None else slideInHorizontally { -it },
                        exit = if (reduceMotion) ExitTransition.None else slideOutHorizontally { -it }
                    )
                    .widthIn(min = 250.dp, max = 316.dp)
                    .fillMaxHeight()
                    .background(palette.surface)
                    .border(BorderStroke(1.dp, palette.borderSubtle))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("collapsible_tab_drawer")
            ) {
                // Header: Title (+ Git status pill) + New Session + Collapse
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = activeWorkspace?.name ?: "Workspace",
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        gitStatus?.let { status ->
                            GitStatusPill(
                                status = status,
                                modifier = Modifier.testTag("drawer_git_status_pill")
                            )
                        }
                    }
                    IconButton(
                        onClick = { onNewSession(); onDismiss() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("drawer_new_session")
                            .semantics { contentDescription = "Create new terminal session" }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("drawer_close_button")
                            .semantics { contentDescription = "Collapse workspace drawer" }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = palette.borderSubtle)

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("drawer_lazy_list"),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (workspaces.isNotEmpty()) {
                        val workspacesCollapsed = "workspaces" in collapsedSections
                        item(key = "sec_workspaces") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { toggleSection("workspaces") }
                                        .padding(vertical = 4.dp)
                                        .testTag("drawer_section_workspaces")
                                        .semantics {
                                            contentDescription = if (workspacesCollapsed) {
                                                "Expand workspaces section"
                                            } else {
                                                "Collapse workspaces section"
                                            }
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = if (workspacesCollapsed) {
                                            Icons.Default.ExpandMore
                                        } else {
                                            Icons.Default.ExpandLess
                                        },
                                        contentDescription = null,
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "WORKSPACES (${workspaces.size})",
                                        color = palette.textMuted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val addShape = RoundedCornerShape(6.dp)
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(addShape)
                                        .background(palette.surfaceElevated, addShape)
                                        .border(1.dp, palette.borderSubtle, addShape)
                                        .clickable {
                                            addWorkspaceName = ""
                                            addWorkspacePath = ""
                                            showFolderPicker = false
                                            showAddWorkspaceDialog = true
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .testTag("drawer_add_workspace")
                                        .semantics { contentDescription = "Add project workspace" },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Add Project",
                                        color = palette.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        if (!workspacesCollapsed) {
                            val homeWs = workspaces.firstOrNull { it.isDefault }
                            val projectWorkspaces = workspaces.filter { !it.isDefault }
                            if (homeWs != null) {
                                item(key = "ws_${homeWs.id}") {
                                    WorkspaceRow(
                                        item = homeWs,
                                        hibernationEnabled = hibernationEnabled,
                                        onSelect = {
                                            onSelectWorkspace(homeWs.id)
                                            onDismiss()
                                        },
                                        onToggleSleep = { onToggleSleepWorkspace(homeWs.id) },
                                        onKillSessions = { onKillWorkspaceSessions(homeWs.id) },
                                        onRequestRename = { workspacePendingRenameId = homeWs.id },
                                        onRequestRemove = { workspacePendingRemoveId = homeWs.id },
                                        onSetProgress = { p -> onSetWorkspaceProgress(homeWs.id, p) },
                                        onToggleFavorite = { onToggleWorkspaceFavorite(homeWs.id) }
                                    )
                                }
                                if (projectWorkspaces.isNotEmpty()) {
                                    item(key = "ws_home_divider") {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 4.dp),
                                            thickness = 1.dp,
                                            color = palette.borderSubtle
                                        )
                                    }
                                }
                            }

                            val favorites = projectWorkspaces.filter { it.isFavorite }
                            val nonFavorites = projectWorkspaces.filter { !it.isFavorite }
                            val progressSections = buildList {
                                if (favorites.isNotEmpty()) add("FAVORITES" to favorites)
                                ProjectProgress.entries.forEach { prog ->
                                    val matching = nonFavorites.filter { it.progress == prog }
                                    if (matching.isNotEmpty()) {
                                        val header = when (prog) {
                                            ProjectProgress.IN_PROGRESS -> "WORK IN PROGRESS"
                                            ProjectProgress.PAUSED -> "STOPPED TEMPORARILY"
                                            ProjectProgress.COMPLETED -> "COMPLETED"
                                            ProjectProgress.NONE -> "PROJECTS"
                                        }
                                        add(header to matching)
                                    }
                                }
                            }

                            progressSections.forEach { (sectionTitle, sectionItems) ->
                                val sectionKey = "ws_sec_$sectionTitle"
                                val subCollapsed = sectionKey in collapsedSections
                                item(key = sectionKey) {
                                    DrawerCollapsibleHeader(
                                        title = sectionTitle,
                                        collapsed = subCollapsed,
                                        onClick = { toggleSection(sectionKey) },
                                        fontSize = 10.sp
                                    )
                                }
                                if (!subCollapsed) {
                                    items(sectionItems, key = { ws -> "ws_${ws.id}" }) { ws ->
                                        WorkspaceRow(
                                            item = ws,
                                            hibernationEnabled = hibernationEnabled,
                                            onSelect = {
                                                onSelectWorkspace(ws.id)
                                                onDismiss()
                                            },
                                            onToggleSleep = { onToggleSleepWorkspace(ws.id) },
                                            onKillSessions = { onKillWorkspaceSessions(ws.id) },
                                            onRequestRename = { workspacePendingRenameId = ws.id },
                                            onRequestRemove = { workspacePendingRemoveId = ws.id },
                                            onSetProgress = { p -> onSetWorkspaceProgress(ws.id, p) },
                                            onToggleFavorite = { onToggleWorkspaceFavorite(ws.id) }
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "sec_workspaces_spacer") {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }

                    val sessionsCollapsed = "sessions" in collapsedSections
                    item(key = "sec_sessions") {
                        DrawerCollapsibleHeader(
                            title = "TERMINAL SESSIONS (${scopedSessions.size})",
                            collapsed = sessionsCollapsed,
                            onClick = { toggleSection("sessions") },
                            testTag = "drawer_section_sessions"
                        )
                    }

                    if (!sessionsCollapsed) {
                        itemsIndexed(scopedSessions, key = { _, item -> "sess_${item.handle}" }) { index, item ->
                            DrawerSessionCard(
                                index = index,
                                item = item,
                                onSelect = { onSelectSession(item.handle); onDismiss() },
                                onClose = { onCloseSession(item.handle) }
                            )
                        }
                    }

                    if (otherWorkspaceSessions.isNotEmpty()) {
                        val otherCollapsed = "other_workspaces" in collapsedSections
                        item(key = "sec_other_workspaces") {
                            Spacer(modifier = Modifier.height(6.dp))
                            DrawerCollapsibleHeader(
                                title = "OTHER WORKSPACES",
                                collapsed = otherCollapsed,
                                onClick = { toggleSection("other_workspaces") },
                                testTag = "drawer_section_other_workspaces"
                            )
                        }

                        if (!otherCollapsed) {
                            otherWorkspaceSessions.forEach { (ws, wsSessions) ->
                                item(key = "other_hdr_${ws.id}") {
                                    Text(
                                        text = "${ws.name} · ${wsSessions.size}",
                                        color = palette.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                                itemsIndexed(
                                    wsSessions,
                                    key = { _, item -> "other_${ws.id}_${item.handle}" }
                                ) { index, item ->
                                    DrawerSessionCard(
                                        index = index,
                                        item = item,
                                        onSelect = { onSelectSession(item.handle); onDismiss() },
                                        onClose = { onCloseSession(item.handle) }
                                    )
                                }
                            }
                        }
                    }

                    val toolsCollapsed = "tools" in collapsedSections
                    item(key = "sec_tools") {
                        Spacer(modifier = Modifier.height(8.dp))
                        DrawerCollapsibleHeader(
                            title = "TABS & TOOLS",
                            collapsed = toolsCollapsed,
                            onClick = { toggleSection("tools") },
                            testTag = "drawer_section_tools"
                        )
                    }

                    if (!toolsCollapsed) {
                        item(key = "tool_browser") {
                            DrawerToolRow(
                                icon = Icons.Default.Language,
                                label = "Dev Browser",
                                onClick = { onOpenDevBrowser(); onDismiss() }
                            )
                        }
                        item(key = "tool_files") {
                            DrawerToolRow(
                                icon = Icons.Default.FolderOpen,
                                label = "File Manager",
                                onClick = { onOpenFileManager(); onDismiss() }
                            )
                        }
                        item(key = "tool_localhost") {
                            DrawerToolRow(
                                icon = Icons.Default.Dns,
                                label = "Localhost Servers",
                                onClick = { onOpenLocalhost(); onDismiss() }
                            )
                        }
                        item(key = "tool_quick") {
                            DrawerToolRow(
                                icon = Icons.Default.Bolt,
                                label = "Quick Commands",
                                onClick = { onDismiss(); onOpenQuickCommands() }
                            )
                        }
                        item(key = "tool_agy_quota") {
                            DrawerToolRow(
                                icon = Icons.Default.AutoAwesome,
                                label = "Antigravity Quota",
                                onClick = { onDismiss(); onOpenAntigravityQuota() }
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = palette.borderSubtle)

                // Footer: Settings
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DrawerToolRow(
                        icon = Icons.Default.Settings,
                        label = "Settings",
                        onClick = { onDismiss(); onOpenSettings() }
                    )
                }
            }
        }
    }

    if (showAddWorkspaceDialog && !showFolderPicker) {
        AddProjectWorkspaceDialog(
            name = addWorkspaceName,
            onNameChange = { addWorkspaceName = it },
            rootPath = addWorkspacePath,
            onRootPathChange = { addWorkspacePath = it },
            onOpenFolderPicker = {
                folderPickerInitialPath = addWorkspacePath
                showFolderPicker = true
            },
            onDismiss = {
                showAddWorkspaceDialog = false
                showFolderPicker = false
            },
            onConfirm = { name, rootPath ->
                showAddWorkspaceDialog = false
                showFolderPicker = false
                onAddWorkspace(name, rootPath)
            }
        )
    }

    if (showFolderPicker) {
        FolderPickerDialog(
            initialPath = folderPickerInitialPath,
            onDismiss = { showFolderPicker = false },
            onSelect = { selected ->
                addWorkspacePath = selected.absolutePath
                if (addWorkspaceName.isBlank()) {
                    addWorkspaceName = selected.name
                }
                showFolderPicker = false
            }
        )
    }

    val renameTarget = workspacePendingRenameId?.let { id -> workspaces.firstOrNull { it.id == id } }
    if (renameTarget != null) {
        RenameWorkspaceDialog(
            workspace = renameTarget,
            onDismiss = { workspacePendingRenameId = null },
            onConfirm = { newName ->
                workspacePendingRenameId = null
                onRenameWorkspace(renameTarget.id, newName)
            }
        )
    }

    val removeTarget = workspacePendingRemoveId?.let { id -> workspaces.firstOrNull { it.id == id } }
    if (removeTarget != null) {
        RemoveWorkspaceDialog(
            workspace = removeTarget,
            onDismiss = { workspacePendingRemoveId = null },
            onConfirm = { terminateSessions ->
                workspacePendingRemoveId = null
                onRemoveWorkspace(removeTarget.id, terminateSessions)
            }
        )
    }
}

@Composable
internal fun GitStatusPill(
    status: GitStatusSummary,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalWarpPalette.current
    val shape = RoundedCornerShape(6.dp)
    val branchLabel = if (status.isDetachedHead) "@${status.branch}" else status.branch
    val statusColor = if (status.isClean) palette.success else palette.warning
    val borderColor = if (status.isClean) palette.borderSubtle else palette.warning.copy(alpha = 0.45f)
    val unstagedAndUntracked = status.modifiedCount + status.untrackedCount
    val dirtyBadge = buildString {
        if (status.stagedCount > 0) append("+${status.stagedCount}")
        if (unstagedAndUntracked > 0) {
            if (isNotEmpty()) append(" ")
            append("•$unstagedAndUntracked")
        }
    }
    val summaryDescription = if (status.isClean) {
        "Git branch $branchLabel, clean"
    } else {
        "Git branch $branchLabel, ${status.totalDirtyCount} changes"
    }

    Row(
        modifier = modifier
            .clip(shape)
            .background(palette.surfaceElevated, shape)
            .border(1.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 7.dp, vertical = 3.dp)
            .semantics { contentDescription = summaryDescription },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Default.AccountTree,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = branchLabel,
            color = palette.textPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (status.isClean) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(palette.success)
            )
        } else {
            Text(
                text = dirtyBadge,
                color = palette.warning,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DrawerCollapsibleHeader(
    title: String,
    collapsed: Boolean,
    onClick: () -> Unit,
    fontSize: androidx.compose.ui.unit.TextUnit = 10.5.sp,
    testTag: String? = null
) {
    val palette = LocalWarpPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics {
                contentDescription = if (collapsed) "Expand $title" else "Collapse $title"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = if (collapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
            contentDescription = null,
            tint = palette.textMuted,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = title,
            color = palette.textMuted,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceRow(
    item: WorkspaceDrawerItem,
    hibernationEnabled: Boolean,
    onSelect: () -> Unit,
    onToggleSleep: () -> Unit,
    onKillSessions: () -> Unit,
    onRequestRename: () -> Unit,
    onRequestRemove: () -> Unit,
    onSetProgress: (ProjectProgress) -> Unit = {},
    onToggleFavorite: () -> Unit = {}
) {
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(8.dp)
    val border = if (item.isActive) accent else palette.borderSubtle
    var menuExpanded by remember { mutableStateOf(false) }

    val effectiveSleepState = if (hibernationEnabled) item.sleepState else WorkspaceSleepState.AWAKE
    val sleepBadgeText: String?
    val sleepBadgeColor: Color
    when (effectiveSleepState) {
        WorkspaceSleepState.SLEEPING -> {
            sleepBadgeText = "zzz"
            sleepBadgeColor = palette.textSecondary
        }
        WorkspaceSleepState.SUSPENDING -> {
            sleepBadgeText = "Suspending…"
            sleepBadgeColor = palette.warning
        }
        WorkspaceSleepState.RESUMING -> {
            sleepBadgeText = "Waking…"
            sleepBadgeColor = palette.info
        }
        WorkspaceSleepState.ERROR -> {
            sleepBadgeText = "Error"
            sleepBadgeColor = palette.error
        }
        WorkspaceSleepState.AWAKE -> {
            sleepBadgeText = null
            sleepBadgeColor = palette.textMuted
        }
    }

    val showOverflowMenu = hibernationEnabled || !item.isDefault || item.sessionCount > 0
    val stateLabel = sleepBadgeText ?: "Awake"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (item.isActive) palette.surfaceElevated else palette.surface, shape)
            .border(1.dp, border, shape)
            .combinedClickable(
                onClick = onSelect,
                onLongClick = { if (showOverflowMenu) menuExpanded = true }
            )
            .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)
            .testTag("workspace_row_${item.id}")
            .semantics {
                contentDescription = "Workspace ${item.name}, ${item.sessionCount} sessions, $stateLabel"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Folder,
            contentDescription = null,
            tint = if (item.isActive) accent else palette.textMuted,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.name,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (item.isActive) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.isFavorite) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Favorite",
                        tint = palette.warning,
                        modifier = Modifier
                            .size(13.dp)
                            .testTag("workspace_favorite_${item.id}")
                    )
                }
                val progressColor = when (item.progress) {
                    ProjectProgress.COMPLETED -> palette.success
                    ProjectProgress.IN_PROGRESS -> palette.warning
                    ProjectProgress.PAUSED -> palette.error
                    ProjectProgress.NONE -> null
                }
                if (progressColor != null) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(progressColor)
                            .testTag("workspace_progress_${item.id}")
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.surfaceInteractive)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = item.sessionCount.toString(),
                        color = palette.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (sleepBadgeText != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(sleepBadgeColor.copy(alpha = 0.14f))
                            .border(1.dp, sleepBadgeColor.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                            .testTag("workspace_sleep_badge_${item.id}")
                    ) {
                        Text(
                            text = sleepBadgeText,
                            color = sleepBadgeColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                text = item.rootPath,
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hibernationEnabled && item.sleepState == WorkspaceSleepState.SLEEPING) {
                Text(
                    text = "Remote SSH sessions may drop during long sleep",
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showOverflowMenu) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("workspace_overflow_${item.id}")
                        .semantics { contentDescription = "Workspace actions for ${item.name}" }
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier.outlinedMenuCard()
                ) {
                    if (hibernationEnabled) {
                        val shouldShowWake =
                            item.sleepState == WorkspaceSleepState.SLEEPING ||
                                item.sleepState == WorkspaceSleepState.SUSPENDING ||
                                item.sleepState == WorkspaceSleepState.ERROR
                        DropdownMenuItem(
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(if (shouldShowWake) "Wake" else "Sleep")
                                    if (!shouldShowWake) {
                                        Text(
                                            text = "Remote SSH sessions may drop during long sleep",
                                            color = palette.textMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleSleep()
                            }
                        )
                    }
                    if (item.sessionCount > 0) {
                        if (hibernationEnabled) {
                            MenuItemDivider()
                        }
                        DropdownMenuItem(
                            text = { Text("Kill All Terminals (${item.sessionCount})", color = palette.error) },
                            onClick = {
                                menuExpanded = false
                                onKillSessions()
                            }
                        )
                    }
                    if (hibernationEnabled || item.sessionCount > 0) {
                        MenuItemDivider()
                    }
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            menuExpanded = false
                            onRequestRename()
                        }
                    )
                    if (!item.isDefault) {
                        MenuItemDivider()
                        DropdownMenuItem(
                            text = { Text(if (item.isFavorite) "Unfavorite" else "Favorite") },
                            onClick = {
                                menuExpanded = false
                                onToggleFavorite()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Progress: Work in Progress", color = palette.warning) },
                            onClick = {
                                menuExpanded = false
                                onSetProgress(ProjectProgress.IN_PROGRESS)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Progress: Stopped Temporarily", color = palette.error) },
                            onClick = {
                                menuExpanded = false
                                onSetProgress(ProjectProgress.PAUSED)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Progress: Completed", color = palette.success) },
                            onClick = {
                                menuExpanded = false
                                onSetProgress(ProjectProgress.COMPLETED)
                            }
                        )
                        if (item.progress != ProjectProgress.NONE) {
                            DropdownMenuItem(
                                text = { Text("Clear Progress") },
                                onClick = {
                                    menuExpanded = false
                                    onSetProgress(ProjectProgress.NONE)
                                }
                            )
                        }
                        MenuItemDivider()
                        DropdownMenuItem(
                            text = { Text("Remove", color = palette.error) },
                            onClick = {
                                menuExpanded = false
                                onRequestRemove()
                            }
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.width(8.dp))
        }
    }
}

@Composable
private fun WarpModalCard(
    title: String,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    BackHandler(enabled = true) {
        onDismiss()
    }
    val palette = LocalWarpPalette.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = 380.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surfaceElevated, shape)
                .border(1.dp, palette.borderStrong, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            content()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                dismissButton()
                Spacer(modifier = Modifier.width(8.dp))
                confirmButton()
            }
        }
    }
}

@Composable
private fun WarpLabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    isError: Boolean = false,
    monospace: Boolean = false
) {
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surface, shape)
                .border(1.dp, if (isError) palette.error else palette.borderStrong, shape)
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.textMuted,
                    fontSize = 13.sp,
                    fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                cursorBrush = SolidColor(accent),
                textStyle = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag)
                    .semantics { contentDescription = label }
            )
        }
    }
}

@Composable
private fun AddProjectWorkspaceDialog(
    name: String,
    onNameChange: (String) -> Unit,
    rootPath: String,
    onRootPathChange: (String) -> Unit,
    onOpenFolderPicker: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (name: String, rootPath: String) -> Unit
) {
    val palette = LocalWarpPalette.current
    val scope = rememberCoroutineScope()
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    var missingFolderPath by rememberSaveable { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    val trimmedCurrentPath = rootPath.trim()
    val needsFolderCreation = missingFolderPath != null && missingFolderPath == trimmedCurrentPath

    WarpModalCard(
        title = "Add Project Workspace",
        onDismiss = onDismiss,
        confirmButton = {
            if (needsFolderCreation) {
                TextButton(
                    enabled = !isWorking,
                    onClick = {
                        val pathToCreate = trimmedCurrentPath
                        isWorking = true
                        validationError = null
                        scope.launch {
                            val created = withContext(Dispatchers.IO) {
                                try {
                                    val dir = File(pathToCreate)
                                    val ok = dir.isDirectory || dir.mkdirs()
                                    if (ok && dir.isDirectory) {
                                        Result.success(Unit)
                                    } else {
                                        Result.failure(IllegalStateException("Could not create folder"))
                                    }
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }
                            isWorking = false
                            created.onSuccess {
                                missingFolderPath = null
                                onConfirm(name.trim(), pathToCreate)
                            }.onFailure { err ->
                                missingFolderPath = null
                                validationError = err.message ?: "Could not create folder at $pathToCreate"
                            }
                        }
                    },
                    modifier = Modifier
                        .testTag("add_workspace_create_folder")
                        .semantics { contentDescription = "Create folder and add workspace" }
                ) {
                    Text(if (isWorking) "Creating…" else "Create Folder")
                }
            } else {
                TextButton(
                    enabled = !isWorking,
                    onClick = {
                        val trimmedPath = rootPath.trim()
                        if (trimmedPath.isEmpty()) {
                            validationError = "Project directory path is required"
                            missingFolderPath = null
                            return@TextButton
                        }
                        if (!File(trimmedPath).isAbsolute) {
                            validationError = "Enter an absolute directory path"
                            missingFolderPath = null
                            return@TextButton
                        }
                        isWorking = true
                        validationError = null
                        scope.launch {
                            val check = withContext(Dispatchers.IO) {
                                try {
                                    val dir = File(trimmedPath)
                                    when {
                                        dir.exists() && dir.isDirectory -> "ok"
                                        dir.exists() -> "not_dir"
                                        else -> "missing"
                                    }
                                } catch (e: Exception) {
                                    "error:${e.message ?: "Unable to access path"}"
                                }
                            }
                            isWorking = false
                            when {
                                check == "ok" -> {
                                    missingFolderPath = null
                                    onConfirm(name.trim(), trimmedPath)
                                }
                                check == "not_dir" -> {
                                    missingFolderPath = null
                                    validationError = "Path is a file, not a directory"
                                }
                                check == "missing" -> {
                                    missingFolderPath = trimmedPath
                                    validationError = null
                                }
                                else -> {
                                    missingFolderPath = null
                                    validationError = check.removePrefix("error:")
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .testTag("add_workspace_confirm")
                        .semantics { contentDescription = "Create workspace" }
                ) {
                    Text(if (isWorking) "Checking…" else "Create")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isWorking,
                onClick = onDismiss,
                modifier = Modifier
                    .testTag("add_workspace_cancel")
                    .semantics { contentDescription = "Cancel add workspace" }
            ) {
                Text("Cancel")
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WarpLabeledTextField(
                label = "Workspace name",
                value = name,
                onValueChange = onNameChange,
                placeholder = "e.g. API Server",
                testTag = "add_workspace_name_input"
            )
            WarpLabeledTextField(
                label = "Project directory path",
                value = rootPath,
                onValueChange = {
                    onRootPathChange(it)
                    if (validationError != null) validationError = null
                    if (missingFolderPath != null) missingFolderPath = null
                },
                placeholder = "/data/data/com.termux/files/home/project",
                testTag = "add_workspace_path_input",
                isError = validationError != null,
                monospace = true
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                TextButton(
                    enabled = !isWorking,
                    onClick = {
                        validationError = null
                        missingFolderPath = null
                        onOpenFolderPicker()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("add_workspace_pick_folder")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Select Folder", fontSize = 12.sp)
                }
            }
            if (needsFolderCreation) {
                Text(
                    text = "Folder does not exist yet. Tap \"Create Folder\" to create it and add this workspace.",
                    color = palette.warning,
                    fontSize = 12.sp
                )
            }
            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    color = palette.error,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun RenameWorkspaceDialog(
    workspace: WorkspaceDrawerItem,
    onDismiss: () -> Unit,
    onConfirm: (newName: String) -> Unit
) {
    val palette = LocalWarpPalette.current
    var name by rememberSaveable(workspace.id) { mutableStateOf(workspace.name) }
    var validationError by rememberSaveable(workspace.id) { mutableStateOf<String?>(null) }

    WarpModalCard(
        title = "Rename Workspace",
        onDismiss = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        validationError = "Workspace name cannot be blank"
                    } else {
                        onConfirm(trimmed)
                    }
                },
                modifier = Modifier
                    .testTag("rename_workspace_confirm")
                    .semantics { contentDescription = "Save workspace name" }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .testTag("rename_workspace_cancel")
                    .semantics { contentDescription = "Cancel rename workspace" }
            ) {
                Text("Cancel")
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WarpLabeledTextField(
                label = "Workspace name",
                value = name,
                onValueChange = {
                    name = it
                    if (validationError != null) validationError = null
                },
                placeholder = workspace.name,
                testTag = "rename_workspace_name_input",
                isError = validationError != null
            )
            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    color = palette.error,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun RemoveWorkspaceDialog(
    workspace: WorkspaceDrawerItem,
    onDismiss: () -> Unit,
    onConfirm: (terminateSessions: Boolean) -> Unit
) {
    val palette = LocalWarpPalette.current
    var terminateSessions by rememberSaveable(workspace.id) { mutableStateOf(false) }

    WarpModalCard(
        title = "Remove Workspace",
        onDismiss = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onConfirm(terminateSessions) },
                modifier = Modifier
                    .testTag("remove_workspace_confirm")
                    .semantics { contentDescription = "Confirm remove workspace" }
            ) {
                Text("Remove", color = palette.error)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .testTag("remove_workspace_cancel")
                    .semantics { contentDescription = "Cancel remove workspace" }
            ) {
                Text("Cancel")
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Remove \"${workspace.name}\"? Existing terminal sessions will move to $DEFAULT_WORKSPACE_NAME. Your project directory on disk (${workspace.rootPath}) will never be deleted.",
                fontSize = 13.sp,
                color = palette.textSecondary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { terminateSessions = !terminateSessions }
            ) {
                Checkbox(
                    checked = terminateSessions,
                    onCheckedChange = { terminateSessions = it },
                    modifier = Modifier
                        .testTag("remove_workspace_terminate_checkbox")
                        .semantics { contentDescription = "Terminate running sessions instead" }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Terminate running sessions instead",
                    fontSize = 13.sp,
                    color = palette.textPrimary
                )
            }
        }
    }
}

@Composable
private fun DrawerSessionCard(
    index: Int,
    item: DrawerSessionItem,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(8.dp)
    val border = if (item.isActive) accent else palette.borderSubtle

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (item.isActive) palette.surfaceElevated else palette.surface, shape)
            .border(1.dp, border, shape)
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp)
            .testTag("drawer_session_${item.handle}")
            .semantics {
                contentDescription = "Session ${index + 1}: ${item.title}, last command ${item.lastCommandSummary ?: "none"}"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Terminal,
            contentDescription = null,
            tint = if (item.isActive) accent else palette.textMuted,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title.ifBlank { "Session ${index + 1}" },
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (item.isActive) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.isRunning) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.success)
                    )
                }
            }
            Text(
                text = item.lastCommandSummary?.takeIf { it.isNotBlank() } ?: "Idle shell",
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(48.dp)
                .testTag("drawer_close_session_${item.handle}")
                .semantics { contentDescription = "Close session ${item.title}" }
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun DrawerToolRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalWarpPalette.current
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surfaceElevated, shape)
            .border(1.dp, palette.borderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
        Text(text = label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun FolderPickerDialog(
    initialPath: String,
    onDismiss: () -> Unit,
    onSelect: (File) -> Unit
) {
    val palette = LocalWarpPalette.current
    var currentDirPath by rememberSaveable(initialPath) { mutableStateOf("") }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var subdirs by remember { mutableStateOf<List<File>>(emptyList()) }
    var parentDir by remember { mutableStateOf<File?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loadedPath by remember { mutableStateOf("") }
    var loadedHidden by remember { mutableStateOf(false) }

    LaunchedEffect(initialPath, currentDirPath, showHidden) {
        if (currentDirPath.isNotEmpty() && currentDirPath == loadedPath && showHidden == loadedHidden) {
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        val outcome = withContext(Dispatchers.IO) {
            val dir = if (currentDirPath.isNotEmpty()) {
                File(currentDirPath)
            } else {
                val candidate = initialPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
                val projectsDir = File(TermuxConstants.TERMUX_HOME_DIR_PATH, "projects")
                when {
                    candidate != null && candidate.isDirectory -> candidate
                    projectsDir.isDirectory -> projectsDir
                    else -> File(TermuxConstants.TERMUX_HOME_DIR_PATH)
                }
            }
            val parent = dir.parentFile?.takeIf { it.exists() && it.canRead() }
            val result = try {
                when {
                    !dir.exists() -> Result.failure(IllegalStateException("Folder does not exist"))
                    !dir.isDirectory -> Result.failure(IllegalStateException("Path is not a directory"))
                    !dir.canRead() -> Result.failure(IllegalStateException("Folder is not readable (permission denied)"))
                    else -> {
                        val listed = dir.listFiles()
                        if (listed == null) {
                            Result.failure(IllegalStateException("Unable to list folder contents"))
                        } else {
                            val filtered = listed
                                .filter { it.isDirectory && (showHidden || !it.name.startsWith(".")) }
                                .sortedBy { it.name.lowercase() }
                            Result.success(filtered)
                        }
                    }
                }
            } catch (e: SecurityException) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(e)
            }
            Triple(dir.absolutePath, parent, result)
        }
        val (resolvedPath, resolvedParent, result) = outcome
        loadedPath = resolvedPath
        loadedHidden = showHidden
        if (currentDirPath != resolvedPath) {
            currentDirPath = resolvedPath
        }
        parentDir = resolvedParent
        result.onSuccess {
            subdirs = it
            loadError = null
        }.onFailure { err ->
            subdirs = emptyList()
            loadError = err.message ?: "Unable to read folder"
        }
        isLoading = false
    }

    val activePath = currentDirPath.ifEmpty { loadedPath }

    WarpModalCard(
        title = "Select Project Folder",
        onDismiss = onDismiss,
        confirmButton = {
            TextButton(
                enabled = !isLoading && loadError == null && activePath.isNotEmpty(),
                onClick = { onSelect(File(activePath)) },
                modifier = Modifier
                    .testTag("folder_picker_confirm")
                    .semantics { contentDescription = "Select this folder" }
            ) {
                Text("Select This Folder")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .testTag("folder_picker_cancel")
                    .semantics { contentDescription = "Cancel folder selection" }
            ) {
                Text("Cancel")
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { parentDir?.let { currentDirPath = it.absolutePath } },
                    enabled = parentDir != null && !isLoading,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("folder_picker_up")
                        .semantics { contentDescription = "Go to parent folder" }
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = activePath.ifEmpty { "Loading…" },
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showHidden = !showHidden }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("folder_picker_show_hidden")
                    .semantics {
                        contentDescription = if (showHidden) "Hide hidden folders" else "Show hidden folders"
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Show hidden",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when {
                    isLoading -> {
                        item(key = "loading") {
                            Text(
                                text = "Loading folders…",
                                color = palette.textMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            )
                        }
                    }
                    loadError != null -> {
                        item(key = "error") {
                            Text(
                                text = loadError.orEmpty(),
                                color = palette.error,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            )
                        }
                    }
                    subdirs.isEmpty() -> {
                        item(key = "empty") {
                            Text(
                                text = "No subfolders here",
                                color = palette.textMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            )
                        }
                    }
                    else -> {
                        items(subdirs, key = { it.absolutePath }) { dir ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.surface)
                                    .clickable { currentDirPath = dir.absolutePath }
                                    .padding(horizontal = 10.dp, vertical = 9.dp)
                                    .semantics { contentDescription = "Open folder ${dir.name}" },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = dir.name,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
