package com.triposr.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.triposr.mobile.PrintReport
import com.triposr.mobile.PrintTools
import com.triposr.mobile.Styles
import com.triposr.mobile.tr

/** Asks for the name on the plate the model will stand on. */
@Composable
fun BaseDialog(name: String, onClose: () -> Unit, onMake: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    ToolDialog(tr("בסיס עם שם"), tr("הוסף בסיס"), onClose, { onMake(text) }) {
        OutlinedTextField(text, { text = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("מה לכתוב?")) }, colors = fieldColors())
        Text(tr("הדגם יעמוד על לוחית, והכיתוב יבלוט לפניו. אפשר גם להשאיר ריק."), color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

/** Asks how many parts and which way to cut, with the size of a part as the answer changes. */
@Composable
fun PartsDialog(report: PrintReport?, onClose: () -> Unit, onMake: (Int, PrintTools.Axis) -> Unit) {
    var n by remember { mutableIntStateOf(2) }
    // The longest side is the one that doesn't fit the printer.
    var axis by remember { mutableStateOf(report?.sizeMm?.let { s ->
        if (s[2] >= s[0] && s[2] >= s[1]) PrintTools.Axis.HEIGHT else if (s[0] >= s[1]) PrintTools.Axis.WIDTH else PrintTools.Axis.DEPTH
    } ?: PrintTools.Axis.HEIGHT) }
    ToolDialog(tr("חיתוך לחלקים"), tr("חתוך"), onClose, { onMake(n, axis) }) {
        Pills(listOf(2, 3, 4), n, { tr("{0} חלקים", it) }) { n = it }
        Pills(PrintTools.Axis.entries.toList(), axis, { when (it) {
            PrintTools.Axis.HEIGHT -> tr("לגובה"); PrintTools.Axis.WIDTH -> tr("לרוחב"); PrintTools.Axis.DEPTH -> tr("לעומק")
        } }) { axis = it }
        if (report != null) Text(tr("כל חלק באורך {0} ס״מ", "%.1f".format(PrintTools.partMm(report, axis, n) / 10)), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(tr("בכל חיתוך נוצרים חורים, ולידם פינים שמחברים את החלקים. במקום דק מדי לפין מדביקים. הדגם המקורי נשאר, והחלקים נשמרים כפרויקט חדש."),
            color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

/** Asks for the look and how fine it is. */
@Composable
fun StyleDialog(onClose: () -> Unit, onMake: (Styles.Style, Float) -> Unit) {
    var style by remember { mutableStateOf(Styles.Style.PIXELS) }
    var detail by remember { mutableFloatStateOf(0.4f) }
    ToolDialog(tr("סגנון"), tr("החל"), onClose, { onMake(style, detail) }) {
        Pills(Styles.Style.entries.toList(), style, { when (it) {
            Styles.Style.PIXELS -> tr("קוביות"); Styles.Style.BRICKS -> tr("לבנים"); Styles.Style.FACETS -> tr("פאות")
        } }) { style = it }
        ValueSlider(tr("כמות הפרטים: {0}%", (detail * 100).toInt()), detail, { detail = it }, 0f..1f)
        Text(tr("אפשר לנסות כמה סגנונות: כל אחד נבנה מהדגם שלפני הסגנון. \"בטל\" מחזיר את המקור."), color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
internal fun ToolDialog(title: String, action: String?, onClose: () -> Unit, onDone: () -> Unit, enabled: Boolean = true, content: @Composable () -> Unit) {
    val card = @Composable {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(C.CardHigh).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = C.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                CloseX(onClose)
            }
            content()
            if (action != null) GradientButton(action, Modifier.fillMaxWidth(), enabled = enabled) { onClose(); onDone() }
        }
    }
    // Screenshot tests can't see a dialog's own window.
    if (LocalInspectionMode.current) Box(Modifier.padding(16.dp)) { card() }
    else Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) { Box(Modifier.padding(16.dp)) { card() } }
}

/** Asks whether the video opens with the photo the model was made from. */
@Composable
fun VideoDialog(onClose: () -> Unit, onMake: (Boolean) -> Unit) {
    var photo by remember { mutableStateOf(true) }
    ToolDialog(tr("סרטון לרשתות"), tr("צור סרטון"), onClose, { onMake(photo) }) {
        Pills(listOf(true, false), photo, { if (it) tr("לפני ואחרי") else tr("רק הדגם") }) { photo = it }
        Text(if (photo) tr("נפתח בתמונה המקורית, ואז הדגם מחליף אותה ומסתובב. התמונה תופיע בסרטון.") else tr("הדגם מסתובב סיבוב שלם."),
            color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
    }
}
