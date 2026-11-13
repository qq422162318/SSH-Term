package com.sshterm.ui.hosts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.data.Host
import com.sshterm.ui.components.ConduitBackdrop
import com.sshterm.ui.components.ConduitGlyph
import com.sshterm.ui.components.ConduitSectionLabel
import com.sshterm.ui.theme.Palette

@Composable
fun HostsScreen(
    viewModel: HostsViewModel,
    onConnect: (Host) -> Unit,
    onAddHost: () -> Unit,
    onEditHost: (Host) -> Unit,
    onOpenSessions: () -> Unit,
    onOpenAppearance: () -> Unit = {},
    onOpenFiles: (Host) -> Unit = {},
) {
    val hosts by viewModel.hosts.collectAsState()
    val query by viewModel.query.collectAsState()
    val tag by viewModel.selectedTag.collectAsState()
    val live = com.sshterm.ssh.SessionsManager.active.size

    ConduitBackdrop {
        Column(Modifier.fillMaxSize()) {
            // Hero row
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConduitGlyph(size = 30.dp)
                Spacer(Modifier.weight(1f))
                GhostIconButton(Icons.Rounded.Palette, "Appearance", onOpenAppearance)
            }

            // Stats row
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile("Saved", hosts.size.toString(), Icons.Rounded.Storage, accent = false, Modifier.weight(1f))
                StatTile("Live sessions", live.toString(), Icons.Rounded.Bolt, accent = live > 0, Modifier.weight(1f))
            }

            // Search
            TextField(
                value = query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                placeholder = { Text("Search machines…", color = Palette.subtle) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Palette.muted) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Palette.panel,
                    unfocusedContainerColor = Palette.panel,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )

            // Section header
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Saved machines", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.W800)
                    Text(
                        "SSH connections you have saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Tag filter
            val tags = viewModel.allTags
            if (tags.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    tags.forEach { t ->
                        TagPill(t, selected = tag == t, onClick = { viewModel.toggleTag(t) })
                    }
                }
            }

            // Host list
            val filtered = viewModel.filtered()
            if (hosts.isEmpty()) {
                EmptyState(onAddHost)
            } else if (filtered.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Palette.subtle, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("No matches", color = Palette.muted)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.id }) { host ->
                        HostCard(
                            host = host,
                            onConnect = { onConnect(host) },
                            onEdit = { onEditHost(host) },
                            onDelete = { viewModel.delete(host.id) },
                            onDuplicate = { viewModel.duplicate(host) },
                            onFiles = { onOpenFiles(host) },
                        )
                    }
                    item { Spacer(Modifier.height(90.dp)) }
                }
            }
        }
    }

    // Floating action button (extended pill)
    Box(
        Modifier
            .fillMaxSize()
            .padding(bottom = 24.dp, end = 20.dp),
        contentAlignment = Alignment.BottomEnd,
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Palette.accent)
                .clickable(onClick = onAddHost)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Add, null, tint = Palette.canvas, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("New machine", color = Palette.canvas, fontWeight = FontWeight.W800)
        }
    }
}

@Composable
private fun GhostIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit = {}) {
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(BorderStroke(1.dp, Palette.hairline), RoundedCornerShape(10.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun StatTile(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Boolean, modifier: Modifier = Modifier) {
    val bg = if (accent) Palette.accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
    val border = if (accent) Palette.accent.copy(alpha = 0.4f) else Palette.hairline
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(BorderStroke(1.dp, border), RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (accent) Palette.accent else Palette.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.W800)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            value,
            fontSize = 28.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight.W900,
            color = if (accent) Palette.accent else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun TagPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) Palette.accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface
    val fg = if (selected) Palette.accent else Palette.muted
    val border = if (selected) Palette.accent.copy(alpha = 0.55f) else Palette.hairline
    Box(
        Modifier
            .clip(CircleShape)
            .background(bg)
            .border(BorderStroke(if (selected) 1.3.dp else 1.dp, border), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(label, color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.W800)
    }
}

@Composable
private fun EmptyState(onAddHost: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.Dns, null, tint = Palette.subtle, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text("No saved machines yet", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text("Add a machine to connect to your SSH server.", color = Palette.muted, style = MaterialTheme.typography.bodySmall)
    }
}
