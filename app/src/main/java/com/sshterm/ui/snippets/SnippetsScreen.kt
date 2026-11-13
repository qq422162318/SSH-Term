package com.sshterm.ui.snippets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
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
import com.sshterm.data.Snippet
import com.sshterm.ui.components.TextInputDialog
import com.sshterm.ui.theme.Palette
import java.util.UUID

@Composable
fun SnippetsScreen(
    title: String,
    snippets: List<Snippet>,
    onSave: (List<Snippet>) -> Unit,
    onBack: () -> Unit,
) {
    var editing by remember { mutableStateOf<Snippet?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Snippet?>(null) }

    Column(Modifier.fillMaxSize().background(Palette.canvas)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Palette.foreground)
            }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(title, color = Palette.foreground, fontWeight = FontWeight.W700, fontSize = 16.sp)
                Text("${snippets.size} snippet${if (snippets.size == 1) "" else "s"}", color = Palette.subtle, fontSize = 12.sp)
            }
            IconButton(onClick = { showAdd = true }) {
                Icon(Icons.Rounded.Add, "Add snippet", tint = Palette.accent)
            }
        }

        if (snippets.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Terminal, null, tint = Palette.subtle, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("No snippets yet", color = Palette.foreground, fontWeight = FontWeight.W700)
                Text("Add commands you reuse often to insert them from the terminal.", color = Palette.muted, fontSize = 13.sp)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                items(snippets, key = { it.id }) { snippet ->
                    SnippetRow(
                        snippet = snippet,
                        onEdit = { editing = snippet },
                        onDelete = { confirmDelete = snippet },
                        onToggleHidden = {
                            onSave(snippets.map { if (it.id == snippet.id) it.copy(hidden = !it.hidden) else it })
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showAdd) {
        SnippetEditorDialog(
            initial = Snippet(id = UUID.randomUUID().toString(), label = "", text = ""),
            confirm = "Add",
            onDismiss = { showAdd = false },
            onSave = { s ->
                onSave(snippets + s)
                showAdd = false
            },
        )
    }
    editing?.let { s ->
        SnippetEditorDialog(
            initial = s,
            confirm = "Save",
            onDismiss = { editing = null },
            onSave = { updated ->
                onSave(snippets.map { if (it.id == s.id) updated else it })
                editing = null
            },
        )
    }
    confirmDelete?.let { s ->
        com.sshterm.ui.components.ConfirmDialog(
            title = "Delete snippet",
            message = "Delete \"${s.label}\"?",
            confirmLabel = "Delete",
        ) {
            onSave(snippets.filterNot { it.id == s.id })
            confirmDelete = null
        }
    }
}

@Composable
private fun SnippetRow(
    snippet: Snippet,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleHidden: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Palette.panel, RoundedCornerShape(12.dp))
            .border(BorderStroke(1.dp, Palette.hairline), RoundedCornerShape(12.dp))
            .clickable { onEdit() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).background(Palette.panelElevated, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Bolt, null, tint = Palette.accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(snippet.label, color = Palette.foreground, fontWeight = FontWeight.W700, fontSize = 14.sp)
            Text(
                snippet.text.replace('\n', ' ').ifBlank { "(empty)" },
                color = Palette.subtle,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleHidden, modifier = Modifier.size(30.dp)) {
                Icon(
                    Icons.Rounded.Edit,
                    "Edit",
                    tint = if (snippet.hidden) Palette.subtle else Palette.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.DeleteOutline, "Delete", tint = Palette.danger, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun SnippetEditorDialog(
    initial: Snippet,
    confirm: String,
    onDismiss: () -> Unit,
    onSave: (Snippet) -> Unit,
) {
    var label by remember { mutableStateOf(initial.label) }
    var text by remember { mutableStateOf(initial.text) }
    var hidden by remember { mutableStateOf(initial.hidden) }
    var submit by remember { mutableStateOf(initial.submit) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.panelElevated,
        title = { Text(if (confirm == "Add") "New snippet" else "Edit snippet", color = Palette.foreground, fontWeight = FontWeight.W700) },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label", color = Palette.muted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().background(Palette.panel, RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Command / text", color = Palette.muted) },
                    modifier = Modifier.fillMaxWidth().height(110.dp).background(Palette.panel, RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Submit after insert (Enter)", color = Palette.foreground, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = submit, onCheckedChange = { submit = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Hidden from menu", color = Palette.foreground, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = hidden, onCheckedChange = { hidden = it })
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                if (label.isNotBlank()) {
                    onSave(initial.copy(label = label.trim(), text = text, hidden = hidden, submit = submit))
                }
            }) { Text(confirm, color = Palette.accent, fontWeight = FontWeight.W700) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel", color = Palette.subtle) }
        },
    )
}
