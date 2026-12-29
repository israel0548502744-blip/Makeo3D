package com.triposr.mobile

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * All projects in one file the user keeps wherever they like (Drive, a computer), and back from
 * it on another phone. The models themselves are not in it: they are downloaded again.
 */
object Backup {
    /** What is happening now, for the settings row; null when idle. */
    var status by mutableStateOf<String?>(null); private set
    /** How the last one ended. */
    var result by mutableStateOf<String?>(null); private set

    /** The only files a project has. Anything else in a backup is ignored, whatever its name. */
    private val FILES = setOf("meta.json", "mesh.bin", "texture.bin", "plan.bin", "size_mm.txt", "source.jpg", "thumb.png", "render.png")
    private const val MAX_FILE = 600L shl 20
    private val ID = Regex("[A-Za-z0-9_-]{1,40}")

    fun fileName() = "Sculpzy-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) + ".zip"

    /** Writes every project under [root]; returns how many. */
    fun write(root: File, out: OutputStream, progress: (Int, Int) -> Unit = { _, _ -> }): Int {
        val dirs = root.listFiles { d -> d.isDirectory && File(d, "meta.json").exists() && File(d, "mesh.bin").exists() }?.sortedBy { it.name } ?: emptyList()
        ZipOutputStream(out.buffered(1 shl 16)).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            dirs.forEachIndexed { i, d ->
                progress(i, dirs.size)
                for (f in d.listFiles().orEmpty()) if (f.name in FILES) {
                    zip.putNextEntry(ZipEntry("projects/${d.name}/${f.name}"))
                    f.inputStream().use { it.copyTo(zip, 1 shl 16) }
                    zip.closeEntry()
                }
            }
        }
        return dirs.size
    }

    class Restored(val added: Int, val already: Int)

    /**
     * Reads a backup into [root]. Projects already here are left as they are. Each one is built
     * aside in [work] and moved in only when whole, so a broken file never leaves half a project.
     */
    fun read(input: InputStream, root: File, work: File, progress: (Int) -> Unit = {}): Restored {
        work.deleteRecursively(); work.mkdirs()
        val have = root.list()?.toSet() ?: emptySet()
        val already = HashSet<String>(); val seen = LinkedHashSet<String>()
        try {
            ZipInputStream(input.buffered(1 shl 16)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val parts = e.name.split('/')
                    if (e.isDirectory || parts.size != 3 || parts[0] != "projects" || !ID.matches(parts[1]) || parts[2] !in FILES) continue
                    if (parts[1] in have) { already += parts[1]; continue }
                    if (seen.add(parts[1])) progress(seen.size)
                    val f = File(File(work, parts[1]).apply { mkdirs() }, parts[2])
                    f.outputStream().use { o ->
                        val buf = ByteArray(1 shl 16); var total = 0L
                        while (true) {
                            val n = zip.read(buf); if (n < 0) break
                            total += n
                            if (total > MAX_FILE) throw IllegalStateException("${e.name} is too large")
                            o.write(buf, 0, n)
                        }
                    }
                }
            }
            var added = 0
            root.mkdirs()
            for (id in seen) {
                val d = File(work, id)
                val whole = runCatching { JSONObject(File(d, "meta.json").readText()).getString("name"); File(d, "mesh.bin").length() > 12 }.getOrDefault(false)
                if (whole && d.renameTo(File(root, id))) added++
            }
            return Restored(added, already.size)
        } finally { work.deleteRecursively() }
    }

    fun save(ctx: Context, uri: Uri) = run(tr("הגיבוי נכשל: {0}")) {
        val n = ctx.contentResolver.openOutputStream(uri, "w")!!.use { o ->
            write(File(ctx.filesDir, "projects"), o) { i, all -> status = tr("מגבה {0} מתוך {1}…", i + 1, all) }
        }
        CrashLog.log("Backup: $n projects")
        tr("גובו {0} פרויקטים", n)
    }

    fun restore(ctx: Context, uri: Uri) = run(tr("השחזור נכשל: {0}")) {
        val r = ctx.contentResolver.openInputStream(uri)!!.use { i ->
            read(i, File(ctx.filesDir, "projects"), File(ctx.cacheDir, "restore")) { n -> status = tr("משחזר פרויקט {0}…", n) }
        }
        AppState.reloadProjects()
        // The automatic clean-up would delete what was just brought back.
        val keep = Settings.keepProjects(ctx)
        val lifted = r.added > 0 && keep in 1 until AppState.projects.size + 1
        if (lifted) Settings.setKeepProjects(ctx, 0)
        CrashLog.log("Restore: ${r.added} added, ${r.already} already here")
        when {
            r.added == 0 && r.already == 0 -> tr("לא נמצאו פרויקטים בקובץ הזה")
            r.added == 0 -> tr("כל הפרויקטים שבקובץ כבר נמצאים כאן")
            else -> tr("שוחזרו {0} פרויקטים", r.added) + if (lifted) ". " + tr("המחיקה האוטומטית כובתה כדי שלא יימחקו") else ""
        }
    }

    private fun run(failed: String, work: () -> String) {
        if (status != null) return
        status = tr("מתחיל..."); result = null
        AppState.scope.launch(Dispatchers.IO) {
            result = try { work() } catch (e: Throwable) {
                CrashLog.error("backup", e)
                failed.replace("{0}", e.message ?: e.javaClass.simpleName)
            }
            status = null
        }
    }
}
