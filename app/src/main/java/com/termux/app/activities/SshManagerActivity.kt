package com.termux.app.activities

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.betermux.compose.BeTermuxComposeTheme
import com.betermux.features.BeTermuxSettings
import com.betermux.features.SshProfile
import com.betermux.features.SshProfileStore
import com.betermux.theme.WarpBackground
import com.betermux.theme.WarpCard
import com.betermux.theme.WarpTopBar

/**
 * SSH connection / port-forward profile manager.
 *
 * Compose migration of the former View-based screen (Phase 1). The data model
 * ([SshProfile] / [SshProfileStore]) is unchanged Java and reused as-is.
 */
class SshManagerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BeTermuxComposeTheme(this) {
                SshManagerScreen(
                    onBack = { finish() },
                    onConnect = { profile ->
                        val command = try {
                            profile.buildCommand() + "\n"
                        } catch (e: IllegalArgumentException) {
                            Toast.makeText(
                                this,
                                e.message ?: "Invalid SSH profile",
                                Toast.LENGTH_LONG,
                            ).show()
                            return@SshManagerScreen
                        }
                        BeTermuxSettings.setPendingCommand(this, command)
                        finish()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SshManagerScreen(
    onBack: () -> Unit,
    onConnect: (SshProfile) -> Unit,
) {
    val context = LocalContext.current
    val profiles = remember { mutableStateListOf<SshProfile>().apply { addAll(SshProfileStore.load()) } }
    val loadFailed = remember { SshProfileStore.isLastLoadFailed() }

    LaunchedEffect(loadFailed) {
        if (loadFailed) {
            Toast.makeText(
                context,
                "Could not load SSH profiles; saving is disabled to protect existing data.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    // Dialog state
    var editorProfile by remember { mutableStateOf<SshProfile?>(null) } // profile being edited
    var showEditor by remember { mutableStateOf(false) }                // true while add/edit dialog open
    var connectTarget by remember { mutableStateOf<SshProfile?>(null) }
    var deleteTarget by remember { mutableStateOf<SshProfile?>(null) }

    fun persist(updated: List<SshProfile>): Boolean {
        val saved = SshProfileStore.save(updated.toMutableList())
        if (!saved) {
            val msg = if (SshProfileStore.isLastLoadFailed()) {
                "Saving disabled: existing ssh-profiles.json failed to load."
            } else {
                "Failed to save SSH profiles."
            }
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
        return saved
    }

    WarpBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            if (profiles.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Filled.Computer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "No SSH profiles yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Tap the + button in the top right to save connection hosts and port-forwarding profiles",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 88.dp,
                            bottom = 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(profiles, key = { it.id }) { profile ->
                            ProfileCard(
                                profile = profile,
                                onClick = { connectTarget = profile },
                                onEdit = { editorProfile = profile; showEditor = true },
                                onDelete = { deleteTarget = profile },
                            )
                        }
                    }
                }
                WarpTopBar(
                    title = "SSH Manager",
                    onBack = onBack,
                    modifier = Modifier.align(Alignment.TopCenter),
                    actions = {
                        IconButton(onClick = { editorProfile = null; showEditor = true }) {
                            Icon(Icons.Filled.Add, contentDescription = "Add profile")
                        }
                    },
                )
        }
    }

    // Add / edit form
    if (showEditor) {
        SshEditorDialog(
            existing = editorProfile,
            onDismiss = { showEditor = false },
            onSave = { result ->
                val updated = profiles.toMutableList()
                val existing = editorProfile
                if (existing == null) {
                    updated.add(result)
                } else {
                    val idx = updated.indexOfFirst { it.id == existing.id }
                    if (idx >= 0) updated[idx] = result else updated.add(result)
                }
                if (persist(updated)) {
                    if (existing == null) {
                        profiles.add(result)
                    } else {
                        val idx = profiles.indexOfFirst { it.id == existing.id }
                        if (idx >= 0) profiles[idx] = result else profiles.add(result)
                    }
                    showEditor = false
                }
            },
        )
    }

    // Connect confirmation
    connectTarget?.let { profile ->
        val tunnel = profile.tunnelLabel()
        AlertDialog(
            onDismissRequest = { connectTarget = null },
            title = { Text("Connect to ${profile.nickname}") },
            text = {
                Text(profile.displayLabel() + (if (tunnel != null) "\nTunnel: $tunnel" else ""))
            },
            confirmButton = {
                TextButton(onClick = { connectTarget = null; onConnect(profile) }) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { connectTarget = null }) { Text("Cancel") }
            },
        )
    }

    // Delete confirmation
    deleteTarget?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Profile") },
            text = { Text("Delete \"${profile.nickname}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    val updated = profiles.toMutableList().apply { remove(profile) }
                    if (persist(updated)) {
                        profiles.remove(profile)
                    }
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ProfileCard(
    profile: SshProfile,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    WarpCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    profile.nickname,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    profile.displayLabel(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                profile.tunnelLabel()?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Tunnel: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = "Edit profile",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Delete profile",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SshEditorDialog(
    existing: SshProfile?,
    onDismiss: () -> Unit,
    onSave: (SshProfile) -> Unit,
) {
    var nickname by remember { mutableStateOf(existing?.nickname ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var port by remember { mutableStateOf((existing?.port ?: 22).toString()) }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    var keyPath by remember { mutableStateOf(existing?.keyPath ?: "") }

    var tunnelEnabled by remember { mutableStateOf(existing?.tunnelEnabled ?: false) }
    var tunnelRemote by remember { mutableStateOf("remote" == existing?.tunnelType) }
    var localPort by remember { mutableStateOf((existing?.tunnelLocalPort ?: 8080).toString()) }
    var remoteHost by remember { mutableStateOf(existing?.tunnelRemoteHost ?: "localhost") }
    var remotePort by remember { mutableStateOf((existing?.tunnelRemotePort ?: 8080).toString()) }

    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing != null) "Edit Profile" else "Add SSH Profile") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(nickname, { nickname = it }, label = { Text("Nickname") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(host, { host = it }, label = { Text("Host") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(port, { port = it }, label = { Text("Port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(keyPath, { keyPath = it }, label = { Text("Private key path (blank = password)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Port forwarding", modifier = Modifier.weight(1f))
                    Switch(checked = tunnelEnabled, onCheckedChange = { tunnelEnabled = it })
                }

                if (tunnelEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !tunnelRemote, onClick = { tunnelRemote = false })
                        Text("Local (-L)", modifier = Modifier.clickable { tunnelRemote = false })
                        Spacer(Modifier.height(0.dp))
                        RadioButton(selected = tunnelRemote, onClick = { tunnelRemote = true })
                        Text("Remote (-R)", modifier = Modifier.clickable { tunnelRemote = true })
                    }
                    OutlinedTextField(localPort, { localPort = it }, label = { Text("Local port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(remoteHost, { remoteHost = it }, label = { Text("Remote host") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(remotePort, { remotePort = it }, label = { Text("Remote port") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (nickname.isBlank() || host.isBlank() || username.isBlank()) {
                    error = "Nickname, host, and username are required"
                    return@TextButton
                }
                val candidate = SshProfile()
                if (existing != null) candidate.id = existing.id
                candidate.nickname = nickname.trim()
                candidate.host = host.trim()
                candidate.port = port.trim().toIntOrNull() ?: 22
                candidate.username = username.trim()
                candidate.keyPath = keyPath.trim()
                candidate.tunnelEnabled = tunnelEnabled
                candidate.tunnelType = if (tunnelRemote) "remote" else "local"
                candidate.tunnelLocalPort = localPort.trim().toIntOrNull() ?: 8080
                candidate.tunnelRemoteHost = remoteHost.trim()
                candidate.tunnelRemotePort = remotePort.trim().toIntOrNull() ?: 8080
                try {
                    candidate.validate()
                } catch (e: IllegalArgumentException) {
                    error = e.message ?: "Invalid SSH profile"
                    return@TextButton
                }
                onSave(candidate)
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
