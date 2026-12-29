package com.triposr.mobile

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

/** A list of names becomes one product for each, side by side on printer beds. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NameListTest {
    private val out = File("build/qa").apply { mkdirs() }
    @Before fun app() { AppState.init(ApplicationProvider.getApplicationContext()) }
    private val people = listOf("נועה", "איתי", "יעל", "דניאל", "תמר", "אורי", "מאיה", "יונתן", "שירה", "Adam", "Mia", "עומר בן־דוד", "רוני", "ליאור", "הילה", "גיא", "עדי", "Noah", "אביגיל", "רון", "טל", "ליה", "עידו", "אלה")

    private fun check(kind: Creations.Kind, o: Creations.Options, names: List<String> = people) {
        val t0 = System.nanoTime()
        val beds = Creations.makeKit(kind, names, o)
        val s = (System.nanoTime() - t0) / 1e9
        var objects = 0
        for ((i, b) in beds.withIndex()) {
            MeshCheck.verify(b, "$kind bed $i")
            val pm = Printability.prepare(b, b.sizeMm!!)
            objects += Printability.apart(pm.mesh).size
            assertTrue("$kind bed $i is ${pm.report.sizeMm.toList()}", pm.report.sizeMm[0] <= 201f && pm.report.sizeMm[1] <= 201f)
            MeshRender.render(b, colors = true).let { r -> File(out, "names_${kind}_$i.png").outputStream().use { r.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        }
        println("$kind: ${names.size} names, ${beds.size} beds, ${beds.map { it.triangleCount }} triangles, %.1fs".format(s))
        assertEquals("$kind: each name is an object of its own", names.size, objects)
    }

    @Test fun tags() = check(Creations.Kind.NAME, Creations.Options(sizeMm = 12f, many = true))
    @Test fun signs() = check(Creations.Kind.SIGN, Creations.Options(sizeMm = 35f, many = true), people.take(6))
    @Test fun bookmarks() = check(Creations.Kind.BOOKMARK, Creations.Options(many = true), people.take(8))
    @Test fun toppers() = check(Creations.Kind.TOPPER, Creations.Options(sizeMm = 110f, many = true), people.take(3))

    @Test fun theList() {
        assertEquals(listOf("א", "ב ג"), Creations.names("  א \n\n ב ג\n   \n"))
        assertEquals(Creations.MAX_NAMES, Creations.names((1..100).joinToString("\n")).size)
        val (t, o) = Creations.decode(Creations.encode("א\nב", Creations.Options(many = true)))!!
        assertEquals("א\nב", t); assertTrue(o.many)
    }

    @Test fun videoOpening() {
        val photo = android.graphics.Bitmap.createBitmap(900, 600, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(photo).apply {
            drawColor(android.graphics.Color.rgb(120, 170, 220))
            drawCircle(450f, 300f, 200f, android.graphics.Paint().apply { color = android.graphics.Color.rgb(230, 120, 40) })
        }
        val b = TurntableVideo.opening(photo)
        File(out, "video_opening.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(720, b.width); assertEquals(1280, b.height)
        assertTrue("the photo is whole and bright", android.graphics.Color.red(b.getPixel(360, 640)) > 200)
        assertTrue("dark around it", android.graphics.Color.blue(b.getPixel(360, 60)) < 160)
    }
}
