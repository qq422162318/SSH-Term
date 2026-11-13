package com.sshterm.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.sshterm.data.Host
import com.sshterm.ssh.SshTerminalSession
import com.sshterm.ui.hosts.HostsViewModel
import com.sshterm.ui.theme.Palette
import com.termux.view.TerminalView

@Composable
fun TerminalScreen(
    host: Host,
    viewModel: HostsViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current

    var connected by remember(host.id) { mutableStateOf(false) }
    var error by remember(host.id) { mutableStateOf<String?>(null) }
    var fullscreen by remember(host.id) { mutableStateOf(false) }

    val session = remember(host.id) {
        SshTerminalSession(host, object : SshTerminalSession.Callbacks {
            override fun onConnected() {
                connected = true
                error = null
                viewModel.setLiveSessions(1)
                viewModel.touchConnected(host.id)
            }
            override fun onDisconnected() {
                connected = false
            }
            override fun onError(message: String) {
                error = message
                connected = false
            }
        })
    }
    val terminalView = remember(host.id) { TerminalView(context, null) }

    LaunchedEffect(host.id) { session.connect(terminalView) }

    DisposableEffect(host.id) {
        onDispose {
            session.disconnect()
            viewModel.setLiveSessions(0)
        }
    }

    Column(Modifier.fillMaxSize().background(Palette.canvas)) {
        if (!fullscreen) {
            // Top bar
            Row(
                Modifier.fillMaxWidth().background(Palette.canvas).padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Machines", tint = Palette.foreground)
                }
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(
                        host.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.W800,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        host.endpoint,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = Palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = {
                    session.disconnect()
                    error = null
                    connected = false
                    session.connect(terminalView)
                }) {
                    Icon(Icons.Rounded.Refresh, "Reconnect", tint = Palette.foreground)
                }
            }
        }

        // Terminal surface
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { terminalView },
                modifier = Modifier.fillMaxSize(),
            )

            if (!connected && error == null) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = Palette.accent)
                    Spacer(Modifier.size(16.dp))
                    Text("Connecting to ${host.host}…", color = Palette.muted)
                }
            }
            if (error != null) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("Connect failed", style = MaterialTheme.typography.titleMedium, color = Palette.danger)
                    Spacer(Modifier.size(8.dp))
                    Text(error!!, color = Palette.muted, fontSize = 13.sp)
                    Spacer(Modifier.size(20.dp))
                    Button(
                        onClick = {
                            error = null
                            connected = false
                            session.connect(terminalView)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.accent, contentColor = Palette.canvas),
                    ) { Text("Retry") }
                }
            }
        }

        if (!fullscreen) {
            TerminalKeyboardBar(session, onToggleFullscreen = { fullscreen = !fullscreen })
        }
    }
}
