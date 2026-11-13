package com.sshterm.data

import com.sshterm.ui.theme.AppPalette
import org.json.JSONArray
import org.json.JSONObject

/**
 * Port of Conduit's AppBackupService: exports/imports hosts, trusted host keys
 * and the theme (palette, font size, keyboard rows, snippets) as a JSON
 * document with format 'conduit.backup'. Secrets are optional on export.
 */
object BackupService {

    const val FORMAT = "conduit.backup"

    data class BackupData(
        val hosts: List<Host>,
        val trustedKeys: List<TrustedKey>,
        val theme: AppSettings?,
    )

    fun exportBackup(
        hosts: List<Host>,
        settings: AppSettings,
        trustedKeys: List<TrustedKey>,
        includeSecrets: Boolean,
    ): String {
        val payload = JSONObject().apply {
            put("hosts", JSONArray().apply {
                hosts.forEach { put(if (includeSecrets) it.toJson() else it.toJson().also { stripSecrets(it) }) }
            })
            put("trustedHostKeys", JSONArray().apply { trustedKeys.forEach { put(it.toJson()) } })
            put("theme", themeToJson(settings, includeSecrets))
        }
        val root = JSONObject().apply {
            put("format", FORMAT)
            put("version", 1)
            put("encrypted", false)
            put("createdAt", java.time.Instant.now().toString())
            put("payload", payload)
        }
        return root.toString(2)
    }

    fun importBackup(raw: String): BackupData? = runCatching {
        val root = JSONObject(raw)
        val format = root.optString("format", "")
        if (format != FORMAT) return@runCatching null
        val payload = root.optJSONObject("payload") ?: return@runCatching null

        val hosts = runCatching {
            val arr = payload.optJSONArray("hosts") ?: JSONArray()
            (0 until arr.length()).mapNotNull {
                runCatching { Host.fromJson(arr.getJSONObject(it)) }.getOrNull()
            }
        }.getOrDefault(emptyList())

        val trustedKeys = runCatching {
            val arr = payload.optJSONArray("trustedHostKeys") ?: JSONArray()
            (0 until arr.length()).mapNotNull {
                runCatching { TrustedKey.fromJson(arr.getJSONObject(it)) }.getOrNull()
            }
        }.getOrDefault(emptyList())

        val theme = runCatching { themeFromJson(payload.optJSONObject("theme")) }.getOrNull()

        BackupData(hosts, trustedKeys, theme)
    }.getOrNull()

    private fun stripSecrets(json: JSONObject) {
        json.put("password", "")
        json.put("privateKey", "")
        json.put("passphrase", "")
    }

    private fun themeToJson(s: AppSettings, includeSecrets: Boolean): JSONObject = JSONObject().apply {
        put("themeMode", s.themeMode.name)
        put("palette", s.palette.name)
        put("terminalFontSize", s.terminalFontSize.toDouble())
        put("terminalKeyboardRows", keyRowListToJson(s.terminalKeyboardRows))
        put("terminalSnippets", JSONArray().apply {
            s.terminalSnippets.forEach { put(it.toJson()) }
        })
        put("terminalMouseInput", s.terminalMouseInput)
        put("terminalEnterSequence", s.terminalEnterSequence.name)
        put("appLockEnabled", s.appLockEnabled)
    }

    private fun themeFromJson(json: JSONObject?): AppSettings? {
        if (json == null) return null
        val palette = AppPalette.entries.firstOrNull { it.name == json.optString("palette") }
            ?: return null
        return AppSettings(
            themeMode = ThemeMode.values().firstOrNull { it.name == json.optString("themeMode") } ?: ThemeMode.dark,
            palette = palette,
            terminalFontSize = AppSettings.clampTerminalFontSize(
                json.optDouble("terminalFontSize", AppSettings.TERMINAL_FONT_SIZE_DEFAULT.toDouble()).toFloat(),
            ),
            terminalKeyboardRows = keyRowListFromJson(json.optString("terminalKeyboardRows", null)),
            terminalSnippets = runCatching {
                Snippet.listFromJson(json.optJSONArray("terminalSnippets"))
            }.getOrDefault(emptyList()),
            terminalMouseInput = json.optBoolean("terminalMouseInput", false),
            terminalEnterSequence = TerminalEnterSequence.values().firstOrNull {
                it.name == json.optString("terminalEnterSequence")
            } ?: TerminalEnterSequence.CR,
            appLockEnabled = json.optBoolean("appLockEnabled", false),
        )
    }
}
