package com.triposr.mobile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.hypot

/** A child's drawing, photographed the way people do it, becomes a closed, puffy body in its colors. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToyTest {
    private val out = File("build/qa").apply { mkdirs() }
    @Before fun app() { AppState.init(ApplicationProvider.getApplicationContext()) }
    private fun save(b: Bitmap, name: String) = File(out, "toy_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** A page on a table, lit from one side, with noise; the figure is outlined and partly colored in. */
    private fun page(table: Boolean = true, gap: Boolean = false, colored: Boolean = true, pen: Float = 9f, rules: Int = 0): Bitmap {
        val w = 1200; val h = 1500
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawColor(if (table) Color.rgb(120, 82, 50) else Color.rgb(246, 244, 236))
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        if (table) { c.save(); c.rotate(3f, w / 2f, h / 2f); c.drawRect(110f, 100f, w - 110f, h - 90f, fill.apply { color = Color.rgb(246, 244, 236) }) }
        // A page from a notebook: lines, or squares.
        val ruled = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 3f; color = Color.rgb(150, 180, 220) }
        if (rules > 0) for (y in 150 until h - 100 step 55) c.drawLine(110f, y.toFloat(), w - 110f, y.toFloat(), ruled)
        if (rules > 1) for (x in 150 until w - 110 step 55) c.drawLine(x.toFloat(), 100f, x.toFloat(), h - 90f, ruled)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = pen; color = Color.rgb(45, 45, 60); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val body = Path().apply {
            // Head, arms, legs in one wobbly line.
            moveTo(560f, 640f); cubicTo(380f, 600f, 390f, 330f, 600f, 330f); cubicTo(820f, 330f, 820f, 600f, 650f, 640f)
            lineTo(700f, 690f); lineTo(900f, 610f); lineTo(925f, 675f); lineTo(740f, 770f); lineTo(760f, 960f)
            lineTo(800f, 1230f); lineTo(690f, 1235f); lineTo(610f, 1000f); lineTo(520f, 1235f); lineTo(410f, 1225f)
            lineTo(460f, 960f); lineTo(470f, 770f); lineTo(280f, 690f); lineTo(305f, 620f); lineTo(500f, 690f)
            if (!gap) close()
        }
        if (colored) {
            c.save(); c.clipPath(Path(body).apply { close() })
            fill.color = Color.rgb(225, 60, 60); c.drawRect(250f, 690f, 950f, 960f, fill)
            fill.color = Color.rgb(60, 110, 210); c.drawRect(250f, 960f, 950f, 1300f, fill)
            c.restore()
        }
        c.drawPath(body, line)
        fill.color = Color.rgb(45, 45, 60); c.drawCircle(530f, 470f, 18f, fill); c.drawCircle(670f, 470f, 18f, fill)
        c.drawArc(530f, 480f, 670f, 570f, 20f, 140f, false, line)
        c.drawCircle(980f, 300f, 60f, line)  // a sun, apart
        if (table) c.restore()
        // Light falls off to one corner, down to half.
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        val rnd = java.util.Random(1)
        for (i in px.indices) {
            val k = 1f - 0.5f * hypot((i % w) / w.toFloat(), (i / w) / h.toFloat()) / 1.42f
            val n = rnd.nextInt(9) - 4
            fun ch(v: Int, warm: Float) = (v * k * warm + n).toInt().coerceIn(0, 255)
            px[i] = Color.rgb(ch(Color.red(px[i]), 1f), ch(Color.green(px[i]), 0.97f), ch(Color.blue(px[i]), 0.88f))
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun share(f: Toy.Found) = f.body.count() / (f.w * f.h).toFloat()

    @Test fun findsTheBody() {
        // The figure covers this much of the page, whatever the light, the table, the pen and a gap in the line do.
        val expected = share(Toy.find(page(table = false)))
        println("toy: body is %.3f of the photo".format(expected))
        assertTrue("$expected", expected in 0.12f..0.25f)
        for ((name, p) in listOf("table" to page(), "gap" to page(gap = true), "outline" to page(colored = false), "thin" to page(colored = false, pen = 5f), "gap_outline" to page(gap = true, colored = false),
            "lines" to page(rules = 1), "lines_outline" to page(rules = 1, colored = false), "squares" to page(rules = 2), "squares_outline" to page(rules = 2, colored = false, pen = 6f))) {
            val f = Toy.find(p)
            save(p, "page_$name")
            save(Bitmap.createBitmap(IntArray(f.w * f.h) { if (f.body.cells[it]) f.px[it] else Color.rgb(20, 20, 30) }, f.w, f.h, Bitmap.Config.ARGB_8888), "found_$name")
            println("toy $name: %.3f".format(share(f)))
            assertEquals(name, expected, share(f), expected * 0.12f)
        }
    }

    @Test fun colorsComeOutClean() {
        val f = Toy.find(page())
        fun at(x: Int, y: Int) = f.px[(y * f.h / 1500) * f.w + x * f.w / 1200]
        val shirt = at(600, 820); val face = at(600, 420); val legs = at(480, 1100)
        assertTrue("shirt is red ${Integer.toHexString(shirt)}", Color.red(shirt) > 180 && Color.blue(shirt) < 110)
        assertTrue("trousers are blue ${Integer.toHexString(legs)}", Color.blue(legs) > 150 && Color.red(legs) < 110)
        assertTrue("paper is white ${Integer.toHexString(face)}", minOf(Color.red(face), Color.green(face), Color.blue(face)) > 225)
    }

    @Test fun bothToysAreClosed() {
        for (stand in listOf(false, true)) {
            val t0 = System.nanoTime()
            val (m, thumb) = Creations.make(Creations.Kind.TOY, page(), if (stand) "דני" else "", Creations.Options(sizeMm = 90f, alt = stand))
            val r = MeshCheck.verify(m, "toy stand=$stand")
            println("toy stand=$stand: ${m.triangleCount} triangles, ${r.sizeMm.toList()} mm, %.1fs".format((System.nanoTime() - t0) / 1e9))
            save(MeshRender.render(m, colors = true), if (stand) "standing" else "lying"); save(thumb, "thumb")
            assertTrue("printable", Printability.prepare(m, m.sizeMm!!).report.watertight)
        }
    }

    @Test fun emptyPageIsRefused() {
        val b = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(240, 238, 230)) }
        assertTrue(runCatching { Toy.find(b) }.isFailure)
    }
}
