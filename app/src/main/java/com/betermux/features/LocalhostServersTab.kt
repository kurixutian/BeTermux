package com.betermux.features

import android.content.Context
import android.widget.Toast
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import com.betermux.workspace.ProjectWorkspace
import com.betermux.workspace.WorkspaceManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.betermux.compose.BeTermuxComposeTheme
import com.betermux.theme.LocalWarpPalette
import com.betermux.theme.WarpBackground
import com.betermux.theme.WarpCard
import com.betermux.theme.WarpRadius
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.function.BiConsumer
import java.util.function.Consumer
import java.util.function.Supplier

object LocalhostServersBridge {
    private val visibilityStates = java.util.WeakHashMap<ComposeView, androidx.compose.runtime.MutableState<Boolean>>()

    @JvmStatic
    fun setVisible(composeView: ComposeView?, visible: Boolean) {
        if (composeView == null) return
        val state = synchronized(visibilityStates) { visibilityStates[composeView] }
        state?.value = visible
    }

    @JvmStatic
    fun detach(composeView: ComposeView?) {
        if (composeView == null) return
        synchronized(visibilityStates) { visibilityStates.remove(composeView) }
    }

    @JvmStatic
    fun attachTo(
        composeView: ComposeView,
        context: Context,
        onOpenUrl: Consumer<String>,
        onServersChanged: Consumer<List<LocalhostServerManager.LocalhostServer>>? = null,
        onClose: Runnable? = null,
        onStartServer: BiConsumer<String, Int>? = null,
        defaultProjectPath: Supplier<String>? = null,
    ) {
        val visibleState = mutableStateOf(true)
        synchronized(visibilityStates) { visibilityStates[composeView] = visibleState }
        composeView.setContent {
            BeTermuxComposeTheme(context) {
                LocalhostServersTab(
                    onOpenUrl = { onOpenUrl.accept(it) },
                    onServersChanged = onServersChanged?.let { cb -> { list -> cb.accept(list) } },
                    onClose = onClose?.let { cb -> { cb.run() } },
                    onStartServer = onStartServer?.let { cb -> { path, port -> cb.accept(path, port) } },
                    defaultProjectPath = defaultProjectPath?.let { sup -> { sup.get() } },
                    isVisible = visibleState.value,
                )
            }
        }
    }
}

/**
 * In-tab Localhost manager screen embedded inside TermuxActivity.
 * Shows live listening development ports with process/PID details,
 * one-tap browser launch, server stop actions, and starting a static
 * file server (python -m http.server) for a project folder on a chosen port.
 */
@Composable
fun LocalhostServersTab(
    onOpenUrl: (String) -> Unit,
    onServersChanged: ((List<LocalhostServerManager.LocalhostServer>) -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    onStartServer: ((String, Int) -> Unit)? = null,
    defaultProjectPath: (() -> String)? = null,
    isVisible: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var servers by remember { mutableStateOf<List<LocalhostServerManager.LocalhostServer>>(emptyList()) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    var isAutoRefreshing by remember { mutableStateOf(false) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var stoppingPort by remember { mutableStateOf<Int?>(null) }
    var serverToStop by remember { mutableStateOf<LocalhostServerManager.LocalhostServer?>(null) }
    var scanError by remember { mutableStateOf<String?>(null) }
    val palette = LocalWarpPalette.current
    var showStartDialog by remember { mutableStateOf(false) }
    var startPath by remember { mutableStateOf("") }
    var startPort by remember { mutableStateOf("") }
    val workspaceState by WorkspaceManager.state.collectAsState()
    var portConfigVersion by remember { mutableStateOf(0) }
    var editingWorkspace by remember { mutableStateOf<ProjectWorkspace?>(null) }
    var editingPortText by remember { mutableStateOf("") }

    suspend fun reload(isManual: Boolean) {
        if (isManual) {
            if (isManualRefreshing) return
            isManualRefreshing = true
            scanError = null
        } else {
            if (isManualRefreshing || isAutoRefreshing) return
            isAutoRefreshing = true
            if (!hasLoadedOnce) scanError = null
        }
        try {
            val latest = withContext(Dispatchers.IO) { LocalhostServerManager.scanServers() }
            servers = latest
            scanError = null
            onServersChanged?.invoke(latest)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            scanError = e.message ?: "Failed to scan servers"
        } finally {
            hasLoadedOnce = true
            if (isManual) {
                isManualRefreshing = false
            } else {
                isAutoRefreshing = false
            }
        }
    }

    LaunchedEffect(isVisible, lifecycleOwner) {
        if (!isVisible) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                reload(isManual = false)
                delay(2500L)
            }
        }
    }

    WarpBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Embedded header without statusBarsPadding(): activity_termux.xml owns root window insets.
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = palette.surface,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                        ) {
                            Text(
                                text = "Localhost",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (servers.isEmpty()) "No active servers" else "${servers.size} live",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onStartServer != null) {
                                IconButton(
                                    onClick = {
                                        val base = defaultProjectPath?.invoke() ?: ""
                                        startPath = base
                                        val remembered = BeTermuxSettings.getLocalhostPort(context, base)
                                        startPort = (if (remembered > 0) remembered else 8000).toString()
                                        showStartDialog = true
                                    },
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Start localhost server")
                                }
                            }
                            IconButton(
                                onClick = { scope.launch { reload(isManual = true) } },
                                enabled = !isManualRefreshing,
                            ) {
                                if (isManualRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh servers")
                                }
                            }
                            if (onClose != null) {
                                IconButton(onClick = onClose) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close tab")
                                }
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = palette.borderSubtle)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                    val error = scanError
                    if (error != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 28.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Filled.Error,
                                contentDescription = "Server scan error",
                                tint = palette.error,
                                modifier = Modifier.size(44.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Server scan failed",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = { scope.launch { reload(isManual = true) } },
                                enabled = !isManualRefreshing,
                            ) {
                                Text("Retry")
                            }
                        }
                    } else if (servers.isEmpty() && workspaceState.workspaces.isEmpty() && hasLoadedOnce && !isManualRefreshing) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 28.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Filled.Dns,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(44.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "No localhost servers running",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Tap + to start a file server for a project folder, or start one in any terminal tab (e.g. npm run dev, vite, python -m http.server) to open or stop it here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (servers.isNotEmpty()) {
                                item(key = "hdr_active") {
                                    Text(
                                        "ACTIVE SERVERS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            items(servers, key = { "${it.port}:${it.pid ?: -1}" }) { server ->
                                val isStopping = stoppingPort == server.port
                                WarpCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(LocalWarpPalette.current.success),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    ":${server.port}",
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                                Text(
                                                    server.processName,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (server.pid != null) {
                                                    Text(
                                                        "PID ${server.pid}",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontSize = 10.sp,
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                } else {
                                                    Text(
                                                        "unattributed",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontSize = 10.sp,
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            if (server.commandLine.isNotBlank()) {
                                                Spacer(Modifier.height(3.dp))
                                                Text(
                                                    server.commandLine,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.sp,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        FilledTonalButton(
                                            onClick = { onOpenUrl("http://127.0.0.1:${server.port}") },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp),
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = "Open in browser",
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Open", fontSize = 12.sp)
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Button(
                                            enabled = !isStopping && server.isKillable,
                                            onClick = { serverToStop = server },
                                            shape = RoundedCornerShape(WarpRadius.md),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = palette.error.copy(alpha = 0.22f),
                                                contentColor = palette.error,
                                                disabledContainerColor = palette.surfaceInteractive,
                                                disabledContentColor = palette.textMuted,
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.height(34.dp),
                                        ) {
                                            Icon(
                                                Icons.Filled.Stop,
                                                contentDescription = "Stop server",
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isStopping) "Stopping" else "Stop", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                            if (workspaceState.workspaces.isNotEmpty()) {
                                item(key = "hdr_projects") {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "PROJECT PORTS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                                    )
                                }
                                items(workspaceState.workspaces, key = { "ws_${it.id}" }) { ws ->
                                    val assignedPort = remember(ws.rootPath, portConfigVersion) {
                                        BeTermuxSettings.getLocalhostPort(context, ws.rootPath)
                                    }
                                    val liveMatch = servers.firstOrNull { it.port == assignedPort }
                                    WarpCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (liveMatch != null) palette.success
                                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                    ),
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    Text(
                                                        ws.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        if (assignedPort in 1024..65535) ":$assignedPort" else "No port",
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                        color = if (assignedPort in 1024..65535) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Text(
                                                    ws.rootPath,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.sp,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    editingWorkspace = ws
                                                    editingPortText = if (assignedPort in 1024..65535) assignedPort.toString() else ""
                                                },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(
                                                    Icons.Filled.Edit,
                                                    contentDescription = "Assign port for ${ws.name}",
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            if (liveMatch != null) {
                                                Spacer(Modifier.width(4.dp))
                                                FilledTonalButton(
                                                    onClick = { onOpenUrl("http://127.0.0.1:${liveMatch.port}") },
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    modifier = Modifier.height(34.dp),
                                                ) {
                                                    Text("Open", fontSize = 12.sp)
                                                }
                                            } else if (assignedPort in 1024..65535 && onStartServer != null) {
                                                Spacer(Modifier.width(4.dp))
                                                FilledTonalButton(
                                                    onClick = { onStartServer(ws.rootPath, assignedPort) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                    modifier = Modifier.height(34.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Filled.PlayArrow,
                                                        contentDescription = "Start server",
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Start", fontSize = 12.sp)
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

            serverToStop?.let { target ->
                val dialogShape = RoundedCornerShape(WarpRadius.lg)
                val buttonShape = RoundedCornerShape(WarpRadius.md)
                AlertDialog(
                    onDismissRequest = { serverToStop = null },
                    shape = dialogShape,
                    containerColor = palette.surfaceElevated,
                    titleContentColor = palette.textPrimary,
                    textContentColor = palette.textSecondary,
                    title = {
                        Text(
                            "Stop server on :${target.port}?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Process: ${target.processName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                "PID: ${target.pid ?: "unknown"}  ·  Port: ${target.port}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                color = palette.textSecondary,
                            )
                            if (target.commandLine.isNotBlank()) {
                                Text(
                                    target.commandLine,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                    ),
                                    color = palette.textSecondary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            shape = buttonShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            onClick = {
                                serverToStop = null
                                stoppingPort = target.port
                                scope.launch {
                                    val stopped = withContext(Dispatchers.IO) {
                                        LocalhostServerManager.stopServer(target)
                                    }
                                    stoppingPort = null
                                    if (stopped) {
                                        Toast.makeText(
                                            context,
                                            "Stopped :${target.port} (${target.processName})",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        delay(180L)
                                        reload(isManual = true)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Could not stop :${target.port} (process changed or exited)",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        ) {
                            Text("Stop Server")
                        }
                    },
                    dismissButton = {
                        FilledTonalButton(
                            shape = buttonShape,
                            onClick = { serverToStop = null },
                        ) {
                            Text("Cancel")
                        }
                    },
                )
            }
            if (showStartDialog && onStartServer != null) {
                val portNum = startPort.toIntOrNull()
                val valid = startPath.isNotBlank() && portNum != null && portNum in 1024..65535
                AlertDialog(
                    onDismissRequest = { showStartDialog = false },
                    title = { Text("Start local server") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (workspaceState.workspaces.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    workspaceState.workspaces.forEach { ws ->
                                        FilterChip(
                                            selected = startPath.trim() == ws.rootPath,
                                            onClick = {
                                                startPath = ws.rootPath
                                                val remembered = BeTermuxSettings.getLocalhostPort(context, ws.rootPath)
                                                startPort = (if (remembered in 1024..65535) remembered else 8000).toString()
                                            },
                                            label = { Text(ws.name, maxLines = 1) },
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = startPath,
                                onValueChange = {
                                    startPath = it
                                    val remembered = BeTermuxSettings.getLocalhostPort(context, it.trim())
                                    if (remembered > 0) startPort = remembered.toString()
                                },
                                label = { Text("Project folder") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = startPort,
                                onValueChange = { startPort = it.filter(Char::isDigit) },
                                label = { Text("Port") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                supportingText = { Text("1024–65535 · serves the folder via python http.server") },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            enabled = valid,
                            onClick = {
                                val trimmed = startPath.trim()
                                BeTermuxSettings.setLocalhostPort(context, trimmed, portNum!!)
                                portConfigVersion++
                                onStartServer(trimmed, portNum)
                                showStartDialog = false
                            },
                        ) {
                            Text("Start")
                        }
                    },
                    dismissButton = {
                        FilledTonalButton(onClick = { showStartDialog = false }) {
                            Text("Cancel")
                        }
                    },
                )
            }
            editingWorkspace?.let { ws ->
                val parsed = editingPortText.toIntOrNull()
                val valid = editingPortText.isEmpty() || (parsed != null && parsed in 1024..65535)
                AlertDialog(
                    onDismissRequest = { editingWorkspace = null },
                    title = { Text("Port for ${ws.name}") },
                    text = {
                        OutlinedTextField(
                            value = editingPortText,
                            onValueChange = { editingPortText = it.filter(Char::isDigit) },
                            label = { Text("Fixed Port (1024–65535)") },
                            placeholder = { Text("e.g. 5173") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            supportingText = { Text("Saved per project even when stopped. Leave blank to clear.") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    confirmButton = {
                        Button(
                            enabled = valid,
                            onClick = {
                                BeTermuxSettings.setLocalhostPort(context, ws.rootPath, parsed ?: -1)
                                portConfigVersion++
                                editingWorkspace = null
                            },
                        ) {
                            Text("Save")
                        }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (editingPortText.isNotEmpty()) {
                                TextButton(onClick = {
                                    BeTermuxSettings.setLocalhostPort(context, ws.rootPath, -1)
                                    portConfigVersion++
                                    editingWorkspace = null
                                }) {
                                    Text("Clear")
                                }
                            }
                            FilledTonalButton(onClick = { editingWorkspace = null }) {
                                Text("Cancel")
                            }
                        }
                    },
                )
            }
        }
}
