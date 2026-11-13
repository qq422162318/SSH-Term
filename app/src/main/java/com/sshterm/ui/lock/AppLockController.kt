package com.sshterm.ui.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class AppLockStatus { locked, checking, unlocked, unavailable }

/**
 * Device-authentication gate shown on cold start, mirroring Conduit's
 * always-on app lock. The app starts locked and only reveals the host list
 * after the user authenticates with the device credential (fingerprint,
 * face, or PIN). If device auth is not configured, the user may continue
 * without auth.
 */
object AppLockController {
    var status: AppLockStatus by mutableStateOf(AppLockStatus.locked)
        private set
    var message: String? by mutableStateOf(null)
        private set

    val isUnlocked: Boolean get() = status == AppLockStatus.unlocked

    fun begin() {
        if (status != AppLockStatus.locked) return
        status = AppLockStatus.checking
        message = null
    }

    fun onUnavailable() {
        status = AppLockStatus.unavailable
        message = "Device authentication is not configured. Set a screen lock to keep saved hosts private."
    }

    fun onSuccess() {
        status = AppLockStatus.unlocked
        message = null
    }

    fun onCancelled(text: String?) {
        status = AppLockStatus.locked
        message = text ?: "Authentication was cancelled."
    }

    fun continueWithoutAuth() {
        if (status != AppLockStatus.unavailable) return
        status = AppLockStatus.unlocked
        message = null
    }
}
