package com.sshterm.ui.sftp

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.data.Host
import com.sshterm.ui.theme.Palette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SftpScreen(
    host: Host,
    onBack: () -> Unit,
) {
    val vm: SftpViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
        key = "sftp-${host.id}",
        factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                SftpViewModel(host) as T
        },
    )
    val path by vm.path.collectAsState()
    val entries by vm.entries.collectAsState()
    val loading by vm.loading.collectAsState()
    val busy by vm.busy.collectAsState()
    val error by vm.error.collectAsState()
    val context = LocalContext.current

    var showNewFolder by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SftpEntry?>(null) }
    var confirmDelete by remember { mutableStateOf<SftpEntry?>(null) }

    // Upload: pick a local file, stream to current remote dir.
    val uploadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val name = displayName(context, uri)
            val input = context.contentResolver.openInputStream(uri)
            if (input != null) vm.upload(name, input)
        }
    }

    // Download: pick a save location, stream the remote file there.
    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri: Uri? ->
        val pending = pendingDownload
        pendingDownload = null
        if (uri != null && pending != null) {
            val out = context.contentResolver.openOutputStream(uri)
            if (out != null) vm.download(pending, out)
        }
    }

    Column(Modifier.fillMaxSize().background(Palette.canvas)) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Palette.foreground)
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(host.name, color = Palette.foreground, fontWeight = FontWeight.W700, fontSize = 16.sp)
                Text("SFTP · ${host.username}@${host.host}", color = Palette.subtle, fontSize = 12.sp)
            }
            IconButton(onClick = { uploadLauncher.launch(arrayOf("*/*")) }) {
                Icon(Icons.Rounded.Upload, "Upload", tint = Palette.foreground)
            }
            IconButton(onClick = { showNewFolder = true }) {
                Icon(Icons.Rounded.CreateNewFolder, "New folder", tint = Palette.foreground)
            }
        }

        // Path bar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(Palette.panel, RoundedCornerShape(10.dp))
                .border(BorderStroke(1.dp, Palette.hairline), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.goRoot() }, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Rounded.PushPin, "Root", tint = Palette.muted, modifier = Modifier.size(16.dp))
            }
            Text(path, color = Palette.muted, fontFamily = FontFamily.Monospace, fontSize = 13.sp, maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (path != "." && path != "/") {
                TextButton(onClick = { vm.goUp() }) { Text("Up", color = Palette.accent, fontSize = 12.sp) }
            }
        }

        Spacer(Modifier.height(10.dp))

        Box(Modifier.weight(1f)) {
            when {
                loading -> CircularProgressIndicator(
                    Modifier.align(Alignment.Center),
                    color = Palette.accent,
                    strokeWidth = 2.dp,
                )
                error != null -> ErrorPane(error!!) { vm.refresh() }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(entries, key = { it.path }) { entry ->
                        SftpRow(
                            entry = entry,
                            onOpen = { vm.open(entry) },
                            onDownload = {
                                pendingDownload = entry
                                downloadLauncher.launch(entry.name)
                            },
                            onRename = { renaming = entry },
                            onDelete = { confirmDelete = entry },
                        )
                    }
                }
            }
        }
    }

    // Overlays
    if (showNewFolder) {
        com.sshterm.ui.components.TextInputDialog(
            title = "New folder",
            label = "Folder name",
            initial = "",
            confirm = "Create",
        ) { name ->
            if (name.isNotBlank()) vm.mkdir(name) {}
            showNewFolder = false
        }
    }
    renaming?.let { entry ->
        com.sshterm.ui.components.TextInputDialog(
            title = "Rename",
            label = "New name",
            initial = entry.name,
            confirm = "Rename",
        ) { name ->
            if (name.isNotBlank() && name != entry.name) vm.rename(entry, name)
            renaming = null
        }
    }
    confirmDelete?.let { entry ->
        com.sshterm.ui.components.ConfirmDialog(
            title = if (entry.isDirectory) "Delete folder" else "Delete file",
            message = "Delete \"${entry.name}\"? This cannot be undone.",
            confirmLabel = "Delete",
        ) {
            vm.delete(entry)
            confirmDelete = null
        }
    }
    if (busy) {
        Box(
            Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = Palette.accent, strokeWidth = 2.dp)
        }
    }
}

private var pendingDownload: SftpEntry? = null

@Composable
private fun SftpRow(
    entry: SftpEntry,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).background(Palette.panelElevated, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.Description,
                null,
                tint = if (entry.isDirectory) Palette.accent else Palette.muted,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.name, color = Palette.foreground, fontSize = 14.sp, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (entry.isDirectory) {
                    Text("folder", color = Palette.subtle, fontSize = 11.sp)
                } else {
                    Text(formatSize(entry.size), color = Palette.subtle, fontSize = 11.sp)
                    Text(formatTime(entry.mtime), color = Palette.subtle, fontSize = 11.sp)
                }
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.MoreVert, "Menu", tint = Palette.subtle, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (!entry.isDirectory) {
                    DropdownMenuItem(
                        text = { Text("Download", color = Palette.foreground) },
                        leadingIcon = { Icon(Icons.Rounded.Download, null, tint = Palette.muted) },
                        onClick = { menuOpen = false; onDownload() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Rename", color = Palette.foreground) },
                    leadingIcon = { Icon(Icons.Rounded.DriveFileMove, null, tint = Palette.muted) },
                    onClick = { menuOpen = false; onRename() },
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = Palette.danger) },
                    leadingIcon = { Icon(Icons.Rounded.Description, null, tint = Palette.danger) },
                    onClick = { menuOpen = false; onDelete() },
                )
            }
        }
    }
}

@Composable
private fun ErrorPane(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("Could not load directory", color = Palette.foreground, fontWeight = FontWeight.W700, fontSize = 16.sp)
        Spacer(Modifier.height(6.dp))
        Text(message, color = Palette.muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onRetry) { Text("Retry", color = Palette.accent) }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024 * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    else -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
}

private fun formatTime(mtime: Long): String =
    if (mtime <= 0) "" else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(mtime * 1000))

private fun displayName(context: android.content.Context, uri: Uri): String {
    var name = uri.lastPathSegment ?: "upload.bin"
    // Trim content://... query params
    if (name.contains('/')) name = name.substringAfterLast('/')
    name = name.substringAfterLast(':')
    return name.ifBlank { "upload.bin" }
}
