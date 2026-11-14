package com.sshterm.ui.hosts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.data.AuthMethod
import com.sshterm.data.HardwareKey
import com.sshterm.data.Host
import com.sshterm.fido.SkKey
import com.sshterm.ui.components.ConduitBackdrop
import com.sshterm.ui.theme.Palette
import java.util.UUID

@Composable
fun HostFormScreen(
    existing: Host?,
    onSave: (Host) -> Unit,
    onBack: () -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var port by remember { mutableStateOf((existing?.port ?: 22).toString()) }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    var authMethod by remember { mutableStateOf(existing?.authMethod ?: AuthMethod.password) }
    var password by remember { mutableStateOf(existing?.password ?: "") }
    var privateKey by remember { mutableStateOf(existing?.privateKey ?: "") }
    var passphrase by remember { mutableStateOf(existing?.passphrase ?: "") }
    var hardwareKeys by remember { mutableStateOf(existing?.hardwareKeys ?: emptyList()) }
    var showAddKey by remember { mutableStateOf(false) }
    var tagsText by remember { mutableStateOf(existing?.tags?.joinToString(", ") ?: "") }
    var useMosh by remember { mutableStateOf(existing?.useMosh ?: false) }

    val isEditing = existing != null
    val fieldShape = RoundedCornerShape(12.dp)

    ConduitBackdrop {
        Column(Modifier.fillMaxSize()) {
            // Header
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = MaterialTheme.colorScheme.onSurface)
                }
                Column(Modifier.padding(start = 8.dp)) {
                    Text(
                        if (isEditing) "Edit machine" else "New machine",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.W800,
                    )
                    Text(
                        if (isEditing) "Update connection details and credentials." else "Connection profile and credentials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.muted,
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                FormField("Name", name, { name = it }, placeholder = "My server")
                Spacer(Modifier.height(14.dp))
                FormField("Host", host, { host = it }, placeholder = "example.com")
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter { c -> c.isDigit() } },
                        label = { Text("Port") },
                        modifier = Modifier.weight(0.4f),
                        singleLine = true,
                        shape = fieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors(),
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        modifier = Modifier.weight(0.6f),
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors(),
                    )
                }

                Spacer(Modifier.height(18.dp))
                Text("Authentication", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.W800)
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val methods = listOf(AuthMethod.password, AuthMethod.privateKey, AuthMethod.hardwareKey)
                    methods.forEachIndexed { i, m ->
                        SegmentedButton(
                            selected = authMethod == m,
                            onClick = { authMethod = m },
                            shape = SegmentedButtonDefaults.itemShape(i, methods.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = Palette.accent.copy(alpha = 0.16f),
                                activeContentColor = Palette.accent,
                                inactiveContainerColor = Palette.panel,
                                inactiveContentColor = Palette.muted,
                            ),
                        ) {
                            Text(
                                when (m) {
                                    AuthMethod.password -> "Password"
                                    AuthMethod.privateKey -> "Key"
                                    AuthMethod.hardwareKey -> "SK"
                                },
                            )
                        }
                    }
                }

                if (authMethod == AuthMethod.password) {
                    Spacer(Modifier.height(14.dp))
                    FormField("Password", password, { password = it }, isPassword = true, placeholder = "••••••••")
                } else if (authMethod == AuthMethod.privateKey) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = privateKey,
                        onValueChange = { privateKey = it },
                        label = { Text("Private key (PEM or OpenSSH)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        shape = fieldShape,
                        colors = fieldColors(),
                    )
                    Spacer(Modifier.height(14.dp))
                    FormField("Key passphrase", passphrase, { passphrase = it }, isPassword = true)
                } else {
                    Spacer(Modifier.height(14.dp))
                    HardwareKeySection(
                        keys = hardwareKeys,
                        onAddClick = { showAddKey = true },
                        onDelete = { id ->
                            hardwareKeys = hardwareKeys.filterNot { it.id == id }
                        },
                    )
                }

                Spacer(Modifier.height(18.dp))
                FormField("Tags", tagsText, { tagsText = it }, placeholder = "production, edge, eu-west…")

                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Use Mosh", color = Palette.foreground, fontSize = 14.sp, fontWeight = FontWeight.W600)
                        Text(
                            "Mosh uses a bundled client and needs mosh-server installed on the remote.",
                            color = Palette.subtle,
                            fontSize = 11.5.sp,
                        )
                    }
                    Switch(checked = useMosh, onCheckedChange = { useMosh = it })
                }

                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = {
                        val tags = tagsText.split(",", " ").map { it.trim() }
                            .filter { it.isNotEmpty() }.distinct()
                        onSave(
                            Host(
                                id = existing?.id ?: UUID.randomUUID().toString(),
                                name = name.trim(),
                                host = host.trim(),
                                port = port.toIntOrNull() ?: 22,
                                username = username.trim(),
                                authMethod = authMethod,
                                password = if (authMethod == AuthMethod.password) password else "",
                                privateKey = if (authMethod == AuthMethod.privateKey) privateKey else "",
                                passphrase = passphrase,
                                hardwareKeys = if (authMethod == AuthMethod.hardwareKey) hardwareKeys else emptyList(),
                                tags = tags,
                                connectionTimeoutSeconds = existing?.connectionTimeoutSeconds ?: 12,
                                lastConnectedAt = existing?.lastConnectedAt,
                                useMosh = useMosh,
                                moshLocale = existing?.moshLocale ?: "C.UTF-8",
                                moshPorts = existing?.moshPorts ?: "",
                            )
                        )
                    },
                    enabled = name.isNotBlank() && host.isNotBlank() && port.toIntOrNull()?.let { it in 1..65535 } == true,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Palette.accent,
                        contentColor = Palette.canvas,
                    ),
                ) {
                    Icon(Icons.Rounded.Check, null, modifier = Modifier.padding(end = 8.dp))
                    Text(if (isEditing) "Save changes" else "Add machine", fontWeight = FontWeight.W700)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Stored on-device only • never synced to the cloud",
                    style = MaterialTheme.typography.labelSmall,
                    color = Palette.muted,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showAddKey) {
        AddHardwareKeyDialog(
            onDismiss = { showAddKey = false },
            onAdd = { key ->
                hardwareKeys = hardwareKeys + key
                showAddKey = false
            },
        )
    }
}

@Composable
private fun HardwareKeySection(
    keys: List<HardwareKey>,
    onAddClick: () -> Unit,
    onDelete: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (keys.isEmpty()) {
            Text(
                "未添加硬件安全密钥。用 ssh-keygen -t ed25519-sk 在电脑上生成后导入。",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.muted,
            )
        } else {
            keys.forEachIndexed { i, key ->
                if (i > 0) HorizontalDivider(color = Palette.hairline)
                val parsed = runCatching { SkKey.parseStub(key.privateKey) }.getOrNull()
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            key.label.ifBlank { parsed?.comment?.ifBlank { null } ?: "Security key" },
                            color = Palette.foreground,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.W600,
                        )
                        Text(
                            parsed?.let { "${if (it.isEd25519) "Ed25519 SK" else "ECDSA SK"} • ${it.fingerprintSha256}" }
                                ?: "无法解析密钥",
                            color = Palette.subtle,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                        )
                    }
                    IconButton(onClick = { onDelete(key.id) }) {
                        Icon(Icons.Rounded.Delete, "Remove", tint = Palette.muted)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onAddClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.padding(end = 6.dp))
            Text("Add security key")
        }
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String = "",
    isPassword: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder, color = Palette.subtle) }) else null,
        modifier = Modifier.fillMaxWidth(),
        singleLine = !isPassword,
        minLines = if (isPassword) 1 else 1,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        shape = RoundedCornerShape(12.dp),
        colors = fieldColors(),
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Palette.accent,
    unfocusedBorderColor = Palette.hairline,
    focusedLabelColor = Palette.accent,
    unfocusedLabelColor = Palette.muted,
    cursorColor = Palette.accent,
    focusedTextColor = Palette.foreground,
    unfocusedTextColor = Palette.foreground,
    focusedContainerColor = Palette.panel.copy(alpha = 0.5f),
    unfocusedContainerColor = Palette.panel.copy(alpha = 0.5f),
)
