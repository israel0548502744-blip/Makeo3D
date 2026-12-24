package com.triposr.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.AppState
import com.triposr.mobile.Creations
import com.triposr.mobile.Sculpt
import com.triposr.mobile.tr
import kotlin.math.roundToInt

/**
 * Draw or sculpt, one at a time: a drawing area that takes the room there is (nothing scrolls, so a
 * line never drags the page), or a ready body to shape by touch.
 */
@Composable
fun SculptScreen(ready: Boolean = false) {
    val density = LocalDensity.current.density
    var shapes by remember { mutableStateOf(ready) }
    var size by remember { mutableFloatStateOf(60f) }
    var pen by remember { mutableFloatStateOf(10f) }      // line width, dp
    var sizing by remember { mutableStateOf(false) }      // the pen slider is held: show the pen
    var thick by remember { mutableFloatStateOf(5f) }     // mm
    var fill by remember { mutableStateOf(true) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val strokes = remember { mutableStateListOf<FloatArray>() }  // x, y pairs in pixels of the drawing area
    val widths = remember { mutableStateListOf<Float>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val busy = Creations.busy

    fun commit() {
        if (current.isNotEmpty()) {
            strokes.add(FloatArray(current.size * 2) { i -> if (i % 2 == 0) current[i / 2].x else current[i / 2].y })
            widths.add(pen * density)
        }
        current = emptyList()
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(tr("ציור ופיסול"), onBack = { AppState.back() })
        Column(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Segmented(listOf(false, true), shapes, { if (it) tr("צורה מוכנה") else tr("ציור באצבע") }, { shapes = it })
            busy?.let { StatusBanner(it, BannerKind.BUSY) }
            Creations.error?.let { StatusBanner(it, BannerKind.ERROR) }
            if (shapes) {
                Text(tr("בחר צורה, ואז עצב אותה באצבע: מושכים, מותחים, חותכים ומחליקים."), color = C.Sub, fontSize = 14.sp, lineHeight = 20.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((shape, icon, label) in listOf(
                        Triple(Sculpt.Shape.CUBE, Icons.Rounded.Inventory2, tr("קובייה")),
                        Triple(Sculpt.Shape.BALL, Icons.Rounded.RadioButtonUnchecked, tr("כדור")),
                        Triple(Sculpt.Shape.CYLINDER, Icons.Rounded.Storage, tr("גליל")),
                    )) ToolTile(icon, label, C.Violet, Modifier.weight(1f)) { if (busy == null) Creations.sculpt(label) { Sculpt.shape(shape, size) } }
                }
                Section { ValueSlider(tr("גודל: {0} מ״מ", size.roundToInt()), size, { size = it.roundToInt().toFloat() }, 20f..150f) }
            } else {
                val shape = RoundedCornerShape(24.dp)
                Box(Modifier.fillMaxWidth().weight(1f).clip(shape).background(C.Card)
                    .onSizeChanged { area = it }
                    .pointerInput(Unit) {
                        detectTapGestures { o -> strokes.add(floatArrayOf(o.x, o.y)); widths.add(pen * density) }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { o -> current = listOf(o) },
                            onDrag = { change, _ -> change.consume(); current = current + change.position },
                            onDragEnd = { commit() },
                            onDragCancel = { commit() },
                        )
                    }) {
                    val ink = C.Violet
                    val dots = C.veil(0x1A)
                    Canvas(Modifier.fillMaxSize()) {
                        // Paper: faint dots, so it is clear where to draw.
                        val gap = 24.dp.toPx()
                        var y = gap / 2
                        while (y < this.size.height) {
                            var x = gap / 2
                            while (x < this.size.width) { drawCircle(dots, 1.4.dp.toPx(), Offset(x, y)); x += gap }
                            y += gap
                        }
                        fun line(points: List<Offset>, width: Float) {
                            if (points.size == 1) { drawCircle(ink, width / 2, points[0]); return }
                            val path = Path().apply {
                                moveTo(points[0].x, points[0].y)
                                for (k in 1 until points.size) lineTo(points[k].x, points[k].y)
                            }
                            drawPath(path, ink, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        for ((i, s) in strokes.withIndex()) line(List(s.size / 2) { Offset(s[it * 2], s[it * 2 + 1]) }, widths[i])
                        if (current.isNotEmpty()) line(current, pen * density)
                        if (sizing) drawCircle(ink, pen * density / 2, center)
                    }
                    if (strokes.isEmpty() && current.isEmpty() && !sizing) Text(tr("צייר כאן באצבע, והציור יהפוך לגוף"), color = C.Sub, fontSize = 15.sp,
                        textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(32.dp))
                    if (strokes.isNotEmpty()) Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircleIcon(Icons.AutoMirrored.Rounded.Undo, tr("בטל קו"), 42.dp) {
                            if (strokes.isNotEmpty()) { strokes.removeAt(strokes.size - 1); widths.removeAt(widths.size - 1) }
                        }
                        CircleIcon(Icons.Rounded.Delete, tr("נקה"), 42.dp, C.Red) { strokes.clear(); widths.clear() }
                    }
                }
                Section {
                    ValueSlider(tr("עובי הקו: {0}", pen.roundToInt()), pen, { pen = it; sizing = true }, 3f..40f) { sizing = false }
                    ValueSlider(tr("עובי הגוף: {0} מ״מ", thick.roundToInt()), thick, { thick = it.roundToInt().toFloat() }, 1f..30f)
                    ValueSlider(tr("גודל: {0} מ״מ", size.roundToInt()), size, { size = it.roundToInt().toFloat() }, 20f..150f)
                    ToggleRow(tr("מלא צורות סגורות"), null, fill) { fill = it }
                }
            }
        }
        if (!shapes) GradientButton(tr("צור מהציור"), Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), Icons.Rounded.Edit,
            enabled = strokes.isNotEmpty() && busy == null && area.width > 0) {
            val mask = Sculpt.strokes(strokes.toList(), widths.toList(), area.width.toFloat(), area.height.toFloat())
            val (s, t, f) = Triple(size, thick, fill)
            Creations.sculpt(tr("ציור")) { Sculpt.drawing(mask, s, t, f) }
        }
    }
}
