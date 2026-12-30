package com.triposr.mobile

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Several photos in line, with a stand-in for the model: what is made, what is kept and what is reported. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoQueueTest {
    private fun photo(c: Int) = Bitmap.createBitmap(200, 150, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }
    private fun files() = File(AppState.app.filesDir, "queue").list().orEmpty().size
    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!ok()) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5); assertTrue("waited too long for $what", System.currentTimeMillis() < end) }
    }
    private fun go() = Maker.start(null, Quality.entries.first(), false, false, Generator.TRIPOSR)
    private val mesh by lazy { TestShapes.figure(24) }

    @Before fun begin() {
        AppState.init(ApplicationProvider.getApplicationContext())
        Settings.setRemoveBackground(AppState.app, false)
        until("start") { !Maker.isRunning }
        PhotoQueue.items.toList().forEach { PhotoQueue.remove(it) }
        Gallery.projects.clear(); PhotoInput.input = null; Maker.job = null; AppState.mesh = null; AppState.project = null; AppState.notice = null
        AppState.navigateRoot(Screen.Create)
    }
    @After fun end() { Maker.cancel(); until("the end") { !Maker.isRunning }; Maker.testModel = null }

    private fun add(vararg colors: Int) {
        PhotoInput.addPhotos(colors.map { c -> { photo(c) } })
        until("photos") { PhotoQueue.items.size == colors.size - 1 && PhotoInput.input != null }
    }

    @Test fun allOfThem() {
        val seen = ArrayList<Int>()
        Maker.testModel = { b -> synchronized(seen) { seen += b.getPixel(50, 50) }; mesh }
        add(Color.RED, Color.GREEN, Color.BLUE)
        assertEquals(3, files())
        go()
        until("three models") { !Maker.isRunning && Gallery.projects.size == 3 && AppState.screen == Screen.Projects }
        assertEquals("in order", listOf(true, true, true), listOf(Color.red(seen[0]) > 200, Color.green(seen[1]) > 200, Color.blue(seen[2]) > 200))
        assertEquals("a folder for each", 3, Gallery.projects.map { it.id }.distinct().size)
        assertNull(Maker.job); assertNull(PhotoInput.input); assertEquals("no photo files left", 0, files())
        assertNull("nothing failed, nothing to say", AppState.notice)
    }

    @Test fun moreThanAreKept() {
        Maker.testModel = { mesh }
        Settings.setKeepProjects(AppState.app, 2)
        try {
            add(1, 2, 3, 4, 5); go()
            until("all five") { !Maker.isRunning && AppState.screen == Screen.Projects }
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("none is cleared before it was seen", 5, Gallery.projects.size)
        } finally { Settings.setKeepProjects(AppState.app, 20) }
    }

    @Test fun oneFails() {
        val n = AtomicInteger()
        Maker.testModel = { if (n.incrementAndGet() == 2) throw IllegalStateException("bad photo"); mesh }
        add(1, 2, 3); go()
        until("the two others") { !Maker.isRunning && Gallery.projects.size == 2 && AppState.screen == Screen.Projects }
        assertNotNull("the failure is told", AppState.notice); assertEquals(0, files())
    }

    @Test fun stopKeepsTheRest() {
        val n = AtomicInteger()
        Maker.testModel = { if (n.incrementAndGet() == 2) { Maker.cancel(); throw kotlinx.coroutines.CancellationException() }; mesh }
        add(1, 2, 3, 4); go()
        until("the stop") { !Maker.isRunning && Gallery.projects.size == 1 }
        assertNotNull("the stopped photo is still there", PhotoInput.input)
        assertEquals("and the ones behind it", 2, PhotoQueue.items.size)
        assertEquals("all three on disk", 3, files())
        // The next run of the app finds them.
        assertEquals(3, PhotoQueue.left(Long.MAX_VALUE).size)
    }

    @Test fun oneAloneAsBefore() {
        Maker.testModel = { mesh }
        PhotoInput.offer(photo(Color.RED)); go()
        until("the result") { !Maker.isRunning && AppState.screen == Screen.Result }
        assertSame(mesh, AppState.mesh); assertEquals(1, Gallery.projects.size)
    }

    @Test fun aFailureAloneStaysOnScreen() {
        Maker.testModel = { throw IllegalStateException("no good") }
        PhotoInput.offer(photo(Color.RED)); go()
        until("the error") { !Maker.isRunning && Maker.job?.error != null }
        assertEquals("no good", Maker.job!!.error); assertNotNull("to try again", PhotoInput.input)
    }

    @Test fun aModelOnScreenIsLeftAlone() {
        val gate = java.util.concurrent.CountDownLatch(1)
        val other = TestShapes.figure(20)
        Maker.testModel = { gate.await(); mesh }
        PhotoInput.offer(photo(Color.RED)); go()
        AppState.mesh = other; AppState.navigateRoot(Screen.Projects); AppState.navigate(Screen.Result)
        // A photo that arrives meanwhile waits in line.
        PhotoInput.offer(photo(Color.BLUE)); until("the queue") { PhotoQueue.items.size == 1 }
        gate.countDown()
        until("both") { !Maker.isRunning && Gallery.projects.size == 2 }
        assertSame("still the model being looked at", other, AppState.mesh); assertEquals(Screen.Result, AppState.screen)
        assertTrue(Maker.job!!.done)
        Maker.showResult()
        assertEquals(Screen.Projects, AppState.screen)
    }
}
