package com.triposr.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface Screen {
    data object Home : Screen
    data object Create : Screen
    data object Processing : Screen
    data object Result : Screen
    data object Projects : Screen
    data object Diagnostics : Screen
    data object Extra : Screen
    data object Models : Screen
    data object Legal : Screen
    /** Everything that can be made, in groups. */
    data object Make : Screen
    /** Settings and everything around them. */
    data object More : Screen
    /** Drawing and sculpting from a plain shape. */
    data object Sculpt : Screen
    /** A chess set from saved models. */
    data object Chess : Screen
    /** The same photo made by both models, side by side. */
    data object Compare : Screen
}

data class JobState(
    val stage: Stage = Stage.LOAD,
    val stageProgress: Float = 0f,
    val status: String = "",
    val error: String? = null,
    val done: Boolean = false,
    val startedAt: Long = System.currentTimeMillis(),
    val backend: Backend = Backend.GPU,
    /** Stages this job goes through (they differ per generator). */
    val plan: List<Stage> = Generator.TRIPOSR.stages,
    /** The name of the model at work, for the progress screen. */
    val model: String = "",
    /** Which photo of the queue this is, how many were tried in all (once done) and how many failed. */
    val number: Int = 1,
    val total: Int = 1,
    val failed: Int = 0,
) {
    /** What the user sees for [s]: the shape step names the model that runs it. */
    fun label(s: Stage): String = if (s == Stage.DENOISE && model.isNotEmpty()) tr("בניית הצורה ({0})", model) else s.label

    /** 0..1 over the whole pipeline, weighted by how long each stage usually takes. */
    val overall: Float
        get() {
            if (done) return 1f
            var sum = 0f
            for (s in plan) {
                if (s.ordinal < stage.ordinal) sum += s.weight
                else if (s == stage) sum += s.weight * stageProgress
            }
            return (sum / plan.sumOf { it.weight.toDouble() }.toFloat()).coerceIn(0f, 1f)
        }
}

/** What the model will be given: the 512 px frame after background removal, and warnings about it. */
class Preview(
    val source: Bitmap,
    val removeBackground: Boolean,
    val framed: Bitmap,
    val issues: List<ImageIssue>,
    /** The image actually processed: [source], or its 4x upscale when that extra is on. */
    val work: Bitmap = source,
    /** Tap-to-select points in [work] pixels; when set they decide the object instead of background removal. */
    val points: List<Pair<Float, Float>> = emptyList(),
    /** [work] with everything outside the selection dimmed, shown while tapping. */
    val selection: Bitmap? = null,
    /** [work] with the foreground as alpha, before framing (TripoSG frames it its own way). */
    val cut: Bitmap? = null,
)

data class Project(
    val id: String,
    val name: String,
    val created: Long,
    val backend: String,
    val quality: String,
    val seconds: Double,
    val vertices: Int,
    val triangles: Int,
    /** Seconds per pipeline stage (Stage names), for the result screen and diagnostics. */
    val timings: Map<String, Double> = emptyMap(),
    /** TRIPOSR, TRIPOSG or a Creations.Kind name; inferred for projects saved before it existed. */
    val kind: String = "",
    /** A print product's text and options (JSON), so it can be opened again and changed. */
    val params: String = "",
    /** Liked by the user: listed under its own tab and never cleared away. */
    val favorite: Boolean = false,
    /** The first project made from the same photo, when this one was made again from it; empty = this is the first. */
    val origin: String = "",
    /** The album the user put it in; empty = none. */
    val album: String = "",
) {
    /** The same for every project made from one photo. */
    val photo: String get() = origin.ifEmpty { id }

    /** Gallery tab: "sr", "sg" or "craft". */
    val group: String get() = when {
        kind == Generator.TRIPOSG.name || (kind.isEmpty() && Stage.DENOISE.name in timings) -> "sg"
        kind == Generator.TRIPOSR.name || (kind.isEmpty() && backend != "—") -> "sr"
        else -> "craft"
    }
    /** The picture the model was made from, for "create again" (thumbnail only for older projects). */
    fun source(ctx: Context): Bitmap? = (File(dir(ctx), "source.jpg").takeIf { it.exists() } ?: File(dir(ctx), "thumb.png")
        .takeIf { it.exists() })?.let { BitmapFactory.decodeFile(it.absolutePath) }

    /** The photo itself was kept, not only a small picture of the model. */
    fun hasPhoto(ctx: Context) = group != "craft" && File(dir(ctx), "source.jpg").exists()

    /** Image -> mesh with vertex colors (encode, density field, surface, colors). */
    val geometrySeconds: Double get() = listOf(Stage.ENCODE, Stage.DENOISE, Stage.FIELD, Stage.SURFACE, Stage.COLOR).sumOf { timings[it.name] ?: 0.0 }
    val textureSeconds: Double? get() = timings[Stage.TEXTURE.name]

    fun dir(ctx: Context) = File(File(ctx.filesDir, "projects"), id)
    fun thumb(ctx: Context): Bitmap? = File(dir(ctx), "thumb.png").takeIf { it.exists() }
        ?.let { BitmapFactory.decodeFile(it.absolutePath) }
    /** The model itself, drawn from the front-right ([MeshRender]); null until drawn. */
    fun render(ctx: Context): Bitmap? = File(dir(ctx), "render.png").takeIf { it.exists() }
        ?.let { BitmapFactory.decodeFile(it.absolutePath) }
    val date: String get() = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US).format(Date(created))
}

/**
 * App-wide state. It lives in the Application (not the Activity) so a running reconstruction
 * keeps going when the user leaves the app; ProcessingService keeps the process alive meanwhile.
 */
object AppState {
    lateinit var app: Context; private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var engine: TripoEngine? = null
    private var runningJob: Job? = null
    @Volatile private var cancelRequested = false

    val backStack = mutableStateListOf<Screen>(Screen.Home)

    /** Which printable the creations screen opens on. */
    var extraKind by mutableStateOf(Creations.Kind.LITHOPHANE)
    /** 0 = terms, 1 = privacy, 2 = open-source licenses. */
    var legalTab by mutableIntStateOf(0)

    /** The one group the Make screen shows (a ui Category name); empty = everything. */
    var category by mutableStateOf("")

    fun openCategory(name: String) { category = name; navigateRoot(Screen.Make) }

    /** What the product screen opens with: a saved product being changed, or a preset. Taken once. */
    class Draft(val kind: Creations.Kind, val text: String, val options: Creations.Options, val image: Bitmap?)
    var draft: Draft? = null

    /** Opens a saved print product in its screen again, with the text, picture and options it was made with. */
    fun editAgain(p: Project) {
        scope.launch {
            val kind = runCatching { Creations.Kind.valueOf(p.kind) }.getOrNull() ?: return@launch
            val (text, options) = Creations.decode(p.params) ?: return@launch
            val image = withContext(Dispatchers.IO) { File(p.dir(app), "source.jpg").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } }
            withContext(Dispatchers.Main) { draft = Draft(kind, text, options, image); openExtra(kind) }
        }
    }

    /** Counts how often each thing is made, for "used lately" on the home screen. */
    fun used(id: String) { prefs().edit().putInt("used_$id", prefs().getInt("used_$id", 0) + 1).putLong("usedAt_$id", System.currentTimeMillis()).apply() }

    /** Ids made most often (latest first among equals). */
    fun mostUsed(n: Int): List<String> = prefs().all.keys.filter { it.startsWith("used_") }.map { it.removePrefix("used_") }
        .sortedWith(compareByDescending<String> { prefs().getInt("used_$it", 0) }.thenByDescending { prefs().getLong("usedAt_$it", 0) }).take(n)

    /** The print format the export button offers: the one used last. */
    var printFormat: String
        get() = prefs().getString("print_format", ExportFormat.THREE_MF.name)!!
        set(v) { prefs().edit().putString("print_format", v).apply() }

    fun openExtra(kind: Creations.Kind) {
        extraKind = kind
        navigate(Screen.Extra)
    }

    fun openLegal(tab: Int) {
        legalTab = tab
        navigate(Screen.Legal)
    }
    val screen: Screen get() = backStack.last()

    var input by mutableStateOf<Bitmap?>(null)
    var framed by mutableStateOf<Bitmap?>(null)
    var preview by mutableStateOf<Preview?>(null)
    var previewBusy by mutableStateOf(false)
    private var sourceInfo = SourceInfo()
    private var previewJob: Job? = null
    var job by mutableStateOf<JobState?>(null)
    var project by mutableStateOf<Project?>(null)
    var mesh by mutableStateOf<Mesh?>(null)
    var originalMesh: Mesh? = null
    val projects = mutableStateListOf<Project>()
    var update by mutableStateOf<Updater.Update?>(null)
    /** Shown once on the home screen, e.g. "NPU crashed, switched to GPU". */
    var notice by mutableStateOf<String?>(null)
    /** The next model shown opens straight in touch editing (a shape made to be sculpted). */
    var editOnOpen = false

    private fun prefs() = app.getSharedPreferences("state", Context.MODE_PRIVATE)

    fun init(context: Context) {
        app = context.applicationContext
        // The previous run died while a backend was in use. Only count it against the backend when
        // Android reports an abnormal exit (crash / native crash / ANR / low memory), not a force-stop.
        prefs().getString("active_backend", null)?.let { name ->
            prefs().edit().remove("active_backend").commit()
            if (!CrashLog.previousSessionCrashed) return@let
            val crashed = Backend.valueOf(name)
            prefs().edit().putBoolean("crashed_${name}", true).commit()
            CrashLog.log("Previous run died while using ${name}")
            if (crashed != Backend.CPU) {
                if (Settings.backendChoice(app) == crashed) Settings.setBackendChoice(app, null)
                notice = tr("בהפעלה הקודמת האפליקציה נסגרה בזמן עבודה על {0}. ", crashed.label) +
                    tr("מעכשיו המצב האוטומטי ידלג עליו. אפשר לאפס בהגדרות, ודוח הקריסה זמין להעתקה.")
            }
        }
        scope.launch { reloadProjects(); drawMissingRenders() }
        val started = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            val left = runCatching { PhotoQueue.left(started) }.getOrDefault(emptyList())
            if (left.isNotEmpty()) withContext(Dispatchers.Main) {
                PhotoQueue.items.addAll(0, left)
                notice = tr("{0} תמונות מהפעם הקודמת עוד מחכות. הן במסך \"תמונה לתלת־ממד\".", left.size)
            }
        }
        scope.launch(Dispatchers.IO) { Health.runStartupChecks(app) }
    }

    fun crashedBefore(b: Backend) = prefs().getBoolean("crashed_${b.name}", false)
    fun clearCrashed(b: Backend) = prefs().edit().remove("crashed_${b.name}").apply()

    fun navigate(s: Screen) {
        if (screen != s) { backStack.add(s); CrashLog.log("Screen: ${s} · ${CrashLog.mem()}") }
    }

    fun navigateRoot(s: Screen) {
        CrashLog.log("Screen: ${s} (from the bottom bar or a shortcut) · ${CrashLog.mem()}")
        backStack.clear()
        backStack.add(Screen.Home)
        if (s != Screen.Home) backStack.add(s)
    }

    /** Returns false when there is nothing to go back to. */
    fun back(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        CrashLog.log("Back to ${screen}")
        return true
    }

    fun setImage(bmp: Bitmap, info: SourceInfo = SourceInfo(), preview: Boolean = true) {
        inputFile?.delete(); inputFile = null
        input = bmp
        origin = ""
        compareAfter = null
        framed = null
        this.preview = null
        sourceInfo = info
        tapPoints = emptyList()
        previewJob?.cancel(); previewBusy = false
        if (preview) refreshPreview(Settings.removeBackground(app))
    }

    /** The waiting file of the photo in [input], when it came from the queue; gone once its model is made. */
    private var inputFile: File? = null

    /** A photo from outside: the one to work on, or the next in line while a model is being made. */
    fun offer(bmp: Bitmap, info: SourceInfo = SourceInfo()) {
        if (!isRunning) { setImage(bmp, info); return }
        scope.launch(Dispatchers.IO) {
            val i = PhotoQueue.write(bmp)
            withContext(Dispatchers.Main) { PhotoQueue.items.add(i) }
        }
    }

    /** Several photos at once: they are read and stored one by one; [onBad] hears how many could not be opened. */
    fun addPhotos(photos: List<() -> Bitmap?>, onBad: (Int) -> Unit = {}) {
        scope.launch(Dispatchers.IO) {
            var bad = 0
            for (load in photos.take(PhotoQueue.MAX)) {
                val b = load()
                if (b == null) { bad++; continue }
                val i = PhotoQueue.write(b)
                withContext(Dispatchers.Main) { PhotoQueue.items.add(i); if (!isRunning && input == null) nextPhoto() }
            }
            if (bad > 0) withContext(Dispatchers.Main) { onBad(bad) }
        }
    }

    /** Takes the first waiting photo as the one to work on; null when none is left. Main thread. */
    fun nextPhoto(preview: Boolean = true): Bitmap? {
        while (PhotoQueue.items.isNotEmpty()) {
            val i = PhotoQueue.items.removeAt(0)
            val b = PhotoQueue.read(i.file)
            if (b == null) { i.file.delete(); continue }
            setImage(b, preview = preview)
            inputFile = i.file
            return b
        }
        return null
    }

    /** Tap-to-select points (in the preview's work-image pixels). */
    var tapPoints by mutableStateOf<List<Pair<Float, Float>>>(emptyList()); private set
    private var sam: Pair<Bitmap, Enhance.SamImage>? = null
    private var upscaled: Pair<Bitmap, Bitmap>? = null

    fun tap(x: Float, y: Float) {
        tapPoints = tapPoints + (x to y)
        refreshPreview(Settings.removeBackground(app))
    }

    fun clearTaps() {
        tapPoints = emptyList()
        refreshPreview(Settings.removeBackground(app))
    }

    @Synchronized
    private fun engine(): TripoEngine = engine ?: TripoEngine(app).also { engine = it }

    /** The built-in background-removal model (u2netp, shipped in the APK). */
    fun segmenter() = engine().segmenter()

    /**
     * Runs background removal and framing for the current image in the background, so the user
     * sees what the model will get (and any warnings) before starting. [start] reuses the result.
     */
    fun refreshPreview(removeBackground: Boolean) {
        val img = input ?: return
        val current = preview
        val points = tapPoints
        if (current != null && current.source === img && current.removeBackground == removeBackground && current.points == points) return
        previewJob?.cancel()
        previewBusy = true
        previewJob = scope.launch {
            val p = runCatching { makePreview(img, removeBackground, points) }
                .onFailure { if (it !is kotlinx.coroutines.CancellationException) CrashLog.error("preview", it) }
                .getOrNull()
            withContext(Dispatchers.Main) {
                if (input === img && p != null) preview = p
                if (input === img) previewBusy = false
            }
        }
    }

    private fun makePreview(img: Bitmap, removeBackground: Boolean, points: List<Pair<Float, Float>>): Preview {
        val t0 = System.nanoTime()
        // Optional extras, each only if installed and switched on in Settings.
        val work = when {
            !Enhance.shouldUpscale(app, img) -> img
            upscaled?.first === img -> upscaled!!.second
            else -> Enhance.upscale(app, img).also { upscaled = img to it; CrashLog.log("Upscaled ${img.width}x${img.height} -> ${it.width}x${it.height}") }
        }
        var selection: Bitmap? = null
        val cut = when {
            points.isNotEmpty() && Extras.ready(app, Extras.TAP) -> {
                val emb = sam?.takeIf { it.first === work }?.second ?: Enhance.samEncode(app, work).also { sam = work to it }
                val mask = Enhance.samMask(app, emb, points)
                selection = dimOutside(work, mask)
                Enhance.applyMask(work, mask)
            }
            removeBackground -> Enhance.removeBackground(app, work) { engine().segmenter() }
            else -> work.copy(Bitmap.Config.ARGB_8888, false)
        }
        val framed = Preprocess.frameForeground(cut)
        val check = Preprocess.check(work, cut, removeBackground || points.isNotEmpty(), sourceInfo)
        CrashLog.log("Preview in %.2fs: removeBg=${removeBackground} taps=${points.size} extras=${Extras.describe(app)} issues=${check.issues} ".format((System.nanoTime() - t0) / 1e9) +
            check.stats.entries.joinToString { "%s=%.3f".format(it.key, it.value) })
        return Preview(img, removeBackground, framed, check.issues, work, points, selection, cut)
    }

    private fun dimOutside(src: Bitmap, mask: IntArray): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
        for (i in px.indices) if (mask[i] < 128) {
            val c = px[i]
            px[i] = android.graphics.Color.rgb(android.graphics.Color.red(c) / 4, android.graphics.Color.green(c) / 4, android.graphics.Color.blue(c) / 4 + 20)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Makes the model for tests, which have no model files: null in the app. */
    internal var testModel: (suspend (Bitmap) -> Mesh)? = null

    /** Makes a model from [input], and then from every photo waiting in [PhotoQueue]. */
    fun start(choice: Backend?, quality: Quality, removeBackground: Boolean, smooth: Boolean,
              generator: Generator = Settings.generator(app)) {
        val first = input ?: return
        if (runningJob?.isActive == true) return
        cancelRequested = false
        val fresh = { n: Int, failed: Int -> JobState(backend = if (generator == Generator.TRIPOSG) Backend.NPU else choice ?: Capabilities.best(app),
            status = tr("מתחיל..."), plan = generator.stages, model = generator.label, number = n, failed = failed) }
        job = fresh(1, 0)
        navigate(Screen.Processing)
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
                            if (input != null && preview == null) refreshPreview(removeBackground)
                            if (screen == Screen.Processing) back()
                        }
                        return@launch
                    } catch (e: Throwable) {
                        // Includes OutOfMemoryError: report it instead of crashing the app.
                        CrashLog.error("reconstruction", e)
                        if (e is OutOfMemoryError) { engine?.close(); engine = null }
                        error = e; failed++
                    } finally {
                        prefs().edit().remove("active_backend").commit()
                    }
                    val next = withContext(Dispatchers.Main) {
                        // The one photo that failed stays on the create screen, to try again.
                        if (error == null || n > 1 || PhotoQueue.items.isNotEmpty()) {
                            inputFile?.delete(); inputFile = null
                            input = null; preview = null
                        }
                        if (alone) null else nextPhoto(preview = false)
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
                        if (job?.done == true && screen == Screen.Processing) showResult()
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
            prefs().edit().putString("active_backend", b.name).commit()
            job = job?.copy(backend = b)
        })

        stage(Stage.SEGMENT, 0f)
        val segStart = System.nanoTime()
        val ready = preview?.takeIf { it.source === image && (it.points.isNotEmpty() || it.removeBackground == removeBackground) }
        val frame = ready?.framed ?: makePreview(image, removeBackground, tapPoints).framed
        framed = frame
        val segSeconds = (System.nanoTime() - segStart) / 1e9
        CrashLog.log("Frame ${if (ready != null) "from preview" else "computed"} in %.2fs, warnings=${ready?.issues}".format(segSeconds))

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
    private val batch: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** The last model a job made, until it is shown: the model on screen (maybe being edited) is left alone. */
    private var fresh: Pair<Mesh, Project>? = null

    private suspend fun finish(m: Mesh, thumb: Bitmap, backend: String, quality: String, timings: Map<String, Double>, seconds: Double,
                               source: Bitmap, kind: String) {
        val p = saveProject(m, thumb, backend, quality, (System.currentTimeMillis() - job!!.startedAt) / 1000.0, timings,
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
        val ready = preview?.takeIf { it.source === image && it.cut != null && (it.points.isNotEmpty() || it.removeBackground == removeBackground) }
        val pv = ready ?: makePreview(image, removeBackground, tapPoints)
        framed = pv.framed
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
        if (isRunning) { navigate(Screen.Processing); return }
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { p.source(app) }
            withContext(Dispatchers.Main) {
                if (bmp == null) { notice = tr("התמונה המקורית של המודל הזה לא נשמרה"); return@withContext }
                if (job?.done == true) job = null
                setImage(bmp)
                origin = p.photo
                navigate(Screen.Create)
            }
        }
    }

    /** The "+" / "create" entry point: shows the running job, or a fresh create screen. */
    fun startNew() {
        if (isRunning) navigate(Screen.Processing)
        else {
            if (job?.done == true) job = null
            navigate(Screen.Create)
        }
    }

    /** Opens the finished job's model (from the processing screen, the home card or the notification). */
    fun showResult() {
        val j = job
        if (j?.done == true && j.total > 1) {
            // Several photos: all their models are the first ones in the gallery.
            job = null; fresh = null
            if (j.failed > 0) notice = tr("{0} מתוך {1} תמונות לא הפכו למודל. אפשר לנסות אותן שוב, אחת אחת.", j.failed, j.total)
            navigateRoot(Screen.Projects)
            return
        }
        fresh?.let { (m, p) -> originalMesh = m; mesh = m; project = p }
        fresh = null
        if (mesh == null) return
        // Back from a fresh model goes to the gallery, not to the create screen it came from.
        navigateRoot(Screen.Projects)
        navigate(Screen.Result)
        if (job?.done == true) job = null
        // Made to be compared: straight to the comparison; back from there is the new model.
        val first = compareAfter?.let { id -> projects.firstOrNull { it.id == id } }
        val fresh = project
        compareAfter = null
        if (first != null && fresh != null) compare(first, fresh)
    }

    /** The photo in work was already used by this project (see [Project.origin]). */
    private var origin = ""
    /** When the running job ends, its model is shown next to this project's. */
    private var compareAfter: String? = null
    /** The two projects on the compare screen, the main model first. */
    var compared by mutableStateOf<List<Project>>(emptyList())

    private fun compare(a: Project, b: Project) {
        compared = listOf(a, b).sortedBy { it.group != "sg" }
        navigate(Screen.Compare)
    }

    private fun other(p: Project) = if (p.group == "sg") Generator.TRIPOSR else Generator.TRIPOSG

    /** The newest model the other generator made from [p]'s photo. */
    fun twin(p: Project): Project? = projects.firstOrNull { it.id != p.id && it.photo == p.photo && it.group != p.group && it.group != "craft" }

    /**
     * Shows [p] next to what the other model makes of the same photo, making it first if needed.
     * Returns the model that has to be downloaded for that, or null when all is well.
     */
    fun compareWithOther(p: Project): Generator? {
        twin(p)?.let { compare(p, it); return null }
        if (isRunning) { navigate(Screen.Processing); return null }
        val g = other(p)
        if (!g.ready(app)) return g
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { p.source(app) }
            withContext(Dispatchers.Main) {
                if (bmp == null) { notice = tr("התמונה המקורית של המודל הזה לא נשמרה"); return@withContext }
                previewJob?.cancel(); previewBusy = false
                setImage(bmp, preview = false)
                origin = p.photo; compareAfter = p.id
                start(Settings.backendChoice(app), Settings.quality(app), Settings.removeBackground(app), Settings.smooth(app), g)
            }
        }
        return null
    }

    /** Leaves the comparison with [p] (already loaded as [m]) open as the current model. */
    fun chooseCompared(p: Project, m: Mesh) {
        if (project?.id != p.id) { originalMesh = m; mesh = m; project = p }
        back()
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

    private fun projectsDir() = File(app.filesDir, "projects").apply { mkdirs() }

    fun saveProject(mesh: Mesh, thumb: Bitmap, backend: String, quality: String, seconds: Double,
                    timings: Map<String, Double>, name: String = tr("מודל {0}", projects.size + 1),
                    source: Bitmap? = null, kind: String = "", params: String = "", origin: String = "", onAdding: (String) -> Unit = {}): Project {
        var t = System.currentTimeMillis()
        while (File(projectsDir(), "$t").exists()) t++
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

    private fun writeMeta(p: Project) {
        File(p.dir(app), "meta.json").writeText(JSONObject().apply {
            put("name", p.name); put("created", p.created); put("backend", p.backend)
            put("quality", p.quality); put("seconds", p.seconds)
            put("vertices", p.vertices); put("triangles", p.triangles)
            put("timings", JSONObject(p.timings)); put("kind", p.kind); put("params", p.params); put("favorite", p.favorite); put("origin", p.origin); put("album", p.album)
        }.toString())
    }

    /** Reads saved projects from disk (blocking; snapshot state lists are safe to update from any thread). */
    fun reloadProjects() {
        val list = projectsDir().listFiles()?.mapNotNull { dir ->
            runCatching {
                val j = JSONObject(File(dir, "meta.json").readText())
                val t = j.optJSONObject("timings")
                val timings = t?.keys()?.asSequence()?.associateWith { t.getDouble(it) } ?: emptyMap()
                Project(dir.name, j.getString("name"), j.getLong("created"), j.optString("backend"),
                    j.optString("quality"), j.optDouble("seconds"), j.optInt("vertices"), j.optInt("triangles"), timings,
                    j.optString("kind"), j.optString("params"), j.optBoolean("favorite"), j.optString("origin"), j.optString("album"))
            }.getOrNull()
        }?.sortedByDescending { it.created } ?: emptyList()
        synchronized(projects) { projects.clear(); projects.addAll(list) }
    }

    /** Shows a freshly made model (from [start] or [Creations]) with back leading to the gallery. */
    fun showNew(m: Mesh, p: Project) {
        originalMesh = m; mesh = m; project = p
        navigateRoot(Screen.Projects)
        navigate(Screen.Result)
    }

    private var openJob: Job? = null

    fun open(p: Project) {
        // A second tap (or another project) while one is still loading replaces it: two dense
        // models loading at once is how memory ran out.
        openJob?.cancel()
        val file = File(p.dir(app), "mesh.bin")
        CrashLog.log("Open project ${p.id} \"${p.name}\" kind=${p.kind.ifBlank { "photo" }} ${p.triangles} triangles, " +
            "file ${file.length() shr 10} KB · ${CrashLog.mem()}")
        openJob = scope.launch {
            try {
                val t0 = System.nanoTime()
                val m = MeshTools.load(file)
                ensureActive()
                withContext(Dispatchers.Main) {
                    originalMesh = m; mesh = m; project = p
                    navigate(Screen.Result)
                }
                CrashLog.log("Project loaded in %d ms (texture: %s) · %s".format((System.nanoTime() - t0) / 1_000_000,
                    if (m.texture != null) "${m.texture!!.size}px" else "none", CrashLog.memFull()))
            } catch (e: kotlinx.coroutines.CancellationException) {
                CrashLog.log("Opening ${p.id} replaced by a newer tap")
            } catch (e: Throwable) {
                CrashLog.error("open project ${p.id}", e)
                notice = tr("לא הצלחתי לפתוח את הפרויקט: {0}", e.message)
            }
        }
    }

    /** A saved project's model, read from disk (blocking). */
    fun meshOf(p: Project): Mesh = MeshTools.load(File(p.dir(app), "mesh.bin"))

    fun delete(p: Project) {
        p.dir(app).deleteRecursively()
        projects.remove(p)
        if (project?.id == p.id) { project = null; mesh = null }
        if (fresh?.second?.id == p.id) { fresh = null; if (job?.done == true) job = null }
        CreateWidget.refresh(app)
    }

    /**
     * Clears the oldest projects beyond the number kept (Settings). Liked projects, the one just
     * made and the one open never go.
     */
    private fun prune(fresh: Project) {
        val keep = Settings.keepProjects(app)
        if (keep <= 0) return
        val old = projects.filter { !it.favorite && it.album.isEmpty() && it.id != fresh.id && it.id != project?.id && it.id !in batch }.drop(keep - 1)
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
        if (project?.id == n.id) project = n
    }

    /** A second copy of [p], to change without touching the first. */
    fun duplicate(p: Project) {
        scope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val n = p.copy(id = now.toString(), name = tr("{0} (עותק)", p.name), created = now, favorite = false, origin = p.photo)
            val ok = runCatching { check(p.dir(app).copyRecursively(n.dir(app))); writeMeta(n) }
                .onFailure { CrashLog.error("duplicate ${p.id}", it); n.dir(app).deleteRecursively() }.isSuccess
            withContext(Dispatchers.Main) {
                // No clean-up here: the oldest project may be the very one that was copied.
                if (ok) projects.add(0, n) else notice = tr("השכפול נכשל. בדוק שיש מקום פנוי בטלפון.")
            }
        }
    }

    /** Saves an edited mesh over the project's stored mesh. */
    fun saveEdits(m: Mesh) {
        val p = project ?: return
        MeshTools.save(m, File(p.dir(app), "mesh.bin"))
        val n = p.copy(vertices = m.vertexCount, triangles = m.triangleCount)
        writeMeta(n)
        val i = projects.indexOfFirst { it.id == p.id }
        if (i >= 0) projects[i] = n
        project = n
        originalMesh = m
        scope.launch { drawRender(n, m) }
    }

    /** The printed size (longest side) of the open model, kept with the project. */
    fun setPrintSize(mm: Float) {
        val p = project ?: return
        mesh?.sizeMm = mm; originalMesh?.sizeMm = mm
        scope.launch(Dispatchers.IO) { runCatching { File(p.dir(app), "size_mm.txt").writeText(mm.toString()) } }
    }

    /** Bumped when a project card's picture of the model is (re)drawn. */
    var renders by mutableIntStateOf(0)

    /** Draws the card picture of [p]'s model; TripoSG models stay clay-colored, as they open. */
    fun drawRender(p: Project, m: Mesh) {
        runCatching {
            val b = MeshRender.render(m, colors = p.group != "sg")
            File(p.dir(app), "render.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            renders++
        }.onFailure { CrashLog.error("render ${p.id}", it) }
    }

    /** Projects saved before cards showed the model: draw them once, newest first, in the background. */
    private fun drawMissingRenders() {
        for (p in projects.toList()) {
            if (File(p.dir(app), "render.png").exists()) continue
            CrashLog.log("Drawing the card picture of ${p.id} (${p.triangles} triangles)")
            runCatching { drawRender(p, MeshTools.load(File(p.dir(app), "mesh.bin"))) }
        }
    }
}
