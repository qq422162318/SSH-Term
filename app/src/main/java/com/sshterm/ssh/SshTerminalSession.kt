package com.sshterm.ssh

import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import com.sshterm.data.AuthMethod
import com.sshterm.data.Host
import com.termux.terminal.SshSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.Session
import net.schmizz.sshj.transport.verification.PromiscuousVerifier
import net.schmizz.sshj.userauth.keyprovider.OpenSSHKeyFile
import net.schmizz.sshj.userauth.password.PasswordFinder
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
) : TerminalViewClient, TerminalSessionClient, SshSession.SshSessionListener {

    interface Callbacks {
        fun onConnected()
        fun onDisconnected()
        fun onError(message: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val connected = AtomicBoolean(false)

    var terminalView: TerminalView? = null
        private set
    var sshSession: SshSession? = null
        private set

    private var client: SSHClient? = null
    private var shell: Session.Shell? = null
    private var readerThread: Thread? = null

    @Volatile private var ctrlLatch = false
    @Volatile private var altLatch = false

    val isConnected: Boolean get() = connected.get()
    val isCtrlLatch: Boolean get() = ctrlLatch
    val isAltLatch: Boolean get() = altLatch

    fun setCtrlLatch(on: Boolean) { ctrlLatch = on }
    fun setAltLatch(on: Boolean) { altLatch = on }

    /** Called on the UI thread; attach the result via [attach]. */
    fun connect(tv: TerminalView) {
        terminalView = tv
        val h = host
        Thread {
            var clientLocal: SSHClient? = null
            try {
                val c = SSHClient()
                clientLocal = c
                c.addHostKeyVerifier(PromiscuousVerifier())
                c.connectTimeout = h.connectionTimeoutSeconds * 1000
                c.connect(h.host, h.port)
                when (h.authMethod) {
                    AuthMethod.password -> c.authPassword(h.username, h.password)
                    AuthMethod.privateKey -> {
                        val kf = OpenSSHKeyFile()
                        kf.init(h.privateKey, h.passphrase, object : PasswordFinder {
                            override fun reqPassword(resource: net.schmizz.sshj.userauth.password.Resource<*>?): CharArray? = null
                            override fun shouldRetry(resource: net.schmizz.sshj.userauth.password.Resource<*>?): Boolean = false
                        })
                        c.authPublickey(h.username, kf)
                    }
                }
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

    fun disconnect() {
        connected.set(false)
        runCatching { client?.close() }
        client = null; shell = null; sshSession = null
    }

    fun write(data: ByteArray) {
        sshSession?.write(data, 0, data.size)
    }

    fun requestResize() { terminalView?.updateSize() }

    // ---- TerminalViewClient ----
    override fun onSingleTapUp(e: MotionEvent) {}
    override fun onScale(scale: Float): Float = 1.0f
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
    override fun onEmulatorSet() { terminalView?.requestFocus() }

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
