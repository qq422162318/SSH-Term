package com.sshterm.ssh

import com.termux.view.TerminalView

/**
 * Common contract for a live terminal backend, implemented by both the SSH
 * ([SshTerminalSession]) and Mosh ([com.sshterm.mosh.MoshTerminalSession])
 * drivers so the UI can drive either without knowing which one is active.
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
}
