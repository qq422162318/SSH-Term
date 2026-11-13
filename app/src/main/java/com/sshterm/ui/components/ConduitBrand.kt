package com.sshterm.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sshterm.ui.theme.Palette

/**
 * Conduit's chevron "M" mark, drawn with two stroked paths + a blurred glow.
 * Mirrors ConduitGlyph from conduit_brand.dart.
 */
@Composable
fun ConduitGlyph(
    size: Dp = 28.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val gs = size.toPx()
        val stroke = gs * 0.10f
        val front = Path().apply {
            moveTo(gs * 0.264f, gs * 0.721f)
            lineTo(gs * 0.498f, gs * 0.5f)
            lineTo(gs * 0.264f, gs * 0.279f)
        }
        val back = Path().apply {
            moveTo(gs * 0.512f, gs * 0.721f)
            lineTo(gs * 0.746f, gs * 0.5f)
            lineTo(gs * 0.512f, gs * 0.279f)
        }
        // Blurred glow pass
        drawPath(
            back, tint.copy(alpha = 0.35f),
            style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            front, tint.copy(alpha = 0.35f),
            style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Base pass: back at 62%, front full
        drawPath(
            back, tint.copy(alpha = 0.62f),
            style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            front, tint,
            style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Uppercase section label, e.g. "PALETTE". */
@Composable
fun ConduitSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontSize = 11.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.W800,
        letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * The brand wordmark: the chevron glyph beside the wordmark name.
 * Mirrors ConduitWordmark from conduit_brand.dart (size in dp).
 */
@Composable
fun ConduitWordmark(size: Dp = 28.dp, name: String = "sshterm") {
    androidx.compose.foundation.layout.Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConduitGlyph(size = size * 0.95f)
        androidx.compose.foundation.layout.Spacer(Modifier.size(size * 0.40f))
        Text(
            name,
            fontSize = (size.value * 0.78f).sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.W900,
            letterSpacing = (-0.4).sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Tinted canvas backdrop with two radial glow blobs (accent + accentSecondary),
 * used behind the home and form screens. Mirrors ConduitBackdrop.
 */
@Composable
fun ConduitBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier = modifier.fillMaxSize().background(Palette.canvas)) {
        RadialGlow(
            color = Palette.accent.copy(alpha = 0.10f),
            xDp = (-60).dp,
            yDp = (-120).dp,
            radiusDp = 360.dp,
        )
        RadialGlow(
            color = Palette.accentSecondary.copy(alpha = 0.06f),
            xDp = 0.dp,
            yDp = 80.dp,
            radiusDp = 320.dp,
            alignEnd = true,
        )
        content()
    }
}

@Composable
private fun RadialGlow(
    color: Color,
    xDp: Dp,
    yDp: Dp,
    radiusDp: Dp,
    alignEnd: Boolean = false,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = if (alignEnd) size.width + 160f else xDp.toPx()
        val cy = yDp.toPx()
        val radius = radiusDp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color, Color.Transparent),
                center = Offset(cx, cy),
                radius = radius,
            ),
            radius = radius,
            center = Offset(cx, cy),
        )
    }
}
