package com.sshterm.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.ssh.HostKeyPrompt
import com.sshterm.ui.theme.Palette

/**
 * Overlay shown when sshj meets an unknown host key: asks the user whether to
 * trust it. Sits on top of the whole navigation graph so it appears regardless
 * of the screen the connect was launched from.
 */
@Composable
fun HostKeyPromptHost() {
    val req = HostKeyPrompt.pending
    if (req != null) {
        AlertDialog(
            onDismissRequest = { req.resolve(false) },
            containerColor = Palette.panelElevated,
            title = { Text("Confirm host key", color = Palette.foreground, fontWeight = FontWeight.W700) },
            text = {
                Column {
                    Text(
                        "The authenticity of ${req.host}:${req.port} can't be established.",
                        color = Palette.muted,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Key type", color = Palette.subtle, fontSize = 11.sp, fontWeight = FontWeight.W700)
                    Text(req.keyType, color = Palette.foreground, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Fingerprint", color = Palette.subtle, fontSize = 11.sp, fontWeight = FontWeight.W700)
                    Text(
                        req.fingerprint,
                        color = Palette.foreground,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Only trust this host if you recognize the fingerprint above.", color = Palette.subtle, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { req.resolve(true) }) {
                    Text("Trust", color = Palette.accent, fontWeight = FontWeight.W700)
                }
            },
            dismissButton = {
                TextButton(onClick = { req.resolve(false) }) {
                    Text("Reject", color = Palette.danger, fontWeight = FontWeight.W700)
                }
            },
        )
    }
}
