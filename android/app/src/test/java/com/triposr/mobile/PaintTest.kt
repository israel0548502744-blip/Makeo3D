package com.triposr.mobile

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/** Painting with a finger: on the corners' colors, and into the sharp texture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaintTest {
    private val red = floatArrayOf(1f, 0f, 0f)

    /** A gray ball with a texture of 0x808080. */
    private fun ball(textured: Boolean, levels: Int = 5): Mesh {
        val b = Sculpt.shape(Sculpt.Shape.BALL, 50f, levels).first
        val m = Mesh(b.positions, b.normals, FloatArray(b.positions.size) { 0.5f }, b.indices)
        if (!textured) return m
        val a = TextureAtlas.build(m, 1024)!!
        return Mesh(m.positions, m.normals, m.colors, a.indices).also { it.uvs = a.uvs; it.texture = Texture(1024, IntArray(1024 * 1024) { 0xFF808080.toInt() }) }
    }
    private fun pick(m: Mesh, r: Float = 0.35f): MeshEditor.Pick {
        val top = (0 until m.vertexCount).maxOf { m.positions[it * 3 + 1] }
        val vs = (0 until m.vertexCount).filter { m.positions[it * 3 + 1] > top * (1 - r) }
        return MeshEditor.Pick(vs.toIntArray(), FloatArray(vs.size) { 1f }, 0.1f)
    }
    private fun color(m: Mesh, t: Int, wa: Float = 1 / 3f, wb: Float = 1 / 3f): Int {
        val u = m.uvs!!; val s = m.texture!!.size; val wc = 1 - wa - wb
        val x = ((u[t * 6] * wa + u[t * 6 + 2] * wb + u[t * 6 + 4] * wc) * s).toInt(); val y = ((u[t * 6 + 1] * wa + u[t * 6 + 3] * wb + u[t * 6 + 5] * wc) * s).toInt()
        return m.texture!!.pixels[y * s + x] and 0xFFFFFF
    }

    @Test fun strokesUndoAndCover() {
        val m = ball(false); val e = MeshEditor(m); val p = pick(m); val v = p.verts[0]
        repeat(5) { e.paint(p, red, 0.5f) }   // one stroke: rubbing doesn't add up
        e.endStroke()
        assertEquals(0.75f, e.colors[v * 3], 1e-3f); assertEquals(0.25f, e.colors[v * 3 + 1], 1e-3f)
        e.paint(p, red, 0.5f); e.endStroke()  // a second one does
        assertEquals(0.125f, e.colors[v * 3 + 1], 1e-3f)
        e.undo(); assertEquals(0.25f, e.colors[v * 3 + 1], 1e-3f)
        e.undo(); assertArrayEquals(m.colors, e.result().colors, 1e-6f)
        e.redo(); e.redo(); assertEquals(0.125f, e.colors[v * 3 + 1], 1e-3f)
        assertArrayEquals(floatArrayOf(0.9375f, 0.125f, 0.125f).let { floatArrayOf(e.colors[v * 3], e.colors[v * 3 + 1], e.colors[v * 3 + 2]) }, e.colorAt(MeshEditor.Pick(intArrayOf(v), floatArrayOf(1f), 0f)), 1e-6f)
        assertNull(e.colorAt(MeshEditor.Pick(IntArray(0), FloatArray(0), 0f)))
    }

    @Test fun textureTakesThePaint() {
        val m = ball(true); val e = MeshEditor(m); val p = pick(m)
        e.paint(p, red); val r = e.result()
        val on = p.verts.toHashSet(); var full = 0; var none = 0
        for (t in 0 until m.triangleCount) {
            val n = (0..2).count { m.indices[t * 3 + it] in on }
            for ((a, b) in listOf(1 / 3f to 1 / 3f, 0.9f to 0.05f, 0.05f to 0.9f, 0.05f to 0.05f, 0.02f to 0.49f)) {
                val c = color(r, t, a, b)
                if (n == 3) { assertEquals("painted $t", 0xFF0000, c); full++ }
                if (n == 0) { assertEquals("clean $t", 0x808080, c); none++ }
            }
        }
        assertTrue(full > 500 && none > 500)
        assertEquals(1024, r.texture!!.size); assertEquals("source untouched", 0x808080, m.texture!!.pixels[5] and 0xFFFFFF)
        // Nothing painted: the very same texture, not a copy.
        assertSame(m.texture, MeshEditor(m).result().texture)
        // Undone paint leaves the texture as it was.
        val e2 = MeshEditor(m); e2.paint(p, red); e2.endStroke(); e2.undo()
        assertArrayEquals(m.texture!!.pixels, e2.result().texture!!.pixels)
    }

    @Test fun paintOverAnErasedPart() {
        val m = ball(true); val e = MeshEditor(m)
        e.erase(pick(m, 0.2f).verts); e.endStroke()
        e.paintAll(red)
        val r = e.result()
        for (t in 0 until r.triangleCount) assertEquals("triangle $t of ${r.triangleCount}", 0xFF0000, color(r, t))
        assertTrue(r.texture!!.size > 1024)
        for (u in r.uvs!!) assertTrue(u in 0f..1f)
        // And again on the result, with another color.
        val e2 = MeshEditor(r); e2.paintAll(floatArrayOf(0f, 0f, 1f)); val r2 = e2.result()
        for (t in 0 until r2.triangleCount) assertEquals(0x0000FF, color(r2, t))
        assertTrue(MeshCheck.inspect(r2).ok)
    }

    @Test fun denseModel() {
        val m = ball(false, 7)
        val big = TextureAtlas.build(m, 4096)!!
        val d = Mesh(m.positions, m.normals, m.colors, big.indices).also { it.uvs = big.uvs; it.texture = Texture(4096, IntArray(4096 * 4096) { 0xFF808080.toInt() }) }
        val e = MeshEditor(d); val t0 = System.nanoTime()
        e.paintAll(red); val t1 = System.nanoTime(); val r = e.result()
        println("dense ${d.triangleCount}: paint %.2fs, texture %.2fs".format((t1 - t0) / 1e9, (System.nanoTime() - t1) / 1e9))
        var bad = 0; for (t in 0 until r.triangleCount) if (color(r, t) != 0xFF0000) bad++
        assertEquals(0, bad); assertTrue(abs(r.colors[0] - 1f) < 1e-3f)
    }
}
