package com.sshterm.util

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.os.Process
import android.provider.MediaStore

/**
 * Writes crash / error logs to /sdcard/Download/sshterm-*.log via MediaStore
 * (allowed without permission on API 29+, and Termux can read that path).
 * logcat is blocked on this device, so this is the only way to retrieve a
 * crash stack.
 */
object CrashLogger {
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            log("sshterm-crash.log", buildString {
                appendLine("Thread: ${thread.name}")
                appendLine(throwable.stackTraceToString())
                throwable.cause?.let { appendLine("Caused by: ${it.stackTraceToString()}") }
            })
            Process.killProcess(Process.myPid())
        }
    }

    fun log(name: String, text: String) {
        val ctx = appContext ?: return
        runCatching {
            val resolver = ctx.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            uri?.let {
                resolver.openOutputStream(it)?.use { os ->
                    os.write(text.toByteArray())
                    os.flush()
                }
                // Finalize so the file becomes visible immediately.
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
        }
    }
}
