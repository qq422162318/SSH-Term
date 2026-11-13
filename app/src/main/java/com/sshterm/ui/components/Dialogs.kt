package com.sshterm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sshterm.ui.theme.Palette

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "OK",
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = Palette.panelElevated,
        title = { Text(title, color = Palette.foreground, fontWeight = FontWeight.W700) },
        text = { Text(message, color = Palette.muted) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel, color = Palette.danger, fontWeight = FontWeight.W700) }
        },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    label: String,
    initial: String,
    confirm: String,
    numeric: Boolean = false,
    onConfirm: (String) -> Unit,
) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = {},
        containerColor = Palette.panelElevated,
        title = { Text(title, color = Palette.foreground, fontWeight = FontWeight.W700) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(label, color = Palette.muted) },
                    singleLine = true,
                    keyboardOptions = if (numeric) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                    modifier = Modifier.fillMaxWidth().background(Palette.panel, RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }) { Text(confirm, color = Palette.accent, fontWeight = FontWeight.W700) }
        },
        dismissButton = {
            TextButton(onClick = { onConfirm("") }) { Text("Cancel", color = Palette.subtle) }
        },
    )
}
