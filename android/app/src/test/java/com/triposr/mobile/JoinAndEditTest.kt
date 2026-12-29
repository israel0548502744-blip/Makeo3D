package com.triposr.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Models made of several solids or of flat faces must survive joining, editing, repair and export. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class JoinAndEditTest {
    private val out = File("build/qa").apply { mkdirs() }
    private val figure by lazy { TestShapes.figure(120) }
    private fun parts(m: Mesh) = MeshCheck.inspect(m).parts
    private fun save(name: String, m: Mesh) = File(out, "$name.png").outputStream().use { MeshRender.render(m, 700).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    private fun fixed(m: Mesh) = MeshEditor(m).let { e -> val r = e.autoFix(); e.result() to r }

    @Test fun smallHatStaysOnADenseFigure() {
        // Twelve triangles against tens of thousands: by count alone it looks like debris.
        val hat = Sculpt.shape(Sculpt.Shape.CUBE, 10f, 0).first
        val j = Joiner(figure, hat)
        for (spot in Joiner.Spot.entries) {
            val m = j.done(j.at(spot, 0.15f))
            save("join_$spot", m)
            println("join $spot: ${MeshCheck.inspect(m)}")
            assertEquals("$spot", 2, parts(m))
            if (spot != Joiner.Spot.TOP) continue
            val p = Printability.prepare(m, m.sizeMm!!).report
            assertTrue(p.watertight); assertEquals("export keeps the hat", 0, p.floatersRemoved)
            assertEquals("repair keeps the hat", 2, parts(fixed(m).first))
            assertTrue("size grew ${m.sizeMm}", m.sizeMm!! > 100f && m.sizeMm!! < 120f)
        }
        val far = j.done(Joiner.Place(0.05f, 1.2f, 0.8f, 0f, 0f))   // in the air: debris, as before
        assertEquals(1, Printability.prepare(far).report.floatersRemoved); assertEquals(1, parts(fixed(far).first))
    }

    @Test fun placesAndTurns() {
        val j = Joiner(figure, figure)
        val m = j.together(Joiner.Place(1f, 2f, 0f, 0f, 90f))
        assertEquals(figure.vertexCount * 2, m.vertexCount)
        val i = figure.vertexCount * 3
        for (v in intArrayOf(0, 100, 2000)) {
            // Turned a quarter: the length of a normal stays, and up stays up.
            assertEquals(figure.normals[v * 3 + 1], m.normals[i + v * 3 + 1], 1e-5f)
            assertEquals(figure.normals[v * 3], -m.normals[i + v * 3 + 2], 1e-5f)
        }
        assertTrue(MeshCheck.inspect(m).ok)
    }

    @Test fun repairKeepsBaseAndParts() {
        assertEquals(2, parts(fixed(PrintTools.onBase(figure, "נועה")).first))
        val cut = PrintTools.inParts(figure, 3, PrintTools.Axis.HEIGHT).mesh
        val n = parts(cut)
        assertEquals(n, parts(fixed(cut).first))
    }

    @Test fun flatFacesCanBeEdited() {
        for (style in Styles.Style.entries) {
            val s = Styles.apply(figure, style, 0.2f)
            val (m, r) = fixed(s)
            println("fix $style: $r, ${s.triangleCount} -> ${m.triangleCount}")
            assertEquals("nothing loose in $style", 0, r.first); assertEquals("no holes in $style", 0, r.second)
            val e = MeshEditor(s); val top = (0 until e.src.vertexCount).sortedByDescending { e.src.positions[it * 3 + 1] }.take(6).toIntArray()
            e.push(MeshEditor.Pick(top, FloatArray(top.size) { 1f }, 0.1f), 0.5f)
            val b = Printability.prepare(e.result()).report
            assertTrue("$style after a push: open ${b.openEdgesAfter}", b.watertight)
            // Smoothing must not tear it either; painting keeps the flat colors.
            assertTrue(Printability.prepare(MeshTools.smooth(s, 2)).report.watertight)
            val p = MeshEditor(s, join = false); assertSame(s, p.src); p.paintAll(floatArrayOf(0f, 1f, 0f))
            assertEquals(s.vertexCount, p.result().vertexCount)
        }
        assertSame("a joined surface is left as it is", figure, MeshTools.joined(figure))
    }
}
