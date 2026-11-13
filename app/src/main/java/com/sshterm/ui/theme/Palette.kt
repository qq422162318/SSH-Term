package com.sshterm.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.termux.terminal.TerminalColors

/**
 * The currently-selected Conduit palette. All colors here are getters that
 * read from [selected], so Compose recomposes any screen that reads them when
 * the user picks a new palette in the Appearance sheet.
 */
object Palette {
    private val _selected = mutableStateOf(AppPalette.catppuccin)
    var selected: AppPalette
        get() = _selected.value
        set(v) { _selected.value = v }

    private val spec get() = selected.spec

    val accent get() = spec.accent
    val accentSecondary get() = spec.accentSecondary
    val canvas get() = spec.canvas
    val panel get() = spec.panel
    val panelElevated get() = spec.panelElevated
    val hairline get() = spec.hairline
    val border get() = spec.border
    val foreground get() = spec.foreground
    val muted get() = spec.mutedForeground
    val subtle get() = spec.subtleForeground
    val success get() = spec.success
    val warning get() = spec.warning
    val danger get() = spec.danger

    /** Dark terminal theme (16 colors + cursor/selection/background/foreground). */
    val term get() = spec.terminalDark

    val termBlack get() = term.black
    val termRed get() = term.red
    val termGreen get() = term.green
    val termYellow get() = term.yellow
    val termBlue get() = term.blue
    val termMagenta get() = term.magenta
    val termCyan get() = term.cyan
    val termWhite get() = term.white
    val termBrightBlack get() = term.brightBlack
    val termBrightRed get() = term.brightRed
    val termBrightGreen get() = term.brightGreen
    val termBrightYellow get() = term.brightYellow
    val termBrightBlue get() = term.brightBlue
    val termBrightMagenta get() = term.brightMagenta
    val termBrightCyan get() = term.brightCyan
    val termBrightWhite get() = term.brightWhite
    val termBackground get() = term.background
    val termForeground get() = term.foreground
    val termSelection get() = term.selection
}

/** Convert a Compose Color to a 0xAARRGGBB int for the Termux renderer. */
fun Color.toArgbInt(): Int {
    val r = (red * 255 + 0.5f).toInt().coerceIn(0, 255)
    val g = (green * 255 + 0.5f).toInt().coerceIn(0, 255)
    val b = (blue * 255 + 0.5f).toInt().coerceIn(0, 255)
    val a = (alpha * 255 + 0.5f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * Push the currently-selected palette's dark terminal theme into the shared
 * [com.termux.terminal.TerminalColors.COLOR_SCHEME]. The Termux emulator
 * copies these colors when it is constructed, so call this before creating a
 * session (and again whenever the palette changes).
 */
fun applyTerminalPalette() {
    val t = Palette.term
    TerminalColors.COLOR_SCHEME.setPaletteColors(
        intArrayOf(
            t.black.toArgbInt(), t.red.toArgbInt(), t.green.toArgbInt(), t.yellow.toArgbInt(),
            t.blue.toArgbInt(), t.magenta.toArgbInt(), t.cyan.toArgbInt(), t.white.toArgbInt(),
            t.brightBlack.toArgbInt(), t.brightRed.toArgbInt(), t.brightGreen.toArgbInt(),
            t.brightYellow.toArgbInt(), t.brightBlue.toArgbInt(), t.brightMagenta.toArgbInt(),
            t.brightCyan.toArgbInt(), t.brightWhite.toArgbInt(),
        ),
        t.foreground.toArgbInt(),
        t.background.toArgbInt(),
        t.cursor.toArgbInt(),
    )
}
