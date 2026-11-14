package com.sshterm.mosh

/**
 * JNI bridge to the native PTY helper (libmoshpty.so). Allocates a pty, forks
 * and execs the bundled mosh-client in it, and exposes non-blocking read /
 * write / resize / close over the master fd.
 */
object MoshPty {

    init {
        System.loadLibrary("moshpty")
    }

    private external fun nativeSpawn(binary: String, argv: Array<String>, terminfo: String, moshKey: String): Long
    private external fun nativeRead(fd: Int, buf: ByteArray, off: Int, len: Int): Int
    private external fun nativeWrite(fd: Int, buf: ByteArray, off: Int, len: Int): Int
    private external fun nativeResize(fd: Int, cols: Int, rows: Int)
    private external fun nativeClose(fd: Int, pid: Long)

    /** A spawned mosh client: the child pid and the pty master fd. */
    class Handle(val pid: Long, val fd: Int)

    /** Spawn [binary] (argv[0]) in a fresh pty. Throws on failure. */
    fun spawn(binary: String, argv: Array<String>, terminfo: String, moshKey: String): Handle {
        val packed = nativeSpawn(binary, argv, terminfo, moshKey)
        if (packed < 0) throw RuntimeException("pty spawn failed")
        return Handle(packed ushr 32, packed.toInt())
    }

    fun read(fd: Int, buf: ByteArray, off: Int, len: Int): Int = nativeRead(fd, buf, off, len)
    fun write(fd: Int, buf: ByteArray, off: Int, len: Int): Int = nativeWrite(fd, buf, off, len)
    fun resize(fd: Int, cols: Int, rows: Int) = nativeResize(fd, cols, rows)
    fun close(fd: Int, pid: Long) = nativeClose(fd, pid)
}
