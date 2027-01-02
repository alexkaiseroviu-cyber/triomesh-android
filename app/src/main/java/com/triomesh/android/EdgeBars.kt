package com.triomesh.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class DockGlyph { Add, ZoomIn, ZoomOut, Reset, Open, Close }

internal data class DockItem(
    val label: String,
    val glyph: DockGlyph,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/** Transparent, collapsible edge dock adapted from the A.V.I.R.A. edge/notch bar design. */
@Composable
internal fun EdgeDock(items: List<DockItem>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Column(modifier.padding(start = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (open) items.forEach { DockButton(it) }
        DockButton(
            DockItem(
                label = if (open) "Close edge dock" else "Open edge dock",
                glyph = if (open) DockGlyph.Close else DockGlyph.Open,
                onClick = { open = !open }
            )
        )
    }
}

/** Status pill that sits under the display cutout. */
@Composable
internal fun NotchPill(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(10.dp), color = Color.White, fontSize = 11.sp)
}

@Composable
private fun DockButton(item: DockItem) {
    Box(
        Modifier
            .size(48.dp)
            .clickable(enabled = item.enabled, role = Role.Button, onClick = item.onClick)
            .semantics { contentDescription = item.label },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(22.dp)) {
            drawGlyph(item.glyph, Color.White.copy(alpha = if (item.enabled) 1f else 0.35f))
        }
    }
}

private fun DrawScope.drawGlyph(glyph: DockGlyph, color: Color) {
    val width = 1.8.dp.toPx()
    val stroke = Stroke(width = width, cap = StrokeCap.Round)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(
        color,
        Offset(size.width * x1, size.height * y1),
        Offset(size.width * x2, size.height * y2),
        strokeWidth = width,
        cap = StrokeCap.Round
    )
    when (glyph) {
        DockGlyph.Add -> { line(0.5f, 0.15f, 0.5f, 0.85f); line(0.15f, 0.5f, 0.85f, 0.5f) }
        DockGlyph.ZoomIn, DockGlyph.ZoomOut -> {
            drawCircle(color, radius = size.width * 0.32f, center = Offset(size.width * 0.42f, size.height * 0.42f), style = stroke)
            line(0.66f, 0.66f, 0.92f, 0.92f)
            line(0.28f, 0.42f, 0.56f, 0.42f)
            if (glyph == DockGlyph.ZoomIn) line(0.42f, 0.28f, 0.42f, 0.56f)
        }
        DockGlyph.Reset -> {
            drawArc(
                color,
                startAngle = -60f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(size.width * 0.15f, size.height * 0.15f),
                size = Size(size.width * 0.7f, size.height * 0.7f),
                style = stroke
            )
            line(0.68f, 0.2f, 0.68f, 0.02f)
            line(0.68f, 0.2f, 0.86f, 0.2f)
        }
        DockGlyph.Open -> { line(0.4f, 0.2f, 0.65f, 0.5f); line(0.65f, 0.5f, 0.4f, 0.8f) }
        DockGlyph.Close -> { line(0.6f, 0.2f, 0.35f, 0.5f); line(0.35f, 0.5f, 0.6f, 0.8f) }
    }
}
