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
    private val out = File("build/qa").apply { mkdirs() }

    /** A standing figure with legs, arms and a rough skin, dense like a real reconstruction. */
    private fun figure(res: Int): Mesh {
        val r = 1f; val step = 2 * r / (res - 1)
        fun capsule(x: Float, y: Float, z: Float, ax: Float, ay: Float, bx: Float, by: Float, rad: Float): Float {
            val dx = bx - ax; val dy = by - ay
            val k = (((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy + 1e-9f)).coerceIn(0f, 1f)
            val ex = x - ax - k * dx; val ey = y - ay - k * dy
            return rad - sqrt(ex * ex + ey * ey + z * z)
        }
        val f = FloatArray(res * res * res) { i ->
            val x = -r + i / (res * res) * step; val y = -r + i / res % res * step; val z = -r + i % res * step
            val d = max(max(capsule(x, y, z, 0f, 0.62f, 0f, 0.62f, 0.2f), capsule(x, y, z, 0f, 0.3f, 0f, -0.1f, 0.24f)),
                max(max(capsule(x, y, z, -0.13f, -0.2f, -0.16f, -0.75f, 0.11f), capsule(x, y, z, 0.13f, -0.2f, 0.16f, -0.75f, 0.11f)),
                    max(capsule(x, y, z, -0.2f, 0.3f, -0.6f, 0.5f, 0.07f), capsule(x, y, z, 0.2f, 0.3f, 0.6f, 0.5f, 0.07f))))
            d + 0.004f * sin(x * 60) * sin(y * 55) * sin(z * 50)
        }
        return SurfaceNets.extract(f, res, r)
    }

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
        val m = figure(140)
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
        val m = figure(140); m.sizeMm = 200f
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
        val m = figure(330)
        val t0 = System.nanoTime()
        val r = MeshCheck.inspect(PrintTools.inParts(m, 3, PrintTools.Axis.HEIGHT).mesh, 1000f)
        println("dense ${m.triangleCount} triangles %.1fs: $r".format((System.nanoTime() - t0) / 1e9))
        assertTrue(r.toString(), r.ok)
    }

    @Test fun debrisStillGoes() {
        val m = figure(80); val s = Sculpt.shape(Sculpt.Shape.entries.first(), 10f, 2).first
        // A small bit floating beside the head.
        val q = FloatArray(s.positions.size) { s.positions[it] * 0.03f + floatArrayOf(0.7f, 0.7f, 0f)[it % 3] }
        val both = Mesh(m.positions + q, m.normals + s.normals, m.colors + s.colors, m.indices + IntArray(s.indices.size) { s.indices[it] + m.vertexCount })
        assertEquals(1, Printability.prepare(both).report.floatersRemoved)
    }
}
