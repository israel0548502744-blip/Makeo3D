package com.triposr.mobile.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.tr
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Things of a known size that lie next to an object in a photo, by width in millimetres. */
enum class Ruler(private val he: String, val mm: Float) {
    SHEKEL("שקל", 18f), TWO("2 שקלים", 21.6f), FIVE("5 שקלים", 24f), TEN("10 שקלים", 23f), HALF("חצי שקל", 26f),
    AGOROT("10 אגורות", 22f), EURO("אירו", 23.25f), QUARTER("רבע דולר", 24.26f), CARD("כרטיס אשראי", 85.6f);

    val label get() = tr(he)
}

/**
 * The real length between [c] and [d] when [a] and [b] are the two sides of something [knownMm]
 * wide. Points are in pixels of one photo. Null while the marks say nothing sensible.
 */
fun realSize(knownMm: Float, a: Offset, b: Offset, c: Offset, d: Offset): Float? {
    val known = hypot(a.x - b.x, a.y - b.y)
    val length = hypot(c.x - d.x, c.y - d.y)
    return if (known < 4f || length < 4f) null else knownMm * length / known
}

/** Finds the print size at which the model is as large as the real thing, from a photo of it next to a coin. */
@Composable
fun CoinSizeDialog(first: Bitmap?, onClose: () -> Unit, onSize: (Float) -> Unit) {
    val ctx = LocalContext.current
    var photo by remember { mutableStateOf(first) }
    var ruler by remember { mutableStateOf(Ruler.SHEKEL) }
    // Shares of the photo: the coin's two sides, then the object's two ends.
    val marks = remember { mutableStateListOf(Offset(0.12f, 0.85f), Offset(0.28f, 0.85f), Offset(0.5f, 0.15f), Offset(0.5f, 0.8f)) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Actions.loadBitmap(ctx, uri)?.let { photo = it } ?: Actions.toast(ctx, tr("לא הצלחתי לפתוח את התמונה"))
    }
    val img = photo
    val mm = img?.let { p ->
        fun at(i: Int) = Offset(marks[i].x * p.width, marks[i].y * p.height)
        realSize(ruler.mm, at(0), at(1), at(2), at(3))
    }
    ToolDialog(tr("גודל אמיתי לפי מטבע"), tr("קבע גודל"), onClose, { mm?.let { onSize(it.coerceIn(20f, 300f)) } }, enabled = mm != null) {
        Text(tr("בתמונה שבה מטבע מונח ליד החפץ: גרור את הקו הכתום לרוחב המטבע, ואת הסגול לצד הארוך ביותר של החפץ."),
            color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
        if (img != null) MarkedPhoto(img, marks)
        SoftButton(if (img == null) tr("בחר תמונה") else tr("תמונה אחרת"), Modifier.fillMaxWidth(), Icons.Rounded.AddPhotoAlternate) {
            pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        for (row in Ruler.entries.chunked(3)) Pills(row, ruler, { it.label }) { ruler = it }
        if (img != null && mm != null) Text(
            if (mm in 20f..300f) tr("החפץ באורך {0} ס״מ", "%.1f".format(mm / 10))
            else tr("החפץ באורך {0} ס״מ. גודל ההדפסה מוגבל לבין 2 ל־30 ס״מ.", "%.1f".format(mm / 10)),
            color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The photo with two lines to drag by their ends. A drag moves the nearest end by as much as the finger moves, so the finger needn't cover it. */
@Composable
private fun MarkedPhoto(photo: Bitmap, marks: MutableList<Offset>) {
    val image = remember(photo) { photo.asImageBitmap() }
    var held by remember { mutableIntStateOf(-1) }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
        val ratio = photo.width.toFloat() / photo.height
        val h = minOf(maxWidth / ratio, 340.dp)
        Canvas(Modifier.size(h * ratio, h).clip(RoundedCornerShape(16.dp)).pointerInput(photo) {
            detectDragGestures(
                onDragStart = { p -> held = marks.indices.minBy { hypot(marks[it].x * size.width - p.x, marks[it].y * size.height - p.y) } },
                onDragEnd = { held = -1 }, onDragCancel = { held = -1 },
            ) { change, by ->
                change.consume()
                if (held >= 0) marks[held] = Offset((marks[held].x + by.x / size.width).coerceIn(0f, 1f), (marks[held].y + by.y / size.height).coerceIn(0f, 1f))
            }
        }) {
            drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
            fun at(i: Int) = Offset(marks[i].x * size.width, marks[i].y * size.height)
            line(at(0), at(1), C.Orange); line(at(2), at(3), C.Violet)
            if (held >= 0) {
                // What is under the held end, enlarged, in the corner away from it.
                val m = marks[held]; val r = 52.dp.toPx()
                val at = Offset(if (m.x < 0.5f) size.width - r - 8.dp.toPx() else r + 8.dp.toPx(), if (m.y < 0.5f) size.height - r - 8.dp.toPx() else r + 8.dp.toPx())
                val half = (photo.width / size.width * r / 3).coerceAtLeast(4f)
                val zoom = r / half
                clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(at, r)) }) {
                    drawRect(Color.Black)
                    drawImage(image, dstOffset = IntOffset((at.x - m.x * photo.width * zoom).roundToInt(), (at.y - m.y * photo.height * zoom).roundToInt()),
                        dstSize = IntSize((photo.width * zoom).roundToInt(), (photo.height * zoom).roundToInt()))
                }
                val color = if (held < 2) C.Orange else C.Violet
                drawCircle(color, r, at, style = Stroke(3.dp.toPx()))
                drawLine(color, at - Offset(9.dp.toPx(), 0f), at + Offset(9.dp.toPx(), 0f), 2.dp.toPx())
                drawLine(color, at - Offset(0f, 9.dp.toPx()), at + Offset(0f, 9.dp.toPx()), 2.dp.toPx())
            }
        }
    }
}

/** A line between two ends; the ends are hollow, so the edge under them can be seen. */
private fun DrawScope.line(a: Offset, b: Offset, color: Color) {
    drawLine(Color.Black.copy(alpha = 0.5f), a, b, 5.dp.toPx()); drawLine(color, a, b, 3.dp.toPx())
    for (p in listOf(a, b)) {
        drawCircle(Color.Black.copy(alpha = 0.5f), 10.dp.toPx(), p, style = Stroke(5.dp.toPx()))
        drawCircle(color, 10.dp.toPx(), p, style = Stroke(3.dp.toPx()))
    }
}
