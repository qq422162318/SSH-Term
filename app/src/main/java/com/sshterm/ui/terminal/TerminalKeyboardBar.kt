package com.sshterm.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.data.Snippet
import com.sshterm.data.TerminalEnterSequence
import com.sshterm.ssh.TerminalBackend
import com.sshterm.ui.theme.Palette

private const val KEY_H = 38
private const val KEY_FONT = 13.5f

@Composable
fun TerminalKeyboardBar(
    session: TerminalBackend?,
    onToggleFullscreen: () -> Unit,
    snippets: List<Snippet> = emptyList(),
    enterSequence: TerminalEnterSequence = TerminalEnterSequence.CR,
) {
    val keys by remember { mutableStateOf(Unit) } // re-render on latch toggle via state below
    var ctrl by remember { mutableStateOf(session?.isCtrlLatch == true) }
    var alt by remember { mutableStateOf(session?.isAltLatch == true) }
    var fullscreen by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .background(Palette.canvas)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Key("/") { send(session, byteArrayOf(0x2f)) }
        Key("Esc") { send(session, ESC) }
        ToggleKey("Ctrl", ctrl) {
            ctrl = !ctrl; session?.setCtrlLatch(ctrl)
        }
        ToggleKey("Alt", alt) {
            alt = !alt; session?.setAltLatch(alt)
        }
        Key("Tab") { send(session, byteArrayOf(0x09)) }
        Key("↑") { send(session, UP) }
        Key("↓") { send(session, DOWN) }
        Key("←") { send(session, LEFT) }
        Key("→") { send(session, RIGHT) }
        Key("-") { send(session, byteArrayOf(0x2d)) }
        Key("|") { send(session, byteArrayOf(0x7c)) }
        Key("Paste") { send(session, com.sshterm.util.ClipboardHelper.paste()?.toByteArray() ?: byteArrayOf()) }
        Key("^C") { send(session, byteArrayOf(0x03)) }
        Key("^D") { send(session, byteArrayOf(0x04)) }
        Key("^Z") { send(session, byteArrayOf(0x1a)) }
        Key("^L") { send(session, byteArrayOf(0x0c)) }
        Key(":") { send(session, byteArrayOf(0x3a)) }
        Key("Home") { send(session, HOME) }
        Key("End") { send(session, END) }
        Key("PgUp") { send(session, PGUP) }
        Key("PgDn") { send(session, PGDN) }
        FnMenu(session)
        SnipMenu(session, snippets, enterSequence)
        ToggleKey("Full", fullscreen) {
            fullscreen = !fullscreen; onToggleFullscreen()
        }
    }
}

@Composable
private fun SnipMenu(
    session: TerminalBackend?,
    snippets: List<Snippet>,
    enterSequence: TerminalEnterSequence,
) {
    val visible = snippets.filter { !it.hidden }
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .height(KEY_H.dp)
                .padding(horizontal = 2.dp)
                .background(Palette.panel, RoundedCornerShape(8.dp))
                .border(1.dp, Palette.hairline, RoundedCornerShape(8.dp))
                .clickable { open = true }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Snip", color = Palette.foreground, fontSize = KEY_FONT.sp, fontWeight = FontWeight.W700)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (visible.isEmpty()) {
                DropdownMenuItem(text = { Text("No snippets", color = Palette.subtle) }, onClick = { open = false })
            }
            visible.forEach { snippet ->
                DropdownMenuItem(
                    text = { Text(snippet.label, maxLines = 1) },
                    onClick = {
                        open = false
                        send(session, snippet.text.toByteArray())
                        if (snippet.submit) send(session, enterSequence.value.toByteArray())
                    },
                )
            }
        }
    }
}

private fun send(session: TerminalBackend?, bytes: ByteArray) {
    if (bytes.isNotEmpty()) session?.write(bytes)
}

@Composable
private fun Key(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .height(KEY_H.dp)
            .padding(horizontal = 2.dp)
            .background(Palette.panel, RoundedCornerShape(8.dp))
            .border(1.dp, Palette.hairline, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Palette.foreground, fontSize = KEY_FONT.sp, fontWeight = FontWeight.W700)
    }
}

@Composable
private fun ToggleKey(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) Palette.accent.copy(alpha = 0.22f) else Palette.panel
    val border = if (selected) Palette.accent.copy(alpha = 0.7f) else Palette.hairline
    val fg = if (selected) Palette.accent else Palette.foreground
    Box(
        Modifier
            .height(KEY_H.dp)
            .padding(horizontal = 2.dp)
            .background(bg, RoundedCornerShape(8.dp))
            .border(1.3.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontSize = KEY_FONT.sp, fontWeight = FontWeight.W800, letterSpacing = 0.4.sp)
    }
}

@Composable
private fun FnMenu(session: TerminalBackend?) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .height(KEY_H.dp)
                .padding(horizontal = 2.dp)
                .background(Palette.panel, RoundedCornerShape(8.dp))
                .border(1.dp, Palette.hairline, RoundedCornerShape(8.dp))
                .clickable { open = true }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Fn", color = Palette.foreground, fontSize = KEY_FONT.sp, fontWeight = FontWeight.W700)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            F1_F12.forEachIndexed { i, seq ->
                DropdownMenuItem(
                    text = { Text("F${i + 1}") },
                    onClick = { open = false; send(session, seq) },
                )
            }
        }
    }
}

// ---- Escape sequences ----
private val ESC = byteArrayOf(0x1b)
private val UP = byteArrayOf(0x1b, 0x5b, 0x41)
private val DOWN = byteArrayOf(0x1b, 0x5b, 0x42)
private val RIGHT = byteArrayOf(0x1b, 0x5b, 0x43)
private val LEFT = byteArrayOf(0x1b, 0x5b, 0x44)
private val HOME = byteArrayOf(0x1b, 0x5b, 0x48)
private val END = byteArrayOf(0x1b, 0x5b, 0x46)
private val PGUP = byteArrayOf(0x1b, 0x5b, 0x35, 0x7e)
private val PGDN = byteArrayOf(0x1b, 0x5b, 0x36, 0x7e)
private val F1_F12 = listOf(
    byteArrayOf(0x1b, 0x4f, 0x50), byteArrayOf(0x1b, 0x4f, 0x51),
    byteArrayOf(0x1b, 0x4f, 0x52), byteArrayOf(0x1b, 0x4f, 0x53),
    byteArrayOf(0x1b, 0x5b, 0x31, 0x35, 0x7e), byteArrayOf(0x1b, 0x5b, 0x31, 0x37, 0x7e),
    byteArrayOf(0x1b, 0x5b, 0x31, 0x38, 0x7e), byteArrayOf(0x1b, 0x5b, 0x31, 0x39, 0x7e),
    byteArrayOf(0x1b, 0x5b, 0x32, 0x30, 0x7e), byteArrayOf(0x1b, 0x5b, 0x32, 0x31, 0x7e),
    byteArrayOf(0x1b, 0x5b, 0x32, 0x33, 0x7e), byteArrayOf(0x1b, 0x5b, 0x32, 0x34, 0x7e),
)
