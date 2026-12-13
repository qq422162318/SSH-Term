package com.sshterm.ssh

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import com.sshterm.data.Host
import com.sshterm.data.SettingsStore
import com.sshterm.fido.SecurityKeyAuthenticator
import com.termux.terminal.SshSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.Session
import kotlin.math.roundToInt
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Drives one SSH terminal session: sshj connection, PTY shell, the Termux
 * emulator bridge (SshSession), and the background reader thread.
 *
 * Implements TerminalViewClient + TerminalSessionClient + SshSessionListener
 * so the Compose UI only needs to construct this and attach [terminalView].
 */
class SshTerminalSession(
    private val host: Host,
    private val callbacks: Callbacks,
    private val securityKeyAuth: SecurityKeyAuthenticator? = null,
) : TerminalBackend, TerminalViewClient, TerminalSessionClient, SshSession.SshSessionListener {

    interface Callbacks {
        fun onConnected()
        fun onDisconnected()
        fun onError(message: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val connected = AtomicBoolean(false)

    // Pinch-zoom state. The vendored TerminalView accumulates a cumulative
    // scale factor and passes it to onScale(); we convert each step's delta
    // into a new font size relative to the size actually applied last time,
    // which keeps zoom self-correcting even after the font is changed elsewhere.
    private var lastCumulativeScale = 1.0f
    private val minFontSize = 6
    private val maxFontSize = 40
    private val keyboardAutoShown = java.util.concurrent.atomic.AtomicBoolean(false)

    override var terminalView: TerminalView? = null
        private set
    var sshSession: SshSession? = null
        private set

    private var client: SSHClient? = null
    private var shell: Session.Shell? = null
    private var readerThread: Thread? = null

    @Volatile private var ctrlLatch = false
    @Volatile private var altLatch = false

    override val isConnected: Boolean get() = connected.get()
    override val isCtrlLatch: Boolean get() = ctrlLatch
    override val isAltLatch: Boolean get() = altLatch

    /**
     * The reader only flips [connected] once it actually sees EOF, which can lag
     * behind reality by up to one keepalive interval. Ask sshj directly whether
     * the transport is still running so the UI can show "disconnected" as soon
     * as the app returns to the foreground.
     */
    override fun checkAlive(): Boolean {
        if (!connected.get()) return false
        val c = client ?: return false
        return runCatching { c.isConnected }.getOrDefault(false)
    }

    override fun setCtrlLatch(on: Boolean) { ctrlLatch = on }
    override fun setAltLatch(on: Boolean) { altLatch = on }

    /** Called on the UI thread; attach the result via [attach]. */
    override fun connect(tv: TerminalView) {
        terminalView = tv
        // Must be set before attachSession(): updateSize() calls
        // mClient.onEmulatorSet() and crashes if the client is null.
        tv.setTerminalViewClient(this)
        // The view is created programmatically (no XML), so enable touch focus
        // explicitly: without isFocusableInTouchMode, requestFocus() from a tap
        // is a no-op and the soft keyboard can never attach.
        tv.isFocusable = true
        tv.isFocusableInTouchMode = true
        val h = host
        Thread {
            var clientLocal: SSHClient? = null
            try {
                // New emulators copy the color scheme at construction, so make
                // sure the current palette's terminal colors are in place.
                com.sshterm.ui.theme.applyTerminalPalette()
                val c = SshConnector.connect(h, securityKeyAuth)
                clientLocal = c
                val s = c.startSession()
                s.allocatePTY("xterm-256color", 80, 24, 0, 0, emptyMap())
                val sh = s.startShell()
                val sess = SshSession(sh, 80, 24, 12, 24, 5000, this, this)
                shell = sh
                client = c
                sshSession = sess
                mainHandler.post {
                    tv.attachSession(sess)
                    connected.set(true)
                    startReader(sh, sess)
                    callbacks.onConnected()
                }
            } catch (e: Throwable) {
                com.sshterm.util.CrashLogger.log(
                    "sshterm-connect-error.log",
                    "${host.endpoint}\n${e.stackTraceToString()}\nCaused by: ${e.cause?.stackTraceToString()}\n",
                )
                // Release the (possibly already-connected) transport, or the
                // server keeps a half-open session and refuses the retry.
                runCatching { clientLocal?.close() }
                mainHandler.post {
                    callbacks.onError(e.message ?: e.javaClass.simpleName)
                }
            }
        }.apply { isDaemon = true; name = "ssh-connect" }.start()
    }

    private fun startReader(sh: Session.Shell, sess: SshSession) {
        readerThread = Thread {
            val buf = ByteArray(8192)
            try {
                while (connected.get()) {
                    val n = sh.inputStream.read(buf)
                    if (n < 0) break
                    if (n > 0) sess.feed(buf, 0, n)
                }
            } catch (e: Throwable) {
                com.sshterm.util.CrashLogger.log("sshterm-reader-error.log", "${host.endpoint}\n${e.stackTraceToString()}\n")
            }
            mainHandler.post { onDisconnected() }
        }.also { it.isDaemon = true; it.name = "ssh-reader"; it.start() }
    }

    fun onDisconnected() {
        if (!connected.getAndSet(false)) return
        callbacks.onDisconnected()
    }

    override fun disconnect() {
        connected.set(false)
        runCatching { client?.close() }
        sshSession?.shutdown()
        client = null; shell = null; sshSession = null
    }

    override fun write(data: ByteArray) {
        val sess = sshSession
        // Writing into a closed channel throws (and the exception would surface
        // as a crash from the IME thread). Dropping the bytes is the right
        // behaviour here: the terminal is dead and the banner says so.
        if (sess == null || !connected.get()) {
            com.sshterm.util.CrashLogger.log("sshterm-write.log", "session.write(${data.size}) -> not connected\n")
            return
        }
        runCatching { sess.write(data, 0, data.size) }
    }

    override fun requestResize() { terminalView?.updateSize() }

    // ---- TerminalViewClient ----
    override fun onSingleTapUp(e: MotionEvent) {
        // A tap raises the soft keyboard (Termux convention). The input
        // connection is created asynchronously after focus is granted, so we
        // defer showSoftInput() to the next frame — calling it synchronously
        // right after requestFocus() is often a silent no-op. We don't toggle
        // here: hiding is the system back button's job, and a wrong toggle
        // (isAcceptingText stays true after the IME is dismissed) would make
        // the keyboard impossible to bring back.
        val tv = terminalView ?: return
        tv.isFocusable = true
        tv.isFocusableInTouchMode = true
        tv.requestFocusFromTouch()
        tv.requestFocus()
        tv.post { raiseKeyboard(tv) }
    }

    private fun raiseKeyboard(tv: TerminalView) {
        val imm = tv.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        if (tv.windowToken == null) return
        try {
            val shown = imm.showSoftInput(tv, InputMethodManager.SHOW_IMPLICIT)
            com.sshterm.util.CrashLogger.log(
                "sshterm-ime.log",
                "showSoftInput=$shown focused=${tv.isFocused} attached=${tv.isAttachedToWindow}\n",
            )
        } catch (t: Throwable) {
            com.sshterm.util.CrashLogger.log("sshterm-ime.log", "showSoftInput failed: ${t.stackTraceToString()}\n")
        }
    }

    override fun onScale(scale: Float): Float {
        // `scale` is the cumulative factor since the last gesture; the delta
        // between successive calls is the incremental factor for this step.
        // Always mirror the cumulative factor (both our own bookkeeping and
        // the return value) so a skipped/defensive branch can't desync us.
        val incremental = if (lastCumulativeScale != 0f) scale / lastCumulativeScale else 1.0f
        lastCumulativeScale = scale
        val tv = terminalView ?: return scale
        val current = tv.textSize
        if (current <= 0) return scale
        val newSize = (current * incremental).roundToInt().coerceIn(minFontSize, maxFontSize)
        if (newSize != current) {
            tv.setTextSize(newSize)
            // Persist so the Compose font-size state (LaunchedEffect) and the
            // next session both pick up the zoomed size.
            SettingsStore.setFontSize(newSize.toFloat())
        }
        return scale
    }

    override fun shouldBackButtonBeMappedToEscape() = true
    override fun shouldEnforceCharBasedInput() = false
    override fun shouldUseCtrlSpaceWorkaround() = false
    override fun isTerminalViewSelected() = true
    override fun copyModeChanged(copyMode: Boolean) {}
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: SshSession) = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent) = false
    override fun onLongPress(event: MotionEvent) = false
    override fun readControlKey(): Boolean {
        val v = ctrlLatch; ctrlLatch = false; return v
    }
    override fun readAltKey(): Boolean {
        val v = altLatch; altLatch = false; return v
    }
    override fun readShiftKey() = false
    override fun readFnKey() = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: SshSession) = false
    override fun onEmulatorSet() {
        terminalView?.requestFocus()
        // Raise the keyboard once when the emulator first goes live so the
        // user can type immediately (matches Conduit's autofocus). Guarded so
        // later resize/updateSize re-entries don't keep yanking it up.
        if (keyboardAutoShown.compareAndSet(false, true)) {
            terminalView?.post { terminalView?.let { raiseKeyboard(it) } }
        }
    }

    // ---- TerminalSessionClient ----
    override fun logError(tag: String, message: String) {}
    override fun logWarn(tag: String, message: String) {}
    override fun logInfo(tag: String, message: String) {}
    override fun logDebug(tag: String, message: String) {}
    override fun logVerbose(tag: String, message: String) {}
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
    override fun logStackTrace(tag: String, e: Exception) {}
    override fun getTerminalCursorStyle(): Int? = null
    override fun onTerminalCursorStateChange(state: Boolean) {}

    // ---- SshSession.SshSessionListener ----
    override fun onEmulatorChanged() { terminalView?.postInvalidate() }
    override fun onClipboardCopy(text: String) {
        com.sshterm.util.ClipboardHelper.copy(text)
    }
    override fun onClipboardPaste(): String? = com.sshterm.util.ClipboardHelper.paste()
    override fun onTitleChanged(title: String) {}
    override fun onBell() {}
}
