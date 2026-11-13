package com.sshterm

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.termux.terminal.SshSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.Session
import net.schmizz.sshj.transport.verification.PromiscuousVerifier
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity(), TerminalViewClient, SshSession.SshSessionListener, TerminalSessionClient {

    private val handler = Handler(Looper.getMainLooper())
    private val connected = AtomicBoolean(false)

    private lateinit var formScroll: ScrollView
    private lateinit var host: EditText
    private lateinit var port: EditText
    private lateinit var user: EditText
    private lateinit var pass: EditText
    private lateinit var status: TextView

    private var terminalView: TerminalView? = null
    private var sshClient: SSHClient? = null
    private var shell: Session.Shell? = null
    private var session: SshSession? = null
    private var readerThread: Thread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        formScroll = findViewById(R.id.form_scroll)
        host = findViewById(R.id.host)
        port = findViewById(R.id.port)
        user = findViewById(R.id.user)
        pass = findViewById(R.id.pass)
        status = findViewById(R.id.status)
        findViewById<Button>(R.id.connect).setOnClickListener { connect() }
    }

    private fun connect() {
        val h = host.text.toString().trim()
        val p = port.text.toString().trim().toIntOrNull() ?: 22
        val u = user.text.toString().trim()
        val pw = pass.text.toString()
        if (h.isEmpty() || u.isEmpty()) { status.text = "Host and username required"; return }
        status.text = "Connecting to $h:$p ..."
        Thread {
            try {
                val client = SSHClient()
                client.addHostKeyVerifier(PromiscuousVerifier())
                client.connectTimeout = 15000
                client.connect(h, p)
                client.authPassword(u, pw)
                val sshSession = client.startSession()
                sshSession.allocatePTY("xterm-256color", 80, 24, 0, 0, emptyMap())
                val sh = sshSession.startShell()
                handler.post {
                    showTerminal(sh, client)
                }
            } catch (e: Exception) {
                handler.post { status.text = "Connect failed: ${e.message ?: e.javaClass.simpleName}" }
            }
        }.start()
    }

    private fun showTerminal(sh: Session.Shell, client: SSHClient) {
        sshClient = client
        shell = sh
        val tv = terminalView ?: TerminalView(this, null).also { tv ->
            tv.setTerminalViewClient(this)
            terminalView = tv
            (findViewById<View>(R.id.root) as android.widget.FrameLayout).addView(tv,
                android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
            tv.visibility = View.GONE
        }
        val sess = SshSession(sh, 80, 24, 12, 24, 5000, this, this)
        session = sess
        tv.attachSession(sess)
        formScroll.visibility = View.GONE
        tv.visibility = View.VISIBLE
        tv.requestFocus()
        connected.set(true)
        startReader(sh)
    }

    private fun startReader(sh: Session.Shell) {
        readerThread = Thread {
            val buf = ByteArray(8192)
            try {
                while (connected.get()) {
                    val n = sh.inputStream.read(buf)
                    if (n < 0) break
                    if (n > 0) session?.feed(buf, 0, n)
                }
            } catch (e: Exception) { /* disconnect */ }
            handler.post { onDisconnected() }
        }.also { it.isDaemon = true; it.start() }
    }

    private fun onDisconnected() {
        if (!connected.getAndSet(false)) return
        formScroll.visibility = View.VISIBLE
        terminalView?.visibility = View.GONE
        status.text = "Disconnected"
        try { sshClient?.close() } catch (e: Exception) {}
        sshClient = null; shell = null; session = null
    }

    override fun onDestroy() {
        connected.set(false)
        try { sshClient?.close() } catch (e: Exception) {}
        super.onDestroy()
    }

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
    override fun readControlKey() = false
    override fun readAltKey() = false
    override fun readShiftKey() = false
    override fun readFnKey() = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: SshSession) = false
    override fun onEmulatorSet() { terminalView?.requestFocus() }
    override fun logError(tag: String, message: String) {}
    override fun logWarn(tag: String, message: String) {}
    override fun logInfo(tag: String, message: String) {}
    override fun logDebug(tag: String, message: String) {}
    override fun logVerbose(tag: String, message: String) {}
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
    override fun logStackTrace(tag: String, e: Exception) {}

    // ---- SshSession.SshSessionListener ----
    override fun onEmulatorChanged() { terminalView?.postInvalidate() }
    override fun onClipboardCopy(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("term", text))
    }
    override fun onClipboardPaste(): String? {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(this).toString()
    }
    override fun onTitleChanged(title: String) {}
    override fun onBell() {}

    // ---- TerminalSessionClient (minimal) ----
    // log* methods are already provided above (identical signature satisfies both interfaces).
    override fun getTerminalCursorStyle(): Int? = null
    override fun onTerminalCursorStateChange(state: Boolean) {}
}
