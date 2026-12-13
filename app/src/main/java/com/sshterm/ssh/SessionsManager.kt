package com.sshterm.ssh

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sshterm.data.Host
import com.sshterm.fido.SecurityKeyAuthenticator
import com.termux.view.TerminalView

enum class SessionState { CONNECTING, CONNECTED, DISCONNECTED }

/**
 * A live terminal session (one SSH connection) kept alive across tab switches
 * and across the app going to the background.
 *
 * [state] is Compose state so the terminal screen re-renders the "disconnected"
 * banner as soon as the transport dies, and [error] carries the reason for the
 * banner text.
 */
class LiveSession(
    var host: Host,
    val session: TerminalBackend,
    val view: TerminalView,
) {
    var state by mutableStateOf(SessionState.CONNECTING)
    var error by mutableStateOf<String?>(null)

    val isConnected: Boolean get() = state == SessionState.CONNECTED
}

/**
 * Registry of all live terminal sessions for the app. Sessions survive the
 * terminal screen's tab switches, navigating back to the host list, and the
 * activity being destroyed while backgrounded (only a real finish closes them).
 *
 * While anything is connected, [SessionKeepAliveService] runs a foreground
 * service with a partial wake lock, so the SSH keepalive timer keeps firing and
 * Android does not freeze the process (which is what silently killed the
 * connection in the background).
 */
object SessionsManager {
    val active = mutableStateListOf<LiveSession>()

    private var appContext: Context? = null

    private const val PREFS = "sshterm-keepalive"
    private const val KEY_LAST_HOST = "last_host_id"

    private fun prefs(context: Context? = appContext): android.content.SharedPreferences? {
        val ctx = context ?: return null
        return ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    /**
     * The host whose terminal was last on screen. Persisted so a cold start
     * (process killed while backgrounded) lands back in that terminal instead of
     * the host list, which is what made every return look like a manual
     * reconnect.
     */
    fun rememberLast(hostId: String) {
        prefs()?.edit()?.putString(KEY_LAST_HOST, hostId)?.apply()
    }

    fun lastHostId(context: Context): String? =
        prefs(context.applicationContext)?.getString(KEY_LAST_HOST, null)

    private fun clearLastIfIdle() {
        if (active.isEmpty()) prefs()?.edit()?.remove(KEY_LAST_HOST)?.apply()
    }

    /** Open (or reuse) a session for [host]. Connects immediately. */
    fun open(
        context: Context,
        host: Host,
        onConnected: () -> Unit,
        onError: (String) -> Unit,
        securityKeyAuth: SecurityKeyAuthenticator? = null,
    ): LiveSession {
        appContext = context.applicationContext
        // Remembered so a cold start reopens this terminal instead of the list.
        rememberLast(host.id)

        // Reuse only a session that is still alive. A dead one used to be handed
        // straight back, which is why returning from the background showed a
        // frozen terminal that only a manual reconnect could fix.
        active.firstOrNull { it.host.id == host.id }?.let { existing ->
            if (existing.session.checkAlive()) {
                existing.host = host // refresh host data (e.g. edited snippets)
                return existing
            }
            existing.session.disconnect()
            active.remove(existing)
        }

        var live: LiveSession? = null
        val session = SshTerminalSession(host, object : SshTerminalSession.Callbacks {
            override fun onConnected() {
                live?.let { it.state = SessionState.CONNECTED; it.error = null }
                SessionKeepAliveService.start(appContext)
                onConnected()
            }

            override fun onDisconnected() {
                // Keep the session (and its scrollback) so the tab can show the
                // "disconnected" banner and reconnect in place.
                live?.let { it.state = SessionState.DISCONNECTED }
                SessionKeepAliveService.refresh(appContext)
            }

            override fun onError(message: String) {
                live?.let { it.state = SessionState.DISCONNECTED; it.error = message }
                SessionKeepAliveService.refresh(appContext)
                onError(message)
            }
        }, securityKeyAuth)

        val view = TerminalView(context, null)
        // Create the renderer immediately so attachSession (which may run
        // before the Compose setTextSize LaunchedEffect) never sees mRenderer==null.
        view.setTextSize(com.sshterm.data.SettingsStore.settings.terminalFontSize.toInt())
        live = LiveSession(host, session, view)
        active.add(live)
        session.connect(view)
        SessionKeepAliveService.start(appContext)
        return live
    }

    /**
     * Ask every backend whether its transport is still there, and flip the
     * Compose state of the ones that died while we were not reading. Called
     * when the terminal screen returns to the foreground.
     */
    fun revalidate() {
        active.forEach { live ->
            if (live.state == SessionState.CONNECTED && !live.session.checkAlive()) {
                live.state = SessionState.DISCONNECTED
            }
        }
        SessionKeepAliveService.refresh(appContext)
    }

    fun close(hostId: String) {
        val live = active.firstOrNull { it.host.id == hostId } ?: return
        live.session.disconnect()
        active.remove(live)
        clearLastIfIdle()
        SessionKeepAliveService.refresh(appContext)
    }

    fun closeAll() {
        active.forEach { it.session.disconnect() }
        active.clear()
        clearLastIfIdle()
        SessionKeepAliveService.stop(appContext)
    }
}
