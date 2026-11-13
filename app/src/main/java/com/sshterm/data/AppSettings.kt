package com.sshterm.data

import com.sshterm.ui.theme.AppPalette

enum class ThemeMode { dark, light, system }

enum class TerminalEnterSequence(val label: String, val value: String) {
    CR("CR", "\r"),
    LF("LF", "\n"),
    CRLF("CRLF", "\r\n"),
}

/** Conduit's persisted appearance + terminal preferences. */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.dark,
    val palette: AppPalette = AppPalette.catppuccin,
    val terminalFontSize: Float = TERMINAL_FONT_SIZE_DEFAULT,
    val terminalKeyboardRows: List<TerminalKeyRow> = listOf(DEFAULT_KEY_ROW),
    val terminalSnippets: List<Snippet> = emptyList(),
    val terminalMouseInput: Boolean = false,
    val terminalEnterSequence: TerminalEnterSequence = TerminalEnterSequence.CR,
    val appLockEnabled: Boolean = false,
) {
    val fontSize: Float get() = clampTerminalFontSize(terminalFontSize)

    companion object {
        const val TERMINAL_FONT_SIZE_DEFAULT = 13.5f
        const val TERMINAL_FONT_SIZE_MIN = 4.0f
        const val TERMINAL_FONT_SIZE_MAX = 30.0f
        const val TERMINAL_FONT_SIZE_STEP = 0.5f

        fun clampTerminalFontSize(size: Float): Float =
            (size / TERMINAL_FONT_SIZE_STEP).let { (it).roundTo() * TERMINAL_FONT_SIZE_STEP }
                .coerceIn(TERMINAL_FONT_SIZE_MIN, TERMINAL_FONT_SIZE_MAX)
    }
}

private fun Float.roundTo(): Int = Math.round(this)
