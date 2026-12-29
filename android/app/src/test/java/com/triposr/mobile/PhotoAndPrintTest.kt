package com.triposr.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/** The photo check, the printed size and the material estimate. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class PhotoAndPrintTest {
    private val n = 400

    /** A busy picture: overlapping blocks and waves, like a detailed subject. */
    private fun picture(): FloatArray {
        val r = Random(7)
        val g = FloatArray(n * n) { 120f + 30f * sin(it % n / 9f) }
        repeat(160) {
            val x = r.nextInt(n - 40); val y = r.nextInt(n - 40); val w = 6 + r.nextInt(34); val h = 6 + r.nextInt(34); val c = r.nextInt(30, 230).toFloat()
            for (j in y until y + h) for (i in x until x + w) g[j * n + i] = c
        }
        return g
    }

    /** Three box blurs, close to a Gaussian. */
    private fun soften(src: FloatArray, r: Int): FloatArray {
        var g = src
        repeat(3) { for (axis in 0..1) {
            val o = FloatArray(g.size)
            for (y in 0 until n) for (x in 0 until n) {
                var s = 0f; var c = 0
                for (d in -r..r) { val i = if (axis == 0) x + d else x; val j = if (axis == 0) y else y + d
                    if (i in 0 until n && j in 0 until n) { s += g[j * n + i]; c++ } }
                o[y * n + x] = s / c
            }
            g = o
        } }
        return g
    }

    private fun check(gray: FloatArray, objectPx: Int = 900): ImageCheck.Result {
        val crop = IntArray(gray.size) { val v = gray[it].toInt().coerceIn(0, 255); (255 shl 24) or (v shl 16) or (v shl 8) or v }
        val alpha = IntArray(64 * 64) { if (it % 64 in 16..48 && it / 64 in 16..48 && (it % 64 + it / 64) % 9 != 0) 255 else 0 }
        return ImageCheck.analyze(64, 64, alpha, crop, 1000, 1000, SourceInfo(cameraExif = true), ImageCheck.Closeup(n, n, gray, null, objectPx))
    }

    @Test fun sharpBlurredDarkAndSmall() {
        val sharp = check(picture())
        println("sharp ${sharp.stats} ${sharp.issues}")
        assertEquals(emptyList<ImageIssue>(), sharp.issues)
        assertEquals(PhotoLevel.GOOD, ImageCheck.level(sharp.issues))
        val blurred = check(soften(picture(), 4))
        println("blurred ${blurred.stats} ${blurred.issues}")
        assertEquals(listOf(ImageIssue.BLURRY), blurred.issues)
        assertEquals(PhotoLevel.POOR, ImageCheck.level(blurred.issues))
        assertTrue(ImageIssue.DARK in check(FloatArray(n * n).also { d -> picture().forEachIndexed { i, v -> d[i] = v / 5 } }).issues)
        assertTrue(ImageIssue.SMALL in check(picture(), objectPx = 90).issues)
        // A plain subject has no detail to judge: no false alarm.
        assertFalse(ImageIssue.BLURRY in check(FloatArray(n * n) { 150f }).issues)
    }

    /** A box in model space, finely divided so simplify and smooth have work to do. */
    private fun shape() = Sculpt.shape(Sculpt.Shape.entries.first(), 40f, 4).first

    @Test fun realSizeSurvivesEditing() {
        val m = shape()
        assertEquals(40f, MeshTools.smooth(m, 3).sizeMm)
        assertEquals(40f, MeshTools.simplify(m, 0.5f).sizeMm)
        assertEquals(40f, Printability.prepared(MeshTools.smooth(m, 2)).report.sizeMm.max(), 0.5f)
    }

    @Test fun changingTheSizeIsPickedUp() {
        val m = shape()
        val a = Printability.prepared(m).report
        m.sizeMm = 80f
        val b = Printability.prepared(m).report
        assertEquals(80f, b.sizeMm.max(), 0.5f)
        assertEquals(8.0, b.volumeCm3 / a.volumeCm3, 0.05)
        assertEquals(4.0, b.areaCm2 / a.areaCm2, 0.05)
    }

    @Test fun estimate() {
        // A solid 40 mm cube: 64 cm3, 96 cm2.
        val e = PrintCost.of(64.0, 96.0, 40f)
        println("cube 40 mm: %.1f g, %d min".format(e.grams, e.minutes))
        assertTrue(e.grams in 15.0..30.0 && e.minutes in 45..110)
        // A thin part weighs what it weighs: no infill saving, never more than solid.
        val thin = PrintCost.of(2.0, 40.0, 2f)
        assertTrue(abs(thin.grams - 2.48) < 0.01)
        assertEquals("2.5", PrintCost.time(150).substringBefore(' '))
    }
}
