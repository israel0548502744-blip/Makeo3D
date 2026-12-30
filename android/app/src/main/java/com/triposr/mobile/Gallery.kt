package com.triposr.mobile

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The saved projects: the list everything shows, and every change to one of them. How they are
 * written to disk is in [ProjectFiles].
 */
object Gallery {
    val projects = mutableStateListOf<Project>()
    private val app get() = AppState.app
    private val scope get() = AppState.scope

    /** Room for a dense model with its texture, twice over (it is written aside first). */
    internal const val MIN_FREE = 300L shl 20

    internal fun dir() = File(app.filesDir, "projects").apply { mkdirs() }

    fun save(mesh: Mesh, thumb: Bitmap, backend: String, quality: String, seconds: Double,
                    timings: Map<String, Double>, name: String = tr("מודל {0}", projects.size + 1),
                    source: Bitmap? = null, kind: String = "", params: String = "", origin: String = "", onAdding: (String) -> Unit = {}): Project {
        var t = System.currentTimeMillis()
        while (File(dir(), "$t").exists()) t++
        val id = t.toString()
        onAdding(id)
        val p = Project(id, name, System.currentTimeMillis(), backend, quality,
            seconds, mesh.vertexCount, mesh.triangleCount, timings, kind, params, origin = origin)
        val dir = p.dir(app).apply { mkdirs() }
        source?.let { src ->
            val s = minOf(1f, 1536f / maxOf(src.width, src.height))
            val b = if (s < 1f) Bitmap.createScaledBitmap(src, (src.width * s).toInt(), (src.height * s).toInt(), true) else src
            File(dir, "source.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        }
        MeshTools.save(mesh, File(dir, "mesh.bin"))
        File(dir, "thumb.png").outputStream().use {
            Bitmap.createScaledBitmap(thumb, 256, 256, true).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        writeMeta(p)
        scope.launch { drawRender(p, mesh) }
        scope.launch(Dispatchers.Main) { projects.add(0, p); prune(p) }
        CreateWidget.refresh(app)
        return p
    }

    private fun writeMeta(p: Project) = ProjectFiles.writeMeta(p.dir(app), p)

    /** Reads saved projects from disk (blocking; snapshot state lists are safe to update from any thread). */
    fun reload() {
        val list = ProjectFiles.list(dir())
        synchronized(projects) { projects.clear(); projects.addAll(list) }
    }

    /** A saved project's model, read from disk (blocking). */
    fun meshOf(p: Project): Mesh = MeshTools.load(File(p.dir(app), "mesh.bin"))

    fun delete(p: Project) {
        p.dir(app).deleteRecursively()
        projects.remove(p)
        if (AppState.project?.id == p.id) { AppState.project = null; AppState.mesh = null }
        Maker.forget(p)
        CreateWidget.refresh(app)
    }

    /**
     * Clears the oldest projects beyond the number kept (Settings). Liked projects, the one just
     * made and the one open never go.
     */
    private fun prune(fresh: Project) {
        val keep = Settings.keepProjects(app)
        if (keep <= 0) return
        val old = projects.filter { !it.favorite && it.album.isEmpty() && it.id != fresh.id && it.id != AppState.project?.id && it.id !in Maker.batch }.drop(keep - 1)
        if (old.isEmpty()) return
        CrashLog.log("Cleared ${old.size} old project(s): the newest ${keep} are kept")
        old.forEach { delete(it) }
    }

    fun toggleFavorite(p: Project) = change(p.copy(favorite = !p.favorite))

    fun rename(p: Project, name: String) = change(p.copy(name = name))

    /** The albums in use, by name. */
    val albums: List<String> get() = projects.map { it.album }.filter { it.isNotEmpty() }.distinct().sorted()
    fun setAlbum(p: Project, album: String) = change(p.copy(album = album))

    private fun change(n: Project) {
        writeMeta(n)
        val i = projects.indexOfFirst { it.id == n.id }
        if (i >= 0) projects[i] = n
        if (AppState.project?.id == n.id) AppState.project = n
    }

    /** A second copy of [p], to change without touching the first. */
    fun duplicate(p: Project) {
        scope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val n = p.copy(id = now.toString(), name = tr("{0} (עותק)", p.name), created = now, favorite = false, origin = p.photo)
            val ok = runCatching { ProjectFiles.readModel(p.dir(app)) { check(p.dir(app).copyRecursively(n.dir(app))) }; writeMeta(n) }
                .onFailure { CrashLog.error("duplicate ${p.id}", it); n.dir(app).deleteRecursively() }.isSuccess
            withContext(Dispatchers.Main) {
                // No clean-up here: the oldest project may be the very one that was copied.
                if (ok) projects.add(0, n) else AppState.notice = tr("השכפול נכשל. בדוק שיש מקום פנוי בטלפון.")
            }
        }
    }

    /** Saves an edited mesh over the project's stored mesh. */
    fun saveEdits(m: Mesh) {
        val p = AppState.project ?: return
        MeshTools.save(m, File(p.dir(app), "mesh.bin"))
        val n = p.copy(vertices = m.vertexCount, triangles = m.triangleCount)
        writeMeta(n)
        val i = projects.indexOfFirst { it.id == p.id }
        if (i >= 0) projects[i] = n
        AppState.project = n
        AppState.originalMesh = m
        scope.launch { drawRender(n, m) }
    }

    /** The printed size (longest side) of the open model, kept with the project. */
    fun setPrintSize(mm: Float) {
        val p = AppState.project ?: return
        AppState.mesh?.sizeMm = mm; AppState.originalMesh?.sizeMm = mm
        scope.launch(Dispatchers.IO) { runCatching { ProjectFiles.replace(File(p.dir(app), "size_mm.txt"), mm.toString()) } }
    }

    /** Bumped when a project card's picture of the model is (re)drawn. */
    var renders by mutableIntStateOf(0)

    /** Draws the card picture of [p]'s model; TripoSG models stay clay-colored, as they open. */
    fun drawRender(p: Project, m: Mesh) {
        runCatching {
            val b = MeshRender.render(m, colors = p.group != "sg")
            ProjectFiles.replace(File(p.dir(app), "render.png")) { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            renders++
        }.onFailure { CrashLog.error("render ${p.id}", it) }
    }

    /** Projects saved before cards showed the model: draw them once, newest first, in the background. */
    internal fun drawMissingRenders() {
        for (p in projects.toList()) {
            if (File(p.dir(app), "render.png").exists()) continue
            CrashLog.log("Drawing the card picture of ${p.id} (${p.triangles} triangles)")
            runCatching { drawRender(p, MeshTools.load(File(p.dir(app), "mesh.bin"))) }
        }
    }
}
