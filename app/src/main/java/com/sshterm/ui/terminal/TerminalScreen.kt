package com.sshterm.ui.terminal

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.sshterm.data.Host
import com.sshterm.data.SettingsStore
import com.sshterm.ssh.LiveSession
import com.sshterm.ssh.SessionState
import com.sshterm.ssh.SessionsManager
import com.sshterm.ui.hosts.HostsViewModel
import com.sshterm.ui.theme.Palette
import com.termux.view.TerminalView

@Composable
fun TerminalScreen(
    host: Host,
    viewModel: HostsViewModel,
    onBack: () -> Unit,
    onEditSnippets: (Host) -> Unit = {},
    securityKeyAuth: com.sshterm.fido.SecurityKeyAuthenticator? = null,
) {
    val context = LocalContext.current

    var activeId by remember { mutableStateOf(host.id) }
    var error by remember { mutableStateOf<String?>(null) }
    var fullscreen by remember { mutableStateOf(false) }
    var sessionOpened by remember(host.id) { mutableStateOf(false) }

    // Ensure this host has a live session (idempotent; opens + connects once).
    LaunchedEffect(host.id) {
        SessionsManager.open(
            context = context,
            host = host,
            onConnected = { error = null; viewModel.touchConnected(host.id) },
            onError = { error = it },
            securityKeyAuth = securityKeyAuth,
        )
        activeId = host.id
        sessionOpened = true
    }

    // Ask once, from the foreground, to be exempt from battery optimisation:
    // Doze suspends the network and that alone kills an idle SSH socket even
    // though the keep-alive service is running.
    LaunchedEffect(Unit) {
        com.sshterm.ssh.KeepAlivePermissions.requestBatteryExemptionOnce(context)
    }

    val sessions = SessionsManager.active
    val sessionIds = sessions.map { it.host.id }
    val active = sessions.firstOrNull { it.host.id == activeId }
        ?: sessions.firstOrNull()

    // Drop the dead backend (and its TerminalView) and open a fresh one for the
    // same host. Used by the top-bar button and by the disconnected banner.
    fun reconnect() {
        val target = active?.host ?: host
        error = null
        SessionsManager.close(target.id)
        SessionsManager.open(context, target, { error = null }, { error = it }, securityKeyAuth)
        activeId = target.id
    }

    // Coming back from the background: re-probe the transport (the keepalive may
    // have torn it down while we were away), give the view its focus and a
    // repaint, and reconnect once if the link is gone. Without the focus/repaint
    // the terminal looks alive but swallows every keystroke.
    var autoReconnectDone by remember(active?.session) { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, active?.session) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                SessionsManager.revalidate()
                val view = active?.view
                view?.post {
                    view.requestFocus()
                    view.invalidate()
                }
                if (active?.state == SessionState.DISCONNECTED && !autoReconnectDone) {
                    autoReconnectDone = true
                    reconnect()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(active?.state) {
        if (active?.state == SessionState.CONNECTED) autoReconnectDone = false
    }

    // A removed selection must never leave the terminal waiting for a closed host.
    LaunchedEffect(sessionOpened, sessionIds, activeId) {
        if (!sessionOpened) return@LaunchedEffect
        if (sessions.isEmpty()) {
            onBack()
        } else if (activeId !in sessionIds) {
            activeId = sessions.first().host.id
            error = null
        }
    }

    // Apply appearance and restore terminal focus when the displayed view changes.
    val fontFloat = SettingsStore.settings.terminalFontSize
    LaunchedEffect(active?.view, fontFloat) {
        active?.view?.let { view ->
            view.setTextSize(fontFloat.toInt())
            view.post { view.requestFocus() }
        }
    }

    val allSnippets = (active?.host?.snippets ?: host.snippets) + SettingsStore.settings.terminalSnippets
    val enterSequence = SettingsStore.settings.terminalEnterSequence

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
                        active?.host?.name ?: host.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.W800,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        active?.host?.endpoint ?: host.endpoint,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        color = Palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { active?.host?.let { onEditSnippets(it) } }) {
                    Icon(Icons.Rounded.Bolt, "Snippets", tint = Palette.foreground)
                }
                IconButton(onClick = { reconnect() }) {
                    Icon(Icons.Rounded.Refresh, "Reconnect", tint = Palette.foreground)
                }
            }

            // Session tab strip
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                sessions.forEach { live ->
                    SessionTab(
                        live = live,
                        active = live == active,
                        onSelect = { activeId = live.host.id; error = null },
                        onClose = {
                            val nextId = activeSessionIdAfterClose(sessionIds, activeId, live.host.id)
                            if (nextId != activeId) error = null
                            nextId?.let { activeId = it }
                            SessionsManager.close(live.host.id)
                        },
                    )
                }
                // Add-another-machine tab: return to the host list to connect more.
                AddTab(onAdd = onBack)
            }
        }

        // Disconnected banner. The session and its scrollback stay in the tab
        // strip, so the connection can be restored in place instead of the
        // terminal silently swallowing input.
        if (active != null && active.state == SessionState.DISCONNECTED) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Palette.danger.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.CloudOff,
                    "Disconnected",
                    tint = Palette.danger,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.size(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("已断联", color = Palette.danger, fontSize = 13.sp, fontWeight = FontWeight.W700)
                    Text(
                        active.error ?: "连接已断开（后台时网络中断或服务端超时）",
                        color = Palette.muted,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = { reconnect() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Palette.accent,
                        contentColor = Palette.canvas,
                    ),
                ) { Text("重连", fontSize = 12.sp) }
            }
        }

        // Terminal surface
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val view: TerminalView? = active?.view
            if (view != null) {
                // Key by view identity so tab switches and reconnects attach
                // the right TerminalView instance.
                androidx.compose.runtime.key(view) {
                    AndroidView(
                        factory = {
                            // The TerminalView is owned by SessionsManager and
                            // outlives this composition (tab/screen switches,
                            // background+return). A view still parented to a
                            // previous (disposed) holder cannot be re-added —
                            // Compose either throws "already has a parent" or
                            // silently renders blank, which is the frozen
                            // terminal after returning. Detach it first.
                            (view.parent as? ViewGroup)?.removeView(view)
                            view
                        },
                        modifier = Modifier.fillMaxSize(),
                        update = { it.requestLayout() },
                        // Drop the view from the holder on dispose so the next
                        // entry can re-attach it cleanly.
                        onRelease = { (it.parent as? ViewGroup)?.removeView(it) },
                    )
                }
            }

            if (!sessionOpened && active == null && error == null) {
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
                            SessionsManager.open(context, host, { error = null }, { error = it }, securityKeyAuth)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.accent, contentColor = Palette.canvas),
                    ) { Text("Retry") }
                }
            }
        }

        if (!fullscreen) {
            TerminalKeyboardBar(
                session = active?.session,
                onToggleFullscreen = { fullscreen = !fullscreen },
                snippets = allSnippets,
                enterSequence = enterSequence,
            )
        }
    }
}

@Composable
private fun AddTab(onAdd: () -> Unit) {
    Box(
        Modifier
            .background(Palette.panel, RoundedCornerShape(9.dp))
            .border(1.dp, Palette.hairline, RoundedCornerShape(9.dp))
            .clickable { onAdd() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Add, "Add machine", tint = Palette.muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SessionTab(
    live: LiveSession,
    active: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        Modifier
            .background(if (active) Palette.accent.copy(alpha = 0.16f) else Palette.panel, RoundedCornerShape(9.dp))
            .border(
                androidx.compose.foundation.BorderStroke(1.dp, if (active) Palette.accent.copy(alpha = 0.6f) else Palette.hairline),
                RoundedCornerShape(9.dp),
            )
            .clickable { onSelect() }
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Red dot marks a tab whose connection dropped.
        if (live.state == SessionState.DISCONNECTED) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(Palette.danger, androidx.compose.foundation.shape.CircleShape),
            )
            Spacer(Modifier.size(6.dp))
        }
        Text(
            live.host.name,
            color = if (active) Palette.accent else Palette.foreground,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.W700,
            maxLines = 1,
        )
        Spacer(Modifier.size(4.dp))
        IconButton(onClick = onClose, modifier = Modifier.size(22.dp)) {
            Icon(Icons.Rounded.Close, "Close", tint = Palette.subtle, modifier = Modifier.size(14.dp))
        }
    }
}
