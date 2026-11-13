package com.sshterm.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.data.SettingsStore
import com.sshterm.data.TrustedKey
import com.sshterm.ui.components.ConfirmDialog
import com.sshterm.ui.theme.Palette

@Composable
fun TrustedKeysScreen(onBack: () -> Unit) {
    val keys = SettingsStore.trustedKeys
    var confirmDelete by remember { mutableStateOf<TrustedKey?>(null) }

    Column(Modifier.fillMaxSize().background(Palette.canvas)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Palette.foreground)
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("Trusted host keys", color = Palette.foreground, fontWeight = FontWeight.W700, fontSize = 16.sp)
                Text("${keys.size} trusted", color = Palette.subtle, fontSize = 12.sp)
            }
        }

        if (keys.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.VpnKey, null, tint = Palette.subtle, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("No trusted host keys", color = Palette.foreground, fontWeight = FontWeight.W700)
                Text("Host fingerprints you approve are saved here.", color = Palette.muted, fontSize = 13.sp)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                items(keys, key = { it.host + it.port + it.fingerprint }) { key ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .background(Palette.panel, RoundedCornerShape(12.dp))
                            .border(BorderStroke(1.dp, Palette.hairline), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${key.host}:${key.port}", color = Palette.foreground, fontWeight = FontWeight.W700, fontSize = 14.sp)
                            Text("${key.keyType} · ${key.fingerprint}", color = Palette.subtle, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                        }
                        IconButton(onClick = { confirmDelete = key }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete", tint = Palette.danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    confirmDelete?.let { key ->
        ConfirmDialog(
            title = "Untrust host key",
            message = "Remove the saved fingerprint for ${key.host}:${key.port}?",
            confirmLabel = "Remove",
        ) {
            SettingsStore.removeTrustedKey(key)
            confirmDelete = null
        }
    }
}
