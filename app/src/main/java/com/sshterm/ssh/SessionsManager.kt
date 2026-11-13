package com.sshterm.ssh

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import com.sshterm.data.Host
import com.termux.view.TerminalView

/** A live terminal session (one SSH connection) kept alive across tab switches. */
class LiveSession(
    var host: Host,
    val session: SshTerminalSession,
    val view: TerminalView,
)

/**
 * Registry of all live terminal sessions for the app. Sessions survive the
 * terminal screen's tab switches and navigating back to the host list, so
 * several machines can be connected at once. Tabs close individual sessions;
 * [closeAll] runs when the activity is destroyed.
 */
object SessionsManager {
    val active = mutableStateListOf<LiveSession>()

    /** Open (or reuse) a session for [host]. Connects immediately. */
    fun open(
        context: Context,
        host: Host,
        onConnected: () -> Unit,
        onError: (String) -> Unit,
    ): LiveSession {
        active.firstOrNull { it.host.id == host.id }?.let {
            it.host = host // refresh host data (e.g. edited snippets)
            return it
        }
        val session = SshTerminalSession(host, object : SshTerminalSession.Callbacks {
            override fun onConnected() { onConnected() }
            override fun onDisconnected() {}
            override fun onError(message: String) { onError(message) }
        })
        val view = TerminalView(context, null)
        val live = LiveSession(host, session, view)
        active.add(live)
        session.connect(view)
        return live
    }

    fun close(hostId: String) {
        val live = active.firstOrNull { it.host.id == hostId } ?: return
        live.session.disconnect()
        active.remove(live)
    }

    fun closeAll() {
        active.forEach { it.session.disconnect() }
        active.clear()
    }
}
