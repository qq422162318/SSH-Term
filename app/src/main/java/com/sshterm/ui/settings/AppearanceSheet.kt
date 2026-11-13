package com.sshterm.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.data.AppSettings
import com.sshterm.data.SettingsStore
import com.sshterm.data.TerminalEnterSequence
import com.sshterm.data.ThemeMode
import com.sshterm.ui.components.ConduitGlyph
import com.sshterm.ui.components.ConduitSectionLabel
import com.sshterm.ui.theme.AppPalette
import com.sshterm.ui.theme.Palette

@Composable
fun AppearanceSheet(
    onDismiss: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenSnippets: () -> Unit,
    onOpenTrustedKeys: () -> Unit,
) {
    val settings = SettingsStore.settings
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Appearance", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.weight(1f))
            ConduitGlyph(size = 24.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Pick a developer palette. The home screen, editor, and dialogs share the same look.",
            color = Palette.muted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(18.dp))

        ConduitSectionLabel("Mode")
        Spacer(Modifier.height(10.dp))
        ModeSelector(
            selected = settings.themeMode,
            onSelect = { SettingsStore.update(settings.copy(themeMode = it)) },
        )

        Spacer(Modifier.height(22.dp))
        ConduitSectionLabel("Terminal")
        Spacer(Modifier.height(10.dp))
        TerminalControls()

        Spacer(Modifier.height(22.dp))
        ConduitSectionLabel("Home")
        Spacer(Modifier.height(10.dp))
        HomeControls(onOpenSnippets, onOpenTrustedKeys)

        Spacer(Modifier.height(22.dp))
        ConduitSectionLabel("Security")
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("App lock", color = Palette.foreground, fontSize = 14.sp, fontWeight = FontWeight.W600)
                Text("Require device authentication on launch", color = Palette.subtle, fontSize = 12.sp)
            }
            Switch(
                checked = settings.appLockEnabled,
                onCheckedChange = { SettingsStore.setAppLockEnabled(it) },
            )
        }

        Spacer(Modifier.height(22.dp))
        ConduitSectionLabel("Backup")
        Spacer(Modifier.height(10.dp))
        BackupControls(onExportBackup, onImportBackup)

        Spacer(Modifier.height(22.dp))
        ConduitSectionLabel("Palette")
        Spacer(Modifier.height(10.dp))
        PaletteGrid(selected = settings.palette, onSelect = { SettingsStore.setPalette(it) })
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun ModeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { mode ->
            val active = mode == selected
            Box(
                Modifier
                    .weight(1f)
                    .background(
                        if (active) Palette.accent.copy(alpha = 0.18f) else Palette.panel,
                        RoundedCornerShape(10.dp),
                    )
                    .border(
                        BorderStroke(1.dp, if (active) Palette.accent.copy(alpha = 0.55f) else Palette.hairline),
                        RoundedCornerShape(10.dp),
                    )
                    .clickable { onSelect(mode) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    mode.name.replaceFirstChar { it.uppercase() },
                    color = if (active) Palette.accent else Palette.muted,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.W700 else FontWeight.W500,
                )
            }
        }
    }
}

@Composable
private fun TerminalControls() {
    val settings = SettingsStore.settings
    // Font size
    SettingRow(title = "Font size", value = "${settings.terminalFontSize}") {
        Slider(
            value = settings.terminalFontSize,
            onValueChange = { SettingsStore.setFontSize(it) },
            valueRange = AppSettings.TERMINAL_FONT_SIZE_MIN..AppSettings.TERMINAL_FONT_SIZE_MAX,
        )
    }
    // Keyboard row height
    SettingRow(title = "Keyboard height", value = "${settings.terminalKeyboardRows.firstOrNull()?.height?.toInt() ?: 50}") {
        Slider(
            value = settings.terminalKeyboardRows.firstOrNull()?.height ?: 50f,
            onValueChange = {
                val row = settings.terminalKeyboardRows.firstOrNull() ?: com.sshterm.data.DEFAULT_KEY_ROW
                SettingsStore.setKeyboardRows(
                    listOf(row.copy(height = com.sshterm.data.clampKeyRowHeight(it))),
                )
            },
            valueRange = com.sshterm.data.KEY_ROW_HEIGHT_MIN..com.sshterm.data.KEY_ROW_HEIGHT_MAX,
        )
    }
    // Mouse input
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Mouse input", color = Palette.foreground, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = settings.terminalMouseInput,
            onCheckedChange = { SettingsStore.setMouseInput(it) },
        )
    }
    // Enter sequence
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Enter sequence", color = Palette.foreground, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TerminalEnterSequence.entries.forEach { seq ->
                val active = seq == settings.terminalEnterSequence
                Box(
                    Modifier
                        .background(if (active) Palette.accent.copy(alpha = 0.18f) else Palette.panel, RoundedCornerShape(8.dp))
                        .border(BorderStroke(1.dp, if (active) Palette.accent.copy(alpha = 0.55f) else Palette.hairline), RoundedCornerShape(8.dp))
                        .clickable { SettingsStore.setEnterSequence(seq) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(seq.label, color = if (active) Palette.accent else Palette.muted, fontSize = 12.sp, fontWeight = FontWeight.W600)
                }
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, value: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Palette.foreground, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(value, color = Palette.subtle, fontSize = 13.sp)
        }
        content()
    }
}

@Composable
private fun HomeControls(onOpenSnippets: () -> Unit, onOpenTrustedKeys: () -> Unit) {
    HomeRow("Command snippets", "Reusable commands for the terminal") { onOpenSnippets() }
    HorizontalDivider(color = Palette.hairline, thickness = 1.dp)
    HomeRow("Trusted host keys", "Fingerprints saved from known hosts") { onOpenTrustedKeys() }
}

@Composable
private fun HomeRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Palette.foreground, fontSize = 14.sp, fontWeight = FontWeight.W600)
            Text(subtitle, color = Palette.subtle, fontSize = 12.sp)
        }
        Text("›", color = Palette.subtle, fontSize = 20.sp)
    }
}

@Composable
private fun BackupControls(onExportBackup: () -> Unit, onImportBackup: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BackupButton("Export", Modifier.weight(1f)) { onExportBackup() }
        BackupButton("Import", Modifier.weight(1f)) { onImportBackup() }
    }
}

@Composable
private fun BackupButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .background(Palette.panel, RoundedCornerShape(10.dp))
            .border(BorderStroke(1.dp, Palette.hairline), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Palette.foreground, fontSize = 13.sp, fontWeight = FontWeight.W600)
    }
}

@Composable
private fun PaletteGrid(selected: AppPalette, onSelect: (AppPalette) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        items(AppPalette.entries) { palette ->
            PaletteCard(palette, palette == selected) { onSelect(palette) }
        }
    }
}

@Composable
private fun PaletteCard(palette: AppPalette, selected: Boolean, onClick: () -> Unit) {
    val s = palette.spec
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                if (selected) Palette.accent.copy(alpha = 0.10f) else Palette.panel,
                RoundedCornerShape(14.dp),
            )
            .border(
                BorderStroke(1.dp, if (selected) Palette.accent.copy(alpha = 0.6f) else Palette.hairline),
                RoundedCornerShape(14.dp),
            )
            .clickable { onClick() }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Mini palette preview strip
            Row(
                Modifier
                    .weight(1f)
                    .height(26.dp)
                    .background(s.canvas, RoundedCornerShape(7.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                listOf(s.accent, s.accentSecondary, s.success, s.warning, s.danger).forEach { c ->
                    Box(Modifier.weight(1f).height(18.dp).background(c, RoundedCornerShape(4.dp)))
                }
            }
            Spacer(Modifier.width(8.dp))
            if (selected) {
                Box(
                    Modifier
                        .size(20.dp)
                        .background(Palette.accent, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Rounded.Check,
                        null,
                        tint = Palette.canvas,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(s.label, color = Palette.foreground, fontSize = 13.sp, fontWeight = FontWeight.W700)
        Text(s.caption, color = Palette.subtle, fontSize = 11.sp, maxLines = 1)
    }
}
