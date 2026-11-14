package com.sshterm.ui.hosts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.data.HardwareKey
import com.sshterm.fido.SkKey
import com.sshterm.ui.theme.Palette
import java.util.UUID

/**
 * Dialog that imports an OpenSSH `*_sk` stub (the file `ssh-keygen -t
 * ed25519-sk` wrote) and stores it as a [HardwareKey]. Mirrors Conduit's
 * add_hardware_key_sheet: paste the stub, see the parsed summary, add a label.
 */
@Composable
fun AddHardwareKeyDialog(
    onDismiss: () -> Unit,
    onAdd: (HardwareKey) -> Unit,
) {
    var stub by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }

    val parsed: SkKey? = remember(stub) {
        if (stub.isBlank()) null
        else runCatching { SkKey.parseStub(stub) }.getOrNull()
    }
    val parseError: String? = remember(stub) {
        if (stub.isBlank()) null
        else runCatching { SkKey.parseStub(stub) }
            .exceptionOrNull()?.message
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add hardware security key", fontWeight = FontWeight.W800) },
        text = {
            Column {
                Text(
                    "粘贴由 ssh-keygen -t ed25519-sk 生成的 *_sk 桩文件内容。密钥本身保存在硬件令牌上,此文件仅含公钥与凭据引用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.muted,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = stub,
                    onValueChange = { stub = it },
                    label = { Text("SK stub (…_sk file)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                parsed?.let { key ->
                    Spacer(Modifier.height(12.dp))
                    KeySummaryCard(key)
                }
                parseError?.let { err ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (stub.isNotBlank()) "无法解析: $err" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAdd(
                        HardwareKey(
                            id = UUID.randomUUID().toString(),
                            label = label.trim(),
                            privateKey = stub.trim(),
                        ),
                    )
                },
                enabled = parsed != null,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.accent),
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Palette.muted) }
        },
    )
}

@Composable
private fun KeySummaryCard(key: SkKey) {
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Row {
            Text(
                if (key.isEd25519) "Ed25519 SK" else "ECDSA SK",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.W700,
                color = Palette.accent,
            )
            Spacer(Modifier.width(8.dp))
            if (key.requiresUserVerification) {
                Text("UV", color = Palette.muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Fingerprint", style = MaterialTheme.typography.labelSmall, color = Palette.muted)
        Text(
            key.fingerprintSha256,
            style = MaterialTheme.typography.bodySmall,
            color = Palette.foreground,
        )
        if (key.comment.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("Comment", style = MaterialTheme.typography.labelSmall, color = Palette.muted)
            Text(key.comment, style = MaterialTheme.typography.bodySmall)
        }
        if (key.application.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("Application", style = MaterialTheme.typography.labelSmall, color = Palette.muted)
            Text(key.application, style = MaterialTheme.typography.bodySmall)
        }
    }
}
