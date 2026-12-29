package com.triposr.mobile

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupTest {
    private val tmp = File("build/backup-test").apply { deleteRecursively(); mkdirs() }
    private fun project(root: File, id: String, mesh: ByteArray) = File(root, id).apply {
        mkdirs(); File(this, "meta.json").writeText("""{"name":"דגם $id","created":1,"album":"חגים"}"""); File(this, "mesh.bin").writeBytes(mesh); File(this, "junk.tmp").writeText("x") }

    @Test fun roundTrip() {
        val a = File(tmp, "a"); val b = File(tmp, "b")
        val mesh = ByteArray(200_000) { (it * 31).toByte() }
        project(a, "100", mesh); project(a, "200", mesh.reversedArray())
        File(a, "300").mkdirs() // half a project: not backed up
        val zip = ByteArrayOutputStream()
        assertEquals(2, Backup.write(a, zip))
        val kept = project(b, "200", byteArrayOf(1, 2, 3))  // already on the new phone: stays as it is
        val r = Backup.read(ByteArrayInputStream(zip.toByteArray()), b, File(tmp, "w"))
        assertEquals(1, r.added); assertEquals(1, r.already)
        assertArrayEquals(mesh, File(b, "100/mesh.bin").readBytes())
        assertTrue(File(b, "100/meta.json").readText().contains("חגים"))
        assertFalse(File(b, "100/junk.tmp").exists()); assertEquals(3, File(kept, "mesh.bin").length())
    }

    @Test fun hostileOrBrokenFile() {
        val b = File(tmp, "c"); val zip = ByteArrayOutputStream()
        ZipOutputStream(zip).use { z ->
            for (n in listOf("projects/../../evil/mesh.bin", "projects/..", "/etc/x", "projects/1/../../../meta.json", "projects/9/evil.sh", "projects/5/mesh.bin")) { z.putNextEntry(ZipEntry(n)); z.write(ByteArray(50)); z.closeEntry() }
        }
        val r = Backup.read(ByteArrayInputStream(zip.toByteArray()), b, File(tmp, "w2"))
        assertEquals(0, r.added); assertEquals(0, b.list()!!.size)
        assertFalse(File(tmp, "evil").exists()); assertFalse(File(tmp, "w2").exists())
        // Cut off in the middle: an error, and nothing half-restored.
        val a = File(tmp, "d"); project(a, "1", ByteArray(100_000) { (it * it).toByte() })
        val whole = ByteArrayOutputStream().also { Backup.write(a, it) }.toByteArray()
        val e = File(tmp, "e")
        runCatching { Backup.read(ByteArrayInputStream(whole.copyOf(whole.size / 2)), e, File(tmp, "w3")) }
        assertEquals(0, e.list()?.size ?: 0)
        assertEquals(0, Backup.read(ByteArrayInputStream("not a zip".toByteArray()), e, File(tmp, "w4")).added)
    }
}
