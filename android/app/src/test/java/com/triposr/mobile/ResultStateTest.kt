package com.triposr.mobile

import androidx.test.core.app.ApplicationProvider
import com.triposr.mobile.ui.Panel
import com.triposr.mobile.ui.ResultState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** Going back, keeping and dropping changes on the result screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ResultStateTest {
    private val p = Project("77", "כלב", 77, "—", "", 0.0, 3, 1, kind = "TRIPOSG")
    private val made = mesh(1f)

    private fun mesh(at: Float) = Mesh(FloatArray(9) { it + at }, FloatArray(9), FloatArray(9), intArrayOf(0, 1, 2)).also { it.sizeMm = 50f * at }

    @Before fun open() {
        AppState.init(ApplicationProvider.getApplicationContext())
        MeshTools.save(made, File(p.dir(AppState.app).apply { mkdirs() }, "mesh.bin")); ProjectFiles.writeMeta(p.dir(AppState.app), p)
        Gallery.projects.clear(); Gallery.projects.add(p)
        AppState.originalMesh = made; AppState.mesh = made; AppState.project = p
        AppState.navigateRoot(Screen.Projects); AppState.navigate(Screen.Result)
    }

    private fun state(start: Panel? = null) = ResultState(made, p, start, AppState.app, CoroutineScope(Dispatchers.Main))

    @Test fun backClosesWhatIsOpenFirst() {
        val s = state(Panel.SHARE)
        assertFalse("a guess of the colors is not shown by itself", s.colors)
        s.big = true
        s.goBack(); assertFalse(s.big); assertEquals(Panel.SHARE, s.panel)
        s.goBack(); assertNull(s.panel); assertEquals(Screen.Result, AppState.screen)
        s.take(mesh(2f))
        s.goBack(); assertEquals("asks before losing a change", false, s.asking); assertEquals(Screen.Result, AppState.screen)
        s.discard(); assertSame(made, AppState.mesh); assertEquals(50f, s.sizeMm, 0f)
        s.goBack(); assertEquals(Screen.Projects, AppState.screen)
    }

    @Test fun aChangeIsKeptWhenSaved() {
        val s = state(); val changed = mesh(2f)
        s.take(changed)
        assertTrue(s.edited); assertEquals(100f, s.sizeMm, 0f)
        var after = false
        s.save { after = true }
        val end = System.currentTimeMillis() + 10_000
        while (!after && System.currentTimeMillis() < end) { ShadowLooper.idleMainLooper(); Thread.sleep(10) }
        assertTrue("saved", after); assertFalse(s.edited); assertFalse(s.busy)
        assertEquals(changed.positions.toList(), Gallery.meshOf(p).positions.toList())
    }

    @Test fun aClosedModelStillHasSomethingToDraw() {
        val s = state()
        AppState.mesh = null; AppState.project = null
        assertSame(made, s.mesh); assertEquals(p, s.project)
    }
}
