package com.betermux.workspace

import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.rememberReduceMotion
import com.termux.app.activities.ArchiveExtractDialog
import com.termux.app.activities.ClipboardOperation
import com.termux.app.activities.FileCategory
import com.termux.app.activities.FileClipboardState
import com.termux.app.activities.IMAGE_EXTENSIONS
import com.termux.app.activities.PropertiesDialog
import com.termux.app.activities.categorizeFile
import com.termux.app.activities.extractArchive
import com.termux.app.activities.installApk
import com.termux.app.activities.installDeb
import com.termux.app.activities.isArchiveFile
import com.termux.app.activities.setWallpaperFromFile
import com.termux.app.activities.shareFileEntry
import com.termux.app.activities.transferFileItemsToDir
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private enum class CreateEntryKind {
    FILE,
    FOLDER
}

private data class PendingCreateTarget(
    val parentDir: File,
    val kind: CreateEntryKind
)

/**
 * Right-edge workspace project file explorer with lazy directory expansion,
 * symlink cycle/depth guards, inline node loading/error states, and friendly
 * recoverable root error cards.
 */
@Composable
fun RightFileDrawer(
    workspaceName: String,
    rootPath: String,
    onClose: () -> Unit,
    onOpenFile: (File) -> Unit,
    onOpenExternally: (File) -> Unit,
    onCopyPath: (String) -> Unit,
    onOpenTerminalHere: (String) -> Unit,
    onOpenFullFileManager: () -> Unit,
    onOpenHomeRoot: (() -> Unit)? = null,
    onSetupStorageHint: (() -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null,
    initialShowHidden: Boolean = false
) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    rememberReduceMotion()

    var showHidden by remember { mutableStateOf(initialShowHidden) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var rootNodes by remember(rootPath) { mutableStateOf<List<FileTreeNode>>(emptyList()) }
    var rootLoading by remember(rootPath) { mutableStateOf(false) }
    var rootError by remember(rootPath) { mutableStateOf<FileTreeError?>(null) }
    var pendingCreate by remember { mutableStateOf<PendingCreateTarget?>(null) }
    var pendingDelete by remember { mutableStateOf<FileTreeNode?>(null) }
    var pendingRename by remember { mutableStateOf<FileTreeNode?>(null) }
    var propertiesTarget by remember { mutableStateOf<File?>(null) }
    var extractDialogFile by remember { mutableStateOf<File?>(null) }
    var clipboardState by remember { mutableStateOf(FileClipboardState()) }
    val trashRoot = remember(context) { File(context.cacheDir, "betermux-trash") }
    var pendingUndo by remember { mutableStateOf<SoftTrashItem?>(null) }
    val latestPendingUndo by rememberUpdatedState(pendingUndo)
    val downloadsDir = remember { File(Environment.getExternalStorageDirectory(), "Download") }

    fun showMessage(msg: String) {
        if (onShowMessage != null) {
            onShowMessage.invoke(msg)
        } else {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun transferToDir(
        items: List<File>,
        destDir: File,
        isMove: Boolean,
        clearClipboardOnSuccess: Boolean = false
    ) {
        if (items.isEmpty()) return
        scope.launch {
            val (successCount, failCount, lastError) = transferFileItemsToDir(
                context = context,
                itemsToTransfer = items,
                destDir = destDir,
                isMove = isMove
            )
            reloadNonce += 1
            val action = if (isMove) "Moved" else "Copied"
            showMessage(
                "$action $successCount item(s)" +
                    if (failCount > 0) " ($failCount failed${lastError?.let { ": $it" } ?: ""})" else ""
            )
            if (clearClipboardOnSuccess && failCount == 0) {
                clipboardState = FileClipboardState()
            }
        }
    }

    suspend fun loadRootPreservingExpanded(expandedSnapshot: Set<String>) {
        if (rootPath.isBlank()) {
            rootNodes = emptyList()
            rootLoading = false
            rootError = FileTreeError(
                type = FileTreeErrorType.ENOENT,
                message = "Workspace root path is empty.",
                path = rootPath
            )
            return
        }
        rootLoading = true
        rootError = null
        val rootFile = File(rootPath)
        val rootAncestors = buildSet {
            FileTreeRepository.canonicalPathOrNull(rootFile)?.let { add(it) }
        }
        val rootResult = FileTreeRepository.loadChildren(
            dir = rootFile,
            depth = 0,
            showHidden = showHidden,
            ancestorCanonicalPaths = rootAncestors,
            context = context
        )
        rootResult.fold(
            onSuccess = { loaded ->
                rootNodes = reloadExpandedSubtrees(
                    nodes = loaded,
                    expandedPaths = expandedSnapshot,
                    showHidden = showHidden,
                    ancestorCanonicalPaths = rootAncestors,
                    context = context
                )
                rootError = null
            },
            onFailure = { err ->
                rootNodes = emptyList()
                rootError = (err as? FileTreeException)?.error ?: FileTreeError(
                    type = FileTreeErrorType.IO_ERROR,
                    message = err.message ?: "Unable to read directory",
                    path = rootPath
                )
            }
        )
        rootLoading = false
    }

    LaunchedEffect(rootPath, showHidden, reloadNonce) {
        val expandedSnapshot = collectExpandedPaths(rootNodes)
        loadRootPreservingExpanded(expandedSnapshot)
    }

    // Clean up any stale trash leftovers from prior drawer sessions not held by pendingUndo.
    LaunchedEffect(trashRoot) {
        withContext(Dispatchers.IO) {
            val activeIds = latestPendingUndo?.let { setOf(it.id) } ?: emptySet()
            SoftTrashManager.cleanupStaleTrash(trashRoot, activeIds = activeIds)
        }
    }

    // Purge any still-pending soft-trash item when the drawer leaves composition.
    DisposableEffect(trashRoot) {
        onDispose {
            val itemToPurge = latestPendingUndo
            if (itemToPurge != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    SoftTrashManager.purgeTrashItem(itemToPurge)
                }
            }
        }
    }

    // Auto-dismiss the delete-undo overlay after ~4s and purge the trashed item unless undone first.
    LaunchedEffect(pendingUndo) {
        val current = pendingUndo ?: return@LaunchedEffect
        delay(4000)
        if (pendingUndo?.id == current.id) {
            pendingUndo = null
            withContext(Dispatchers.IO) {
                SoftTrashManager.purgeTrashItem(current)
            }
        }
    }

    fun expandOrRetryNode(node: FileTreeNode) {
        if (!node.isDirectory || node.isLoading) return
        if (node.isExpanded && node.error == null) {
            rootNodes = updateTreeNode(rootNodes, node.path) {
                it.copy(isExpanded = false, isLoading = false, error = null)
            }
            return
        }
        if (node.symlinkCycleDetected) {
            rootNodes = updateTreeNode(rootNodes, node.path) {
                it.copy(isExpanded = !it.isExpanded, isLoading = false)
            }
            return
        }
        val ancestors = collectAncestorCanonicalPaths(rootPath, rootNodes, node.path)
        rootNodes = updateTreeNode(rootNodes, node.path) {
            it.copy(isExpanded = true, isLoading = true, error = null)
        }
        scope.launch {
            val result = FileTreeRepository.loadChildren(
                dir = File(node.path),
                depth = node.depth + 1,
                showHidden = showHidden,
                ancestorCanonicalPaths = ancestors,
                context = context
            )
            result.fold(
                onSuccess = { loadedChildren ->
                    rootNodes = updateTreeNode(rootNodes, node.path) {
                        it.copy(
                            isExpanded = true,
                            isLoading = false,
                            error = null,
                            children = loadedChildren
                        )
                    }
                },
                onFailure = { err ->
                    val treeErr = (err as? FileTreeException)?.error ?: FileTreeError(
                        type = FileTreeErrorType.IO_ERROR,
                        message = err.message ?: "Unable to read directory",
                        path = node.path
                    )
                    rootNodes = updateTreeNode(rootNodes, node.path) {
                        it.copy(
                            isExpanded = true,
                            isLoading = false,
                            error = treeErr
                        )
                    }
                }
            )
        }
    }

    val visibleNodes = remember(rootNodes) { flattenVisibleTree(rootNodes) }
    val shape = RoundedCornerShape(8.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
        // Header: Title + Workspace + Reload + Close (48dp touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Project Files",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = workspaceName,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { reloadNonce += 1 },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("right_drawer_reload")
                    .semantics { contentDescription = "Reload project files" }
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("right_drawer_close")
                    .semantics { contentDescription = "Close project files drawer" }
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Compact root path display
        Text(
            text = rootPath.ifBlank { "~" },
            color = palette.textSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .background(palette.surfaceElevated, shape)
                .border(BorderStroke(1.dp, palette.borderSubtle), shape)
                .padding(horizontal = 8.dp, vertical = 5.dp)
        )

        // Toolbar: Show Hidden, + File, + Folder, Full Manager (48dp min touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { showHidden = !showHidden },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("right_drawer_toggle_hidden")
                    .semantics {
                        contentDescription = if (showHidden) "Hide hidden files" else "Show hidden files"
                    }
            ) {
                Icon(
                    imageVector = if (showHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = if (showHidden) accent else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DrawerToolbarChip(
                    icon = Icons.AutoMirrored.Filled.NoteAdd,
                    label = "+ File",
                    contentDescription = "New file in project root",
                    testTag = "right_drawer_create_file",
                    enabled = rootError == null && rootPath.isNotBlank(),
                    onClick = {
                        pendingCreate = PendingCreateTarget(File(rootPath), CreateEntryKind.FILE)
                    }
                )
                DrawerToolbarChip(
                    icon = Icons.Default.CreateNewFolder,
                    label = "+ Folder",
                    contentDescription = "New folder in project root",
                    testTag = "right_drawer_create_folder",
                    enabled = rootError == null && rootPath.isNotBlank(),
                    onClick = {
                        pendingCreate = PendingCreateTarget(File(rootPath), CreateEntryKind.FOLDER)
                    }
                )
            }

            IconButton(
                onClick = onOpenFullFileManager,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("right_drawer_open_file_manager")
                    .semantics { contentDescription = "Open full File Manager" }
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = palette.borderSubtle)

        // Body: loading / root error card / empty / lazy file tree
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                rootLoading && visibleNodes.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .testTag("right_drawer_root_loading"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = accent
                        )
                        Text(
                            text = "Loading project files…",
                            color = palette.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
                rootError != null -> {
                    RootErrorCard(
                        error = rootError!!,
                        onRetry = { reloadNonce += 1 },
                        onOpenFullFileManager = onOpenFullFileManager,
                        onOpenHomeRoot = onOpenHomeRoot,
                        onSetupStorageHint = onSetupStorageHint
                    )
                }
                visibleNodes.isEmpty() -> {
                    EmptyDirectoryCard(
                        showHidden = showHidden,
                        onShowHidden = { showHidden = true },
                        onCreateFile = {
                            if (rootPath.isNotBlank()) {
                                pendingCreate = PendingCreateTarget(File(rootPath), CreateEntryKind.FILE)
                            }
                        }
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("right_drawer_file_list"),
                        contentPadding = PaddingValues(vertical = 6.dp, horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(
                            items = visibleNodes,
                            key = { it.path }
                        ) { node ->
                            val nodeFile = File(node.path)
                            val targetDir = if (node.isDirectory) nodeFile else (nodeFile.parentFile ?: File(rootPath))
                            FileTreeRow(
                                node = node,
                                rootPath = rootPath,
                                hasClipboardItems = clipboardState.pendingOperation != null && clipboardState.selectedItems.isNotEmpty(),
                                onToggleDir = { expandOrRetryNode(node) },
                                onOpenFile = { onOpenFile(nodeFile) },
                                onOpenExternally = { onOpenExternally(nodeFile) },
                                onCopyPath = { onCopyPath(node.path) },
                                onOpenTerminalHere = { dirPath -> onOpenTerminalHere(dirPath) },
                                onCreateInDir = { kind ->
                                    pendingCreate = PendingCreateTarget(nodeFile, kind)
                                },
                                onShare = { shareFileEntry(context, nodeFile) },
                                onRename = { pendingRename = node },
                                onProperties = { propertiesTarget = nodeFile },
                                onCdToPath = { dirPath -> onOpenTerminalHere(dirPath) },
                                onExtractHere = {
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            extractArchive(nodeFile, targetDir)
                                        }
                                        reloadNonce += 1
                                        showMessage(if (ok) "Extracted to ${targetDir.name}" else "Extraction failed")
                                    }
                                },
                                onExtractToFolder = { extractDialogFile = nodeFile },
                                onSetAsWallpaper = {
                                    scope.launch { setWallpaperFromFile(context, nodeFile) }
                                },
                                onInstallApk = { installApk(context, nodeFile) },
                                onInstallDeb = { installDeb(context, nodeFile) },
                                onPasteHere = {
                                    val op = clipboardState.pendingOperation
                                    val items = clipboardState.selectedItems
                                    if (op != null && items.isNotEmpty()) {
                                        transferToDir(
                                            items = items,
                                            destDir = targetDir,
                                            isMove = op == ClipboardOperation.MOVE,
                                            clearClipboardOnSuccess = true
                                        )
                                    }
                                },
                                onCopy = {
                                    clipboardState = FileClipboardState(ClipboardOperation.COPY, listOf(nodeFile))
                                    showMessage("Copied ${node.name} to clipboard")
                                },
                                onMove = {
                                    clipboardState = FileClipboardState(ClipboardOperation.MOVE, listOf(nodeFile))
                                    showMessage("Ready to move ${node.name}")
                                },
                                onCopyToDownloads = {
                                    transferToDir(listOf(nodeFile), downloadsDir, isMove = false)
                                },
                                onMoveToDownloads = {
                                    transferToDir(listOf(nodeFile), downloadsDir, isMove = true)
                                },
                                onDelete = { pendingDelete = node }
                            )

                            if (node.isDirectory && node.isExpanded) {
                                val childIndent = ((node.depth + 1).coerceAtMost(8) * 14 + 26).dp
                                when {
                                    node.isLoading -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = childIndent, top = 2.dp, bottom = 4.dp)
                                                .testTag("file_tree_loading_${node.path}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(12.dp),
                                                strokeWidth = 1.5.dp,
                                                color = accent
                                            )
                                            Text(
                                                text = "Loading…",
                                                color = palette.textMuted,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    }
                                    node.error != null -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = childIndent, end = 6.dp, top = 2.dp, bottom = 4.dp)
                                                .background(palette.surfaceElevated, RoundedCornerShape(6.dp))
                                                .border(1.dp, palette.error.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                                .testTag("file_tree_error_${node.path}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = null,
                                                tint = palette.error,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = node.error.message,
                                                color = palette.textSecondary,
                                                fontSize = 11.5.sp,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            TextButton(
                                                onClick = { expandOrRetryNode(node) },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) {
                                                Text("Retry", fontSize = 11.5.sp)
                                            }
                                        }
                                    }
                                    node.symlinkCycleDetected -> {
                                        Text(
                                            text = "Symlink cycle or max depth (32) reached",
                                            color = palette.warning,
                                            fontSize = 11.sp,
                                            modifier = Modifier
                                                .padding(start = childIndent, top = 2.dp, bottom = 4.dp)
                                                .testTag("file_tree_cycle_notice_${node.path}")
                                        )
                                    }
                                    node.children.isEmpty() -> {
                                        Text(
                                            text = "(empty)",
                                            color = palette.textMuted,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.padding(start = childIndent, top = 2.dp, bottom = 4.dp)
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

    // Transient undo overlay shown at the bottom of the drawer after a delete.
    pendingUndo?.let { deleted ->
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .background(palette.surfaceElevated, shape)
                    .border(1.dp, palette.borderSubtle, shape)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("right_drawer_undo"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Deleted ${deleted.name}",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(
                    onClick = {
                        val item = pendingUndo ?: return@TextButton
                        if (item.id != deleted.id) return@TextButton
                        pendingUndo = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                SoftTrashManager.restoreFromTrash(item)
                            }
                            if (result.isSuccess) {
                                val parentPath = item.originalParent.absolutePath
                                if (parentPath != rootPath) {
                                    rootNodes = updateTreeNode(rootNodes, parentPath) {
                                        it.copy(isExpanded = true)
                                    }
                                }
                                reloadNonce += 1
                            } else {
                                val msg = result.exceptionOrNull()?.message ?: "Failed to restore ${item.name}"
                                showMessage(msg)
                            }
                        }
                    },
                    modifier = Modifier.testTag("right_drawer_undo_button")
                ) {
                    Text("Undo")
                }
            }
        }
    }

    val createTarget = pendingCreate
    if (createTarget != null) {
        CreateEntryDialog(
            target = createTarget,
            onDismiss = { pendingCreate = null },
            onCreate = { name ->
                val result = when (createTarget.kind) {
                    CreateEntryKind.FILE -> FileTreeRepository.createFile(createTarget.parentDir, name)
                    CreateEntryKind.FOLDER -> FileTreeRepository.createDirectory(createTarget.parentDir, name)
                }
                if (result.isSuccess) {
                    val parentPath = createTarget.parentDir.absolutePath
                    if (parentPath != rootPath) {
                        rootNodes = updateTreeNode(rootNodes, parentPath) { it.copy(isExpanded = true) }
                    }
                    pendingCreate = null
                    reloadNonce += 1
                }
                result
            }
        )
    }

    val renameTarget = pendingRename
    if (renameTarget != null) {
        var renameText by remember(renameTarget.path) { mutableStateOf(renameTarget.name) }
        var renameError by remember(renameTarget.path) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { pendingRename = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = {
                        renameText = it
                        if (renameError != null) renameError = null
                    },
                    label = { Text("New name") },
                    isError = renameError != null,
                    supportingText = renameError?.let { msg ->
                        {
                            Text(
                                text = msg,
                                modifier = Modifier.testTag("rename_entry_error")
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_entry_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val validated = FileTreeRepository.validateEntryName(renameText).getOrElse { err ->
                            renameError = err.message ?: "Invalid name"
                            return@Button
                        }
                        if (validated == renameTarget.name) {
                            pendingRename = null
                            return@Button
                        }
                        val src = File(renameTarget.path)
                        val parentDir = src.parentFile
                        if (parentDir == null) {
                            renameError = "Cannot resolve parent directory"
                            return@Button
                        }
                        val dest = File(parentDir, validated)
                        scope.launch {
                            val outcome = withContext(Dispatchers.IO) {
                                if (FileTreeRepository.isSymbolicLinkCompat(dest) || dest.exists()) {
                                    return@withContext Result.failure<Unit>(
                                        IOException("Already exists: $validated")
                                    )
                                }
                                try {
                                    if (src.renameTo(dest)) {
                                        Result.success(Unit)
                                    } else {
                                        Result.failure(IOException("Rename failed"))
                                    }
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }
                            outcome.fold(
                                onSuccess = {
                                    reloadNonce += 1
                                    showMessage("Renamed to $validated")
                                    pendingRename = null
                                },
                                onFailure = { e ->
                                    renameError = e.message ?: "Rename failed"
                                }
                            )
                        }
                    },
                    modifier = Modifier.testTag("rename_entry_confirm")
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRename = null }) { Text("Cancel") }
            }
        )
    }

    propertiesTarget?.let { file ->
        PropertiesDialog(
            file = file,
            onDismiss = { propertiesTarget = null },
            onRefresh = { reloadNonce += 1 }
        )
    }

    extractDialogFile?.let { file ->
        ArchiveExtractDialog(
            file = file,
            onDismiss = { extractDialogFile = null },
            onExtract = { destDir ->
                extractDialogFile = null
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        extractArchive(file, destDir)
                    }
                    reloadNonce += 1
                    showMessage(if (ok) "Extracted to ${destDir.name}" else "Extraction failed")
                }
            }
        )
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        DeleteEntryDialog(
            node = deleteTarget,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                val targetFile = File(deleteTarget.path)
                val previousUndo = pendingUndo
                val trashed = withContext(Dispatchers.IO) {
                    SoftTrashManager.moveToTrash(targetFile, trashRoot)
                }
                if (trashed != null) {
                    if (previousUndo != null && previousUndo.id != trashed.id) {
                        withContext(Dispatchers.IO) {
                            SoftTrashManager.purgeTrashItem(previousUndo)
                        }
                    }
                    pendingUndo = trashed
                    pendingDelete = null
                    reloadNonce += 1
                    Result.success(Unit)
                } else {
                    // Cross-filesystem or atomic move failed: never show a fake Undo.
                    val permResult = FileTreeRepository.deleteEntry(targetFile)
                    if (permResult.isSuccess) {
                        if (previousUndo != null) {
                            withContext(Dispatchers.IO) {
                                SoftTrashManager.purgeTrashItem(previousUndo)
                            }
                        }
                        pendingUndo = null
                        pendingDelete = null
                        reloadNonce += 1
                        showMessage("Permanently deleted ${deleteTarget.name}")
                    } else {
                        val msg = permResult.exceptionOrNull()?.message ?: "Failed to delete ${deleteTarget.name}"
                        showMessage(msg)
                    }
                    permResult
                }
            }
        )
    }
    }
}

@Composable
private fun DrawerToolbarChip(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalWarpPalette.current
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .background(palette.surfaceElevated, shape)
                .border(1.dp, palette.borderSubtle, shape)
                .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) palette.textPrimary else palette.textMuted,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = if (enabled) palette.textPrimary else palette.textMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileTreeRow(
    node: FileTreeNode,
    rootPath: String,
    hasClipboardItems: Boolean,
    onToggleDir: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenExternally: () -> Unit,
    onCopyPath: () -> Unit,
    onOpenTerminalHere: (String) -> Unit,
    onCreateInDir: (CreateEntryKind) -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onProperties: () -> Unit,
    onCdToPath: (String) -> Unit,
    onExtractHere: () -> Unit,
    onExtractToFolder: () -> Unit,
    onSetAsWallpaper: () -> Unit,
    onInstallApk: () -> Unit,
    onInstallDeb: () -> Unit,
    onPasteHere: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onCopyToDownloads: () -> Unit,
    onMoveToDownloads: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(6.dp)
    var menuExpanded by remember { mutableStateOf(false) }

    val fileObj = remember(node.path) { File(node.path) }
    val ext = remember(node.path) { fileObj.extension.lowercase() }
    val isArchive = remember(node.path, node.isDirectory) { !node.isDirectory && isArchiveFile(fileObj) }
    val isImage = remember(ext, node.isDirectory) { !node.isDirectory && ext in IMAGE_EXTENSIONS }
    val isApk = remember(ext, node.isDirectory) { !node.isDirectory && ext == "apk" }
    val isDeb = remember(ext, node.isDirectory) { !node.isDirectory && ext == "deb" }
    val terminalDir = remember(node.path, node.isDirectory, rootPath) {
        if (node.isDirectory) node.path else (fileObj.parent ?: rootPath)
    }
    val category = remember(node.path, node.isDirectory) {
        if (node.isDirectory) FileCategory.FOLDER else categorizeFile(fileObj)
    }
    val openLabel = remember(category) {
        when (category) {
            FileCategory.MARKDOWN, FileCategory.HTML, FileCategory.CODE_TEXT -> "Edit / View"
            FileCategory.FOLDER -> "Open Folder Tab"
            else -> "View"
        }
    }
    val indent = (node.depth.coerceAtMost(8) * 14).dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indent)
            .clip(shape)
            .background(
                if (node.isDirectory && node.isExpanded) palette.surfaceElevated else palette.surface,
                shape
            )
            .border(
                width = 1.dp,
                color = if (node.isDirectory && node.isExpanded) palette.borderSubtle else palette.surface,
                shape = shape
            )
            .combinedClickable(
                onClick = {
                    if (node.isDirectory) onToggleDir() else onOpenFile()
                },
                onLongClick = { menuExpanded = true }
            )
            .padding(start = 6.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
            .testTag("file_tree_row_${node.path}")
            .semantics {
                contentDescription = buildString {
                    append(if (node.isDirectory) "Folder " else "File ")
                    append(node.name)
                    if (node.isSymlink) append(", symlink")
                    if (node.symlinkCycleDetected) append(", cycle detected")
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (node.isDirectory) {
            Icon(
                imageVector = if (node.isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                contentDescription = null,
                tint = palette.textMuted,
                modifier = Modifier.size(16.dp)
            )
        } else {
            Spacer(modifier = Modifier.width(16.dp))
        }

        Spacer(modifier = Modifier.width(4.dp))

        Icon(
            imageVector = iconForNode(node, category),
            contentDescription = null,
            tint = if (node.isDirectory) accent else palette.textSecondary,
            modifier = Modifier.size(16.dp)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = node.name,
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = if (node.isDirectory) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (node.isSymlink) {
            Icon(
                imageVector = Icons.Default.Link,
                contentDescription = "Symlink",
                tint = palette.info,
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(13.dp)
            )
        }

        if (node.symlinkCycleDetected) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .background(palette.warning.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                    .border(1.dp, palette.warning.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
                    .testTag("file_tree_cycle_${node.path}")
            ) {
                Text(
                    text = "Cycle",
                    color = palette.warning,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (node.isLoading) {
            CircularProgressIndicator(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(13.dp),
                strokeWidth = 1.5.dp,
                color = accent
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("file_tree_menu_${node.path}")
                    .semantics { contentDescription = "Actions for ${node.name}" }
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            if (menuExpanded) {
                val menuActions = buildList<Triple<String, Boolean, () -> Unit>> {
                    add(Triple(openLabel, false, onOpenFile))
                    if (!node.isDirectory) {
                        add(Triple("Open Externally", false, onOpenExternally))
                    } else {
                        add(Triple("New File Here", false) { onCreateInDir(CreateEntryKind.FILE) })
                        add(Triple("New Folder Here", false) { onCreateInDir(CreateEntryKind.FOLDER) })
                    }
                    add(Triple("Share", false, onShare))
                    add(Triple("Copy Path", false, onCopyPath))
                    add(Triple("Rename", false, onRename))
                    add(Triple("Properties", false, onProperties))
                    add(Triple("Open Terminal Here", false) { onOpenTerminalHere(terminalDir) })
                    add(Triple(if (node.isDirectory) "cd to this folder" else "cd to this file path", false) { onCdToPath(terminalDir) })
                    if (isArchive) {
                        add(Triple("Extract Here", false, onExtractHere))
                        add(Triple("Extract to Folder…", false, onExtractToFolder))
                    }
                    if (isImage) add(Triple("Set as Wallpaper", false, onSetAsWallpaper))
                    if (isApk) add(Triple("Install APK", false, onInstallApk))
                    if (isDeb) add(Triple("Install DEB (pkg)", false, onInstallDeb))
                    if (hasClipboardItems) add(Triple("Paste Here", false, onPasteHere))
                    add(Triple("Copy", false, onCopy))
                    add(Triple("Move", false, onMove))
                    add(Triple("Copy to Downloads", false, onCopyToDownloads))
                    add(Triple("Move to Downloads", false, onMoveToDownloads))
                    add(Triple("Delete", true, onDelete))
                }
                AlertDialog(
                    onDismissRequest = { menuExpanded = false },
                    title = {
                        Text(
                            text = node.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            menuActions.forEach { (label, isDanger, action) ->
                                if (label == "Open Terminal Here" || label == "Paste Here" || label == "Delete") {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        color = palette.borderSubtle
                                    )
                                }
                                Text(
                                    text = label,
                                    color = if (isDanger) palette.error else palette.textPrimary,
                                    fontSize = 14.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            menuExpanded = false
                                            action()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { menuExpanded = false }) { Text("Cancel") }
                    }
                )
            }
        }
    }
}

private fun iconForNode(node: FileTreeNode, category: FileCategory): ImageVector {
    if (node.isDirectory) {
        return if (node.isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder
    }
    return when (category) {
        FileCategory.CODE_TEXT -> Icons.Default.Code
        FileCategory.MARKDOWN, FileCategory.HTML, FileCategory.DOCX,
        FileCategory.PPTX, FileCategory.SPREADSHEET -> Icons.Default.Description
        FileCategory.IMAGE -> Icons.Default.Image
        FileCategory.VIDEO -> Icons.Default.VideoFile
        FileCategory.AUDIO -> Icons.Default.AudioFile
        FileCategory.PDF -> Icons.Default.PictureAsPdf
        else -> Icons.AutoMirrored.Filled.InsertDriveFile
    }
}

@Composable
private fun RootErrorCard(
    error: FileTreeError,
    onRetry: () -> Unit,
    onOpenFullFileManager: () -> Unit,
    onOpenHomeRoot: (() -> Unit)?,
    onSetupStorageHint: (() -> Unit)?
) {
    val palette = LocalWarpPalette.current
    val shape = RoundedCornerShape(10.dp)
    val title = when (error.type) {
        FileTreeErrorType.ENOENT -> "Directory not found"
        FileTreeErrorType.EACCES -> "Permission denied"
        FileTreeErrorType.UNMOUNTED_STORAGE -> "Storage unmounted"
        FileTreeErrorType.STORAGE_PERMISSION_MISSING -> "Storage permission required"
        FileTreeErrorType.IO_ERROR -> "Unable to read directory"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .background(palette.surfaceElevated, shape)
            .border(1.dp, palette.error.copy(alpha = 0.55f), shape)
            .padding(14.dp)
            .testTag("right_drawer_error_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = palette.error,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = error.message,
            color = palette.textSecondary,
            fontSize = 12.5.sp
        )
        if (error.type == FileTreeErrorType.STORAGE_PERMISSION_MISSING) {
            Text(
                text = "Tip: Run `termux-setup-storage` in a terminal or grant storage access.",
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ErrorActionButton(label = "Retry", onClick = onRetry)
            ErrorActionButton(label = "Open File Manager", onClick = onOpenFullFileManager)
        }
        if (error.type == FileTreeErrorType.STORAGE_PERMISSION_MISSING && onSetupStorageHint != null) {
            ErrorActionButton(label = "Grant Storage / Setup", onClick = onSetupStorageHint)
        } else if (error.type == FileTreeErrorType.ENOENT && onOpenHomeRoot != null) {
            ErrorActionButton(label = "Open Home", onClick = onOpenHomeRoot)
        }
    }
}

@Composable
private fun ErrorActionButton(
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalWarpPalette.current
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(shape)
            .background(palette.surfaceInteractive, shape)
            .border(1.dp, palette.borderStrong, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun EmptyDirectoryCard(
    showHidden: Boolean,
    onShowHidden: () -> Unit,
    onCreateFile: () -> Unit
) {
    val palette = LocalWarpPalette.current
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .background(palette.surfaceElevated, shape)
            .border(1.dp, palette.borderSubtle, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (showHidden) "This folder is empty." else "No visible files in this folder.",
            color = palette.textSecondary,
            fontSize = 13.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!showHidden) {
                ErrorActionButton(label = "Show Hidden", onClick = onShowHidden)
            }
            ErrorActionButton(label = "New File", onClick = onCreateFile)
        }
    }
}

@Composable
private fun CreateEntryDialog(
    target: PendingCreateTarget,
    onDismiss: () -> Unit,
    onCreate: suspend (String) -> Result<File>
) {
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val shape = RoundedCornerShape(12.dp)
    val fieldShape = RoundedCornerShape(8.dp)
    val title = if (target.kind == CreateEntryKind.FILE) "New File" else "New Folder"

    BackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 240.dp, max = 320.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surfaceElevated, shape)
                .border(1.dp, palette.borderStrong, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = target.parentDir.absolutePath,
                color = palette.textMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(fieldShape)
                    .background(palette.surface, fieldShape)
                    .border(1.dp, if (errorMsg != null) palette.error else palette.borderStrong, fieldShape)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                if (name.isEmpty()) {
                    Text(
                        text = if (target.kind == CreateEntryKind.FILE) "e.g. notes.md" else "e.g. components",
                        color = palette.textMuted,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (errorMsg != null) errorMsg = null
                    },
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_entry_name_input")
                )
            }
            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    color = palette.error,
                    fontSize = 12.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        scope.launch {
                            val res = onCreate(name)
                            if (res.isFailure) {
                                errorMsg = res.exceptionOrNull()?.message ?: "Failed to create"
                            }
                        }
                    },
                    modifier = Modifier.testTag("create_entry_confirm")
                ) {
                    Text("Create")
                }
            }
        }
    }
}

@Composable
private fun DeleteEntryDialog(
    node: FileTreeNode,
    onDismiss: () -> Unit,
    onConfirm: suspend () -> Result<Unit>
) {
    val palette = LocalWarpPalette.current
    val scope = rememberCoroutineScope()
    var errorMsg by remember(node.path) { mutableStateOf<String?>(null) }
    var deleting by remember(node.path) { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val detail = when {
        node.isSymlink -> "Remove symbolic link \"${node.name}\"? The link target on disk will not be deleted."
        node.isDirectory -> "Delete folder \"${node.name}\" and all of its contents? This cannot be undone."
        else -> "Delete file \"${node.name}\"? This cannot be undone."
    }

    BackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 240.dp, max = 320.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surfaceElevated, shape)
                .border(1.dp, palette.borderStrong, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Delete ${if (node.isDirectory) "Folder" else "File"}",
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = detail,
                color = palette.textSecondary,
                fontSize = 13.sp
            )
            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    color = palette.error,
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("delete_entry_error")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss, enabled = !deleting) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        if (deleting) return@TextButton
                        scope.launch {
                            deleting = true
                            val res = onConfirm()
                            deleting = false
                            if (res.isFailure) {
                                errorMsg = res.exceptionOrNull()?.message ?: "Failed to delete ${node.name}"
                            }
                        }
                    },
                    enabled = !deleting,
                    modifier = Modifier.testTag("delete_entry_confirm")
                ) {
                    Text("Delete", color = palette.error)
                }
            }
        }
    }
}

private fun collectExpandedPaths(nodes: List<FileTreeNode>): Set<String> {
    if (nodes.isEmpty()) return emptySet()
    val expanded = LinkedHashSet<String>()
    fun walk(list: List<FileTreeNode>) {
        for (node in list) {
            if (node.isDirectory && node.isExpanded) {
                expanded.add(node.path)
                walk(node.children)
            }
        }
    }
    walk(nodes)
    return expanded
}

private suspend fun reloadExpandedSubtrees(
    nodes: List<FileTreeNode>,
    expandedPaths: Set<String>,
    showHidden: Boolean,
    ancestorCanonicalPaths: Set<String>,
    context: android.content.Context
): List<FileTreeNode> {
    if (expandedPaths.isEmpty()) return nodes
    return nodes.map { node ->
        if (node.isDirectory && node.path in expandedPaths && !node.symlinkCycleDetected) {
            val childCanonical = FileTreeRepository.canonicalPathOrNull(File(node.path))
            val nextAncestors = if (childCanonical != null) {
                ancestorCanonicalPaths + childCanonical
            } else {
                ancestorCanonicalPaths
            }
            val result = FileTreeRepository.loadChildren(
                dir = File(node.path),
                depth = node.depth + 1,
                showHidden = showHidden,
                ancestorCanonicalPaths = nextAncestors,
                context = context
            )
            result.fold(
                onSuccess = { loadedChildren ->
                    node.copy(
                        isExpanded = true,
                        isLoading = false,
                        error = null,
                        children = reloadExpandedSubtrees(
                            nodes = loadedChildren,
                            expandedPaths = expandedPaths,
                            showHidden = showHidden,
                            ancestorCanonicalPaths = nextAncestors,
                            context = context
                        )
                    )
                },
                onFailure = { err ->
                    val treeErr = (err as? FileTreeException)?.error ?: FileTreeError(
                        type = FileTreeErrorType.IO_ERROR,
                        message = err.message ?: "Unable to read directory",
                        path = node.path
                    )
                    node.copy(isExpanded = true, isLoading = false, error = treeErr)
                }
            )
        } else {
            node
        }
    }
}
