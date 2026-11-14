package com.sshterm.mosh

import com.termux.terminal.SshSession
import com.termux.terminal.TerminalSessionClient

/**
 * A terminal session backed by the mosh client subprocess instead of an SSH
 * shell channel. Reuses the [SshSession] emulator for rendering; the [write]
 * path goes to the pty master (mosh client stdin) rather than an ssh channel.
 */
class MoshSession(
    private val masterFd: Int,
    columns: Int, rows: Int, cellWidthPixels: Int, cellHeightPixels: Int, transcriptRows: Int,
    client: TerminalSessionClient, listener: SshSession.SshSessionListener,
) : SshSession(null, columns, rows, cellWidthPixels, cellHeightPixels, transcriptRows, client, listener) {

    /** Keystrokes / control bytes go to the mosh client via the pty. */
    override fun write(data: ByteArray, offset: Int, count: Int) {
        MoshPty.write(masterFd, data, offset, count)
    }

    /** Resize the emulator and forward the window size to the mosh client. */
    override fun updateSize(columns: Int, rows: Int, cellWidthPixels: Int, cellHeightPixels: Int) {
        super.updateSize(columns, rows, cellWidthPixels, cellHeightPixels)
        MoshPty.resize(masterFd, columns, rows)
    }
}
