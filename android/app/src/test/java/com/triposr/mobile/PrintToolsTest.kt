package com.triposr.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Standing a model on a plate with a name, and cutting it into parts with pins. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PrintToolsTest {
    @Test fun realSizeFromACoin() {
        fun p(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)
        // A shekel 90 px wide, and an object 600 px long on a slant (360, 480).
        assertEquals(120f, com.triposr.mobile.ui.realSize(18f, p(10f, 10f), p(100f, 10f), p(0f, 0f), p(360f, 480f))!!, 0.01f)
        assertEquals("marks on one spot say nothing", null, com.triposr.mobile.ui.realSize(18f, p(5f, 5f), p(5f, 5f), p(0f, 0f), p(300f, 400f)))
    }

    @Test fun framingKeepsTheWholeModel() {
        val cube = Sculpt.shape(Sculpt.Shape.entries.first(), 60f, 6).first
        val tall = TestShapes.figure(60)
        for (aspect in listOf(720f / 1280, 1f, 1.8f)) for ((name, m) in listOf("cube" to cube, "figure" to tall)) {
            val d = Framing.distance(m, aspect, 12f)
            // Through the viewer's own camera, at every angle of the turn.
            val proj = FloatArray(16); val view = FloatArray(16); val model = FloatArray(16); val mvp = FloatArray(16)
            android.opengl.Matrix.perspectiveM(proj, 0, Framing.FOV, aspect, 0.05f, 50f)
            android.opengl.Matrix.setLookAtM(view, 0, 0f, 0.1f, d, 0f, 0f, 0f, 0f, 1f, 0f)
            var edge = 0f
            for (yaw in 0 until 360 step 7) {
                android.opengl.Matrix.setIdentityM(model, 0)
                android.opengl.Matrix.rotateM(model, 0, 12f, 1f, 0f, 0f); android.opengl.Matrix.rotateM(model, 0, yaw.toFloat(), 0f, 1f, 0f)
                android.opengl.Matrix.multiplyMM(mvp, 0, view, 0, model, 0); android.opengl.Matrix.multiplyMM(mvp, 0, proj, 0, mvp.copyOf(), 0)
                val out = FloatArray(4)
                for (v in 0 until m.vertexCount) {
                    android.opengl.Matrix.multiplyMV(out, 0, mvp, 0, floatArrayOf(m.positions[v * 3], m.positions[v * 3 + 1], m.positions[v * 3 + 2], 1f), 0)
                    edge = maxOf(edge, kotlin.math.abs(out[0] / out[3]), kotlin.math.abs(out[1] / out[3]))
                }
            }
            println("framing $name aspect %.2f: distance %.2f, reaches %.2f of the edge".format(aspect, d, edge))
            assertTrue("$name $aspect $edge", edge in 0.8f..1f)
        }
    }

    @Test fun chessSet() {
        val t0 = System.nanoTime()
        val dense = TestShapes.figure(150)
        // The king is slim and gets its whole height; the others spread their arms and are held to the square.
        val slim = Mesh(FloatArray(dense.positions.size) { if (it % 3 == 0) dense.positions[it] * 0.5f else dense.positions[it] }, dense.normals, dense.colors, dense.indices)
        val beds = Chess.make(Chess.Role.entries.toSet()) { if (it == Chess.Role.KING) slim else dense }
        println("chess: from ${dense.triangleCount} triangles, ${beds.size} beds, ${beds.map { it.triangleCount }} triangles, %.1fs".format((System.nanoTime() - t0) / 1e9))
        var pieces = 0
        for ((i, b) in beds.withIndex()) {
            MeshCheck.verify(b, "chess bed $i")
            val pm = Printability.prepare(b, b.sizeMm!!)
            for (part in Printability.apart(pm.mesh).map { tris -> IntArray(tris.size * 3) { pm.mesh.indices[tris[it / 3] * 3 + it % 3] } }) {
                pieces++
                val span = (0..1).maxOf { a -> part.maxOf { pm.mesh.positions[it * 3 + a] } - part.minOf { pm.mesh.positions[it * 3 + a] } }
                assertTrue("a piece fits a square: $span", span <= 47f)
            }
            assertTrue("bed $i ${pm.report.sizeMm.toList()}", pm.report.sizeMm[0] <= 201f && pm.report.sizeMm[1] <= 201f && pm.report.watertight)
            assertEquals("the king is the tallest", 78f, pm.report.sizeMm[2], if (i == 0) 1.5f else 78f)
            java.io.File("build/qa").mkdirs()
            java.io.File("build/qa/chess_$i.png").outputStream().use { MeshRender.render(b, colors = true).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertEquals("sixteen pieces, each its own object", 16, pieces)
    }

    private val out = File("build/qa").apply { mkdirs() }

    private fun save(name: String, m: Mesh) = File(out, "$name.png").outputStream().use {
        MeshRender.render(m, 700).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    private fun objects(m: Mesh): Int {
        val b = ByteArrayOutputStream().also { MeshTools.write(m, ExportFormat.THREE_MF, it) }
        ZipInputStream(ByteArrayInputStream(b.toByteArray())).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (e.name.endsWith(".model")) return Regex("<object ").findAll(z.readBytes().decodeToString()).count() }
        }
        return 0
    }

    @Test fun baseWithName() {
        val m = TestShapes.figure(140)
        for ((i, text) in listOf("נועה", "אלוף הכיתה 2026 בכדורגל", "").withIndex()) {
            val t0 = System.nanoTime()
            val b = PrintTools.onBase(m, text)
            val r = MeshCheck.inspect(b)
            println("base '$text' %.1fs: $r".format((System.nanoTime() - t0) / 1e9))
            save("tool_base_$i", b)
            assertTrue(r.toString(), r.ok)
            // The plate must survive the export clean-up, and the model stay its size above it.
            val p = Printability.prepare(b, b.sizeMm!!).report
            assertTrue("watertight", p.watertight); assertEquals(0, p.floatersRemoved)
            assertTrue("height ${p.sizeMm[2]}", p.sizeMm[2] in 101f..106f)
        }
    }

    @Test fun parts() {
        val m = TestShapes.figure(140); m.sizeMm = 200f
        val whole = Printability.prepared(m).report
        for ((n, axis) in listOf(2 to PrintTools.Axis.HEIGHT, 4 to PrintTools.Axis.HEIGHT, 2 to PrintTools.Axis.WIDTH, 2 to PrintTools.Axis.DEPTH)) {
            val t0 = System.nanoTime()
            val res = PrintTools.inParts(m, n, axis)
            val r = MeshCheck.inspect(res.mesh, 1000f)
            println("parts $n $axis %.1fs, ${res.pins} pins: $r".format((System.nanoTime() - t0) / 1e9))
            save("tool_parts_${n}_$axis", res.mesh)
            assertTrue(r.toString(), r.ok)
            assertTrue("pins", res.pins >= n - 1)
            // What is left is the model, less the holes, plus the pins.
            assertEquals(whole.volumeCm3, r.volumeMm3 / 1000, whole.volumeCm3 * 0.03)
            val p = Printability.prepare(res.mesh, res.mesh.sizeMm!!).report
            assertTrue("watertight", p.watertight); assertEquals("dropped parts", 0, p.floatersRemoved)
            assertTrue("objects", objects(res.mesh) >= n + res.pins)
        }
    }

    /** Straight outlines, full of points in a row. */
    @Test fun cubeInParts() {
        val m = Sculpt.shape(Sculpt.Shape.entries.first(), 60f, 5).first
        val res = PrintTools.inParts(m, 2, PrintTools.Axis.WIDTH)
        val p = Printability.prepare(res.mesh, res.mesh.sizeMm!!).report
        println("cube: ${res.pins} pins, ${MeshCheck.inspect(res.mesh)} open=${p.openEdgesAfter} nm=${p.nonManifoldAfter}")
        assertTrue(p.watertight); assertEquals(2, res.pins)
    }

    /** As dense as TripoSG gets. */
    @Test fun denseModel() {
        val m = TestShapes.figure(330)
        val t0 = System.nanoTime()
        val r = MeshCheck.inspect(PrintTools.inParts(m, 3, PrintTools.Axis.HEIGHT).mesh, 1000f)
        println("dense ${m.triangleCount} triangles %.1fs: $r".format((System.nanoTime() - t0) / 1e9))
        assertTrue(r.toString(), r.ok)
    }

    @Test fun debrisStillGoes() {
        val m = TestShapes.figure(80); val s = Sculpt.shape(Sculpt.Shape.entries.first(), 10f, 2).first
        // A small bit floating beside the head.
        val q = FloatArray(s.positions.size) { s.positions[it] * 0.03f + floatArrayOf(0.7f, 0.7f, 0f)[it % 3] }
        val both = Mesh(m.positions + q, m.normals + s.normals, m.colors + s.colors, m.indices + IntArray(s.indices.size) { s.indices[it] + m.vertexCount })
        assertEquals(1, Printability.prepare(both).report.floatersRemoved)
    }
}
