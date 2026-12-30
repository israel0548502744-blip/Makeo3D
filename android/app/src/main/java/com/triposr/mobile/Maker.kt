package com.triposr.mobile

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Makes models: the running job, the photos behind it in line, and showing or comparing what came out. */
object Maker {
    var job by mutableStateOf<JobState?>(null)
    private var engine: TripoEngine? = null
    private var runningJob: Job? = null
    @Volatile private var cancelRequested = false
    private val app get() = AppState.app
    private val scope get() = AppState.scope

    @Synchronized
    private fun engine(): TripoEngine = engine ?: TripoEngine(app).also { engine = it }

    /** The built-in background-removal model (u2netp, shipped in the APK). */
    fun segmenter() = engine().segmenter()

    /** Makes the model for tests, which have no model files: null in the app. */
    internal var testModel: (suspend (Bitmap) -> Mesh)? = null

    /** Makes a model from [PhotoInput.input], and then from every photo waiting in [PhotoQueue]. */
    fun start(choice: Backend?, quality: Quality, removeBackground: Boolean, smooth: Boolean,
              generator: Generator = Settings.generator(app)) {
        val first = PhotoInput.input ?: return
        if (runningJob?.isActive == true) return
        cancelRequested = false
        val fresh = { n: Int, failed: Int -> JobState(backend = if (generator == Generator.TRIPOSG) Backend.NPU else choice ?: Capabilities.best(app),
            status = tr("מתחיל..."), plan = generator.stages, model = generator.label, number = n, failed = failed) }
        job = fresh(1, 0)
        AppState.navigate(Screen.Processing)
        ProcessingService.start(app)
        CrashLog.log("Job start: generator=${generator} backend=${choice ?: "AUTO"} quality=${quality} removeBg=${removeBackground} smooth=${smooth} " +
            "image=${first.width}x${first.height} waiting=${PhotoQueue.items.size}")
        batch.clear()
        // A second model made to be compared is only about its own photo.
        val alone = compareAfter != null

        runningJob = scope.launch {
            var image = first
            var n = 1
            var failed = 0
            try {
                while (true) {
                    var error: Throwable? = null
                    try {
                        make(image, choice, quality, removeBackground, smooth, generator)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        // The photo stays on the create screen, and the ones behind it stay in line.
                        CrashLog.log("Job cancelled")
                        job = null
                        withContext(Dispatchers.Main) {
                            if (PhotoInput.input != null && PhotoInput.preview == null) PhotoInput.refreshPreview(removeBackground)
                            if (AppState.screen == Screen.Processing) AppState.back()
                        }
                        return@launch
                    } catch (e: Throwable) {
                        // Includes OutOfMemoryError: report it instead of crashing the app.
                        CrashLog.error("reconstruction", e)
                        if (e is OutOfMemoryError) { engine?.close(); engine = null }
                        error = e; failed++
                    } finally {
                        AppState.prefs().edit().remove("active_backend").commit()
                    }
                    val next = withContext(Dispatchers.Main) {
                        // The one photo that failed stays on the create screen, to try again.
                        if (error == null || n > 1 || PhotoQueue.items.isNotEmpty()) PhotoInput.done()
                        if (alone) null else PhotoInput.nextPhoto(preview = false)
                    }
                    if (next != null) {
                        image = next; n++
                        CrashLog.log("Next photo: number $n, waiting=${PhotoQueue.items.size}")
                        job = fresh(n, failed)
                        continue
                    }
                    withContext(Dispatchers.Main) {
                        job = if (failed == n) job?.copy(error = (error!!.message ?: error.javaClass.simpleName).take(300))
                            else job?.copy(done = true, stageProgress = 1f, status = tr("המודל מוכן!"), total = n, failed = failed)
                        if (job?.done == true && AppState.screen == Screen.Processing) showResult()
                    }
                    return@launch
                }
            } finally {
                ProcessingService.finished(app)
            }
        }
    }

    /** One photo to one saved model. */
    private suspend fun make(image: Bitmap, choice: Backend?, quality: Quality, removeBackground: Boolean, smooth: Boolean, generator: Generator) {
        fun stage(s: Stage, p: Float, status: String = s.label) {
            job = job?.let { it.copy(stage = s, stageProgress = p, status = if (status == s.label) it.label(s) else status) }
        }
        // Better now than after minutes of work, when the finished model can't be saved.
        if (Gallery.dir().usableSpace < Gallery.MIN_FREE) throw IllegalStateException(tr("אין מספיק מקום פנוי בטלפון לשמירת הדגם. פנה מקום ונסה שוב."))
        testModel?.let { finish(it(image), image, "—", quality.label, emptyMap(), 0.0, image, generator.name); if (cancelRequested) throw kotlinx.coroutines.CancellationException(); return }
        if (generator == Generator.TRIPOSG) {
            runTripoSG(image, removeBackground, smooth) { s, p -> stage(s, p) }
            return
        }
        stage(Stage.LOAD, 0f)
        if (!ModelStore.triposrReady(app)) throw IllegalStateException(tr("צריך להוריד את המודל קודם"))
        if (choice == null && !Capabilities.probed(app)) {
            Capabilities.probe(app) { stage(Stage.LOAD, 0.2f, it) }
        }
        val chain = Capabilities.chain(app, choice)
        CrashLog.log("Backend chain: ${chain} (${Capabilities.describe(app)})")
        val eng = engine()
        eng.load(chain, onStatus = { stage(Stage.LOAD, 0.5f, it) }, onAttempt = { b ->
            // Written synchronously: if the process dies inside native code we find it on next launch.
            AppState.prefs().edit().putString("active_backend", b.name).commit()
            job = job?.copy(backend = b)
        })

        stage(Stage.SEGMENT, 0f)
        val segStart = System.nanoTime()
        val (view, ready) = PhotoInput.prepared(image, removeBackground)
        val frame = view.framed
        PhotoInput.framed = frame
        val segSeconds = (System.nanoTime() - segStart) / 1e9
        CrashLog.log("Frame ${if (ready) "from preview" else "computed"} in %.2fs, warnings=${view.issues}".format(segSeconds))

        val t0 = System.nanoTime()
        // Texture baking costs one decoder pass per texel: 4M texels on NPU/GPU, 1M on the CPU.
        val textureSize = when {
            !Settings.bakeTexture(app) -> 0
            eng.encoderBackend == Backend.CPU -> 1024
            else -> 2048
        }
        val smoothIterations = Settings.smoothStrength(app)
        val density = Settings.densityThreshold(app)
        CrashLog.log("Advanced: smooth=${smoothIterations} density=${density}")
        val out = eng.reconstruct(Preprocess.toChw(frame), quality.resolution, smooth, textureSize,
            smoothIterations, density,
            progress = { s, p -> stage(s, p) },
            cancelled = { heatGate(); cancelRequested })
        val seconds = (System.nanoTime() - t0) / 1e9

        val timings = LinkedHashMap<String, Double>()
        timings[Stage.SEGMENT.name] = segSeconds
        for ((s, t) in out.timings) timings[s.name] = t
        finish(out.mesh, frame, eng.encoderBackend.short, quality.label, timings, seconds, image, Generator.TRIPOSR.name)
    }

    /** What the current run of photos made: none of it is cleared to make room before it was seen. */
    internal val batch: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** The last model a job made, until it is shown: the model on screen (maybe being edited) is left alone. */
    private var fresh: Pair<Mesh, Project>? = null

    /** [p] was deleted: it is no longer waiting to be shown. */
    internal fun forget(p: Project) { if (fresh?.second?.id == p.id) { fresh = null; if (job?.done == true) job = null } }

    private suspend fun finish(m: Mesh, thumb: Bitmap, backend: String, quality: String, timings: Map<String, Double>, seconds: Double,
                               source: Bitmap, kind: String) {
        val p = Gallery.save(m, thumb, backend, quality, (System.currentTimeMillis() - job!!.startedAt) / 1000.0, timings,
            source = source, kind = kind, origin = origin, onAdding = { batch += it })
        CrashLog.log(("Job done in %.1fs (pipeline %.1fs): geometry %.2fs, texture %s, ${m.triangleCount} triangles, " +
            "texture ${m.texture?.size ?: 0}px").format(p.seconds, seconds, p.geometrySeconds,
            p.textureSeconds?.let { "%.2fs".format(it) } ?: "off"))
        withContext(Dispatchers.Main) { fresh = m to p }
    }

    /** Between heavy steps: waits while the phone is too hot (see Thermal), showing why. */
    private fun heatGate() = Thermal.gate({ cancelRequested }) { w -> if (w != null) job = job?.copy(status = w) }

    /** TripoSG on the NPU: background removal as usual, then its own framing and pipeline. */
    private suspend fun runTripoSG(image: Bitmap, removeBackground: Boolean, smooth: Boolean, stage: (Stage, Float) -> Unit) {
        stage(Stage.SEGMENT, 0f)
        val segStart = System.nanoTime()
        val (pv, _) = PhotoInput.prepared(image, removeBackground) { it.cut != null }
        PhotoInput.framed = pv.framed
        val segSeconds = (System.nanoTime() - segStart) / 1e9
        // TripoSR's sessions stay open between runs; TripoSG needs that memory (the background remover stays).
        engine?.release()
        val steps = Settings.sgSteps(app)
        val t0 = System.nanoTime()
        val out = SgEngine(app).use { sg ->
            sg.generate(pv.cut!!, steps, seed = 0L, smoothIterations = if (smooth) Settings.smoothStrength(app) else 0,
                guidanceInterval = Settings.sgGuidanceInterval(app), texture = Settings.bakeTexture(app), progress = stage, cancelled = { heatGate(); cancelRequested })
        }
        val timings = LinkedHashMap<String, Double>()
        timings[Stage.SEGMENT.name] = segSeconds
        for ((s, t) in out.timings) timings[s.name] = t
        finish(out.mesh, pv.framed, "NPU", tr("TripoSG · {0} צעדים", steps) + if (Settings.sgGuidanceInterval(app)) tr(" · הכוונה חכמה") else "", timings, (System.nanoTime() - t0) / 1e9,
            image, Generator.TRIPOSG.name)
    }

    /** "Create again": the project's picture goes back to the create screen, with today's settings. */
    fun recreate(p: Project) {
        if (isRunning) { AppState.navigate(Screen.Processing); return }
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { p.source(app) }
            withContext(Dispatchers.Main) {
                if (bmp == null) { AppState.notice = tr("התמונה המקורית של המודל הזה לא נשמרה"); return@withContext }
                if (job?.done == true) job = null
                PhotoInput.setImage(bmp)
                origin = p.photo
                AppState.navigate(Screen.Create)
            }
        }
    }

    /** The "+" / "create" entry point: shows the running job, or a fresh create screen. */
    fun startNew() {
        if (isRunning) AppState.navigate(Screen.Processing)
        else {
            if (job?.done == true) job = null
            AppState.navigate(Screen.Create)
        }
    }

    /** Opens the finished job's model (from the processing screen, the home card or the notification). */
    fun showResult() {
        val j = job
        if (j?.done == true && j.total > 1) {
            // Several photos: all their models are the first ones in the gallery.
            job = null; fresh = null
            if (j.failed > 0) AppState.notice = tr("{0} מתוך {1} תמונות לא הפכו למודל. אפשר לנסות אותן שוב, אחת אחת.", j.failed, j.total)
            AppState.navigateRoot(Screen.Projects)
            return
        }
        fresh?.let { (m, p) -> AppState.originalMesh = m; AppState.mesh = m; AppState.project = p }
        fresh = null
        if (AppState.mesh == null) return
        // Back from a fresh model goes to the gallery, not to the create screen it came from.
        AppState.navigateRoot(Screen.Projects)
        AppState.navigate(Screen.Result)
        if (job?.done == true) job = null
        // Made to be compared: straight to the comparison; back from there is the new model.
        val first = compareAfter?.let { id -> Gallery.projects.firstOrNull { it.id == id } }
        val fresh = AppState.project
        compareAfter = null
        if (first != null && fresh != null) compare(first, fresh)
    }

    /** The photo in work was already used by this project (see [Project.origin]). */
    private var origin = ""
    /** When the running job ends, its model is shown next to this project's. */
    private var compareAfter: String? = null
    /** A new photo was chosen: it belongs to no project and to no comparison. */
    internal fun newPhoto() { origin = ""; compareAfter = null }
    /** The two projects on the compare screen, the main model first. */
    var compared by mutableStateOf<List<Project>>(emptyList())

    private fun compare(a: Project, b: Project) {
        compared = listOf(a, b).sortedBy { it.group != "sg" }
        AppState.navigate(Screen.Compare)
    }

    private fun other(p: Project) = if (p.group == "sg") Generator.TRIPOSR else Generator.TRIPOSG

    /** The newest model the other generator made from [p]'s photo. */
    fun twin(p: Project): Project? = Gallery.projects.firstOrNull { it.id != p.id && it.photo == p.photo && it.group != p.group && it.group != "craft" }

    /**
     * Shows [p] next to what the other model makes of the same photo, making it first if needed.
     * Returns the model that has to be downloaded for that, or null when all is well.
     */
    fun compareWithOther(p: Project): Generator? {
        twin(p)?.let { compare(p, it); return null }
        if (isRunning) { AppState.navigate(Screen.Processing); return null }
        val g = other(p)
        if (!g.ready(app)) return g
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { p.source(app) }
            withContext(Dispatchers.Main) {
                if (bmp == null) { AppState.notice = tr("התמונה המקורית של המודל הזה לא נשמרה"); return@withContext }
                PhotoInput.stopPreview()
                PhotoInput.setImage(bmp, preview = false)
                origin = p.photo; compareAfter = p.id
                start(Settings.backendChoice(app), Settings.quality(app), Settings.removeBackground(app), Settings.smooth(app), g)
            }
        }
        return null
    }

    /** Leaves the comparison with [p] (already loaded as [m]) open as the current model. */
    fun chooseCompared(p: Project, m: Mesh) {
        if (AppState.project?.id != p.id) { AppState.originalMesh = m; AppState.mesh = m; AppState.project = p }
        AppState.back()
    }

    /** Closes the model sessions, e.g. before the model files are deleted. */
    fun resetEngine() {
        if (isRunning) return
        engine?.close()
        engine = null
    }

    fun cancel() {
        cancelRequested = true
    }

    val isRunning get() = runningJob?.isActive == true
}
