package com.sshterm.mosh

import android.content.Context
import java.io.File

/**
 * Extracts the bundled mosh runtime (client binary, its dynamic libs and the
 * terminfo entry) from assets into the app's files dir on first use. The
 * client is built with a `$ORIGIN` rpath, so dropping everything in one
 * directory lets the loader find libc++_shared.so and libz.so.1 next to it.
 */
object MoshAssets {

    private const val DIR = "mosh"

    val files = listOf(
        "mosh-client",
        "libc++_shared.so",
        "libz.so.1",
        "terminfo/x/xterm-256color",
    )

    /** Ensure the runtime is extracted; returns its directory. */
    fun ensure(context: Context): File {
        val dir = File(context.filesDir, DIR)
        dir.mkdirs()
        for (asset in files) {
            val out = File(dir, asset)
            if (!out.exists() || out.length() == 0L) {
                out.parentFile?.mkdirs()
                runCatching {
                    context.assets.open(asset).use { inp ->
                        out.outputStream().use { o -> inp.copyTo(o) }
                    }
                }
                if (asset == "mosh-client") out.setExecutable(true)
            }
        }
        return dir
    }

    /** Terminfo directory for the TERMINFO env var. */
    fun terminfoDir(context: Context): String =
        File(context.filesDir, "$DIR/terminfo").absolutePath

    /** Absolute path to the extracted mosh-client binary. */
    fun binaryPath(context: Context): String =
        File(context.filesDir, "$DIR/mosh-client").absolutePath
}
