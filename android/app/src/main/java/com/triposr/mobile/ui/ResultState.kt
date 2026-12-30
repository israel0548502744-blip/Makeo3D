package com.triposr.mobile.ui

import com.triposr.mobile.Gallery
import com.triposr.mobile.TurntableVideo
import java.io.File
import com.triposr.mobile.tr
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.triposr.mobile.AppState
import com.triposr.mobile.Mesh
import com.triposr.mobile.PrintModel
import com.triposr.mobile.Printability
import com.triposr.mobile.CrashLog
import com.triposr.mobile.ExportFormat
import com.triposr.mobile.MeshView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.rounded.Print
import androidx.compose.runtime.Stable

/**
 * What the result screen remembers and does while one model is open. The panels in
 * ResultPanels.kt are written as extensions of it, so each reads and changes the same things.
 */
@Stable
class ResultState(mesh: Mesh, project: com.triposr.mobile.Project, start: Panel?, val ctx: android.content.Context, val scope: kotlinx.coroutines.CoroutineScope) {
    // The model may be deleted while its screen is still on its way out: the last one stands in.
    private var lastMesh = mesh
    private var lastProject = project
    val mesh: Mesh get() = AppState.mesh?.also { lastMesh = it } ?: lastMesh
    val project: com.triposr.mobile.Project get() = AppState.project?.also { lastProject = it } ?: lastProject

    // TripoSG's colors are a guess from one picture (the back and sides are filled in), so its
    // models open plain; the "color" button shows the guess. Every other model opens in color.
    var colors by mutableStateOf(lastProject.group != "sg")
    var wire by mutableStateOf(false)
    var light by mutableStateOf(true)
    var grid by mutableStateOf(true)
    var rotate by mutableStateOf(false)
    var view by mutableStateOf<MeshView?>(null)
    var format by mutableStateOf(ExportFormat.GLB)
    var busy by mutableStateOf(false)
    var smoothIt by mutableFloatStateOf(0f)
    var reduce by mutableFloatStateOf(0f)
    // Also true on coming back from "make again" or a mold with changes still waiting.
    var edited by mutableStateOf(AppState.originalMesh != null && lastMesh !== AppState.originalMesh)
    var renaming by mutableStateOf(false)
    var exportTime by mutableStateOf<String?>(null)
    var print by mutableStateOf<PrintModel?>(null)
    var thinPreview by mutableStateOf<Mesh?>(null)
    var showThin by mutableStateOf(false)
    var baseCut by mutableFloatStateOf(0f)
    var sizeMm by mutableFloatStateOf(lastMesh.sizeMm ?: Printability.TARGET_MM)
    var tool3d by mutableStateOf("")  // the open tool: "base", "parts", "style", "join", "video" or none
    var styled by mutableStateOf<Pair<Mesh, Mesh>?>(null)  // what the style was made from, and the result
    // Joining another model: both of them, and where the second one stands now.
    var joining by mutableStateOf<com.triposr.mobile.Joiner?>(null)
    var place by mutableStateOf<com.triposr.mobile.Joiner.Place?>(null)
    var joinShown by mutableStateOf<Mesh?>(null)
    fun leaveJoin() { joining = null; place = null; joinShown = null }
    var needModel by mutableStateOf<com.triposr.mobile.Generator?>(null)
    var panel by mutableStateOf(start)
    var menu by mutableStateOf(false)
    var deleting by mutableStateOf(false)
    // Leaving with changes that were not saved: ask first. True = the touch-up, false = the whole screen.
    var asking by mutableStateOf<Boolean?>(null)
    var video by mutableStateOf<Float?>(null)
    // Touch-up: rubbing parts away or flat, on a model that fills the screen.
    var clean by mutableStateOf<com.triposr.mobile.MeshEditor?>(null)
    var tool by mutableStateOf(MeshView.Tool.ERASE)
    var paint by mutableStateOf(Color(0xFFE5322D))
    var brush by mutableFloatStateOf(60f)
    var through by mutableStateOf(false)
    var strength by mutableFloatStateOf(0.5f)
    // Stretch sliders: where each stands, and how much of it is already applied to the model.
    var stretch by mutableStateOf(floatArrayOf(1f, 1f, 1f))
    var applied by mutableStateOf(floatArrayOf(1f, 1f, 1f))
    var edits by mutableStateOf(0)  // counts strokes, so undo and redo show what they can do
    var ring by mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
    var cleaned by mutableStateOf(lastMesh.takeIf { edited })
    var big by mutableStateOf(false)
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

    /** Takes a changed model from an edit: it is what is shown, and what the next edit starts from. */
    fun take(m: Mesh) { AppState.mesh = m; cleaned = m; edited = true; smoothIt = 0f; reduce = 0f; sizeMm = m.sizeMm ?: Printability.TARGET_MM }
    fun discard() { AppState.mesh = AppState.originalMesh; sizeMm = AppState.originalMesh?.sizeMm ?: Printability.TARGET_MM; edited = false; smoothIt = 0f; reduce = 0f; cleaned = null }
    fun save(then: () -> Unit = {}) {
        val mesh = this.mesh
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { Gallery.saveEdits(mesh) } }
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

    val formats: List<ExportFormat> get() = ExportFormat.available(mesh)
    /** What "Print" sends: the format used last. */
    val quick: ExportFormat get() = formats.firstOrNull { it.name == AppState.printFormat && (it == ExportFormat.STL || it == ExportFormat.THREE_MF) } ?: ExportFormat.THREE_MF

    /** Runs [write] off the main thread and records how long the export took. */
    suspend fun <T> timedExport(fmt: ExportFormat, write: () -> T): T {
        val mesh = this.mesh
        val t0 = System.nanoTime()
        val r = withContext(Dispatchers.IO) { write() }
        val s = (System.nanoTime() - t0) / 1e9
        CrashLog.log("Export ${fmt.name} in %.2fs (${mesh.triangleCount} triangles, texture ${mesh.texture?.size ?: 0}px)".format(s))
        exportTime = tr("ייצוא {0}: %.1f ש׳", fmt.label).format(s)
        return r
    }

    fun makeVideo(withPhoto: Boolean) {
        val mesh = this.mesh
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
        val mesh = this.mesh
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
}
