package com.sshterm.ssh

import com.sshterm.data.Host
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.sftp.OpenMode
import net.schmizz.sshj.sftp.RemoteResourceInfo
import net.schmizz.sshj.sftp.SFTPClient
import java.io.InputStream
import java.io.OutputStream
import java.util.EnumSet

/**
 * Wraps an SSH connection for the SFTP file browser. Connects lazily on first
 * use and reuses one client for the life of the screen. The caller must call
 * [close] when leaving.
 */
class SftpSession(private val host: Host) : AutoCloseable {

    private var client: SSHClient? = null
    private var sftp: SFTPClient? = null

    /** Directory listing for [path]. Throws IOException on failure. */
    @Throws(Exception::class)
    fun list(path: String): List<RemoteResourceInfo> {
        ensureConnected()
        return sftp!!.ls(path).sortedWith(
            compareByDescending<RemoteResourceInfo> { it.isDirectory }
                .thenBy { it.name },
        )
    }

    @Throws(Exception::class)
    fun mkdir(path: String) {
        ensureConnected(); sftp!!.mkdir(path)
    }

    @Throws(Exception::class)
    fun delete(path: String, isDirectory: Boolean) {
        ensureConnected()
        if (isDirectory) sftp!!.rmdir(path) else sftp!!.rm(path)
    }

    @Throws(Exception::class)
    fun rename(from: String, to: String) {
        ensureConnected(); sftp!!.rename(from, to)
    }

    @Throws(Exception::class)
    fun stat(path: String) = ensureConnected().let { sftp!!.stat(path) }

    /** Download [remotePath] into [out] (caller closes). */
    @Throws(Exception::class)
    fun download(remotePath: String, out: OutputStream) {
        ensureConnected()
        val f = sftp!!.open(remotePath)
        f.use { rf ->
            val len = rf.length()
            val buf = ByteArray(64 * 1024)
            var offset = 0L
            while (offset < len) {
                val n = rf.read(offset, buf, 0, buf.size)
                if (n < 0) break
                out.write(buf, 0, n)
                offset += n
            }
            out.flush()
        }
    }

    /** Upload [input] (caller closes) into [remotePath]. */
    @Throws(Exception::class)
    fun upload(remotePath: String, input: InputStream) {
        ensureConnected()
        val f = sftp!!.open(remotePath, EnumSet.of(OpenMode.WRITE, OpenMode.CREAT))
        f.use { rf ->
            val buf = ByteArray(64 * 1024)
            var offset = 0L
            var n: Int
            while (true) {
                n = input.read(buf)
                if (n < 0) break
                rf.write(offset, buf, 0, n)
                offset += n
            }
        }
    }

    private fun ensureConnected() {
        if (sftp != null) return
        val c = SshConnector.connect(host)
        client = c
        sftp = c.newSFTPClient()
    }

    override fun close() {
        runCatching { sftp?.close() }
        runCatching { client?.close() }
        sftp = null; client = null
    }
}
