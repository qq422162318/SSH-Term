package com.sshterm.util

import android.content.Context

/** Compatibility entry points; diagnostic file logging is disabled. */
@Suppress("UNUSED_PARAMETER")
object CrashLogger {
    fun init(context: Context) {}

    fun log(name: String, text: String) {}
}
