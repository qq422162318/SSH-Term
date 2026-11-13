package com.sshterm.data

import android.content.Context
import android.content.SharedPreferences
import com.sshterm.ui.theme.AppPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray

/**
 * Persists appearance/terminal preferences, global snippets and trusted host
 * keys in SharedPreferences. Exposes an observable [settings] StateFlow so
 * Compose screens recompose when a preference changes.
 */
class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("sshterm_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings

    fun setSettings(s: AppSettings) {
        val mode = s.themeMode.name
        prefs.edit()
            .putString(KEY_THEME_MODE, mode)
            .putString(KEY_PALETTE, s.palette.name)
            .putFloat(KEY_FONT_SIZE, s.terminalFontSize)
            .putString(KEY_KEYBOARD_ROWS, keyRowListToJson(s.terminalKeyboardRows))
            .putString(KEY_SNIPPETS, snippetListToJson(s.terminalSnippets))
            .putBoolean(KEY_MOUSE_INPUT, s.terminalMouseInput)
            .putString(KEY_ENTER_SEQUENCE, s.terminalEnterSequence.name)
            .putBoolean(KEY_APP_LOCK, s.appLockEnabled)
            .apply()
        _settings.value = s
    }

    fun setPalette(palette: AppPalette) {
        setSettings(_settings.value.copy(palette = palette))
    }

    fun setFontSize(size: Float) {
        setSettings(_settings.value.copy(terminalFontSize = AppSettings.clampTerminalFontSize(size)))
    }

    fun setKeyboardRows(rows: List<TerminalKeyRow>) {
        setSettings(_settings.value.copy(terminalKeyboardRows = rows))
    }

    fun setMouseInput(on: Boolean) {
        setSettings(_settings.value.copy(terminalMouseInput = on))
    }

    fun setEnterSequence(seq: TerminalEnterSequence) {
        setSettings(_settings.value.copy(terminalEnterSequence = seq))
    }

    fun setGlobalSnippets(snippets: List<Snippet>) {
        setSettings(_settings.value.copy(terminalSnippets = snippets))
    }

    fun setAppLockEnabled(on: Boolean) {
        setSettings(_settings.value.copy(appLockEnabled = on))
    }

    private fun loadSettings(): AppSettings {
        val mode = ThemeMode.values().firstOrNull { it.name == prefs.getString(KEY_THEME_MODE, null) }
            ?: ThemeMode.dark
        val palette = AppPalette.entries.firstOrNull { it.name == prefs.getString(KEY_PALETTE, null) }
            ?: AppPalette.catppuccin
        val fontSize = if (prefs.contains(KEY_FONT_SIZE)) prefs.getFloat(KEY_FONT_SIZE, AppSettings.TERMINAL_FONT_SIZE_DEFAULT)
        else AppSettings.TERMINAL_FONT_SIZE_DEFAULT
        val rows = keyRowListFromJson(prefs.getString(KEY_KEYBOARD_ROWS, null))
        val snippets = snippetListFromJson(prefs.getString(KEY_SNIPPETS, null))
        val mouse = prefs.getBoolean(KEY_MOUSE_INPUT, false)
        val enter = TerminalEnterSequence.values().firstOrNull {
            it.name == prefs.getString(KEY_ENTER_SEQUENCE, null)
        } ?: TerminalEnterSequence.CR
        return AppSettings(
            themeMode = mode,
            palette = palette,
            terminalFontSize = fontSize,
            terminalKeyboardRows = rows,
            terminalSnippets = snippets,
            terminalMouseInput = mouse,
            terminalEnterSequence = enter,
            appLockEnabled = prefs.getBoolean(KEY_APP_LOCK, false),
        )
    }

    // ---- Trusted host keys ----
    fun loadTrustedKeys(): List<TrustedKey> = runCatching {
        val raw = prefs.getString(KEY_TRUSTED_KEYS, null) ?: return@runCatching emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull {
            runCatching { TrustedKey.fromJson(arr.getJSONObject(it)) }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun saveTrustedKeys(keys: List<TrustedKey>) {
        prefs.edit().putString(KEY_TRUSTED_KEYS, JSONArray().apply {
            keys.forEach { put(it.toJson()) }
        }.toString()).apply()
    }

    companion object {
        private const val KEY_THEME_MODE = "conduit.theme_mode.v1"
        private const val KEY_PALETTE = "conduit.palette.v1"
        private const val KEY_FONT_SIZE = "conduit.terminal_font_size.v1"
        private const val KEY_KEYBOARD_ROWS = "conduit.terminal_keyboard_rows.v1"
        private const val KEY_SNIPPETS = "conduit.terminal_snippets.v1"
        private const val KEY_MOUSE_INPUT = "conduit.terminal_mouse_input.v1"
        private const val KEY_ENTER_SEQUENCE = "conduit.terminal_enter_sequence.v1"
        private const val KEY_APP_LOCK = "conduit.app_lock.v1"
        private const val KEY_TRUSTED_KEYS = "conduit.trusted_keys.v1"

        fun snippetListToJson(snippets: List<Snippet>): String =
            JSONArray().apply { snippets.forEach { put(it.toJson()) } }.toString()

        fun snippetListFromJson(raw: String?): List<Snippet> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching { Snippet.listFromJson(JSONArray(raw)) }.getOrDefault(emptyList())
        }
    }
}
