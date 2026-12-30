package com.triposr.mobile.ui

import com.triposr.mobile.Maker
import com.triposr.mobile.Gallery
import com.triposr.mobile.DeviceTier
import java.io.File
import com.triposr.mobile.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Link
import kotlinx.coroutines.flow.conflate
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Grid4x4
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.triposr.mobile.AppState
import com.triposr.mobile.Printability
import com.triposr.mobile.CrashLog
import com.triposr.mobile.ExportFormat
import com.triposr.mobile.MeshTools
import com.triposr.mobile.Creations
import com.triposr.mobile.MeshView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.DropdownMenu

/** The top bar while touching up: undo, redo, done. */
@Composable
internal fun ResultState.TouchBar() {
    TopBar(tr("עריכה במגע"), onBack = { goBack() }) {
        val editor = clean ?: return@TopBar
        val n = edits  // read, so the two arrows follow every stroke
        CircleIcon(Icons.AutoMirrored.Rounded.Undo, tr("בטל פעולה"), tint = if (n >= 0 && editor.canUndo) C.Text else C.Faint) {
            if (!busy && editor.canUndo) view?.runEdit({ it.undo() }) { edits++ }
        }
        CircleIcon(Icons.AutoMirrored.Rounded.Redo, tr("בצע שוב"), tint = if (editor.canRedo) C.Text else C.Faint) {
            if (!busy && editor.canRedo) view?.runEdit({ it.redo() }) { edits++ }
        }
        CircleIcon(Icons.Rounded.Check, tr("סיום"), tint = C.Green) {
            if (!editor.changed) leaveClean()
            else if (!busy) {
                busy = true
                scope.launch {
                    val m = withContext(Dispatchers.Default) { editor.result() }
                    busy = false
                    if (m.triangleCount == 0) Actions.toast(ctx, tr("לא נשאר כלום מהדגם. בטל פעולה ונסה שוב."))
                    else {
                        leaveClean()
                        take(m)
                    }
                }
            }
        }
    }
}

/** The top bar: the name, a heart and the rest under three dots. */
@Composable
internal fun ResultState.ModelBar() {
    val project = this.project
    TopBar(project.name, onBack = { goBack() }) {
        CircleIcon(if (project.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, tr("אהבתי"),
            tint = if (project.favorite) Color(0xFFFF5C8A) else C.Text) { Gallery.toggleFavorite(project) }
        Box {
            CircleIcon(Icons.Rounded.MoreVert, tr("אפשרויות")) { menu = true }
            DropdownMenu(menu, { menu = false }, containerColor = C.CardHigh, shape = RoundedCornerShape(18.dp)) {
                SourceItem(Icons.Rounded.Edit, tr("שנה שם")) { menu = false; renaming = true }
                SourceItem(Icons.Rounded.Info, tr("פרטים")) { menu = false; panel = Panel.INFO }
                SourceItem(Icons.Rounded.Delete, tr("מחק")) { menu = false; deleting = true }
            }
        }
    }
}

/** The model itself, with the brush ring and the button that gives it the whole screen. */
@Composable
internal fun ResultState.ModelBox(modifier: Modifier) = Box(modifier.glass(RoundedCornerShape(24.dp))) {
    val mesh = this@ModelBox.mesh
    val project = this@ModelBox.project
    // Screenshot tests (inspection mode) have no OpenGL: show the mesh's thumbnail instead.
    if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        rememberThumb(project)?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null,
            modifier = Modifier.fillMaxSize().padding(40.dp)) }
    } else AndroidView(
        factory = { MeshView(it).also { v ->
            view = v
            v.onBrush = { x, y, down -> ring = if (down) androidx.compose.ui.geometry.Offset(x, y) else null }
            v.onStroke = { edits++ }
            v.onSample = { c -> paint = Color(c[0].coerceIn(0f, 1f), c[1].coerceIn(0f, 1f), c[2].coerceIn(0f, 1f)); tool = MeshView.Tool.PAINT }
        } },
        modifier = Modifier.fillMaxSize(),
        update = { v ->
            v.setMesh(joinShown ?: if (showThin) thinPreview ?: mesh else mesh)
            v.setOptions(colors, wire, light, grid, rotate)
            if (clean != null) { v.tool = tool; v.brushPx = brush; v.through = through; v.strength = strength; v.paint = floatArrayOf(paint.red, paint.green, paint.blue) }
        },
        onRelease = { it.onPause() },
    )
    ring?.let { o ->
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White, brush, o, style = androidx.compose.ui.graphics.drawscope.Stroke(4f))
            drawCircle(Color(0x33FFFFFF), brush, o)
        }
    }
    if (clean == null) Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) {
        CircleIcon(if (big) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, tr(if (big) "הקטן" else "הגדל"), 40.dp) { big = !big }
    }
}

/** Under the model while painting: colors, brush, cover. */
@Composable
internal fun ResultState.PaintPanel() {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PaintColors(paint, tool == MeshView.Tool.SAMPLE, { tool = if (tool == MeshView.Tool.SAMPLE) MeshView.Tool.PAINT else MeshView.Tool.SAMPLE }) {
            paint = it; tool = MeshView.Tool.PAINT
        }
        Text((if (tool == MeshView.Tool.SAMPLE) tr("גע בדגם כדי לקחת ממנו צבע.") else tr("שפשף על הדגם כדי לצבוע אותו.")) + " " +
            tr("נגיעה מחוץ לדגם מסובבת אותו, ושתי אצבעות מזיזות ומקרבות."), color = C.Sub, fontSize = 12.sp, lineHeight = 17.sp)
        BrushSize(brush, { b -> brush = b; ring = view?.let { androidx.compose.ui.geometry.Offset(it.width / 2f, it.height / 2f) } }) { ring = null }
        ValueSlider(tr("כיסוי: {0}%", (strength * 100).roundToInt()), strength, { strength = it }, 0.1f..1f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pills(listOf(false, true), through, { if (it) tr("גם מה שמאחור") else tr("רק מה שרואים") }, Modifier.weight(1f)) { through = it }
            SoftButton(tr("צבע הכול"), icon = Icons.Rounded.Palette, enabled = !busy) {
                busy = true
                val c = floatArrayOf(paint.red, paint.green, paint.blue)
                view?.runEdit({ it.paintAll(c, strength) }) { busy = false; edits++ } ?: run { busy = false }
            }
        }
    }
}

/** Under the model while shaping it: the tools and what the chosen one needs. */
@Composable
internal fun ResultState.TouchPanel() {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The tools, each with its own picture; the one in use is lit.
        Row(Modifier.fillMaxWidth()) {
            val w = Modifier.weight(1f)
            ViewToggle(Icons.Rounded.TouchApp, tr("משוך"), tool == MeshView.Tool.PULL, w) { tool = MeshView.Tool.PULL }
            ViewToggle(Icons.Rounded.Fullscreen, tr("מתח"), tool == MeshView.Tool.STRETCH, w) { tool = MeshView.Tool.STRETCH }
            ViewToggle(Icons.Rounded.ContentCut, tr("מחק"), tool == MeshView.Tool.ERASE, w) { tool = MeshView.Tool.ERASE }
            ViewToggle(Icons.Rounded.Waves, tr("החלק"), tool == MeshView.Tool.SMOOTH, w) { tool = MeshView.Tool.SMOOTH }
            ViewToggle(Icons.Rounded.AddCircle, tr("הבלט"), tool == MeshView.Tool.RAISE, w) { tool = MeshView.Tool.RAISE }
            ViewToggle(Icons.Rounded.RemoveCircle, tr("השקע"), tool == MeshView.Tool.SINK, w) { tool = MeshView.Tool.SINK }
            ViewToggle(Icons.Rounded.HorizontalRule, tr("יישר"), tool == MeshView.Tool.FLATTEN, w) { tool = MeshView.Tool.FLATTEN }
            ViewToggle(Icons.Rounded.Autorenew, tr("סובב"), tool == MeshView.Tool.ROTATE, w) { tool = MeshView.Tool.ROTATE }
        }
        Text(when (tool) {
            MeshView.Tool.ERASE -> tr("גע בחלק מיותר והוא נמחק, והחתך נסגר לבד.")
            MeshView.Tool.SMOOTH -> tr("שפשף על בליטות וקוצים והם נבלעים במשטח.")
            MeshView.Tool.RAISE -> tr("שפשף כדי להוסיף חומר: ממלא שקעים ומעבה חלקים דקים.")
            MeshView.Tool.SINK -> tr("שפשף כדי להוריד חומר: מנמיך בליטות ויוצר שקעים.")
            MeshView.Tool.FLATTEN -> tr("שפשף כדי ליישר אזור למשטח שטוח.")
            MeshView.Tool.ROTATE -> tr("גרור כדי לסובב את הדגם.")
            MeshView.Tool.PULL -> tr("תפוס חלק בדגם וגרור: הוא נמתח אחרי האצבע. מברשת גדולה מושכת אזור רחב.")
            MeshView.Tool.PAINT, MeshView.Tool.SAMPLE -> ""
            MeshView.Tool.STRETCH -> tr("מתח או כווץ את כל הדגם לרוחב, לגובה או לעומק.")
        } + " " + tr("נגיעה מחוץ לדגם מסובבת אותו, ושתי אצבעות מזיזות ומקרבות."), color = C.Sub, fontSize = 12.sp, lineHeight = 17.sp)
        if (tool == MeshView.Tool.STRETCH) {
            for ((axis, label) in listOf(0 to tr("רוחב"), 1 to tr("גובה"), 2 to tr("עומק"))) {
                ValueSlider("${label}: ${(stretch[axis] * 100).roundToInt()}%", stretch[axis],
                    { stretch = stretch.copyOf().also { s -> s[axis] = it } }, 0.5f..2f) {
                    val k = FloatArray(3) { 1f }.also { it[axis] = stretch[axis] / applied[axis] }
                    applied = applied.copyOf().also { it[axis] = stretch[axis] }
                    view?.runEdit({ it.scale(k[0], k[1], k[2]) }) { edits++ }
                }
            }
        }
        if (tool != MeshView.Tool.ROTATE && tool != MeshView.Tool.STRETCH) {
            BrushSize(brush, { b -> brush = b; ring = view?.let { androidx.compose.ui.geometry.Offset(it.width / 2f, it.height / 2f) } }) { ring = null }
            if (tool != MeshView.Tool.ERASE && tool != MeshView.Tool.PULL)
                ValueSlider(tr("עוצמה: {0}%", (strength * 100).roundToInt()), strength, { strength = it }, 0.1f..1f)
            Pills(listOf(false, true), through, { if (it) tr("גם מה שמאחור") else tr("רק מה שרואים") }) { through = it }
        }
        // Whole-model helpers, one tap each.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(if (busy) tr("מתקן…") else tr("תיקון אוטומטי"), Modifier.weight(1f), Icons.Rounded.AutoFixHigh, enabled = !busy) {
                busy = true
                var r = Triple(0, 0, 0)
                view?.runEdit({ r = it.autoFix() }) { ok ->
                    busy = false; edits++
                    val (pieces, holes, spikes) = r
                    Actions.toast(ctx, if (!ok) tr("התיקון נכשל. בטל פעולה ונסה שוב.")
                        else if (pieces + holes + spikes == 0) tr("הדגם תקין, לא היה מה לתקן")
                        else tr("תוקן: {0} חתיכות מנותקות, {1} חורים, {2} קוצים", pieces, holes, spikes))
                } ?: run { busy = false }
            }
            SoftButton(tr("החלק הכול"), Modifier.weight(1f), Icons.Rounded.Waves, enabled = !busy) {
                busy = true
                view?.runEdit({ it.smoothAll() }) { busy = false; edits++ } ?: run { busy = false }
            }
        }
    }
}

/** Places the second model on the first. */
@Composable
internal fun ResultState.JoinPlace(j: com.triposr.mobile.Joiner, p: com.triposr.mobile.Joiner.Place) {
    JoinPanel(j, p, busy, { place = it }, { leaveJoin() }) {
        busy = true
        scope.launch {
            val out = runCatching { withContext(Dispatchers.Default) { j.done(p) } }
            busy = false; leaveJoin()
            out.onSuccess { take(it) }
            out.onFailure { CrashLog.error("join", it); Actions.toast(ctx, tr("הפעולה נכשלה: {0}", it.message)) }
        }
    }
}

/** One line about the model, and under it the changes that wait to be saved. */
@Composable
internal fun ResultState.ModelLine() {
    val project = this.project
    val report = print?.report
    // One line about the model; it opens the print check.
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).pressable { panel = Panel.PRINT }.padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(listOfNotNull(projectKind(project), report?.sizeMm?.let { tr("{0} × {1} × {2} מ״מ", it[0].roundToInt(), it[1].roundToInt(), it[2].roundToInt()) })
            .joinToString(" · "), color = C.Sub, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f),
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (report != null) {
            Icon(if (report.watertight) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null,
                tint = if (report.watertight) C.Green else C.Amber, modifier = Modifier.size(16.dp))
            Text(if (report.watertight) tr("מוכן להדפסה") else tr("כדאי לתקן"), color = if (report.watertight) C.Green else C.Amber,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        } else Text(tr("בודק…"), color = C.Faint, fontSize = 13.sp)
    }
    // Changes wait here until they are kept or dropped; they can't be missed or lost.
    if (edited) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp).clip(ButtonShape)
        .background(C.Violet.copy(alpha = 0.16f)).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(tr("יש שינויים שלא נשמרו"), color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        TextButton({ discard() }, enabled = !busy) { Text(tr("בטל"), color = C.Sub) }
        TextButton({ save() }, enabled = !busy) { Text(tr("שמור"), color = C.Violet, fontWeight = FontWeight.Bold) }
    }
}

/** How the model is shown. */
@Composable
internal fun ResultState.ViewPanel() {
    for (row in listOf(
        listOf<@Composable (Modifier) -> Unit>(
            { ViewToggle(Icons.Rounded.Palette, tr("צבע"), colors, it) { colors = !colors } },
            { ViewToggle(Icons.Rounded.Lightbulb, tr("תאורה"), light, it) { light = !light } },
            { ViewToggle(Icons.Rounded.GridOn, tr("רצפה"), grid, it) { grid = !grid } }),
        listOf<@Composable (Modifier) -> Unit>(
            { ViewToggle(Icons.Rounded.Grid4x4, tr("קווי מבנה"), wire, it) { wire = !wire } },
            { ViewToggle(Icons.Rounded.Autorenew, tr("סיבוב"), rotate, it) { rotate = !rotate } },
            { ViewToggle(Icons.Rounded.CenterFocusStrong, tr("החזר למרכז"), false, it) { view?.resetView() } }),
    )) Row(Modifier.fillMaxWidth()) { for (b in row) b(Modifier.weight(1f)) }
}

/** Everything that changes the model. */
@Composable
internal fun ResultState.EditPanel() {
    val mesh = this.mesh
    val project = this.project
    Column {
        NavRow(Icons.Rounded.TouchApp, tr("עריכה במגע"), tr("מוחקים, מושכים, מחליקים ומעצבים באצבע")) { if (!busy) startTouch(MeshView.Tool.ERASE) }
        RowDivider()
        NavRow(Icons.Rounded.Brush, tr("צביעה באצבע"), tr("משנים צבע לכל חלק בדגם"), tint = C.Pink) { if (!busy) startTouch(MeshView.Tool.PAINT) }
        RowDivider()
        NavRow(Icons.Rounded.Apps, tr("סגנון"), tr("קוביות, לבני משחק או פאות גדולות"), tint = C.Orange) { if (!busy) tool3d = "style" }
        RowDivider()
        NavRow(Icons.Rounded.Link, tr("חיבור דגם נוסף"), tr("למשל כובע על דמות, או שתי דמויות יחד"), tint = C.Blue) { if (!busy) tool3d = "join" }
        RowDivider()
        NavRow(Icons.Rounded.AutoFixHigh, if (busy) tr("מתקן…") else tr("תיקון אוטומטי"), tr("סוגר חורים ומסיר קוצים וחלקים צפים"), tint = C.Green) {
            if (!busy) {
                busy = true
                scope.launch {
                    val out = runCatching { withContext(Dispatchers.Default) {
                        val e = com.triposr.mobile.MeshEditor(mesh)
                        val r = e.autoFix()
                        e.result() to r
                    } }
                    busy = false
                    out.onFailure { CrashLog.error("auto-fix", it); Actions.toast(ctx, tr("התיקון נכשל. בטל פעולה ונסה שוב.")) }
                    out.onSuccess { (m, r) ->
                        val (pieces, holes, spikes) = r
                        if (pieces + holes + spikes == 0) Actions.toast(ctx, tr("הדגם תקין, לא היה מה לתקן"))
                        else { take(m); Actions.toast(ctx, tr("תוקן: {0} חתיכות מנותקות, {1} חורים, {2} קוצים", pieces, holes, spikes)) }
                    }
                }
            }
        }
        if (project.group == "craft" && project.params.isNotEmpty()) {
            RowDivider()
            NavRow(Icons.Rounded.Tune, tr("שינוי מידות וטקסט"), tr("חוזרים לאפשרויות של היצירה"), tint = C.Orange) { AppState.editAgain(project) }
        }
        if (project.group != "craft") {
            RowDivider()
            NavRow(Icons.Rounded.Autorenew, tr("יצירה מחדש"), tr("מאותה תמונה, עם מודל או הגדרות אחרות"), tint = C.Blue) { Maker.recreate(project) }
        }
        if (project.group != "craft" && (Maker.twin(project) != null || ModelInfo.possible(ctx, DeviceTier.advice(ctx)).size > 1)) {
            RowDivider()
            NavRow(Icons.Rounded.Compare, tr("השוואה בין המודלים"),
                if (Maker.twin(project) != null) tr("הראשי והמהיר, מאותה תמונה") else tr("יוצר את אותה תמונה גם במודל השני"), tint = C.Teal) {
                if (edited) Actions.toast(ctx, tr("קודם שמור או בטל את השינויים"))
                else needModel = Maker.compareWithOther(project)
            }
        }
        if (project.group != "craft" || project.kind == "SCULPT") {
            RowDivider()
            NavRow(Icons.Rounded.Science, Creations.busy ?: tr("תבנית יציקה משני חצאים"), tr("ליציקת נר, סבון או גבס"), tint = C.Orange) {
                if (Creations.busy == null) Creations.moldOf(mesh)
            }
            Creations.error?.let { Text(it, color = C.Red, fontSize = 13.sp) }
        }
        RowDivider()
        Advanced(tr("החלקה והקטנת הקובץ")) { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ValueSlider(tr("החלקה: {0}", smoothIt.roundToInt()), smoothIt, { smoothIt = it }, 0f..10f)
            ValueSlider(tr("הקטנת הקובץ: {0}%", (reduce * 100).toInt()), reduce, { reduce = it }, 0f..0.9f)
            if (reduce > 0.01f && (AppState.originalMesh ?: mesh).texture != null)
                Text(tr("הקטנה מבטלת את הצביעה החדה (נשאר צבע בסיסי)"), color = C.Amber, fontSize = 13.sp)
            SoftButton(if (busy) tr("עובד…") else tr("החל"), Modifier.fillMaxWidth(), Icons.Rounded.Check, enabled = !busy && (smoothIt >= 0.5f || reduce > 0.01f)) {
                busy = true
                scope.launch {
                    val base = cleaned ?: AppState.originalMesh ?: mesh
                    runCatching { withContext(Dispatchers.Default) { MeshTools.smooth(MeshTools.simplify(base, reduce), smoothIt.roundToInt()) } }
                        .onSuccess { AppState.mesh = it; edited = true }
                        .onFailure { CrashLog.error("smooth", it); Actions.toast(ctx, tr("הפעולה נכשלה: {0}", it.message)) }
                    busy = false
                }
            }
        } }
    }
}

/** Files, a video and AR. */
@Composable
internal fun ResultState.SharePanel() {
    val mesh = this.mesh
    val project = this.project
    Pills(formats, format, { it.label }) { format = it }
    Text(when (format) {
        ExportFormat.GLB -> if (mesh.texture != null) tr("מומלץ: עם הטקסטורה החדה, נפתח בכל צופה 3D ובאנדרואיד")
            else tr("מומלץ: עם צבעים, נפתח בכל צופה 3D ובאנדרואיד")
        ExportFormat.OBJ_ZIP -> tr("ZIP עם OBJ, MTL ו-PNG: הטקסטורה החדה ל-Blender ו-MeshLab")
        ExportFormat.OBJ -> tr("Blender, Maya ותוכנות עריכה (צבע לכל קודקוד, בלי הטקסטורה)")
        ExportFormat.STL -> tr("להדפסה: מתוקן, במילימטרים, עומד על הבסיס (בלי צבע)")
        ExportFormat.THREE_MF -> tr("הפורמט של תוכנות ההדפסה: מתוקן, במילימטרים, עומד על הבסיס")
        ExportFormat.SVG -> tr("לחותך לייזר, ויניל או Cricut: קו חיתוך אדום וחלקים בולטים בשחור לחריטה, במילימטרים")
        ExportFormat.WRL -> tr("הדפסה בצבע מלא (שירותי הדפסה, מדפסות צבע): מתוקן, במילימטרים, עם הצבעים")
        ExportFormat.PLY -> tr("סריקות ו-MeshLab, צבע לכל קודקוד (בלי הטקסטורה)")
    }, color = C.Sub, fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GradientButton(tr("שתף מודל"), Modifier.weight(1f), Icons.Rounded.Share, enabled = !busy) {
                    export { Actions.share(ctx, it, format) }
        }
        SoftButton(tr("שמור"), Modifier.weight(0.8f), Icons.Rounded.Download, enabled = !busy) {
            busy = true
            scope.launch {
                try {
                    val path = timedExport(format) { Actions.saveToDownloads(ctx, mesh, format, project.name) }
                    Actions.toast(ctx, tr("נשמר: {0}", path))
                } catch (e: Throwable) {
                    CrashLog.error("save", e); Actions.toast(ctx, tr("השמירה נכשלה: {0}", e.message))
                } finally { busy = false }
            }
        }
    }
    RowDivider()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftButton(video?.let { tr("מכין… {0}%", (it * 100).toInt()) } ?: tr("סרטון לרשתות"),
            Modifier.weight(1f), Icons.Rounded.Movie, enabled = video == null) {
            if (project.hasPhoto(ctx)) tool3d = "video" else makeVideo(false)
        }
        SoftButton(tr("צפייה ב־AR"), Modifier.weight(1f), Icons.AutoMirrored.Rounded.OpenInNew, enabled = !busy) {
            export(ExportFormat.GLB) { Actions.openExternal(ctx, it) }
        }
    }
}

/** Size, cost and what helps a print succeed. */
@Composable
internal fun ResultState.PrintPanel() {
    val project = this.project
    PrintSection(print, showThin, baseCut, onBaseCut = { baseCut = it },
        // Print products are designed to measure; their size is changed where they were made.
        sizeMm = sizeMm.takeIf { project.group != "craft" || project.kind == "SCULPT" },
        onSize = { Gallery.setPrintSize(it); sizeMm = it },
        onShowThin = { on ->
            showThin = on
            val pm = print
            if (on && thinPreview == null && pm != null) scope.launch {
                thinPreview = withContext(Dispatchers.Default) { Printability.thicknessPreview(pm) }
            }
        },
        format = quick, onFormat = { AppState.printFormat = it.name },
        tools = if (project.group == "craft" && project.kind != "SCULPT") null else { {
            NavRow(Icons.Rounded.Straighten, tr("גודל אמיתי לפי מטבע"), tr("מצלמים את החפץ ליד מטבע, והדגם מקבל את גודלו"), tint = C.Blue) { tool3d = "coin" }
            RowDivider()
            NavRow(Icons.Rounded.EmojiEvents, if (busy) tr("עובד…") else tr("בסיס עם שם"), tr("הדגם עומד על לוחית עם כיתוב"), tint = C.Orange) { if (!busy) tool3d = "base" }
            RowDivider()
            NavRow(Icons.Rounded.ContentCut, Creations.busy ?: tr("חיתוך לחלקים"), tr("לדגם גדול מהמדפסת, עם פינים לחיבור"), tint = C.Teal) {
                if (Creations.busy == null && !busy) tool3d = "parts"
            }
            Creations.error?.let { Text(it, color = C.Red, fontSize = 13.sp) }
        } })
}

/** The numbers. */
@Composable
internal fun ResultState.InfoPanel() {
    val mesh = this.mesh
    val project = this.project
    fun line(k: String, v: String) = k to v
    for ((k, v) in listOfNotNull(
        line(tr("סוג"), projectKind(project)),
        line(tr("נוצר"), projectDate(project)),
        line(tr("פוליגונים"), shortCount(mesh.triangleCount)),
        line(tr("קודקודים"), shortCount(mesh.vertexCount)),
        line(tr("זמן יצירה"), tr("%.1f שניות").format(project.seconds)),
        mesh.texture?.let { line(tr("טקסטורה"), "${it.size}px") },
        line(tr("מעבד"), project.backend),
        exportTime?.let { line(tr("ייצוא אחרון"), it) },
    )) Row { Text(k, color = C.Sub, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(v, color = C.Text, fontSize = 14.sp) }
}

/** The dialogs that the panels open. */
@Composable
internal fun ResultState.ToolDialogs() {
    val mesh = this.mesh
    val project = this.project
    if (tool3d == "base") BaseDialog("", { tool3d = "" }) { text ->
        busy = true
        scope.launch {
            val source = AppState.mesh ?: mesh
            val out = runCatching { withContext(Dispatchers.Default) {
                com.triposr.mobile.PrintTools.onBase(source, text, baseCut).also { com.triposr.mobile.MeshCheck.verify(it, "base", 1000f) }
            } }
            busy = false
            out.onSuccess { baseCut = 0f; take(it) }  // the flat base is already part of it
            out.onFailure { CrashLog.error("base", it); Actions.toast(ctx, tr("הפעולה נכשלה: {0}", it.message)) }
        }
    }
    if (tool3d == "join") JoinDialog(project, { tool3d = "" }) { other ->
        busy = true
        scope.launch {
            val source = AppState.mesh ?: mesh
            val out = runCatching { withContext(Dispatchers.IO) { com.triposr.mobile.Joiner(source, com.triposr.mobile.MeshTools.load(java.io.File(other.dir(ctx), "mesh.bin"))) } }
            busy = false
            out.onSuccess { showThin = false; panel = null; place = it.at(com.triposr.mobile.Joiner.Spot.TOP, 0.35f); joining = it }
            out.onFailure { CrashLog.error("join", it); Actions.toast(ctx, tr("הפעולה נכשלה: {0}", it.message)) }
        }
    }
    if (tool3d == "style") StyleDialog({ tool3d = "" }) { style, detail ->
        busy = true
        scope.launch {
            // Another style replaces the last one instead of being built on top of it.
            val shown = AppState.mesh ?: mesh
            val source = styled?.takeIf { it.second === shown }?.first ?: shown
            val out = runCatching { withContext(Dispatchers.Default) { com.triposr.mobile.Styles.apply(source, style, detail) } }
            busy = false
            out.onSuccess { take(it); styled = source to it }
            out.onFailure { CrashLog.error("style", it); Actions.toast(ctx, tr("הפעולה נכשלה: {0}", it.message)) }
        }
    }
    if (tool3d == "coin") CoinSizeDialog(remember(project.id) { if (project.hasPhoto(ctx)) project.source(ctx) else null }, { tool3d = "" }) { mm ->
        Gallery.setPrintSize(mm); sizeMm = mm
    }
    if (tool3d == "video") VideoDialog({ tool3d = "" }) { makeVideo(it) }
    if (tool3d == "parts") PartsDialog(print?.report, { tool3d = "" }) { n, axis -> Creations.partsOf(AppState.mesh ?: mesh, n, axis, baseCut) }
    needModel?.let { g ->
        val advice = remember { DeviceTier.advice(ctx) }
        ModelNeededDialog(g, listOf(g), advice) { needModel = null }
    }
    if (deleting) DeleteDialog(project) { deleting = false }
    if (renaming) RenameDialog(project, onDone = { renaming = false })
}

/** What runs by itself while the screen is open: the print check, the joined preview, opening straight into editing. */
@Composable
internal fun ResultState.Work() {
    val mesh = this.mesh
    LaunchedEffect(joining) {
        // Only the newest place is built, so a slider never waits for the ones it passed.
        val j = joining ?: return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { place }.conflate().collect { p -> if (p != null) joinShown = withContext(Dispatchers.Default) { j.together(p) } }
    }
    LaunchedEffect(mesh, baseCut, sizeMm) {
        print = null; thinPreview = null
        Printability.baseCutMm = baseCut
        runCatching {
            // One check at a time: a check doesn't stop when its screen is left, and several
            // dense meshes checked at once (results opened one after another) ran out of heap.
            printCheckLock.withLock { withContext(Dispatchers.Default) {
                ensureActive()
                val t0 = System.nanoTime()
                // Very dense meshes (TripoSG makes ~800k triangles) run the check out of Java heap.
                val m = if (mesh.triangleCount > PRINT_CHECK_MAX_TRIANGLES)
                    MeshTools.simplify(mesh, (1f - PRINT_CHECK_MAX_TRIANGLES.toFloat() / mesh.triangleCount).coerceAtMost(0.9f)) else mesh
                Printability.prepared(m, baseCut).also {
                    CrashLog.log("Print check in %.2fs: watertight=${it.report.watertight} minWall=%.2fmm".format(
                        (System.nanoTime() - t0) / 1e9, it.report.minWallMm))
                }
            } }
        }.onSuccess { pm ->
            print = pm
            // "Show thin areas" stays as the user set it: redraw it for the new check.
            if (showThin) thinPreview = withContext(Dispatchers.Default) { Printability.thicknessPreview(pm) }
        }.onFailure { CrashLog.error("print check", it) }
    }
    LaunchedEffect(view, mesh) {
        val v = view ?: return@LaunchedEffect
        if (!AppState.editOnOpen) return@LaunchedEffect
        AppState.editOnOpen = false
        v.setMesh(mesh)
        v.startEdit(MeshView.Tool.PULL)?.let { clean = it; tool = MeshView.Tool.PULL }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Printability.clearCache() } }
}
