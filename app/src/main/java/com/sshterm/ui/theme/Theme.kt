package com.sshterm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val ConduitColorScheme = darkColorScheme(
    primary = Palette.accent,
    onPrimary = Palette.canvas,
    primaryContainer = Color(0xFF3A2E52),
    onPrimaryContainer = Palette.foreground,
    secondary = Palette.accentSecondary,
    onSecondary = Palette.canvas,
    secondaryContainer = Color(0xFF4A3A52),
    onSecondaryContainer = Palette.foreground,
    tertiary = Palette.accentSecondary,
    background = Palette.canvas,
    onBackground = Palette.foreground,
    surface = Palette.panel,
    onSurface = Palette.foreground,
    surfaceVariant = Palette.panelElevated,
    onSurfaceVariant = Palette.muted,
    surfaceContainer = Palette.panel,
    surfaceContainerHigh = Palette.panelElevated,
    surfaceContainerHighest = Palette.panelElevated,
    surfaceContainerLow = Palette.canvas,
    surfaceContainerLowest = Palette.canvas,
    outline = Palette.border,
    outlineVariant = Palette.hairline,
    error = Palette.danger,
    onError = Palette.canvas,
)

// Conduit's custom text theme: heavy weights, tight letter-spacing.
private val ConduitTypography = Typography(
    displayLarge = TextStyle(fontSize = 56.sp, fontWeight = FontWeight.W900, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.W900, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.W900, letterSpacing = (-0.4).sp),
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.W800),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.W800),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.W800),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.W800),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.W700),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.W800),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.W400),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.W400),
    bodySmall = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.W400),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.W700),
    labelMedium = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.W700),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.W700),
)

@Composable
fun SshTermTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ConduitColorScheme,
        typography = ConduitTypography,
        content = content,
    )
}
