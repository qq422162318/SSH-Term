package com.sshterm

import android.os.Bundle
import java.security.Security
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sshterm.data.Host
import com.sshterm.data.HostRepository
import com.sshterm.ui.hosts.HostFormScreen
import com.sshterm.ui.hosts.HostsScreen
import com.sshterm.ui.hosts.HostsViewModel
import com.sshterm.ui.terminal.TerminalScreen
import com.sshterm.ui.theme.SshTermTheme
import com.sshterm.util.ClipboardHelper
import com.sshterm.util.CrashLogger

class MainActivity : androidx.fragment.app.FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLogger.init(this)
        ensureFullBouncyCastle()
        ClipboardHelper.init(this)
        com.sshterm.data.SettingsStore.init(this)
        com.sshterm.fido.FidoBridge.init(this)
        requestNotificationPermission()
        setContent {
            SshTermTheme {
                val lockEnabled = com.sshterm.data.SettingsStore.settings.appLockEnabled
                val unlocked = !lockEnabled || com.sshterm.ui.lock.AppLockController.isUnlocked
                if (unlocked) {
                    AppNav()
                } else {
                    com.sshterm.ui.lock.LockScreen()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Sessions live in SessionsManager and are deliberately *not* closed
        // here. The keep-alive foreground service owns them now, and tearing
        // them down on every activity destroy (config change, task removal,
        // system reclaim) is what made returning to the app reconnect. They are
        // closed by the tab's close button or by the notification action.
        com.sshterm.fido.FidoBridge.shutdown()
    }

    /**
     * The keep-alive service posts a silent notification; without this the
     * notification is suppressed on Android 13+ (the service still runs, but the
     * user gets no indication that a session is being held open).
     */
    private fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
        val granted = checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) return
        runCatching { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1) }
    }
}

/**
 * Android ships a *stripped* BouncyCastle provider under the name "BC" that
 * lacks X25519 and EC. sshj's SecurityUtils picks provider "BC" whenever it
 * finds KeyAgreement/ECDH there (which the stripped BC does have), then dies
 * on "no such algorithm:EC for provider BC" the moment it needs an EC key.
 *
 * The fix is to replace "BC" with the full bcprov (which has X25519 + EC)
 * BEFORE sshj first touches its SecurityUtils (i.e. before any connect).
 * insertProviderAt does not reliably replace an existing provider on Android,
 * so we remove then add. Verified: if EC is still missing we log it so the
 * failure is visible instead of silently swallowing the problem.
 */
private fun ensureFullBouncyCastle() {
    try {
        val full = org.bouncycastle.jce.provider.BouncyCastleProvider()
        Security.removeProvider("BC")
        val pos = Security.insertProviderAt(full, 1)
        if (pos == -1) {
            Security.addProvider(full)
        }
        // Sanity check: the full BC must actually be the one answering "EC".
        val bc = Security.getProvider("BC")
        val hasEC = bc?.getService("KeyPairGenerator", "EC") != null ||
            bc?.getService("KeyFactory", "EC") != null
        if (!hasEC) {
            com.sshterm.util.CrashLogger.log(
                "sshterm-bc.log",
                "EC still unavailable after BC replacement; provider=${bc?.javaClass?.name}\n",
            )
        }
    } catch (e: Throwable) {
        com.sshterm.util.CrashLogger.log(
            "sshterm-bc.log",
            "BC replacement failed: ${e.stackTraceToString()}\n",
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AppNav() {
    val context = LocalContext.current
    val viewModel: HostsViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                HostsViewModel(HostRepository(context)) as T
        },
    )

    var showForm by remember { mutableStateOf(false) }
    var editingHost by remember { mutableStateOf<Host?>(null) }
    var connectingHost by remember { mutableStateOf<Host?>(null) }
    var sftpHost by remember { mutableStateOf<Host?>(null) }
    var showAppearance by remember { mutableStateOf(false) }
    var showGlobalSnippets by remember { mutableStateOf(false) }
    var showTrustedKeys by remember { mutableStateOf(false) }
    var snippetsHost by remember { mutableStateOf<Host?>(null) }

    val hosts by viewModel.hosts.collectAsState()

    // Cold start after Android killed the process while the app was backgrounded:
    // SessionsManager is empty again, so re-open the terminal that was on screen
    // instead of dropping the user back on the host list (that list, followed by
    // a manual tap, is what "every return is a reconnect" looked like).
    var restoredLast by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(hosts) {
        if (restoredLast || hosts.isEmpty()) return@LaunchedEffect
        restoredLast = true
        val lastId = com.sshterm.ssh.SessionsManager.lastHostId(context) ?: return@LaunchedEffect
        hosts.firstOrNull { it.id == lastId }?.let { connectingHost = it }
    }

    // Hardware security-key auth: opens a USB/NFC transport and prompts for a
    // PIN via FidoBridge (which delegates to this activity).
    val securityKeyAuth = remember {
        com.sshterm.fido.SecurityKeyAuthenticator(
            opener = com.sshterm.fido.SkTransportOpener { com.sshterm.fido.FidoBridge.openTransport() },
            pinProvider = object : com.sshterm.fido.SkPinProvider {
                override fun requestPin(key: com.sshterm.fido.SkKey): CharArray? =
                    com.sshterm.fido.FidoBridge.promptPin(key)
                override fun onStatus(message: String) {
                    com.sshterm.fido.FidoBridge.status(message)
                }
            },
        )
    }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri: android.net.Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val raw = com.sshterm.util.FileStore.readUri(context, uri)
        if (raw == null) {
            android.widget.Toast.makeText(context, "Could not read backup file", android.widget.Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        val data = com.sshterm.data.BackupService.importBackup(raw)
        if (data == null) {
            android.widget.Toast.makeText(context, "Invalid backup file", android.widget.Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        // Merge hosts (imported overwrites same-id, keeps existing), restore theme + keys.
        val existingById = hosts.associateBy { it.id }
        val merged = hosts.map { existing -> data.hosts.firstOrNull { it.id == existing.id } ?: existing } +
            data.hosts.filter { it.id !in existingById }
        viewModel.replaceAll(merged)
        data.theme?.let { com.sshterm.data.SettingsStore.update(it) }
        if (data.trustedKeys.isNotEmpty()) {
            com.sshterm.data.SettingsStore.replaceTrustedKeys(
                (com.sshterm.data.SettingsStore.trustedKeys + data.trustedKeys).distinctBy { "${it.host}:${it.port}:${it.fingerprint}" },
            )
        }
        android.widget.Toast.makeText(
            context,
            "Imported ${data.hosts.size} host${if (data.hosts.size == 1) "" else "s"}, ${data.trustedKeys.size} keys",
            android.widget.Toast.LENGTH_LONG,
        ).show()
        showAppearance = false
    }

    fun exportBackup() {
        val json = com.sshterm.data.BackupService.exportBackup(
            hosts = hosts,
            settings = com.sshterm.data.SettingsStore.settings,
            trustedKeys = com.sshterm.data.SettingsStore.trustedKeys,
            includeSecrets = true,
        )
        val name = "sshterm-backup-${java.time.LocalDate.now()}.json"
        val ok = com.sshterm.util.FileStore.writeToDownloads(context, name, json)
        android.widget.Toast.makeText(
            context,
            if (ok) "Backup saved to Download/$name" else "Backup failed",
            android.widget.Toast.LENGTH_LONG,
        ).show()
        showAppearance = false
    }

    val inTerminal = connectingHost != null

    BackHandler(enabled = showAppearance || showTrustedKeys || snippetsHost != null || showGlobalSnippets || sftpHost != null || inTerminal || showForm) {
        when {
            showAppearance -> showAppearance = false
            showTrustedKeys -> showTrustedKeys = false
            snippetsHost != null -> snippetsHost = null
            showGlobalSnippets -> showGlobalSnippets = false
            sftpHost != null -> sftpHost = null
            inTerminal -> connectingHost = null
            showForm -> { showForm = false; editingHost = null }
        }
    }

    if (showAppearance && !inTerminal && showForm.not() && sftpHost == null && snippetsHost == null && showGlobalSnippets.not() && showTrustedKeys.not()) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { showAppearance = false },
            containerColor = com.sshterm.ui.theme.Palette.canvas,
            scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f),
        ) {
            com.sshterm.ui.settings.AppearanceSheet(
                onDismiss = { showAppearance = false },
                onExportBackup = { exportBackup() },
                onImportBackup = { importLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                onOpenSnippets = { showAppearance = false; showGlobalSnippets = true },
                onOpenTrustedKeys = { showAppearance = false; showTrustedKeys = true },
            )
        }
    }

    when {
        showTrustedKeys -> com.sshterm.ui.settings.TrustedKeysScreen(onBack = { showTrustedKeys = false })
        snippetsHost != null -> com.sshterm.ui.snippets.SnippetsScreen(
            title = "Snippets · ${snippetsHost!!.name}",
            snippets = snippetsHost!!.snippets,
            onSave = { updated ->
                val newHost = snippetsHost!!.copy(snippets = updated)
                viewModel.upsert(newHost)
                snippetsHost = null
                connectingHost = newHost
            },
            onBack = { snippetsHost = null },
        )
        showGlobalSnippets -> com.sshterm.ui.snippets.SnippetsScreen(
            title = "Command snippets",
            snippets = com.sshterm.data.SettingsStore.settings.terminalSnippets,
            onSave = { com.sshterm.data.SettingsStore.setGlobalSnippets(it) },
            onBack = { showGlobalSnippets = false },
        )
        sftpHost != null -> com.sshterm.ui.sftp.SftpScreen(
            host = sftpHost!!,
            onBack = { sftpHost = null },
        )
        inTerminal -> TerminalScreen(
            host = connectingHost!!,
            viewModel = viewModel,
            onBack = { connectingHost = null },
            onEditSnippets = { snippetsHost = it },
            securityKeyAuth = securityKeyAuth,
        )
        showForm -> HostFormScreen(
            existing = editingHost,
            onSave = {
                viewModel.upsert(it)
                showForm = false
                editingHost = null
            },
            onBack = {
                showForm = false
                editingHost = null
            },
        )
        else -> HostsScreen(
            viewModel = viewModel,
            onConnect = { connectingHost = it },
            onAddHost = { editingHost = null; showForm = true },
            onEditHost = { editingHost = it; showForm = true },
            onOpenSessions = {},
            onOpenAppearance = { showAppearance = true },
            onOpenFiles = { sftpHost = it },
        )
    }

    // Host-key trust prompt overlays every screen (it may fire from any connect).
    com.sshterm.ui.components.HostKeyPromptHost()
}
