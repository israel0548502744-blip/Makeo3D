package com.triposr.mobile

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The photo on the create screen: choosing it, the ones behind it in line, and what the model will see of it. */
object PhotoInput {
    var input by mutableStateOf<Bitmap?>(null)
    var framed by mutableStateOf<Bitmap?>(null)
    var preview by mutableStateOf<Preview?>(null)
    var previewBusy by mutableStateOf(false)
    private var sourceInfo = SourceInfo()
    private var previewJob: Job? = null
    private val app get() = AppState.app
    private val scope get() = AppState.scope

    fun setImage(bmp: Bitmap, info: SourceInfo = SourceInfo(), preview: Boolean = true) {
        inputFile?.delete(); inputFile = null
        input = bmp
        Maker.newPhoto()
        framed = null
        this.preview = null
        sourceInfo = info
        tapPoints = emptyList()
        previewJob?.cancel(); previewBusy = false
        if (preview) refreshPreview(Settings.removeBackground(app))
    }

    /** The waiting file of the photo in [input], when it came from the queue; gone once its model is made. */
    private var inputFile: File? = null

    /** The model was made (or this photo failed among others): the create screen is free for the next one. */
    internal fun done() {
        inputFile?.delete(); inputFile = null
        input = null; preview = null
    }

    /** The prepared picture for [image]: the one on screen when it still fits ([fits]), or a new one. */
    internal fun prepared(image: Bitmap, removeBackground: Boolean, fits: (Preview) -> Boolean = { true }): Pair<Preview, Boolean> {
        val ready = preview?.takeIf { it.source === image && fits(it) && (it.points.isNotEmpty() || it.removeBackground == removeBackground) }
        return (ready ?: makePreview(image, removeBackground, tapPoints)) to (ready != null)
    }

    /** The photo is about to be used as it is: no preview is needed any more. */
    internal fun stopPreview() { previewJob?.cancel(); previewBusy = false }

    /** A photo from outside: the one to work on, or the next in line while a model is being made. */
    fun offer(bmp: Bitmap, info: SourceInfo = SourceInfo()) {
        if (!Maker.isRunning) { setImage(bmp, info); return }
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
                withContext(Dispatchers.Main) { PhotoQueue.items.add(i); if (!Maker.isRunning && input == null) nextPhoto() }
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

    /**
     * Runs background removal and framing for the current image in the background, so the user
     * sees what the model will get (and any warnings) before starting. [Maker.start] reuses the result.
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
            removeBackground -> Enhance.removeBackground(app, work) { Maker.segmenter() }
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
}
