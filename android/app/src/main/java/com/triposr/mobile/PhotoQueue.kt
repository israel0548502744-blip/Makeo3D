package com.triposr.mobile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableStateListOf
import java.io.File

/**
 * Photos waiting to become models, one after the other. Each waits as a file, so an app that was
 * closed in the middle still has them. Change it on the main thread only.
 */
object PhotoQueue {
    class Item(val file: File, val thumb: Bitmap)

    const val MAX = 20

    val items = mutableStateListOf<Item>()

    private fun dir() = File(AppState.app.filesDir, "queue").apply { mkdirs() }

    /** Writes [photo] to its waiting place (blocking); [add] puts the result in line. */
    fun write(photo: Bitmap): Item {
        var t = System.currentTimeMillis()
        while (File(dir(), "$t.jpg").exists()) t++
        val f = File(dir(), "$t.jpg")
        val part = File(dir(), "$t.part")
        part.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        part.renameTo(f)
        return Item(f, small(photo))
    }

    /** What runs of the app before [started] left behind (blocking). */
    fun left(started: Long): List<Item> = dir().listFiles().orEmpty().filter { (it.nameWithoutExtension.toLongOrNull() ?: 0L) < started }.sortedBy { it.name }.mapNotNull { f ->
        read(f)?.let { Item(f, small(it)) } ?: null.also { f.delete() }
    }

    fun read(f: File): Bitmap? = if (f.extension == "jpg") BitmapFactory.decodeFile(f.path) else null

    fun remove(i: Item) { items.remove(i); i.file.delete() }

    private fun small(b: Bitmap): Bitmap {
        val side = minOf(b.width, b.height)
        val cut = Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
        return Bitmap.createScaledBitmap(cut, 144, 144, true)
    }
}
