package com.triposr.mobile.ui

import com.triposr.mobile.TurntableVideo
import com.triposr.mobile.DeviceTier
import java.io.File
import com.triposr.mobile.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.triposr.mobile.AppState
import androidx.compose.material3.CircularProgressIndicator
import com.triposr.mobile.Mesh
import com.triposr.mobile.PrintModel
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.DropdownMenu

private const val PRINT_CHECK_MAX_TRIANGLES = 300_000
private val printCheckLock = kotlinx.coroutines.sync.Mutex()

/** What the panel under the model shows. Closed, the model has the whole screen. */
enum class Panel(val titleHe: String) { VIEW("תצוגה"), EDIT("עריכה"), SHARE("שיתוף וייצוא"), PRINT("הדפסה"), INFO("פרטים"); val title get() = tr(titleHe) }

/**
 * One finished model: the model itself, one line about it, and one row of actions. Each action
 * opens a panel under the model, with an X; nothing else is on the screen until it is asked for.
 */
@Composable
fun ResultScreen(start: Panel? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val mesh = AppState.mesh
    val project = AppState.project
    if (mesh == null || project == null) {
        LaunchedEffect(Unit) { AppState.back() }
        return
    }
    // TripoSG's colors are a guess from one picture (the back and sides are filled in), so its
    // models open plain; the "color" button shows the guess. Every other model opens in color.
    var colors by remember(project.id) { mutableStateOf(project.group != "sg") }
    var wire by remember { mutableStateOf(false) }
    var light by remember { mutableStateOf(true) }
    var grid by remember { mutableStateOf(true) }
    var rotate by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<MeshView?>(null) }
    var format by remember { mutableStateOf(ExportFormat.GLB) }
    var busy by remember { mutableStateOf(false) }
    var smoothIt by remember { mutableFloatStateOf(0f) }
    var reduce by remember { mutableFloatStateOf(0f) }
    // Also true on coming back from "make again" or a mold with changes still waiting.
    var edited by remember(project.id) { mutableStateOf(AppState.originalMesh != null && mesh !== AppState.originalMesh) }
    var renaming by remember { mutableStateOf(false) }
    var exportTime by remember { mutableStateOf<String?>(null) }
    var print by remember { mutableStateOf<PrintModel?>(null) }
    var thinPreview by remember { mutableStateOf<Mesh?>(null) }
    var showThin by remember { mutableStateOf(false) }
    var baseCut by remember { mutableFloatStateOf(0f) }
    var sizeMm by remember(project.id) { mutableFloatStateOf(mesh.sizeMm ?: Printability.TARGET_MM) }
    var tool3d by remember { mutableStateOf("") }  // the open tool: "base", "parts", "style", "join", "video" or none
    var styled by remember(project.id) { mutableStateOf<Pair<Mesh, Mesh>?>(null) }  // what the style was made from, and the result
    // Joining another model: both of them, and where the second one stands now.
    var joining by remember { mutableStateOf<com.triposr.mobile.Joiner?>(null) }
    var place by remember { mutableStateOf<com.triposr.mobile.Joiner.Place?>(null) }
    var joinShown by remember { mutableStateOf<Mesh?>(null) }
    fun leaveJoin() { joining = null; place = null; joinShown = null }
    LaunchedEffect(joining) {
        // Only the newest place is built, so a slider never waits for the ones it passed.
        val j = joining ?: return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { place }.conflate().collect { p -> if (p != null) joinShown = withContext(Dispatchers.Default) { j.together(p) } }
    }
    var needModel by remember { mutableStateOf<com.triposr.mobile.Generator?>(null) }
    var panel by remember { mutableStateOf(start) }
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    // Leaving with changes that were not saved: ask first. True = the touch-up, false = the whole screen.
    var asking by remember { mutableStateOf<Boolean?>(null) }
    var video by remember { mutableStateOf<Float?>(null) }
    // Touch-up: rubbing parts away or flat, on a model that fills the screen.
    var clean by remember { mutableStateOf<com.triposr.mobile.MeshEditor?>(null) }
    var tool by remember { mutableStateOf(MeshView.Tool.ERASE) }
    var paint by remember { mutableStateOf(Color(0xFFE5322D)) }
    var brush by remember { mutableFloatStateOf(60f) }
    var through by remember { mutableStateOf(false) }
    var strength by remember { mutableFloatStateOf(0.5f) }
    // Stretch sliders: where each stands, and how much of it is already applied to the model.
    var stretch by remember { mutableStateOf(floatArrayOf(1f, 1f, 1f)) }
    var applied by remember { mutableStateOf(floatArrayOf(1f, 1f, 1f)) }
    var edits by remember { mutableStateOf(0) }  // counts strokes, so undo and redo show what they can do
    var ring by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var cleaned by remember(project.id) { mutableStateOf(mesh.takeIf { edited }) }
    var big by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Printability.clearCache() } }
    fun leaveClean() { view?.stopEdit(); clean = null; ring = null; stretch = floatArrayOf(1f, 1f, 1f); applied = floatArrayOf(1f, 1f, 1f) }
    fun goBack() { when {
        clean?.changed == true -> asking = true
        clean != null -> leaveClean()
        joining != null -> leaveJoin()
        big -> big = false
        panel != null -> panel = null
        edited -> asking = false
        else -> AppState.back()
    } }
    androidx.activity.compose.BackHandler { goBack() }
    /** Takes a changed model from an edit: it is what is shown, and what the next edit starts from. */
    fun take(m: Mesh) { AppState.mesh = m; cleaned = m; edited = true; smoothIt = 0f; reduce = 0f; sizeMm = m.sizeMm ?: Printability.TARGET_MM }
    fun discard() { AppState.mesh = AppState.originalMesh; sizeMm = AppState.originalMesh?.sizeMm ?: Printability.TARGET_MM; edited = false; smoothIt = 0f; reduce = 0f; cleaned = null }
    fun save(then: () -> Unit = {}) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { AppState.saveEdits(mesh) } }
                .onFailure { CrashLog.error("save edits", it) }.isSuccess
            busy = false
            if (ok) { edited = false; smoothIt = 0f; reduce = 0f; cleaned = null; Actions.toast(ctx, tr("נשמר")); then() }
            else Actions.toast(ctx, tr("השמירה נכשלה. נסה שוב."))
        }
    }
    fun startTouch(first: MeshView.Tool) {
        showThin = false; rotate = false; wire = false; big = false
        // Paint covers fully unless asked otherwise; shaping starts gently.
        strength = if (first == MeshView.Tool.PAINT) 1f else 0.5f
        if (first == MeshView.Tool.PAINT) colors = true
        view?.let { v -> v.setMesh(mesh); v.startEdit(first)?.let { clean = it; tool = first } }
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
    val formats = ExportFormat.available(mesh)
    if (format !in formats) format = ExportFormat.GLB

    /** Runs [write] off the main thread and records how long the export took. */
    suspend fun <T> timedExport(fmt: ExportFormat, write: () -> T): T {
        val t0 = System.nanoTime()
        val r = withContext(Dispatchers.IO) { write() }
        val s = (System.nanoTime() - t0) / 1e9
        CrashLog.log("Export ${fmt.name} in %.2fs (${mesh.triangleCount} triangles, texture ${mesh.texture?.size ?: 0}px)".format(s))
        exportTime = tr("ייצוא {0}: %.1f ש׳", fmt.label).format(s)
        return r
    }

    fun makeVideo(withPhoto: Boolean) {
        video = 0f
        scope.launch {
            runCatching {
                withContext(Dispatchers.Default) {
                    File(ctx.cacheDir, "export/Sculpzy.mp4").also {
                        it.parentFile?.mkdirs()
                        TurntableVideo.render(ctx, mesh, it, if (withPhoto) project.source(ctx) else null) { p -> video = p }
                    }
                }
            }.onSuccess { Actions.shareVideo(ctx, it) }
                .onFailure {
                    CrashLog.error("turntable video", it)
                    Actions.toast(ctx, tr("יצירת הסרטון נכשלה: {0}", it.message))
                }
            video = null
        }
    }

    fun export(fmt: ExportFormat = format, action: (android.net.Uri) -> Unit) {
        busy = true
        scope.launch {
            try {
                val uri = timedExport(fmt) { Actions.exportToCache(ctx, mesh, fmt, project.name) }
                action(uri)
            } catch (e: Throwable) {
                CrashLog.error("export", e); Actions.toast(ctx, tr("הייצוא נכשל: {0}", e.message))
            } finally { busy = false }
        }
    }

    Column(Modifier.fillMaxSize()) {
        val editor = clean
        if (editor != null) TopBar(tr("עריכה במגע"), onBack = { goBack() }) {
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
        } else TopBar(project.name, onBack = { goBack() }) {
            CircleIcon(if (project.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, tr("אהבתי"),
                tint = if (project.favorite) Color(0xFFFF5C8A) else C.Text) { AppState.toggleFavorite(project) }
            Box {
                CircleIcon(Icons.Rounded.MoreVert, tr("אפשרויות")) { menu = true }
                DropdownMenu(menu, { menu = false }, containerColor = C.CardHigh, shape = RoundedCornerShape(18.dp)) {
                    SourceItem(Icons.Rounded.Edit, tr("שנה שם")) { menu = false; renaming = true }
                    SourceItem(Icons.Rounded.Info, tr("פרטים")) { menu = false; panel = Panel.INFO }
                    SourceItem(Icons.Rounded.Delete, tr("מחק")) { menu = false; deleting = true }
                }
            }
        }
        val full = clean != null || big
            Box(Modifier.fillMaxWidth().padding(horizontal = if (clean != null) 8.dp else 20.dp).weight(1f)
                .glass(RoundedCornerShape(24.dp))) {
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
        val painting = tool == MeshView.Tool.PAINT || tool == MeshView.Tool.SAMPLE
        if (editor != null && painting) {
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
            Leaving(asking, { asking = null }, discard = { asking = null; leaveClean() }, save = null)
            return@Column
        }
        if (editor != null) {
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
            Leaving(asking, { asking = null }, discard = { asking = null; leaveClean() }, save = null)
            return@Column
        }
        joining?.let { j ->
            val p = place ?: return@let
            JoinPanel(j, p, busy, { place = it }, { leaveJoin() }) {
                busy = true
                scope.launch {
                    val out = runCatching { withContext(Dispatchers.Default) { j.done(p) } }
                    busy = false; leaveJoin()
                    out.onSuccess { take(it) }
                    out.onFailure { CrashLog.error("join", it); Actions.toast(ctx, tr("הפעולה נכשלה: {0}", it.message)) }
                }
            }
            return@Column
        }
        val report = print?.report
        // One line about the model; it opens the print check.
        if (!big) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).pressable { panel = Panel.PRINT }.padding(horizontal = 4.dp, vertical = 10.dp),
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
        if (edited && !big) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp).clip(ButtonShape)
            .background(C.Violet.copy(alpha = 0.16f)).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(tr("יש שינויים שלא נשמרו"), color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            TextButton({ discard() }, enabled = !busy) { Text(tr("בטל"), color = C.Sub) }
            TextButton({ save() }, enabled = !busy) { Text(tr("שמור"), color = C.Violet, fontWeight = FontWeight.Bold) }
        }
        // What "Print" sends: the format used last.
        val quick = formats.firstOrNull { it.name == AppState.printFormat && (it == ExportFormat.STL || it == ExportFormat.THREE_MF) } ?: ExportFormat.THREE_MF
        val open = panel
        if (open != null && !big) Column(Modifier.fillMaxWidth().heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.46f).dp)
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(C.Card)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(open.title, color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                CloseX { panel = null }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (open) {
                    Panel.VIEW -> for (row in listOf(
                        listOf<@Composable (Modifier) -> Unit>(
                            { ViewToggle(Icons.Rounded.Palette, tr("צבע"), colors, it) { colors = !colors } },
                            { ViewToggle(Icons.Rounded.Lightbulb, tr("תאורה"), light, it) { light = !light } },
                            { ViewToggle(Icons.Rounded.GridOn, tr("רצפה"), grid, it) { grid = !grid } }),
                        listOf<@Composable (Modifier) -> Unit>(
                            { ViewToggle(Icons.Rounded.Grid4x4, tr("קווי מבנה"), wire, it) { wire = !wire } },
                            { ViewToggle(Icons.Rounded.Autorenew, tr("סיבוב"), rotate, it) { rotate = !rotate } },
                            { ViewToggle(Icons.Rounded.CenterFocusStrong, tr("החזר למרכז"), false, it) { view?.resetView() } }),
                    )) Row(Modifier.fillMaxWidth()) { for (b in row) b(Modifier.weight(1f)) }

                    Panel.EDIT -> Column {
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
                            NavRow(Icons.Rounded.Autorenew, tr("יצירה מחדש"), tr("מאותה תמונה, עם מודל או הגדרות אחרות"), tint = C.Blue) { AppState.recreate(project) }
                        }
                        if (project.group != "craft" && (AppState.twin(project) != null || ModelInfo.possible(ctx, DeviceTier.advice(ctx)).size > 1)) {
                            RowDivider()
                            NavRow(Icons.Rounded.Compare, tr("השוואה בין המודלים"),
                                if (AppState.twin(project) != null) tr("הראשי והמהיר, מאותה תמונה") else tr("יוצר את אותה תמונה גם במודל השני"), tint = C.Teal) {
                                if (edited) Actions.toast(ctx, tr("קודם שמור או בטל את השינויים"))
                                else needModel = AppState.compareWithOther(project)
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

                    Panel.SHARE -> {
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

                    Panel.PRINT -> PrintSection(print, showThin, baseCut, onBaseCut = { baseCut = it },
                        // Print products are designed to measure; their size is changed where they were made.
                        sizeMm = sizeMm.takeIf { project.group != "craft" || project.kind == "SCULPT" },
                        onSize = { AppState.setPrintSize(it); sizeMm = it },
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

                    Panel.INFO -> {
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
                }
            }
        }
        // One row of actions, always in the same place.
        if (!big) Row(Modifier.fillMaxWidth().background(if (open != null) C.Card else Color.Transparent).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            DockButton(Icons.Rounded.Visibility, tr("תצוגה"), open == Panel.VIEW) { panel = if (open == Panel.VIEW) null else Panel.VIEW }
            DockButton(Icons.Rounded.Edit, tr("עריכה"), open == Panel.EDIT) { panel = if (open == Panel.EDIT) null else Panel.EDIT }
            DockButton(Icons.Rounded.Share, tr("שיתוף"), open == Panel.SHARE) { panel = if (open == Panel.SHARE) null else Panel.SHARE }
            Spacer(Modifier.width(6.dp))
            GradientButton(if (open == Panel.PRINT) tr("שלח להדפסה") else tr("הדפסה"), Modifier.weight(1f), Icons.Rounded.Print, enabled = !busy) {
                if (open != Panel.PRINT) panel = Panel.PRINT
                else export(quick) { Actions.share(ctx, it, quick) }
            }
        }
    }

    Leaving(asking, { asking = null }, discard = { asking = null; discard(); AppState.back() }, save = { asking = null; save { AppState.back() } })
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
        AppState.setPrintSize(mm); sizeMm = mm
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

/** "Keep the changes?", when leaving with some that were not saved. [asking]: null = not asked now. */
@Composable
private fun Leaving(asking: Boolean?, onStay: () -> Unit, discard: () -> Unit, save: (() -> Unit)?) {
    if (asking == null) return
    AlertDialog(
        onDismissRequest = onStay, containerColor = C.CardHigh,
        title = { Text(if (save != null) tr("לשמור את השינויים?") else tr("לצאת בלי להחיל את העריכה?"), color = C.Text, fontWeight = FontWeight.Bold) },
        text = { Text(if (save != null) tr("ערכת את הדגם ועוד לא שמרת.") else tr("כדי לשמור אותה לחץ על ה־✓ למעלה."), color = C.Sub, fontSize = 14.sp) },
        confirmButton = { if (save != null) TextButton(save) { Text(tr("שמור"), color = C.Violet, fontWeight = FontWeight.Bold) }
            else TextButton(onStay) { Text(tr("המשך לערוך"), color = C.Violet, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(discard) { Text(if (save != null) tr("אל תשמור") else tr("צא"), color = C.Red) } },
    )
}

/** One action of the row under the model: icon and word, lit while its panel is open. */
@Composable
private fun DockButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(62.dp).clip(ButtonShape).background(if (on) C.Violet.copy(alpha = 0.18f) else Color.Transparent)
        .pressable(onClick = onClick).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icon, label, tint = if (on) C.Violet else C.Text, modifier = Modifier.size(22.dp))
        Text(label, color = if (on) C.Text else C.Sub, fontSize = 12.sp, maxLines = 1)
    }
}

/** A switch drawn as an icon with its name; lit when on. */
@Composable
private fun BrushSize(value: Float, onChange: (Float) -> Unit, onDone: () -> Unit) =
    ValueSlider(tr("גודל המברשת: {0}", value.roundToInt()), value, onChange, 15f..220f, onDone = onDone)

@Composable
private fun ViewToggle(icon: ImageVector, label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.pressable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(if (on) C.Violet.copy(alpha = 0.22f) else C.veil(0x12)),
            contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (on) C.Violet else C.Sub, modifier = Modifier.size(21.dp))
        }
        Text(label, color = if (on) C.Text else C.Sub, fontSize = 12.sp, maxLines = 1)
    }
}

/** Print-readiness report: size, repairs, watertightness, wall thickness, and print exports. */
@Composable
internal fun PrintSection(print: PrintModel?, showThin: Boolean, baseCut: Float = 0f,
                         onBaseCut: (Float) -> Unit = {}, onShowThin: (Boolean) -> Unit,
                         format: ExportFormat = ExportFormat.THREE_MF, onFormat: (ExportFormat) -> Unit = {},
                         sizeMm: Float? = null, onSize: (Float) -> Unit = {}, tools: (@Composable () -> Unit)? = null) {
    val ctx = LocalContext.current
    var sizeDraft by remember(sizeMm) { mutableFloatStateOf(sizeMm ?: 0f) }
    var perKg by remember { mutableFloatStateOf(com.triposr.mobile.PrintCost.perKg(ctx)) }
    var cutDraft by remember(baseCut) { mutableFloatStateOf(if (baseCut > 0f) baseCut else 3f) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (sizeMm != null) ValueSlider(tr("גודל בהדפסה: {0} ס״מ", "%.1f".format(sizeDraft / 10)), sizeDraft,
            { sizeDraft = (it / 5).roundToInt() * 5f }, 20f..300f) { if (sizeDraft != sizeMm) onSize(sizeDraft) }
        if (print == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = C.Violet, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(tr("בודק את המודל להדפסה…"), color = C.Sub, fontSize = 13.sp)
            }
            return@Column
        }
        val r = print.report
        fun mm(x: Float) = "%.0f".format(x)
        val cost = com.triposr.mobile.PrintCost.of(r)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.veil(0x0E)).padding(vertical = 12.dp)) {
            Fact(tr("{0} גרם", cost.grams.roundToInt().coerceAtLeast(1)), tr("חומר"), Modifier.weight(1f))
            Fact(com.triposr.mobile.PrintCost.time(cost.minutes), tr("זמן"), Modifier.weight(1f))
            Fact(com.triposr.mobile.PrintCost.currency + "%.1f".format(cost.price(perKg)), tr("עלות"), Modifier.weight(1f))
        }
        val wallOk = r.minWallMm.isNaN() || r.minWallMm >= Printability.THIN_MM
        // All well: one line. Something to know: it is said here, with the switch that shows where.
        if (r.watertight && wallOk) PrintRow(true, tr("תקין להדפסה"), tr("אטום, בלי חורים ובלי דפנות דקות"))
        if (!r.watertight) PrintRow(false, tr("המודל לא אטום לגמרי"), tr("אפשר לתקן בעריכה: תיקון אוטומטי"))
        if (!wallOk) {
            PrintRow(false, tr("יש חלקים דקים מדי: %.1f מ״מ").format(r.minWallMm), tr("הגדלת הדגם מעבה אותם"))
            ToggleRow(tr("הצג אזורים דקים"), tr("אדום: פחות מ-1 מ״מ · כתום: 1–2 מ״מ"), showThin, onShowThin)
        }
        if (tools != null) Column { RowDivider(); tools(); RowDivider() }
        ToggleRow(tr("בסיס שטוח"), tr("חותך את התחתית כדי שהמודל יעמוד יציב על המגש"), baseCut > 0f) { on -> onBaseCut(if (on) cutDraft else 0f) }
        if (baseCut > 0f) {
            ValueSlider(tr("גובה החיתוך: %.0f מ״מ").format(cutDraft), cutDraft, { cutDraft = it.roundToInt().toFloat() }, 1f..20f) { onBaseCut(cutDraft) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("סוג הקובץ"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Pills(listOf(ExportFormat.THREE_MF, ExportFormat.STL), format, { it.label }, onSelect = onFormat)
        }
        Text(tr("עומד על הבסיס, ציר Z למעלה, במילימטרים. 3MF נפתח ישירות ב-Bambu Studio, PrusaSlicer ו-Cura."),
            color = C.Sub, fontSize = 12.sp)
        RowDivider()
        Advanced(tr("פרטי הבדיקה")) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrintRow(true, tr("גודל: {0} × {1} × {2} מ״מ", mm(r.sizeMm[0]), mm(r.sizeMm[1]), mm(r.sizeMm[2])),
                tr("הצלע הארוכה {0} מ״מ · נפח %.1f סמ״ק", mm(r.sizeMm.max())).format(r.volumeCm3))
            PrintRow(r.watertight, if (r.watertight) tr("אטום ותקין להדפסה") else tr("המודל לא אטום לגמרי"),
                listOfNotNull(
                    r.nonManifoldBefore.takeIf { it > 0 }?.let { tr("תוקנו {0} צלעות לא תקינות", it) },
                    r.holesFilled.takeIf { it > 0 }?.let { tr("נסגרו {0} פתחים", it) },
                    r.floatersRemoved.takeIf { it > 0 }?.let { tr("הוסרו {0} חלקים צפים", it) },
                    r.openEdgesAfter.takeIf { it > 0 }?.let { tr("נשארו {0} צלעות פתוחות", it) },
                ).joinToString(" · ").ifEmpty { tr("לא נדרש תיקון") })
            PrintRow(wallOk, if (r.minWallMm.isNaN()) tr("עובי דפנות: לא נמדד") else tr("דופן מינימלית: %.1f מ״מ").format(r.minWallMm),
                if (r.thinShare > 0f) tr("%.1f%% מהמשטח דק מ-%.0f מ״מ (באדום)").format(r.thinShare * 100, Printability.THIN_MM)
                else tr("אין אזורים דקים מ-%.0f מ״מ").format(Printability.THIN_MM))
            if (wallOk) ToggleRow(tr("הצג אזורים דקים"), tr("אדום: פחות מ-1 מ״מ · כתום: 1–2 מ״מ"), showThin, onShowThin)
        } }
        RowDivider()
        Advanced(tr("איך חושב המחיר")) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ValueSlider(tr("מחיר לקילו חומר: {0}", com.triposr.mobile.PrintCost.currency + perKg.roundToInt()), perKg,
                { perKg = (it / 5).roundToInt() * 5f }, com.triposr.mobile.PrintCost.range) { com.triposr.mobile.PrintCost.setPerKg(ctx, perKg) }
            Text(tr("הערכה למדפסת ביתית: PLA, שכבות 0.2 מ״מ, מילוי 15%, בלי תמיכות. המספר המדויק מופיע בתוכנת ההדפסה."), color = C.Sub, fontSize = 12.sp)
        } }
    }
}

/** A number and what it is, for a row of three. */
@Composable
private fun Fact(value: String, label: String, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    Text(label, color = C.Sub, fontSize = 12.sp)
}

@Composable
private fun PrintRow(ok: Boolean, title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null,
            tint = if (ok) C.Green else C.Amber, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = C.Sub, fontSize = 12.sp)
        }
    }
}

