package com.triposr.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.triposr.mobile.tr

private val PAINTS = longArrayOf(0xFFFFFFFF, 0xFF1C1C1E, 0xFF8E8E93, 0xFFF2C9A5, 0xFF8D5A34, 0xFFE5322D, 0xFFFF8A1F, 0xFFFFD02E,
    0xFF3BB54A, 0xFF17A2A2, 0xFF2F7BE8, 0xFF7B4DE0, 0xFFF062A6).map { Color(it) }

/** The color to paint with: ready ones, one taken from the model, or any other from two bars. */
@Composable
fun PaintColors(color: Color, sampling: Boolean, onSample: () -> Unit, onColor: (Color) -> Unit) {
    var mixing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Dot(color, true, tr("הצבע שנבחר"), null)
            RoundTool(Icons.Rounded.Palette, tr("צבע אחר"), mixing) { mixing = !mixing }
            RoundTool(Icons.Rounded.Colorize, tr("קח צבע מהדגם"), sampling, onSample)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in PAINTS) Dot(c, false, tr("צבע")) { onColor(c) }
            }
        }
        if (mixing) {
            // Hue, then from white through the full color to black.
            var hue by remember { mutableFloatStateOf(FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }[0] / 360f) }
            var shade by remember { mutableFloatStateOf(0.5f) }
            Bar((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }, hue, tr("גוון")) { hue = it; onColor(mix(hue, shade)) }
            Bar(listOf(Color.White, Color.hsv(hue * 359.9f, 1f, 1f), Color.Black), shade, tr("בהירות")) { shade = it; onColor(mix(hue, shade)) }
        }
    }
}

/** [shade] 0 = white, 0.5 = the full color, 1 = black. */
internal fun mix(hue: Float, shade: Float) = Color.hsv(hue.coerceIn(0f, 1f) * 359.9f, (shade * 2).coerceIn(0f, 1f), (2 - shade * 2).coerceIn(0f, 1f))

@Composable
private fun Dot(c: Color, large: Boolean, label: String, onClick: (() -> Unit)?) = Box(
    Modifier.size(if (large) 40.dp else 34.dp).clip(CircleShape).background(c).border(if (large) 3.dp else 1.dp, if (large) C.Violet else C.veil(0x40), CircleShape)
        .then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier).semantics { contentDescription = label })

@Composable
private fun RoundTool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(40.dp).clip(CircleShape).background(if (on) C.Violet.copy(alpha = 0.22f) else C.veil(0x12)).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
    Icon(icon, label, tint = if (on) C.Violet else C.Sub, modifier = Modifier.size(20.dp))
}

/** A bar of colors to slide along; the same way round in every language. */
@Composable
private fun Bar(colors: List<Color>, at: Float, label: String, onChange: (Float) -> Unit) {
    val change by rememberUpdatedState(onChange)
    Canvas(Modifier.fillMaxWidth().height(28.dp).clip(RoundedCornerShape(14.dp)).semantics { contentDescription = label }.pointerInput(Unit) {
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume()
            change((d.position.x / size.width).coerceIn(0f, 1f))
            while (true) {
                val e = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!e.pressed) break
                e.consume(); change((e.position.x / size.width).coerceIn(0f, 1f))
            }
        }
    }) {
        drawRect(Brush.horizontalGradient(colors))
        val r = size.height / 2
        val o = Offset((at * size.width).coerceIn(r, size.width - r), r)
        drawCircle(Color.White, r - 4f, o, style = Stroke(6f)); drawCircle(Color.Black.copy(alpha = 0.35f), r - 1f, o, style = Stroke(2f))
    }
}
