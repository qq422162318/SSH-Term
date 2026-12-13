package com.sshterm.ssh

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import com.sshterm.data.Host
import com.sshterm.data.SettingsStore
import com.sshterm.mosh.MoshAssets
import com.sshterm.mosh.MoshPty
import com.sshterm.mosh.MoshSession
import com.sshterm.util.CrashLogger
import com.termux.terminal.SshSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import net.schmizz.sshj.SSHClient
import kotlin.math.roundToInt
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Mosh-backed terminal session. On connect it SSHes to the remote, runs
 * `mosh-server new` to obtain a `MOSH CONNECT <port> <key>` handshake, then
 * spawns the bundled static mosh-client binary in a pty. Output from the pty
 * is fed to the [SshSession] emulator; keystrokes are written back into the
 * pty (mosh client stdin). Implements the same client interfaces as
 * [SshTerminalSession] so the Compose UI drives it identically.
 */
class MoshTerminalSession(
    private val context: Context,
    private val host: Host,
    private val callbacks: Callbacks,
    private val securityKeyAuth: com.sshterm.fido.SecurityKeyAuthenticator? = null,
) : TerminalBackend, TerminalViewClient, TerminalSessionClient, SshSession.SshSessionListener {

    interface Callbacks {
        fun onConnected()
        fun onDisconnected()
        fun onError(message: String)
    }

    // Pinch-zoom state (see SshTerminalSession for the reasoning).
    private var lastCumulativeScale = 1.0f
    private val minFontSize = 6
    private val maxFontSize = 40
    private val keyboardAutoShown = java.util.concurrent.atomic.AtomicBoolean(false)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val connected = AtomicBoolean(false)

    override var terminalView: TerminalView? = null
        private set
    var moshSession: MoshSession? = null
        private set

    private var sshClient: SSHClient? = null
    private var masterFd = -1
    private var childPid = -1L
    private var readerThread: Thread? = null

    @Volatile private var ctrlLatch = false
    @Volatile private var altLatch = false

    override val isConnected: Boolean get() = connected.get()
    override val isCtrlLatch: Boolean get() = ctrlLatch
    override val isAltLatch: Boolean get() = altLatch
    override fun setCtrlLatch(on: Boolean) { ctrlLatch = on }
    override fun setAltLatch(on: Boolean) { altLatch = on }

    override fun connect(tv: TerminalView) {
        terminalView = tv
        // Must be set before attachSession(): updateSize() calls
        // mClient.onEmulatorSet() and crashes if the client is null.
        tv.setTerminalViewClient(this)
        // Touch focus so a tap can raise the soft keyboard (see SshTerminalSession).
        tv.isFocusable = true
        tv.isFocusableInTouchMode = true
        val h = host
        Thread {
            var fd = -1
            var pid = -1L
            try {
                com.sshterm.ui.theme.applyTerminalPalette()
                val c = SshConnector.connect(h, securityKeyAuth)
                sshClient = c
                val (port, key) = startMoshServer(c, h)

                val dir = MoshAssets.ensure(context)
                val locale = h.moshLocale.ifBlank { "C.UTF-8" }
                val cmdline = "new -s -l $locale"
                val bin = MoshAssets.binaryPath(context)
                val argv = arrayOf(bin, "-# $cmdline |", h.host, port.toString())
                val handle = MoshPty.spawn(bin, argv, MoshAssets.terminfoDir(context), key)
                fd = handle.fd
                pid = handle.pid
                masterFd = fd
                childPid = pid

                val sess = MoshSession(fd, 80, 24, 12, 24, 5000, this, this)
                moshSession = sess
                mainHandler.post {
                    tv.attachSession(sess)
                    connected.set(true)
                    startReader(sess)
                    callbacks.onConnected()
                }
            } catch (e: Throwable) {
                CrashLogger.log(
                    "sshterm-mosh-error.log",
                    "${h.endpoint}\n${e.stackTraceToString()}\nCaused by: ${e.cause?.stackTraceToString()}\n",
                )
                if (fd >= 0) MoshPty.close(fd, pid)
                // The SSH control connection to mosh-server must go too, or the
                // server keeps the session and refuses the retry.
                runCatching { sshClient?.close() }
                sshClient = null
                masterFd = -1; childPid = -1
                mainHandler.post { callbacks.onError(e.message ?: e.javaClass.simpleName) }
            }
        }.apply { isDaemon = true; name = "mosh-connect" }.start()
    }

    /** SSH to the remote and run `mosh-server new`; parse MOSH CONNECT. */
    private fun startMoshServer(c: SSHClient, h: Host): Pair<Int, String> {
        val s = c.startSession()
        try {
            s.allocatePTY("xterm-256color", 80, 24, 0, 0, emptyMap())
            val locale = h.moshLocale.ifBlank { "C.UTF-8" }
            var cmd = "mosh-server new -s -l $locale"
            if (h.moshPorts.isNotBlank()) cmd += " -p ${h.moshPorts}"
            val chan = s.exec(cmd)
            val reader = chan.inputStream.bufferedReader()
            var out = StringBuilder()
            var m: MatchResult? = null
            // Read lines until the MOSH CONNECT handshake (the server frontend
            // exits right after printing it, so this returns promptly).
            val limit = System.currentTimeMillis() + 20_000
            while (System.currentTimeMillis() < limit) {
                val line = reader.readLine() ?: break
                out.appendLine(line)
                m = Regex("MOSH CONNECT (\\d+) ([A-Za-z0-9/+=]{22})").find(line)
                if (m != null) break
            }
            val match = m ?: throw RuntimeException(
                "mosh-server did not print MOSH CONNECT. Output: ${out.take(400)}",
            )
            return match.groupValues[1].toInt() to match.groupValues[2]
        } finally {
            runCatching { s.close() }
        }
    }

    private fun startReader(sess: MoshSession) {
        readerThread = Thread {
            val buf = ByteArray(8192)
            try {
                while (connected.get() && masterFd >= 0) {
                    val n = MoshPty.read(masterFd, buf, 0, buf.size)
                    if (n > 0) sess.feed(buf, 0, n)
                    else if (n == 0) break
                    else Thread.sleep(20) // EAGAIN / transient
                }
            } catch (e: Throwable) {
                CrashLogger.log("sshterm-mosh-reader.log", "${host.endpoint}\n${e.stackTraceToString()}\n")
            }
            mainHandler.post { onDisconnected() }
        }.also { it.isDaemon = true; it.name = "mosh-reader"; it.start() }
    }

    fun onDisconnected() {
        if (!connected.getAndSet(false)) return
        callbacks.onDisconnected()
    }

    override fun disconnect() {
        connected.set(false)
        if (masterFd >= 0) {
            MoshPty.close(masterFd, childPid)
            masterFd = -1; childPid = -1
        }
        runCatching { sshClient?.close() }
        sshClient = null
    }

    override fun write(data: ByteArray) {
        if (masterFd >= 0) MoshPty.write(masterFd, data, 0, data.size)
    }

    override fun requestResize() { terminalView?.updateSize() }

    // ---- TerminalViewClient ----
    override fun onSingleTapUp(e: MotionEvent) {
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
        val incremental = if (lastCumulativeScale != 0f) scale / lastCumulativeScale else 1.0f
        lastCumulativeScale = scale
        val tv = terminalView ?: return scale
        val current = tv.textSize
        if (current <= 0) return scale
        val newSize = (current * incremental).roundToInt().coerceIn(minFontSize, maxFontSize)
        if (newSize != current) {
            tv.setTextSize(newSize)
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
        // Raise the keyboard once when the emulator first goes live.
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
    override fun onClipboardCopy(text: String) { com.sshterm.util.ClipboardHelper.copy(text) }
    override fun onClipboardPaste(): String? = com.sshterm.util.ClipboardHelper.paste()
    override fun onTitleChanged(title: String) {}
    override fun onBell() {}
}
