package com.sshterm.ssh

import com.termux.view.TerminalView

/**
 * Common contract for a live terminal backend, currently implemented by
 * [SshTerminalSession] only (the bundled mosh client was removed).
 *
 * The UI drives a backend through this interface without knowing the details,
 * and reads [isConnected] to decide whether to show the "disconnected" banner.
 */
interface TerminalBackend {
    val isConnected: Boolean
    val isCtrlLatch: Boolean
    val isAltLatch: Boolean
    val terminalView: TerminalView?

    fun write(data: ByteArray)
    fun requestResize()
    fun disconnect()
    fun setCtrlLatch(on: Boolean)
    fun setAltLatch(on: Boolean)
    fun connect(view: TerminalView)

    /**
     * Re-probe the transport. [isConnected] is only flipped by the reader
     * thread when it notices EOF, which can lag behind reality while the app is
     * backgrounded; this asks the socket/transport directly. Returns false when
     * the link is already gone.
     */
    fun checkAlive(): Boolean
}
