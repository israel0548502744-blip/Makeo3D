package com.triposr.mobile

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * How projects are kept on disk. Nothing is ever written over the only copy: a phone that dies or
 * an app that is closed in the middle of a save leaves either the old project or the new one,
 * whole. A model is several files that belong together, so they are written aside in one folder,
 * that folder is renamed once complete, and only then its files take their places; a move that
 * was cut short is finished the next time the project is touched ([settle]).
 */
object ProjectFiles {
    /** Still being written: worth nothing if found later. */
    private const val SAVING = "saving"
    /** Complete, waiting to be moved into place. */
    private const val SAVED = "saved"
    /** In [SAVED]: the project no longer has a file of this name. */
    private const val GONE = ".gone"
    /** What belongs to a model besides mesh.bin, when it has it. */
    private val PARTS = listOf("texture.bin", "plan.bin", "size_mm.txt")

    private val models = Any()
    private val single = Any()

    /** Replaces [file] by what [write] writes, all at once. */
    fun replace(file: File, write: (OutputStream) -> Unit) = synchronized(single) {
        val part = File(file.parentFile, file.name + ".part")
        try {
            FileOutputStream(part).use { o -> write(o); o.flush(); o.fd.sync() }
            move(part, file)
        } catch (e: Throwable) { part.delete(); throw e }
    }

    fun replace(file: File, text: String) = replace(file) { it.write(text.toByteArray()) }

    /** Replaces the model in [dir] by the files [write] puts in the folder it is given. */
    fun saveModel(dir: File, write: (File) -> Unit) = synchronized(models) {
        settle(dir)
        val aside = File(dir, SAVING)
        try {
            check(aside.mkdirs()) { "can't write to ${dir.name}" }
            write(aside)
            for (name in PARTS) if (!File(aside, name).exists()) File(aside, name + GONE).createNewFile()
            for (f in aside.listFiles().orEmpty()) RandomAccessFile(f, "rw").use { it.fd.sync() }
            move(aside, File(dir, SAVED))
        } catch (e: Throwable) { aside.deleteRecursively(); throw e }
        settle(dir)
    }

    /** Reads the model in [dir] while no save is moving its files. */
    fun <T> readModel(dir: File, read: () -> T): T = synchronized(models) { settle(dir); read() }

    /** Finishes a save that was cut short, or forgets one that never got complete. */
    fun settle(dir: File) = synchronized(models) {
        File(dir, SAVING).let { if (it.exists()) it.deleteRecursively() }
        val done = File(dir, SAVED)
        if (!done.exists()) return@synchronized
        for (f in done.listFiles().orEmpty()) {
            if (f.name.endsWith(GONE)) { File(dir, f.name.removeSuffix(GONE)).delete(); f.delete() }
            else move(f, File(dir, f.name))
        }
        done.delete()
    }

    private fun move(from: File, to: File) { Files.move(from.toPath(), to.toPath(), ATOMIC_MOVE, REPLACE_EXISTING) }

    fun writeMeta(dir: File, p: Project) = replace(File(dir, "meta.json"), JSONObject().apply {
        put("name", p.name); put("created", p.created); put("backend", p.backend)
        put("quality", p.quality); put("seconds", p.seconds)
        put("vertices", p.vertices); put("triangles", p.triangles)
        put("timings", JSONObject(p.timings)); put("kind", p.kind); put("params", p.params); put("favorite", p.favorite); put("origin", p.origin); put("album", p.album)
    }.toString())

    fun readMeta(dir: File): Project? = runCatching {
        val j = JSONObject(File(dir, "meta.json").readText())
        val t = j.optJSONObject("timings")
        val timings = t?.keys()?.asSequence()?.associateWith { t.getDouble(it) } ?: emptyMap()
        Project(dir.name, j.getString("name"), j.getLong("created"), j.optString("backend"),
            j.optString("quality"), j.optDouble("seconds"), j.optInt("vertices"), j.optInt("triangles"), timings,
            j.optString("kind"), j.optString("params"), j.optBoolean("favorite"), j.optString("origin"), j.optString("album"))
    }.getOrNull()

    /** Every project under [root], newest first. */
    fun list(root: File): List<Project> = root.listFiles().orEmpty().filter { it.isDirectory }.mapNotNull { readMeta(it) }.sortedByDescending { it.created }

    /**
     * Once when the app starts: finishes saves that were cut short, and gives a model whose
     * details were lost new ones, so it shows up in the gallery again. Returns how many came back.
     */
    fun recover(root: File, before: Long): Int {
        var back = 0
        for (dir in root.listFiles().orEmpty()) {
            val made = dir.name.toLongOrNull() ?: continue
            if (!dir.isDirectory || made >= before) continue
            runCatching {
                settle(dir)
                if (readMeta(dir) != null || !File(dir, "mesh.bin").exists()) return@runCatching
                val m = MeshTools.load(File(dir, "mesh.bin"))
                val photo = File(dir, "source.jpg").exists()
                writeMeta(dir, Project(dir.name, tr("דגם ששוחזר"), made, "—", "", 0.0, m.vertexCount, m.triangleCount, kind = if (photo) Generator.TRIPOSG.name else "SCULPT"))
                CrashLog.log("Project ${dir.name} had lost its details: brought back")
                back++
            }.onFailure { CrashLog.error("recover ${dir.name}", it) }
        }
        return back
    }
}
