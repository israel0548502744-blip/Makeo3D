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
import java.io.File

/**
 * App-wide state: which screen is open and which model is on it. The photo to work on is in
 * [PhotoInput], making models in [Maker], the saved projects in [Gallery]. It lives in the Application (not the Activity) so a running reconstruction
 * keeps going when the user leaves the app; ProcessingService keeps the process alive meanwhile.
 */
object AppState {
    lateinit var app: Context; private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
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

    var project by mutableStateOf<Project?>(null)
    var mesh by mutableStateOf<Mesh?>(null)
    var originalMesh: Mesh? = null
    var update by mutableStateOf<Updater.Update?>(null)
    /** Shown once on the home screen, e.g. "NPU crashed, switched to GPU". */
    var notice by mutableStateOf<String?>(null)
    /** The next model shown opens straight in touch editing (a shape made to be sculpted). */
    var editOnOpen = false

    internal fun prefs() = app.getSharedPreferences("state", Context.MODE_PRIVATE)

    fun init(context: Context) {
        app = context.applicationContext
        // Whatever screens watch has to exist before the first of them is drawn: born later, in a
        // background thread, it is unknown to a drawing already under way, which then crashes.
        Gallery.projects; PhotoInput.input; Maker.job; PhotoQueue.items; Health.tick; Creations.busy; Backup.status; Thermal.last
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
        val started = System.currentTimeMillis()
        scope.launch {
            ProjectFiles.recover(Gallery.dir(), started)
            Gallery.reload(); Gallery.drawMissingRenders()
        }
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

    /** Shows a freshly made model (from [Maker] or [Creations]) with back leading to the gallery. */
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
}
