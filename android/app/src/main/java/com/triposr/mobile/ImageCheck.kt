package com.triposr.mobile

/** A reason the 3D result may disappoint. Shown as a warning; never blocks the user. */
enum class ImageIssue(val title: String, val detail: String) {
    NO_OBJECT(tr("לא זוהה אובייקט"),
        tr("הסרת הרקע לא מצאה אובייקט ברור. נסה תמונה עם אובייקט אחד במרכז, או כבה את הסרת הרקע.")),
    BACKGROUND_FAILED(tr("הסרת הרקע כנראה נכשלה"),
        tr("רוב התמונה נשארה, או שהגבולות לא ברורים. הרקע ייכנס למודל. רקע פשוט וניגודיות טובה עוזרים.")),
    FLAT(tr("נראה כמו תמונה שטוחה"),
        tr("ציור, פוסטר, מסך או תמונה של תמונה ייצאו כמו לוח שטוח, כי זה מה שהמודל רואה.")),
    SCREENSHOT(tr("נראה כמו צילום מסך"),
        tr("צילום מסך כולל ממשק ורקע. עדיף לחתוך רק את האובייקט או להשתמש בתמונה המקורית.")),
    CUT_OFF(tr("האובייקט נחתך בשולי התמונה"),
        tr("חלקים שלא נראים בתמונה יושלמו בניחוש. עדיף שכל האובייקט ייכנס לתמונה.")),
    BLURRY(tr("התמונה מטושטשת"),
        tr("המודל רואה פרטים מרוחים. נקה את העדשה, החזק יציב וצלם שוב באור טוב.")),
    DARK(tr("התמונה חשוכה"),
        tr("בצללים אין פרטים שאפשר לבנות מהם. צלם ליד חלון או הדלק אור.")),
    SMALL(tr("האובייקט קטן מאוד בתמונה"),
        tr("מעט פיקסלים על האובייקט אומר פחות פרטים. התקרב או חתוך את התמונה.")),
}

/** How good a start the photo is. Three plain levels: the outcome can't be promised as a number. */
enum class PhotoLevel { GOOD, FAIR, POOR }

/** Facts about where the image came from, used for the screenshot check. */
data class SourceInfo(val name: String? = null, val cameraExif: Boolean = false)

/**
 * Heuristic checks on the image and the background-removal mask. Pure Kotlin on ARGB / alpha
 * arrays so it can be tested on the JVM; the Android side passes a downscaled copy (≤ 256 px)
 * plus a full-resolution centre crop for the pixel-noise test.
 */
object ImageCheck {

    class Result(val issues: List<ImageIssue>, val stats: Map<String, Float>)

    /** Issues that usually spoil the model, not only make it a little worse. */
    private val severe = setOf(ImageIssue.NO_OBJECT, ImageIssue.BACKGROUND_FAILED, ImageIssue.FLAT, ImageIssue.BLURRY, ImageIssue.SCREENSHOT)
    fun level(issues: List<ImageIssue>): PhotoLevel = when {
        issues.any { it in severe } -> PhotoLevel.POOR
        issues.isNotEmpty() -> PhotoLevel.FAIR
        else -> PhotoLevel.GOOD
    }

    /** The object close up, as grey levels (longest side at most 512), with its mask. */
    class Closeup(val w: Int, val h: Int, val gray: FloatArray, val mask: BooleanArray?, val objectPx: Int)

    /** Blur above this is a photo that lost its detail: sharp ones measure 0.16-0.36, soft ones 0.4-0.55. */
    const val BLUR_LIMIT = 0.60f
    /** The object's longest side in source pixels, below which the model gets an enlarged smudge. */
    const val MIN_OBJECT_PX = 220
    /** The bright end (90th percentile) of a photo taken without enough light. */
    const val DARK_LIMIT = 75f

    /**
     * How blurred the picture is, 0..1 (Crete et al. 2007): blur it once more and see how much
     * detail that costs. A sharp picture loses a lot, a blurred one has nothing left to lose, so
     * the measure doesn't depend on how busy the subject is. NaN when the subject is plain.
     */
    fun blur(c: Closeup): Float {
        val n = 4 // a box of 9
        var worst = 0f
        for (axis in 0..1) {
            val len = if (axis == 0) c.w else c.h; val lines = if (axis == 0) c.h else c.w
            if (len < 24) return Float.NaN
            fun at(l: Int, i: Int) = if (axis == 0) l * c.w + i else i * c.w + l
            val sum = FloatArray(len + 1); val soft = FloatArray(len)
            var all = 0.0; var lost = 0.0; var count = 0
            for (l in 0 until lines) {
                for (i in 0 until len) sum[i + 1] = sum[i] + c.gray[at(l, i)]
                for (i in 0 until len) {
                    val a = maxOf(0, i - n); val b = minOf(len, i + n + 1)
                    soft[i] = (sum[b] - sum[a]) / (b - a)
                }
                for (i in 1 until len) {
                    if (c.mask != null && !(c.mask[at(l, i)] && c.mask[at(l, i - 1)])) continue
                    val d = kotlin.math.abs(c.gray[at(l, i)] - c.gray[at(l, i - 1)])
                    all += d; count++
                    lost += maxOf(0f, d - kotlin.math.abs(soft[i] - soft[i - 1]))
                }
            }
            if (count < 1000 || all / count < 0.6) return Float.NaN
            worst = maxOf(worst, ((all - lost) / all).toFloat())
        }
        return worst
    }

    /**
     * @param alpha mask 0..255 for each pixel of the w×h image, or null when the background was not removed.
     * @param crop ARGB pixels of an unscaled crop of the original (for the "flat colours" screenshot cue).
     * @param srcW / srcH size of the original image.
     */
    fun analyze(w: Int, h: Int, alpha: IntArray?, crop: IntArray?, srcW: Int, srcH: Int, source: SourceInfo,
                closeup: Closeup? = null): Result {
        val issues = ArrayList<ImageIssue>()
        val stats = LinkedHashMap<String, Float>()

        if (alpha != null) {
            var fg = 0; var soft = 0
            var x1 = w; var y1 = h; var x2 = -1; var y2 = -1
            for (y in 0 until h) for (x in 0 until w) {
                val a = alpha[y * w + x]
                if (a in 40..215) soft++
                if (a > 127) {
                    fg++
                    if (x < x1) x1 = x; if (x > x2) x2 = x; if (y < y1) y1 = y; if (y > y2) y2 = y
                }
            }
            val area = (w * h).toFloat()
            val coverage = fg / area
            stats["coverage"] = coverage
            stats["soft"] = if (fg > 0) soft / fg.toFloat() else 0f
            when {
                coverage < 0.01f -> issues += ImageIssue.NO_OBJECT
                coverage > 0.92f || (fg > 0 && soft / fg.toFloat() > 0.25f) -> issues += ImageIssue.BACKGROUND_FAILED
            }
            if (x2 >= 0) {
                val bw = x2 - x1 + 1; val bh = y2 - y1 + 1
                val fill = fg / (bw * bh).toFloat()
                val boxShare = bw * bh / area
                stats["rect_fill"] = fill
                stats["box_share"] = boxShare
                // A cut-out that is a solid axis-aligned rectangle: a picture, poster, screen or book cover.
                if (fill > 0.93f && boxShare > 0.12f && ImageIssue.BACKGROUND_FAILED !in issues) issues += ImageIssue.FLAT
                // Foreground pressed against two or more image edges.
                var sides = 0
                fun edge(count: Int, len: Int) { if (count > len / 10) sides++ }
                edge((0 until w).count { alpha[it] > 127 }, w)
                edge((0 until w).count { alpha[(h - 1) * w + it] > 127 }, w)
                edge((0 until h).count { alpha[it * w] > 127 }, h)
                edge((0 until h).count { alpha[it * w + w - 1] > 127 }, h)
                stats["edges"] = sides.toFloat()
                if (sides >= 2 && ImageIssue.BACKGROUND_FAILED !in issues && ImageIssue.FLAT !in issues) issues += ImageIssue.CUT_OFF
            }
        }

        if (closeup != null && ImageIssue.NO_OBJECT !in issues && ImageIssue.BACKGROUND_FAILED !in issues) {
            stats["object_px"] = closeup.objectPx.toFloat()
            if (closeup.objectPx < MIN_OBJECT_PX) issues += ImageIssue.SMALL
            else {
                val b = blur(closeup)
                stats["blur"] = b
                if (b > BLUR_LIMIT) issues += ImageIssue.BLURRY
            }
        }
        if (crop != null && crop.isNotEmpty()) {
            val hist = IntArray(256)
            for (p in crop) hist[((p shr 16 and 255) * 299 + (p shr 8 and 255) * 587 + (p and 255) * 114) / 1000]++
            var left = crop.size / 10; var bright = 255
            while (bright > 0 && left - hist[bright] > 0) { left -= hist[bright]; bright-- }
            stats["bright"] = bright.toFloat()
            if (bright < DARK_LIMIT) issues += ImageIssue.DARK
        }

        // Screenshots: the file name says so, or a phone-shaped image without camera EXIF made of
        // flat UI colours (photos have sensor noise, so neighbouring pixels are rarely identical).
        val flat = crop?.let { flatRatio(it) } ?: 0f
        stats["flat"] = flat
        val aspect = maxOf(srcW, srcH) / minOf(srcW, srcH).coerceAtLeast(1).toFloat()
        val named = source.name?.contains("screenshot", ignoreCase = true) == true ||
            source.name?.contains("צילום מסך") == true
        if (named || (!source.cameraExif && aspect >= 1.9f && flat > 0.45f)) issues += ImageIssue.SCREENSHOT

        return Result(issues, stats)
    }

    /** Share of horizontally adjacent pixel pairs with exactly the same RGB. */
    fun flatRatio(px: IntArray): Float {
        if (px.size < 2) return 0f
        var same = 0
        for (i in 1 until px.size) if ((px[i] xor px[i - 1]) and 0xFFFFFF == 0) same++
        return same / (px.size - 1).toFloat()
    }
}
