package com.termux.app.activities

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.MimeTypeMap
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.betermux.compose.BeTermuxComposeTheme
import com.betermux.theme.CuratedThemes
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.WarpDropdownMenu
import com.betermux.theme.WarpPalette
import com.betermux.theme.WarpRadius
import com.betermux.workspace.FileTreeRepository
import com.termux.app.activities.viewer.FileLoadState
import com.termux.app.activities.viewer.MarkdownHtmlTheme
import com.termux.app.activities.viewer.SyntaxTokenType
import com.termux.app.activities.viewer.TextMatch
import com.termux.app.activities.viewer.buildOfflineMarkdownHtml
import com.termux.app.activities.viewer.canSaveFile
import com.termux.app.activities.viewer.findAllMatches
import com.termux.app.activities.viewer.formatMs
import com.termux.app.activities.viewer.formatSize
import com.termux.app.activities.viewer.isWithinRootDirectory
import com.termux.app.activities.viewer.parseDelimitedFile
import com.termux.app.activities.viewer.parseDocxText
import com.termux.app.activities.viewer.parsePptxSlides
import com.termux.app.activities.viewer.parseXlsxFile
import com.termux.app.activities.viewer.readFileLoadState
import com.termux.app.activities.viewer.replaceAllMatches
import com.termux.app.activities.viewer.replaceMatchAt
import com.termux.app.activities.viewer.tokenizeSyntax
import com.termux.app.activities.viewer.writeFileAtomically
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

object FileTabBridge {
    @JvmStatic
    fun attachTo(
        composeView: ComposeView,
        context: Context,
        file: File,
        onClose: Runnable,
        onFileSaved: Runnable,
        onOpenFile: java.util.function.Consumer<File>? = null
    ) {
        composeView.setContent {
            BeTermuxComposeTheme(context) {
                FileTabViewer(
                    file = file,
                    onClose = { onClose.run() },
                    onFileSaved = { onFileSaved.run() },
                    onOpenFile = { onOpenFile?.accept(it) }
                )
            }
        }
    }
}

enum class FileCategory {
    IMAGE,
    VIDEO,
    AUDIO,
    PDF,
    MARKDOWN,
    HTML,
    DOCX,
    PPTX,
    SPREADSHEET,
    CODE_TEXT,
    BINARY,
    FOLDER
}

fun categorizeFile(file: File): FileCategory {
    if (file.isDirectory) return FileCategory.FOLDER
    val ext = file.name.substringAfterLast('.', "").lowercase()
    val name = file.name.lowercase()

    return when {
        ext in listOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "ico") -> FileCategory.IMAGE
        ext in listOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v") -> FileCategory.VIDEO
        ext in listOf("mp3", "wav", "ogg", "m4a", "aac", "flac", "opus") -> FileCategory.AUDIO
        ext == "pdf" -> FileCategory.PDF
        ext in listOf("md", "markdown") -> FileCategory.MARKDOWN
        ext in listOf("html", "htm", "xhtml") -> FileCategory.HTML
        ext in listOf("docx", "doc") -> FileCategory.DOCX
        ext in listOf("pptx", "ppt") -> FileCategory.PPTX
        ext in listOf("xlsx", "xls", "csv", "tsv") -> FileCategory.SPREADSHEET
        ext in listOf(
            "txt", "json", "js", "ts", "tsx", "jsx", "py", "c", "cpp", "h", "hpp", "rs", "go",
            "java", "kt", "sh", "bash", "zsh", "xml", "yaml", "yml", "css", "scss", "sass", "properties",
            "conf", "ini", "env", "gradle", "sql", "log", "toml", "lock", "diff", "patch"
        ) || !name.contains(".") || file.length() <= 2 * 1024 * 1024 -> FileCategory.CODE_TEXT
        else -> FileCategory.BINARY
    }
}

@Composable
fun FileTabViewer(
    file: File,
    onClose: () -> Unit,
    onFileSaved: () -> Unit,
    onOpenFile: (File) -> Unit = {}
) {
    val category = remember(file) { categorizeFile(file) }

    when (category) {
        FileCategory.FOLDER -> FolderTabViewer(root = file, onClose = onClose, onOpenFile = onOpenFile)
        FileCategory.IMAGE -> ImageTabViewer(file = file, onClose = onClose)
        FileCategory.VIDEO -> VideoTabViewer(file = file, onClose = onClose)
        FileCategory.AUDIO -> AudioTabViewer(file = file, onClose = onClose)
        FileCategory.PDF -> PdfTabViewer(file = file, onClose = onClose)
        FileCategory.MARKDOWN -> MarkdownTabViewer(file = file, onClose = onClose, onSaved = onFileSaved)
        FileCategory.HTML -> HtmlTabViewer(file = file, onClose = onClose, onSaved = onFileSaved)
        FileCategory.DOCX -> DocxTabViewer(file = file, onClose = onClose)
        FileCategory.PPTX -> PptxTabViewer(file = file, onClose = onClose)
        FileCategory.SPREADSHEET -> SpreadsheetTabViewer(file = file, onClose = onClose)
        FileCategory.CODE_TEXT -> CodeTextTabViewer(file = file, onClose = onClose, onSaved = onFileSaved)
        FileCategory.BINARY -> BinaryTabViewer(file = file, onClose = onClose)
    }
}

// -------------------------------------------------------------------------------------------------
// SHARED DIALOGS & BANNERS
// -------------------------------------------------------------------------------------------------

@Composable
private fun UnsavedChangesDialog(
    fileName: String,
    isSaving: Boolean,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalWarpPalette.current
    AlertDialog(
        onDismissRequest = { if (!isSaving) onCancel() },
        containerColor = palette.surfaceElevated,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textSecondary,
        title = { Text("Unsaved changes") },
        text = { Text("Save changes to \"$fileName\" before closing?") },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !isSaving) {
                Text(if (isSaving) "Saving…" else "Save", color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCancel, enabled = !isSaving) {
                    Text("Cancel", color = palette.textSecondary)
                }
                TextButton(onClick = onDiscard, enabled = !isSaving) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}

@Composable
private fun FileReadErrorBanner(
    message: String,
    onRetry: () -> Unit
) {
    val palette = LocalWarpPalette.current
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(WarpRadius.sm),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Unable to read file — saving disabled",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary
                )
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            TextButton(onClick = onRetry) {
                Text("Retry", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun viewerTopBarColors() = TopAppBarDefaults.topAppBarColors(
    containerColor = LocalWarpPalette.current.surface,
    titleContentColor = LocalWarpPalette.current.textPrimary,
    navigationIconContentColor = LocalWarpPalette.current.textPrimary,
    actionIconContentColor = LocalWarpPalette.current.textSecondary
)

// -------------------------------------------------------------------------------------------------
// 0. FOLDER VIEWER
// -------------------------------------------------------------------------------------------------
/**
 * Browsable folder tab: lists the directory's entries in-tab; tapping a subfolder navigates
 * inside this tab, tapping a file opens it in its own viewer tab via [onOpenFile].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FolderTabViewer(
    root: File,
    onClose: () -> Unit,
    onOpenFile: (File) -> Unit
) {
    val palette = LocalWarpPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentDir by remember(root) { mutableStateOf(root) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var pendingDelete by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(currentDir, refreshKey) {
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            currentDir.listFiles()
                ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                ?: emptyList()
        }
        entries = loaded
        isLoading = false
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = palette.surfaceElevated,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text(
                    if (target.isDirectory) {
                        "This permanently deletes this folder and its contents (symlinks are unlinked without following)."
                    } else {
                        "This permanently removes this file from disk."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        val result = FileTreeRepository.deleteEntry(target)
                        result.onSuccess {
                            refreshKey++
                        }.onFailure { err ->
                            Toast.makeText(
                                context,
                                "Delete failed: ${err.message ?: "unknown error"}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Text(
                            currentDir.name.ifBlank { currentDir.absolutePath },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            currentDir.absolutePath,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        val parent = currentDir.parentFile
                        if (parent != null && isWithinRootDirectory(parent, root)) {
                            currentDir = parent
                        } else {
                            onClose()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refreshKey++ }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh folder")
                    }
                }
            )
        }
    ) { padding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            entries.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "This folder is empty",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    items(entries, key = { it.absolutePath }) { entry ->
                        var showMenu by remember { mutableStateOf(false) }
                        val clipboard = LocalClipboardManager.current
                        Box {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            if (entry.isDirectory) currentDir = entry else onOpenFile(entry)
                                        },
                                        onLongClick = { showMenu = true }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                    contentDescription = null,
                                    tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else palette.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        entry.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.isDirectory) {
                                        Text(
                                            "Folder",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                }
                            }
                            WarpDropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Copy path", color = palette.textPrimary) },
                                    onClick = {
                                        clipboard.setText(AnnotatedString(entry.absolutePath))
                                        showMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMenu = false
                                        pendingDelete = entry
                                    }
                                )
                            }
                        }
                        HorizontalDivider(color = palette.borderSubtle)
                    }
                }
            }
        }
    }
}

private fun decodeSafeBitmap(file: File, reqWidth: Int = 2048, reqHeight: Int = 2048): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(file.absolutePath, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null

        var inSampleSize = 1
        if (options.outHeight > reqHeight || options.outWidth > reqWidth) {
            val halfHeight = options.outHeight / 2
            val halfWidth = options.outWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
    } catch (_: Throwable) {
        null
    }
}

// -------------------------------------------------------------------------------------------------
// 1. IMAGE VIEWER
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageTabViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    var zoomScale by remember { mutableFloatStateOf(1f) }
    val isSvg = file.name.endsWith(".svg", ignoreCase = true)
    var bitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(file) { mutableStateOf(!isSvg) }

    LaunchedEffect(file, isSvg) {
        if (!isSvg) {
            isLoading = true
            bitmap = withContext(Dispatchers.IO) { decodeSafeBitmap(file) }
            isLoading = false
        }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (bitmap != null) "${bitmap!!.width} × ${bitmap!!.height} · ${formatSize(file.length())}" else formatSize(file.length()),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(onClick = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.5f) }) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom Out")
                    }
                    IconButton(onClick = { zoomScale = (zoomScale + 0.25f).coerceAtMost(4f) }) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom In")
                    }
                    IconButton(onClick = { shareFile(context, file) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share Image")
                    }
                    IconButton(onClick = { openWithSystem(context, file) }) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open Externally")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.background),
            contentAlignment = Alignment.Center
        ) {
            val bgArgb = palette.background.toArgb()
            when {
                isSvg -> {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.allowFileAccess = true
                                setBackgroundColor(bgArgb)
                                loadUrl("file://${file.absolutePath}")
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                isLoading -> {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                bitmap != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = bitmap!!.asImageBitmap(),
                            contentDescription = file.name,
                            modifier = Modifier
                                .graphicsLayer(scaleX = zoomScale, scaleY = zoomScale)
                                .padding(16.dp)
                        )
                    }
                }
                else -> {
                    Text("Failed to decode image.", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 2. VIDEO VIEWER
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoTabViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatSize(file.length()), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(onClick = { shareFile(context, file) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share Video")
                    }
                    IconButton(onClick = { openWithSystem(context, file) }) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open Externally")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.background),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val mc = MediaController(ctx)
                        mc.setAnchorView(this)
                        setMediaController(mc)
                        setVideoPath(file.absolutePath)
                        start()
                    }
                },
                onRelease = { videoView ->
                    try {
                        videoView.stopPlayback()
                    } catch (_: Exception) {}
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 3. AUDIO VIEWER
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioTabViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    var isPlaying by remember { mutableStateOf(false) }
    var currentPos by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(1) }

    val mediaPlayer = remember(file) {
        try {
            MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
            }
        } catch (_: Exception) {
            null
        }
    }

    DisposableEffect(mediaPlayer) {
        if (mediaPlayer != null) {
            duration = mediaPlayer.duration.coerceAtLeast(1)
        }
        onDispose {
            try {
                mediaPlayer?.stop()
            } catch (_: Exception) {}
            mediaPlayer?.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying && mediaPlayer != null) {
            currentPos = mediaPlayer.currentPosition
            delay(500)
        }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatSize(file.length()), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(onClick = { shareFile(context, file) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share Audio")
                    }
                    IconButton(onClick = { openWithSystem(context, file) }) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open Externally")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.background)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(100.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(54.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(file.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))

            Slider(
                value = currentPos.toFloat(),
                onValueChange = {
                    currentPos = it.toInt()
                    mediaPlayer?.seekTo(currentPos)
                },
                valueRange = 0f..duration.toFloat(),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatMs(currentPos), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                Text(formatMs(duration), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }

            Spacer(Modifier.height(24.dp))

            IconButton(
                onClick = {
                    if (mediaPlayer != null) {
                        if (mediaPlayer.isPlaying) {
                            mediaPlayer.pause()
                            isPlaying = false
                        } else {
                            mediaPlayer.start()
                            isPlaying = true
                        }
                    }
                },
                modifier = Modifier
                    .size(64.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            ) {
                Icon(
                    if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 4. PDF VIEWER (Native Android PdfRenderer)
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfTabViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(0) }
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pdfRenderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pfd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var zoomScale by remember { mutableFloatStateOf(1f) }

    fun renderPage(index: Int) {
        val renderer = pdfRenderer ?: return
        if (index < 0 || index >= renderer.pageCount) return
        try {
            val page = renderer.openPage(index)
            val w = (page.width * 2).coerceAtLeast(300)
            val h = (page.height * 2).coerceAtLeast(400)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            page.close()
            val oldBmp = currentBitmap
            currentBitmap = bmp
            oldBmp?.recycle()
            currentPageIndex = index
        } catch (e: Exception) {
            Toast.makeText(context, "Page render error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(file) {
        try {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(descriptor)
            pfd = descriptor
            pdfRenderer = renderer
            totalPages = renderer.pageCount
            renderPage(0)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open PDF: ${e.message}", Toast.LENGTH_SHORT).show()
        }

        onDispose {
            try {
                currentBitmap?.recycle()
                currentBitmap = null
                pdfRenderer?.close()
                pfd?.close()
            } catch (_: Exception) {}
        }
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (totalPages > 0) "Page ${currentPageIndex + 1} of $totalPages" else "PDF Document",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { if (currentPageIndex > 0) renderPage(currentPageIndex - 1) },
                        enabled = currentPageIndex > 0
                    ) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous Page")
                    }
                    IconButton(
                        onClick = { if (currentPageIndex < totalPages - 1) renderPage(currentPageIndex + 1) },
                        enabled = currentPageIndex < totalPages - 1
                    ) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = "Next Page")
                    }
                    IconButton(onClick = { zoomScale = (zoomScale - 0.25f).coerceAtLeast(0.75f) }) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom Out")
                    }
                    IconButton(onClick = { zoomScale = (zoomScale + 0.25f).coerceAtMost(3f) }) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom In")
                    }
                    IconButton(onClick = { openWithSystem(context, file) }) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open Externally")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.surface),
            contentAlignment = Alignment.Center
        ) {
            if (currentBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = currentBitmap!!.asImageBitmap(),
                        contentDescription = "PDF Page ${currentPageIndex + 1}",
                        modifier = Modifier
                            .graphicsLayer(scaleX = zoomScale, scaleY = zoomScale)
                            .padding(16.dp)
                            .clip(RoundedCornerShape(WarpRadius.sm))
                    )
                }
            } else {
                Text("Loading PDF...", color = palette.textSecondary)
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 5. MARKDOWN VIEWER / EDITOR (100% Offline-Safe Renderer)
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarkdownTabViewer(
    file: File,
    onClose: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()

    var reloadKey by remember(file) { mutableIntStateOf(0) }
    var loadState by remember(file) { mutableStateOf<FileLoadState>(FileLoadState.Loading) }
    var savedText by remember(file) { mutableStateOf("") }
    var text by remember(file) { mutableStateOf("") }
    var showPreview by remember { mutableStateOf(true) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val canSave = canSaveFile(loadState)
    val isModified = canSave && text != savedText

    LaunchedEffect(file, reloadKey) {
        loadState = FileLoadState.Loading
        val result = withContext(Dispatchers.IO) { readFileLoadState(file) }
        loadState = result
        if (result is FileLoadState.Loaded) {
            savedText = result.content
            text = result.content
        }
    }

    fun performSave(closeAfter: Boolean = false) {
        if (!canSave || isSaving) return
        isSaving = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { writeFileAtomically(file, text) }
            isSaving = false
            res.onSuccess {
                savedText = text
                loadState = FileLoadState.Loaded(text)
                onSaved()
                Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                if (closeAfter) {
                    showUnsavedDialog = false
                    onClose()
                }
            }.onFailure { e ->
                Toast.makeText(context, "Save error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun requestClose() {
        if (isModified) showUnsavedDialog = true else onClose()
    }

    BackHandler(enabled = isModified) {
        showUnsavedDialog = true
    }

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            fileName = file.name,
            isSaving = isSaving,
            onSave = { performSave(closeAfter = true) },
            onDiscard = {
                showUnsavedDialog = false
                onClose()
            },
            onCancel = { showUnsavedDialog = false }
        )
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (isModified) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                            }
                        }
                        Text(
                            if (showPreview) "Markdown Preview (Offline)" else "Edit Markdown",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { requestClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(onClick = { showPreview = !showPreview }, enabled = canSave) {
                        Icon(
                            if (showPreview) Icons.Filled.Edit else Icons.Filled.Visibility,
                            contentDescription = if (showPreview) "Edit" else "Preview",
                            tint = if (canSave) accent else palette.textMuted
                        )
                    }
                    if (!showPreview) {
                        IconButton(
                            onClick = { performSave(closeAfter = false) },
                            enabled = isModified && canSave && !isSaving
                        ) {
                            Icon(
                                Icons.Filled.Save,
                                contentDescription = "Save",
                                tint = if (isModified && canSave) accent else palette.textMuted.copy(alpha = 0.45f)
                            )
                        }
                    } else {
                        IconButton(onClick = { shareFile(context, file) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.background)
        ) {
            when (val state = loadState) {
                is FileLoadState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                }
                is FileLoadState.ReadError -> {
                    FileReadErrorBanner(
                        message = state.message,
                        onRetry = { reloadKey++ }
                    )
                }
                is FileLoadState.Loaded -> {
                    if (showPreview) {
                        val mdTheme = remember(palette, accent) {
                            MarkdownHtmlTheme(
                                background = palette.background.toCssHex(),
                                surface = palette.surface.toCssHex(),
                                text = palette.textPrimary.toCssHex(),
                                textMuted = palette.textSecondary.toCssHex(),
                                heading = palette.info.toCssHex(),
                                accent = accent.toCssHex(),
                                border = palette.borderSubtle.toCssHex(),
                                codeText = palette.warning.toCssHex()
                            )
                        }
                        val html = remember(text, mdTheme) { buildOfflineMarkdownHtml(text, mdTheme) }
                        val bgArgb = palette.background.toArgb()
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.apply {
                                        javaScriptEnabled = false
                                        domStorageEnabled = false
                                        allowFileAccess = false
                                        allowContentAccess = false
                                        blockNetworkLoads = true
                                        setSupportZoom(true)
                                        builtInZoomControls = true
                                        displayZoomControls = false
                                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    }
                                    setBackgroundColor(bgArgb)
                                }
                            },
                            update = { wv ->
                                wv.setBackgroundColor(bgArgb)
                                wv.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                            },
                            onRelease = { wv ->
                                try {
                                    wv.stopLoading()
                                    wv.loadUrl("about:blank")
                                    wv.destroy()
                                } catch (_: Exception) {}
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = palette.textPrimary,
                                lineHeight = 19.sp
                            ),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 6. HTML VIEWER / SOURCE EDITOR
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HtmlTabViewer(
    file: File,
    onClose: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()

    var reloadKey by remember(file) { mutableIntStateOf(0) }
    var loadState by remember(file) { mutableStateOf<FileLoadState>(FileLoadState.Loading) }
    var savedText by remember(file) { mutableStateOf("") }
    var text by remember(file) { mutableStateOf("") }
    var showPreview by remember { mutableStateOf(true) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val canSave = canSaveFile(loadState)
    val isModified = canSave && text != savedText

    LaunchedEffect(file, reloadKey) {
        loadState = FileLoadState.Loading
        val result = withContext(Dispatchers.IO) { readFileLoadState(file) }
        loadState = result
        if (result is FileLoadState.Loaded) {
            savedText = result.content
            text = result.content
        }
    }

    fun performSave(closeAfter: Boolean = false) {
        if (!canSave || isSaving) return
        isSaving = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { writeFileAtomically(file, text) }
            isSaving = false
            res.onSuccess {
                savedText = text
                loadState = FileLoadState.Loaded(text)
                onSaved()
                Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                if (closeAfter) {
                    showUnsavedDialog = false
                    onClose()
                }
            }.onFailure { e ->
                Toast.makeText(context, "Save error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun requestClose() {
        if (isModified) showUnsavedDialog = true else onClose()
    }

    BackHandler(enabled = isModified) {
        showUnsavedDialog = true
    }

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            fileName = file.name,
            isSaving = isSaving,
            onSave = { performSave(closeAfter = true) },
            onDiscard = {
                showUnsavedDialog = false
                onClose()
            },
            onCancel = { showUnsavedDialog = false }
        )
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (isModified) {
                                Spacer(Modifier.width(6.dp))
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
                            }
                        }
                        Text(if (showPreview) "HTML Render" else "HTML Source", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { requestClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(onClick = { showPreview = !showPreview }, enabled = canSave) {
                        Icon(
                            if (showPreview) Icons.Filled.Code else Icons.Filled.Visibility,
                            contentDescription = if (showPreview) "Source" else "Preview",
                            tint = if (canSave) accent else palette.textMuted
                        )
                    }
                    if (!showPreview) {
                        IconButton(
                            onClick = { performSave(closeAfter = false) },
                            enabled = isModified && canSave && !isSaving
                        ) {
                            Icon(
                                Icons.Filled.Save,
                                contentDescription = "Save",
                                tint = if (isModified && canSave) accent else palette.textMuted.copy(alpha = 0.45f)
                            )
                        }
                    } else {
                        IconButton(onClick = { openWithSystem(context, file) }) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = "Open Externally")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).background(palette.background)) {
            when (val state = loadState) {
                is FileLoadState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                }
                is FileLoadState.ReadError -> {
                    FileReadErrorBanner(
                        message = state.message,
                        onRetry = { reloadKey++ }
                    )
                }
                is FileLoadState.Loaded -> {
                    if (showPreview) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        allowFileAccess = true
                                        setSupportZoom(true)
                                        builtInZoomControls = true
                                        displayZoomControls = false
                                    }
                                    loadDataWithBaseURL("file://${file.parent}/", text, "text/html", "UTF-8", null)
                                }
                            },
                            update = { wv ->
                                wv.loadDataWithBaseURL("file://${file.parent}/", text, "text/html", "UTF-8", null)
                            },
                            onRelease = { wv ->
                                try {
                                    wv.stopLoading()
                                    wv.destroy()
                                } catch (_: Exception) {}
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            textStyle = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = palette.textPrimary,
                                lineHeight = 19.sp
                            ),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 7. DOCX VIEWER
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocxTabViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    var paragraphs by remember(file) { mutableStateOf<List<String>>(emptyList()) }
    var isLoading by remember(file) { mutableStateOf(true) }

    LaunchedEffect(file) {
        isLoading = true
        paragraphs = withContext(Dispatchers.IO) { parseDocxText(file) }
        isLoading = false
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (isLoading) "Loading Word Document…" else "Word Document · ${paragraphs.size} sections",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(onClick = { openWithSystem(context, file) }) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open Externally")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(palette.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(palette.background)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(paragraphs) { p ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            p,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                            color = palette.textPrimary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 8. PPTX VIEWER (Slide-by-slide presentation deck)
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PptxTabViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    var slides by remember(file) { mutableStateOf<List<List<String>>>(emptyList()) }
    var isLoading by remember(file) { mutableStateOf(true) }
    var currentSlideIdx by remember { mutableIntStateOf(0) }

    LaunchedEffect(file) {
        isLoading = true
        slides = withContext(Dispatchers.IO) { parsePptxSlides(file) }
        currentSlideIdx = 0
        isLoading = false
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                isLoading -> "Loading presentation…"
                                slides.isNotEmpty() -> "Slide ${currentSlideIdx + 1} of ${slides.size}"
                                else -> "PowerPoint Presentation"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { if (currentSlideIdx > 0) currentSlideIdx-- },
                        enabled = !isLoading && currentSlideIdx > 0
                    ) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous Slide")
                    }
                    IconButton(
                        onClick = { if (currentSlideIdx < slides.size - 1) currentSlideIdx++ },
                        enabled = !isLoading && currentSlideIdx < slides.size - 1
                    ) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = "Next Slide")
                    }
                    IconButton(onClick = { openWithSystem(context, file) }) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open Externally")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.background)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading -> {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                slides.isNotEmpty() && currentSlideIdx in slides.indices -> {
                    val slide = slides[currentSlideIdx]
                    Card(
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(WarpRadius.lg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "SLIDE ${currentSlideIdx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${currentSlideIdx + 1} / ${slides.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textSecondary
                                )
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 10.dp),
                                color = palette.borderSubtle
                            )

                            slide.forEach { line ->
                                Text(
                                    line,
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                    color = palette.textPrimary,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                else -> {
                    Text("No slides found in presentation.", color = palette.textSecondary)
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// 9. SPREADSHEET VIEWER (XLSX, CSV, TSV)
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpreadsheetTabViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    val ext = remember(file.name) { file.name.substringAfterLast('.', "").lowercase() }
    var table by remember(file) { mutableStateOf<List<List<String>>>(emptyList()) }
    var isLoading by remember(file) { mutableStateOf(true) }

    LaunchedEffect(file, ext) {
        isLoading = true
        table = withContext(Dispatchers.IO) {
            if (ext in listOf("csv", "tsv")) {
                parseDelimitedFile(file, if (ext == "tsv") '\t' else ',')
            } else {
                parseXlsxFile(file)
            }
        }
        isLoading = false
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (isLoading) "Loading spreadsheet…" else "${table.size} rows · ${table.firstOrNull()?.size ?: 0} cols",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(onClick = { openWithSystem(context, file) }) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Open Externally")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(palette.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(palette.background)
                    .horizontalScroll(rememberScrollState())
                    .verticalScroll(rememberScrollState())
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    table.forEachIndexed { rowIdx, row ->
                        Row {
                            Surface(
                                color = palette.surface,
                                border = BorderStroke(0.5.dp, palette.borderSubtle),
                                modifier = Modifier.size(width = 44.dp, height = 36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "${rowIdx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.textSecondary
                                    )
                                }
                            }

                            row.forEach { cell ->
                                Surface(
                                    color = if (rowIdx == 0) palette.surfaceElevated else palette.background,
                                    border = BorderStroke(0.5.dp, palette.borderSubtle),
                                    modifier = Modifier.size(width = 120.dp, height = 36.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 6.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            cell,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (rowIdx == 0) MaterialTheme.colorScheme.primary else palette.textPrimary,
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
    }
}

// -------------------------------------------------------------------------------------------------
// 10. CODE / TEXT VIEWER & EDITOR
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CodeTextTabViewer(
    file: File,
    onClose: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val ext = remember(file.name) { file.name.substringAfterLast('.', "").lowercase() }

    var reloadKey by remember(file) { mutableIntStateOf(0) }
    var loadState by remember(file) { mutableStateOf<FileLoadState>(FileLoadState.Loading) }
    var savedText by remember(file) { mutableStateOf("") }
    var textFieldValue by remember(file) { mutableStateOf(TextFieldValue("", TextRange(0))) }
    val text = textFieldValue.text
    val canSave = canSaveFile(loadState)
    val isModified = canSave && text != savedText

    var lineWrap by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    // Find & Replace state
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var activeMatchIndex by remember { mutableIntStateOf(0) }

    val matches = remember(text, findQuery, caseSensitive, showFindBar) {
        if (!showFindBar || findQuery.isEmpty()) emptyList()
        else findAllMatches(text, findQuery, caseSensitive)
    }

    LaunchedEffect(matches.size) {
        activeMatchIndex = when {
            matches.isEmpty() -> 0
            activeMatchIndex >= matches.size -> matches.size - 1
            activeMatchIndex < 0 -> 0
            else -> activeMatchIndex
        }
    }

    val undoStack = remember(file) { mutableStateListOf<String>() }
    val redoStack = remember(file) { mutableStateListOf<String>() }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val gutterListState = rememberLazyListState()
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val lineHeightSp = 20.sp
    val lineHeightPx = with(density) { lineHeightSp.toPx() }.coerceAtLeast(1f)
    val lineHeightDp = with(density) { lineHeightSp.toDp() }
    val lineCount = remember(text) { text.count { it == '\n' } + 1 }

    val lineStartOffsets = remember(text, lineWrap) {
        if (!lineWrap) emptyList()
        else {
            val starts = ArrayList<Int>(lineCount)
            starts.add(0)
            var idx = text.indexOf('\n')
            while (idx >= 0) {
                starts.add(idx + 1)
                idx = text.indexOf('\n', idx + 1)
            }
            starts
        }
    }

    // Keep virtualized LazyColumn gutter synchronized with editor scroll position.
    LaunchedEffect(vScroll, gutterListState, lineWrap, lineCount, lineHeightPx, textLayoutResult, lineStartOffsets) {
        snapshotFlow { vScroll.value }.collectLatest { scrollY ->
            if (lineCount <= 0) return@collectLatest
            if (!lineWrap || textLayoutResult == null || lineStartOffsets.isEmpty()) {
                val firstIdx = (scrollY / lineHeightPx).toInt().coerceIn(0, lineCount - 1)
                val offsetPx = (scrollY - firstIdx * lineHeightPx).roundToInt().coerceAtLeast(0)
                gutterListState.scrollToItem(firstIdx, offsetPx)
            } else {
                val layout = textLayoutResult!!
                val maxLine = (layout.lineCount - 1).coerceAtLeast(0)
                val visualLineAtTop = layout.getLineForVerticalPosition(scrollY.toFloat()).coerceIn(0, maxLine)
                val charOffset = layout.getLineStart(visualLineAtTop)
                var lo = 0
                var hi = lineStartOffsets.size - 1
                var logicalLine = 0
                while (lo <= hi) {
                    val mid = (lo + hi) ushr 1
                    if (lineStartOffsets[mid] <= charOffset) {
                        logicalLine = mid
                        lo = mid + 1
                    } else {
                        hi = mid - 1
                    }
                }
                val startVisual = layout.getLineForOffset(lineStartOffsets[logicalLine].coerceIn(0, text.length))
                val topPx = layout.getLineTop(startVisual)
                val offsetPx = (scrollY - topPx).roundToInt().coerceAtLeast(0)
                gutterListState.scrollToItem(logicalLine.coerceIn(0, lineCount - 1), offsetPx)
            }
        }
    }

    LaunchedEffect(file, reloadKey) {
        loadState = FileLoadState.Loading
        val result = withContext(Dispatchers.IO) { readFileLoadState(file) }
        loadState = result
        if (result is FileLoadState.Loaded) {
            savedText = result.content
            textFieldValue = TextFieldValue(result.content, TextRange(0))
            undoStack.clear()
            redoStack.clear()
        }
    }

    fun updateText(newVal: TextFieldValue, addToUndo: Boolean = true) {
        if (addToUndo && newVal.text != textFieldValue.text) {
            undoStack.add(textFieldValue.text)
            if (undoStack.size > 50) undoStack.removeAt(0)
            redoStack.clear()
        }
        textFieldValue = newVal
    }

    fun insertSymbol(symbol: String) {
        val current = textFieldValue
        val sel = current.selection
        val min = sel.min.coerceIn(0, current.text.length)
        val max = sel.max.coerceIn(min, current.text.length)
        val before = current.text.substring(0, min)
        val after = current.text.substring(max)
        val newText = before + symbol + after
        val newCursor = min + symbol.length
        updateText(TextFieldValue(newText, TextRange(newCursor)))
    }

    fun jumpToMatch(index: Int) {
        if (matches.isEmpty()) return
        val wrapped = ((index % matches.size) + matches.size) % matches.size
        activeMatchIndex = wrapped
        val match = matches[wrapped]
        val safeStart = match.start.coerceIn(0, text.length)
        val safeEnd = match.end.coerceIn(safeStart, text.length)
        textFieldValue = textFieldValue.copy(selection = TextRange(safeStart, safeEnd))
        val targetScroll = if (lineWrap && textLayoutResult != null) {
            val layout = textLayoutResult!!
            val visualLine = layout.getLineForOffset(safeStart)
            (layout.getLineTop(visualLine) - lineHeightPx * 2f).roundToInt().coerceAtLeast(0)
        } else {
            val logicalLine = text.substring(0, safeStart).count { it == '\n' }
            ((logicalLine - 2).coerceAtLeast(0) * lineHeightPx).roundToInt()
        }
        scope.launch {
            vScroll.animateScrollTo(targetScroll.coerceIn(0, vScroll.maxValue))
        }
    }

    fun performSave(closeAfter: Boolean = false) {
        if (!canSave || isSaving) return
        isSaving = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { writeFileAtomically(file, text) }
            isSaving = false
            res.onSuccess {
                savedText = text
                loadState = FileLoadState.Loaded(text)
                onSaved()
                Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                if (closeAfter) {
                    showUnsavedDialog = false
                    onClose()
                }
            }.onFailure { e ->
                Toast.makeText(context, "Save error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun requestClose() {
        if (isModified) showUnsavedDialog = true else onClose()
    }

    BackHandler(enabled = isModified) {
        showUnsavedDialog = true
    }

    if (showUnsavedDialog) {
        UnsavedChangesDialog(
            fileName = file.name,
            isSaving = isSaving,
            onSave = { performSave(closeAfter = true) },
            onDiscard = {
                showUnsavedDialog = false
                onClose()
            },
            onCancel = { showUnsavedDialog = false }
        )
    }

    val codingSymbols = remember {
        listOf("Tab", "{", "}", "(", ")", "[", "]", "=>", ";", ":", "\"", "'", "<", ">", "/", "\\", "_", "$", "!", "?", "=", "+", "-", "&", "|")
    }

    val syntaxColors = remember(palette, accent) {
        syntaxColorsFromPalette(palette, accent)
    }

    val activeMatchesForTransform = if (showFindBar) matches else emptyList()
    val activeMatchIndexForTransform = if (showFindBar) activeMatchIndex else -1
    val visualTransformation = remember(ext, syntaxColors, activeMatchesForTransform, activeMatchIndexForTransform, palette.warning, accent) {
        EditorSyntaxTransformation(
            ext = ext,
            colors = syntaxColors,
            searchMatches = activeMatchesForTransform,
            activeMatchIndex = activeMatchIndexForTransform,
            matchHighlightColor = palette.warning.copy(alpha = 0.25f),
            activeMatchHighlightColor = accent.copy(alpha = 0.45f)
        )
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (isModified) {
                                Spacer(Modifier.width(6.dp))
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
                            }
                        }
                        Text(formatSize(file.length()), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { requestClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { performSave(closeAfter = false) },
                        enabled = isModified && canSave && !isSaving
                    ) {
                        Icon(
                            Icons.Filled.Save,
                            contentDescription = "Save",
                            tint = if (isModified && canSave) accent else palette.textMuted.copy(alpha = 0.45f)
                        )
                    }
                    IconButton(
                        onClick = {
                            showFindBar = !showFindBar
                            if (showFindBar && findQuery.isEmpty() && !textFieldValue.selection.collapsed) {
                                val sel = textFieldValue.selection
                                val min = sel.min.coerceIn(0, text.length)
                                val max = sel.max.coerceIn(min, text.length)
                                val selected = text.substring(min, max)
                                if (!selected.contains('\n')) findQuery = selected
                            }
                        },
                        enabled = canSave
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = "Find and Replace",
                            tint = if (showFindBar) accent else palette.textSecondary
                        )
                    }
                    IconButton(onClick = { lineWrap = !lineWrap }) {
                        Icon(
                            Icons.AutoMirrored.Filled.WrapText,
                            contentDescription = "Toggle Word Wrap",
                            tint = if (lineWrap) accent else palette.textSecondary
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More Options")
                        }
                        WarpDropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Reload from disk", color = palette.textPrimary) },
                                onClick = {
                                    showMoreMenu = false
                                    reloadKey++
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share", color = palette.textPrimary) },
                                onClick = {
                                    showMoreMenu = false
                                    shareFile(context, file)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Open externally", color = palette.textPrimary) },
                                onClick = {
                                    showMoreMenu = false
                                    openWithSystem(context, file)
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (canSave) {
                Column(modifier = Modifier.fillMaxWidth().background(palette.surface)) {
                    HorizontalDivider(color = palette.borderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    val prev = undoStack.removeAt(undoStack.size - 1)
                                    redoStack.add(textFieldValue.text)
                                    updateText(TextFieldValue(prev, TextRange(prev.length)), addToUndo = false)
                                }
                            },
                            enabled = undoStack.isNotEmpty(),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Undo",
                                tint = if (undoStack.isNotEmpty()) palette.textPrimary else palette.textMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                if (redoStack.isNotEmpty()) {
                                    val next = redoStack.removeAt(redoStack.size - 1)
                                    undoStack.add(textFieldValue.text)
                                    updateText(TextFieldValue(next, TextRange(next.length)), addToUndo = false)
                                }
                            },
                            enabled = redoStack.isNotEmpty(),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Redo,
                                contentDescription = "Redo",
                                tint = if (redoStack.isNotEmpty()) palette.textPrimary else palette.textMuted.copy(alpha = 0.4f),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        codingSymbols.forEach { sym ->
                            Surface(
                                color = palette.surfaceElevated,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.5.dp, palette.borderSubtle),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        if (sym == "Tab") insertSymbol("  ") else insertSymbol(sym)
                                    }
                            ) {
                                Text(
                                    sym,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = palette.borderSubtle)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$lineCount lines · ${text.length} chars",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Text(
                            if (isModified) "● Modified" else "UTF-8",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isModified) accent else palette.textSecondary
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.background)
        ) {
            if (showFindBar && canSave) {
                FindAndReplaceBar(
                    query = findQuery,
                    onQueryChange = {
                        findQuery = it
                        activeMatchIndex = 0
                    },
                    replacement = replaceQuery,
                    onReplacementChange = { replaceQuery = it },
                    caseSensitive = caseSensitive,
                    onToggleCaseSensitive = { caseSensitive = !caseSensitive },
                    matchCount = matches.size,
                    activeIndex = activeMatchIndex,
                    onPrev = { jumpToMatch(activeMatchIndex - 1) },
                    onNext = { jumpToMatch(activeMatchIndex + 1) },
                    onReplace = {
                        if (matches.isNotEmpty()) {
                            val idx = activeMatchIndex.coerceIn(0, matches.lastIndex)
                            val match = matches[idx]
                            val replaced = replaceMatchAt(text, match, replaceQuery)
                            val newCursor = (match.start + replaceQuery.length).coerceIn(0, replaced.length)
                            updateText(TextFieldValue(replaced, TextRange(newCursor)))
                        }
                    },
                    onReplaceAll = {
                        if (findQuery.isNotEmpty()) {
                            val (replaced, count) = replaceAllMatches(text, findQuery, replaceQuery, caseSensitive)
                            if (count > 0) {
                                updateText(TextFieldValue(replaced, TextRange(textFieldValue.selection.min.coerceIn(0, replaced.length))))
                                Toast.makeText(context, "Replaced $count occurrence${if (count == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDismiss = { showFindBar = false }
                )
            }

            when (val state = loadState) {
                is FileLoadState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                }
                is FileLoadState.ReadError -> {
                    FileReadErrorBanner(
                        message = state.message,
                        onRetry = { reloadKey++ }
                    )
                }
                is FileLoadState.Loaded -> {
                    val digits = lineCount.toString().length.coerceAtLeast(2)
                    val gutterWidth = (digits * 9 + 16).dp

                    Row(modifier = Modifier.fillMaxSize()) {
                        // Virtualized line-number gutter (O(visible lines) composition)
                        LazyColumn(
                            state = gutterListState,
                            userScrollEnabled = false,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .width(gutterWidth)
                                .fillMaxHeight()
                                .background(palette.surface)
                        ) {
                            items(count = lineCount, key = { it }) { index ->
                                val itemHeightDp = if (lineWrap && textLayoutResult != null && index in lineStartOffsets.indices) {
                                    val layout = textLayoutResult!!
                                    val startOffset = lineStartOffsets[index].coerceIn(0, text.length)
                                    val endOffset = if (index + 1 < lineStartOffsets.size) {
                                        (lineStartOffsets[index + 1] - 1).coerceIn(startOffset, text.length)
                                    } else {
                                        text.length
                                    }
                                    val firstVisual = layout.getLineForOffset(startOffset)
                                    val lastVisual = layout.getLineForOffset(endOffset)
                                    val px = (layout.getLineBottom(lastVisual) - layout.getLineTop(firstVisual))
                                        .coerceAtLeast(lineHeightPx)
                                    with(density) { px.toDp() }
                                } else {
                                    lineHeightDp
                                }

                                Box(
                                    modifier = Modifier.height(itemHeightDp),
                                    contentAlignment = Alignment.TopEnd
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        color = palette.textMuted,
                                        lineHeight = lineHeightSp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Divider between gutter and editor
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(palette.borderSubtle)
                        )

                        // Editable code surface
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(vScroll)
                                .then(if (!lineWrap) Modifier.horizontalScroll(hScroll) else Modifier)
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            BasicTextField(
                                value = textFieldValue,
                                onValueChange = { updateText(it) },
                                visualTransformation = visualTransformation,
                                onTextLayout = { textLayoutResult = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 200.dp),
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    color = palette.textPrimary,
                                    lineHeight = lineHeightSp
                                ),
                                cursorBrush = SolidColor(accent)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FindAndReplaceBar(
    query: String,
    onQueryChange: (String) -> Unit,
    replacement: String,
    onReplacementChange: (String) -> Unit,
    caseSensitive: Boolean,
    onToggleCaseSensitive: () -> Unit,
    matchCount: Int,
    activeIndex: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val counterLabel = if (query.isEmpty() || matchCount == 0) "0/0" else "${activeIndex + 1}/$matchCount"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(WarpRadius.sm))
                    .background(palette.background)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(WarpRadius.sm))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                if (query.isEmpty()) {
                    Text("Find…", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = palette.textPrimary
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Case-sensitive toggle
            Surface(
                color = if (caseSensitive) accent.copy(alpha = 0.2f) else palette.surfaceElevated,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, if (caseSensitive) accent else palette.borderSubtle),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleCaseSensitive)
            ) {
                Text(
                    "Aa",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (caseSensitive) accent else palette.textSecondary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)
                )
            }

            Text(
                counterLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (matchCount > 0) palette.textPrimary else palette.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            IconButton(onClick = onPrev, enabled = matchCount > 0, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onNext, enabled = matchCount > 0, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close find bar", modifier = Modifier.size(18.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(WarpRadius.sm))
                    .background(palette.background)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(WarpRadius.sm))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                if (replacement.isEmpty()) {
                    Text("Replace…", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                }
                BasicTextField(
                    value = replacement,
                    onValueChange = onReplacementChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = palette.textPrimary
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            TextButton(
                onClick = onReplace,
                enabled = matchCount > 0,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text("Replace", style = MaterialTheme.typography.labelMedium)
            }
            TextButton(
                onClick = onReplaceAll,
                enabled = matchCount > 0,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text("All", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    HorizontalDivider(color = palette.borderSubtle)
}

// -------------------------------------------------------------------------------------------------
// 11. BINARY / GENERIC VIEWER
// -------------------------------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BinaryTabViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = viewerTopBarColors(),
                title = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Tab")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(palette.background)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(file.name, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(formatSize(file.length()), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { openWithSystem(context, file) }) {
                    Text("Open in App")
                }
                Button(onClick = { shareFile(context, file) }) {
                    Text("Share")
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// SYNTAX HIGHLIGHTING ENGINE (Powered by single-pass tokenizeSyntax)
// -------------------------------------------------------------------------------------------------
data class SyntaxHighlightColors(
    val keyword: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val type: Color,
    val function: Color,
    val annotation: Color
)

private fun syntaxColorsFromPalette(palette: WarpPalette, accent: Color): SyntaxHighlightColors =
    SyntaxHighlightColors(
        keyword = palette.error,
        string = palette.success,
        number = palette.info,
        comment = palette.textMuted,
        type = palette.warning,
        function = accent,
        annotation = palette.warning
    )

private fun defaultSyntaxColors(): SyntaxHighlightColors =
    syntaxColorsFromPalette(CuratedThemes.WarmDark, CuratedThemes.WarmDark.defaultAccent)

class CodeSyntaxTransformation(
    private val ext: String,
    private val colors: SyntaxHighlightColors = defaultSyntaxColors()
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        return TransformedText(highlightSyntax(text.text, ext, colors), OffsetMapping.Identity)
    }
}

private class EditorSyntaxTransformation(
    private val ext: String,
    private val colors: SyntaxHighlightColors,
    private val searchMatches: List<TextMatch> = emptyList(),
    private val activeMatchIndex: Int = -1,
    private val matchHighlightColor: Color = Color.Unspecified,
    private val activeMatchHighlightColor: Color = Color.Unspecified
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = highlightSyntaxInternal(
            code = text.text,
            ext = ext,
            colors = colors,
            searchMatches = searchMatches,
            activeMatchIndex = activeMatchIndex,
            matchHighlightColor = matchHighlightColor,
            activeMatchHighlightColor = activeMatchHighlightColor
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

fun highlightSyntax(code: String, ext: String): AnnotatedString =
    highlightSyntax(code, ext, defaultSyntaxColors())

fun highlightSyntax(
    code: String,
    ext: String,
    colors: SyntaxHighlightColors
): AnnotatedString = highlightSyntaxInternal(code, ext, colors)

internal fun highlightSyntaxInternal(
    code: String,
    ext: String,
    colors: SyntaxHighlightColors,
    searchMatches: List<TextMatch> = emptyList(),
    activeMatchIndex: Int = -1,
    matchHighlightColor: Color = Color.Unspecified,
    activeMatchHighlightColor: Color = Color.Unspecified
): AnnotatedString {
    val builder = AnnotatedString.Builder(code)
    val tokens = tokenizeSyntax(code, ext)
    for (token in tokens) {
        val style = when (token.type) {
            SyntaxTokenType.KEYWORD -> SpanStyle(color = colors.keyword, fontWeight = FontWeight.Bold)
            SyntaxTokenType.TYPE -> SpanStyle(color = colors.type)
            SyntaxTokenType.FUNCTION -> SpanStyle(color = colors.function)
            SyntaxTokenType.STRING -> SpanStyle(color = colors.string)
            SyntaxTokenType.NUMBER -> SpanStyle(color = colors.number)
            SyntaxTokenType.COMMENT -> SpanStyle(color = colors.comment, fontStyle = FontStyle.Italic)
            SyntaxTokenType.ANNOTATION -> SpanStyle(color = colors.annotation)
        }
        builder.addStyle(style, token.start, token.end)
    }

    if (searchMatches.isNotEmpty() && matchHighlightColor != Color.Unspecified) {
        val maxLen = code.length
        searchMatches.forEachIndexed { idx, match ->
            val start = match.start.coerceIn(0, maxLen)
            val end = match.end.coerceIn(start, maxLen)
            if (start < end) {
                val bg = if (idx == activeMatchIndex && activeMatchHighlightColor != Color.Unspecified) {
                    activeMatchHighlightColor
                } else {
                    matchHighlightColor
                }
                builder.addStyle(SpanStyle(background = bg), start, end)
            }
        }
    }

    return builder.toAnnotatedString()
}

private fun Color.toCssHex(): String {
    val r = (red * 255f).roundToInt().coerceIn(0, 255)
    val g = (green * 255f).roundToInt().coerceIn(0, 255)
    val b = (blue * 255f).roundToInt().coerceIn(0, 255)
    return String.format("#%02x%02x%02x", r, g, b)
}

// -------------------------------------------------------------------------------------------------
// EXTERNAL INTENT HELPERS
// -------------------------------------------------------------------------------------------------

/**
 * Launches an external editor (via [Intent.ACTION_EDIT] with read+write URI grants)
 * or falls back to [Intent.ACTION_VIEW]. Returns false cleanly if [FileProvider]
 * rejects the path or no activity can handle the file.
 */
fun openExternalEditor(context: Context, file: File): Boolean {
    val uri: Uri = try {
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    } catch (_: IllegalArgumentException) {
        Toast.makeText(
            context,
            "Cannot share ${file.name}: path is outside exposed storage",
            Toast.LENGTH_SHORT
        ).show()
        return false
    } catch (e: Exception) {
        Toast.makeText(context, "Cannot open ${file.name}: ${e.message}", Toast.LENGTH_SHORT).show()
        return false
    }

    val ext = file.extension.lowercase()
    val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        ?: when (categorizeFile(file)) {
            FileCategory.CODE_TEXT, FileCategory.MARKDOWN, FileCategory.HTML -> "text/plain"
            else -> "*/*"
        }

    val editIntent = Intent(Intent.ACTION_EDIT).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        if (editIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(editIntent)
            return true
        }
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }

    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        if (viewIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(viewIntent)
            true
        } else {
            Toast.makeText(context, "No external app found for ${file.name}", Toast.LENGTH_SHORT).show()
            false
        }
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No external app found for ${file.name}", Toast.LENGTH_SHORT).show()
        false
    } catch (e: Exception) {
        Toast.makeText(context, "Cannot open ${file.name}: ${e.message}", Toast.LENGTH_SHORT).show()
        false
    }
}

private fun openWithSystem(context: Context, file: File) {
    try {
        val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Open ${file.name}"))
    } catch (e: Exception) {
        Toast.makeText(context, "Cannot open: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun shareFile(context: Context, file: File) {
    try {
        val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
    } catch (e: Exception) {
        Toast.makeText(context, "Cannot share: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
