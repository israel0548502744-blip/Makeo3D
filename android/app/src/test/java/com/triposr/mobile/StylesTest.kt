package com.triposr.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StylesTest {
    private val out = File("build/qa").apply { mkdirs() }
    private fun colored(m: Mesh) = Mesh(m.positions, m.normals, FloatArray(m.positions.size) { i ->
        val y = m.positions[i - i % 3 + 1]; val rgb = if (y > 0.4f) floatArrayOf(0.95f, 0.78f, 0.62f) else if (y > -0.2f) floatArrayOf(0.85f, 0.2f, 0.2f) else floatArrayOf(0.2f, 0.3f, 0.7f); rgb[i % 3] }, m.indices)

    private fun check(m: Mesh, style: Styles.Style, d: Float) {
        val whole = Printability.prepare(m).report
        val t0 = System.nanoTime()
        val s = Styles.apply(m, style, d)
        val sec = (System.nanoTime() - t0) / 1e9
        val p = Printability.prepare(s, s.sizeMm!!).report
        println("style $style $d %.2fs: ${s.triangleCount} triangles, size %.1f, volume %.1f of %.1f, tight=${p.watertight} open=${p.openEdgesAfter} nm=${p.nonManifoldAfter} dropped=${p.floatersRemoved}"
            .format(sec, s.sizeMm, p.volumeCm3, whole.volumeCm3))
        File(out, "style_${style}_${(d * 100).toInt()}.png").outputStream().use { MeshRender.render(s, 700).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("watertight", p.watertight); assertEquals(0, p.floatersRemoved)
        assertEquals(whole.volumeCm3, p.volumeCm3, whole.volumeCm3 * if (style == Styles.Style.FACETS) 0.12 else 0.3)
        assertTrue("size ${s.sizeMm}", abs(s.sizeMm!! - 100f) < 100f * 0.16f)
        assertTrue("$sec s", sec < 12)
    }
    private val figure by lazy { colored(TestShapes.figure(160)) }

    @Test fun pixels() { for (d in listOf(0f, 0.4f, 1f)) check(figure, Styles.Style.PIXELS, d) }
    @Test fun bricks() { for (d in listOf(0f, 0.4f, 1f)) check(figure, Styles.Style.BRICKS, d) }
    @Test fun facets() { for (d in listOf(0f, 0.4f, 1f)) check(figure, Styles.Style.FACETS, d) }
}
