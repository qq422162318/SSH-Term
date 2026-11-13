package com.sshterm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ClipboardHelper.init(this)
        setContent {
            SshTermTheme {
                AppNav()
            }
        }
    }
}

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

    val inTerminal = connectingHost != null
    val inForm = showForm && !inTerminal

    BackHandler(enabled = inTerminal || inForm) {
        if (inTerminal) {
            connectingHost = null
        } else {
            showForm = false
            editingHost = null
        }
    }

    when {
        inTerminal -> TerminalScreen(
            host = connectingHost!!,
            viewModel = viewModel,
            onBack = { connectingHost = null },
        )
        inForm -> HostFormScreen(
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
        )
    }
}
