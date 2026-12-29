package com.triposr.mobile

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** A save that is cut short, at any point, leaves a whole project: the old one or the new one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectFilesTest {
    @get:Rule val tmp = TemporaryFolder()
    @Before fun app() { AppState.init(ApplicationProvider.getApplicationContext()) }

    private fun mesh(at: Float, texture: Boolean) = Mesh(FloatArray(9) { it + at }, FloatArray(9), FloatArray(9) { 0.5f }, intArrayOf(0, 1, 2)).also {
        it.sizeMm = at
        if (texture) { it.uvs = FloatArray(6) { at }; it.texture = Texture(4, IntArray(16) { at.toInt() }) }
    }

    private fun same(a: Mesh, b: Mesh) {
        assertArrayEquals(a.positions, b.positions, 0f); assertEquals(a.sizeMm, b.sizeMm)
        assertEquals(a.texture == null, b.texture == null)
        a.texture?.let { assertArrayEquals(it.pixels, b.texture!!.pixels) }
    }

    /** Copies [dir] as it would be found after a power cut with the first [moved] files of a complete save in place. */
    private fun cut(old: File, new: File, moved: Int): File {
        val d = File(tmp.root, "cut_${System.nanoTime()}"); old.copyRecursively(d)
        val saved = File(d, "saved").apply { mkdirs() }
        val names = listOf("mesh.bin", "texture.bin", "plan.bin", "size_mm.txt")
        names.forEachIndexed { i, n ->
            val f = File(new, n)
            if (i < moved) { if (f.exists()) f.copyTo(File(d, n), true) else File(d, n).delete() }
            else if (f.exists()) f.copyTo(File(saved, n)) else File(saved, "$n.gone").createNewFile()
        }
        return d
    }

    @Test fun aCutSaveIsFinished() {
        for ((first, second) in listOf(true to false, false to true, true to true)) {
            val a = mesh(1f, first); val b = mesh(2f, second)
            val da = File(tmp.root, "a$first$second").apply { mkdirs() }; val db = File(tmp.root, "b$first$second").apply { mkdirs() }
            MeshTools.save(a, File(da, "mesh.bin")); MeshTools.save(b, File(db, "mesh.bin"))
            same(a, MeshTools.load(File(da, "mesh.bin")))
            for (moved in 0..4) {
                val d = cut(da, db, moved)
                same(b, MeshTools.load(File(d, "mesh.bin")))
                assertFalse("nothing left aside", File(d, "saved").exists())
            }
        }
    }

    @Test fun anIncompleteSaveChangesNothing() {
        val d = tmp.newFolder("p"); val a = mesh(1f, true)
        MeshTools.save(a, File(d, "mesh.bin"))
        File(d, "saving").mkdirs(); File(d, "saving/mesh.bin").writeBytes(ByteArray(7))
        same(a, MeshTools.load(File(d, "mesh.bin")))
        assertFalse(File(d, "saving").exists())
        // A write that fails half way (no room) reports it and leaves the old model.
        assertTrue(runCatching { ProjectFiles.saveModel(d) { File(it, "mesh.bin").writeBytes(ByteArray(7)); throw java.io.IOException("full") } }.isFailure)
        same(a, MeshTools.load(File(d, "mesh.bin")))
        // So does one of the small files.
        ProjectFiles.replace(File(d, "meta.json"), "old")
        assertTrue(runCatching { ProjectFiles.replace(File(d, "meta.json")) { it.write(1); throw java.io.IOException("full") } }.isFailure)
        assertEquals("old", File(d, "meta.json").readText())
        assertEquals(setOf("mesh.bin", "texture.bin", "size_mm.txt", "meta.json"), d.list()!!.toSet())
    }

    @Test fun texturesAndSizesDoNotOutliveTheirModel() {
        val d = tmp.newFolder("q")
        MeshTools.save(mesh(1f, true), File(d, "mesh.bin"))
        val plain = mesh(3f, false).also { it.sizeMm = null }
        MeshTools.save(plain, File(d, "mesh.bin"))
        same(plain, MeshTools.load(File(d, "mesh.bin")))
        assertEquals(setOf("mesh.bin"), d.list()!!.toSet())
    }

    @Test fun lostDetailsComeBack() {
        val root = tmp.newFolder("projects")
        val whole = File(root, "1000").apply { mkdirs() }; val torn = File(root, "2000").apply { mkdirs() }
        val running = File(root, "9000").apply { mkdirs() }; val broken = File(root, "3000").apply { mkdirs() }
        for (d in listOf(whole, torn, running)) MeshTools.save(mesh(1f, true), File(d, "mesh.bin"))
        val p = Project("1000", "כלב", 1000, "NPU", "q", 2.0, 3, 1, mapOf("A" to 1.0), "TRIPOSG", favorite = true, album = "x")
        ProjectFiles.writeMeta(whole, p); File(torn, "meta.json").writeText("{\"name\":\"ha"); File(broken, "mesh.bin").writeBytes(ByteArray(20))
        assertEquals(listOf("1000"), ProjectFiles.list(root).map { it.id })
        assertEquals(1, ProjectFiles.recover(root, before = 5000))
        assertEquals(p, ProjectFiles.readMeta(whole))
        assertNotNull(ProjectFiles.readMeta(torn))
        assertNull("one being made right now is left alone", ProjectFiles.readMeta(running))
        assertNull(ProjectFiles.readMeta(broken))
        assertTrue("nothing is deleted", File(broken, "mesh.bin").exists())
    }

    @Test fun aTornModelIsRefusedInWords() {
        val d = tmp.newFolder("t"); val f = File(d, "mesh.bin")
        MeshTools.save(mesh(1f, false), f)
        val bytes = f.readBytes(); f.writeBytes(bytes.copyOf(bytes.size / 2))
        assertEquals("the model file is cut short", runCatching { MeshTools.load(f) }.exceptionOrNull()!!.message)
    }
}
