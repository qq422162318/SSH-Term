package com.sshterm.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sshterm.ui.theme.AppPalette
import com.sshterm.ui.theme.Palette
import com.sshterm.ui.theme.applyTerminalPalette

/**
 * App-wide observable settings + trusted keys. Screens read [settings] (a
 * Compose state) so they recompose when the user changes a preference.
 * Backed by [SettingsRepository] for persistence.
 */
object SettingsStore {
    private lateinit var repo: SettingsRepository

    var settings by mutableStateOf(AppSettings())
        private set
    var trustedKeys by mutableStateOf<List<TrustedKey>>(emptyList())
        private set

    fun init(context: Context) {
        repo = SettingsRepository(context)
        settings = repo.settings.value
        trustedKeys = repo.loadTrustedKeys()
        Palette.selected = settings.palette
        applyTerminalPalette()
    }

    fun update(s: AppSettings) {
        settings = s
        repo.setSettings(s)
        Palette.selected = s.palette
        applyTerminalPalette()
    }

    fun setPalette(p: AppPalette) = update(settings.copy(palette = p))
    fun setFontSize(size: Float) = update(settings.copy(terminalFontSize = AppSettings.clampTerminalFontSize(size)))
    fun setKeyboardRows(rows: List<TerminalKeyRow>) = update(settings.copy(terminalKeyboardRows = rows))
    fun setMouseInput(on: Boolean) = update(settings.copy(terminalMouseInput = on))
    fun setEnterSequence(seq: TerminalEnterSequence) = update(settings.copy(terminalEnterSequence = seq))
    fun setGlobalSnippets(snippets: List<Snippet>) = update(settings.copy(terminalSnippets = snippets))
    fun setAppLockEnabled(on: Boolean) = update(settings.copy(appLockEnabled = on))

    fun addTrustedKey(key: TrustedKey) {
        val updated = (trustedKeys.filterNot { it.host == key.host && it.port == key.port } + key)
        trustedKeys = updated
        repo.saveTrustedKeys(updated)
    }

    fun removeTrustedKey(key: TrustedKey) {
        val updated = trustedKeys.filterNot { it.host == key.host && it.port == key.port && it.fingerprint == key.fingerprint }
        trustedKeys = updated
        repo.saveTrustedKeys(updated)
    }

    fun isTrusted(host: String, port: Int, fingerprint: String): Boolean =
        trustedKeys.any { it.host == host && it.port == port && it.fingerprint == fingerprint }

    /** Import a list of trusted keys (used by backup restore). */
    fun replaceTrustedKeys(keys: List<TrustedKey>) {
        trustedKeys = keys
        repo.saveTrustedKeys(keys)
    }
}
