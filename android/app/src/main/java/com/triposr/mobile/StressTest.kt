package com.triposr.mobile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Stress test that runs on the phone itself: opens every saved project again and again (slowly,
 * then as fast as a finger can tap), turns the view options on and off, and logs memory after
 * each step. A crash or a kill shows up as the next launch's report, with the last step logged.
 */
object StressTest {
    var running by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    private var job: Job? = null

    fun stop() { job?.cancel() }

    /** A real finger, the back gesture or leaving the app stops the test: the user wants the phone back. */
    fun stopByUser(how: String) {
        if (!running || job?.isActive != true) return
        CrashLog.log("STRESS stopped by the user (${how})")
        stop()
    }

    fun start(rounds: Int = 3, onDone: (String) -> Unit = {}) {
        if (running) return
        job = AppState.scope.launch(Dispatchers.Main) {
            running = true
            val list = AppState.projects.toList()
            var steps = 0
            val t0 = System.currentTimeMillis()
            CrashLog.log("STRESS start: ${list.size} projects × ${rounds} rounds · ${memFull()}")
            var summary = ""
            try {
                if (list.isEmpty()) { summary = tr("אין פרויקטים לבדיקה"); return@launch }
                for (r in 1..rounds) {
                    val rapid = r == rounds
                    for ((i, p) in list.withIndex()) {
                        Thermal.gateSuspend()
                        status = tr("סבב {0}/{1} · פרויקט {2}/{3}", r, rounds, i + 1, list.size) + if (rapid) " ⚡" else ""
                        AppState.open(p)
                        if (rapid) delay(300) else {
                            waitFor { AppState.screen == Screen.Result && AppState.project?.id == p.id }
                            delay(3000) // the print check runs meanwhile
                            AppState.back()
                            delay(600)
                        }
                        steps++
                        CrashLog.log("STRESS ${r}.${i + 1} ${p.id} (${p.triangles} tri): ${memFull()}")
                    }
                    if (rapid) {
                        waitFor { AppState.screen == Screen.Result }
                        delay(3000)
                        while (AppState.screen == Screen.Result && AppState.back()) delay(100)
                    }
                    // What a collection gives back was only waiting for Java; what stays is a real leak.
                    delay(1000)
                    withContext(Dispatchers.IO) { System.gc(); System.runFinalization(); System.gc() }
                    delay(1000)
                    CrashLog.log("STRESS round ${r} after GC: ${memFull()}")
                }
                System.gc()
                delay(1500)
                summary = tr("עבר: {0} פתיחות ב־{1} שניות, בלי קריסה.", steps, (System.currentTimeMillis() - t0) / 1000) + "\n" +
                    tr("שיא זיכרון: Java {0} MB · native {1} MB · סה״כ {2} MB", CrashLog.peakHeap, CrashLog.peakNative, CrashLog.peakPss) +
                    "\n" + tr("עכשיו: {0}", memFull())
                CrashLog.log("STRESS done: ${steps} opens, peak heap ${CrashLog.peakHeap} MB, native ${CrashLog.peakNative} MB, pss ${CrashLog.peakPss} MB · heat ${Thermal.summary()}")
            } catch (e: kotlinx.coroutines.CancellationException) {
                summary = tr("הבדיקה נעצרה אחרי {0} פתיחות", steps)
                CrashLog.log("STRESS stopped after ${steps} opens")
            } catch (e: Throwable) {
                summary = tr("שגיאה: {0}", e.toString())
                CrashLog.error("stress test", e)
            } finally {
                running = false
                status = summary
                onDone(summary)
            }
        }
    }

    private suspend fun memFull() = withContext(Dispatchers.IO) { CrashLog.memFull() }

    private suspend fun waitFor(timeoutMs: Long = 20_000, test: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!test()) {
            if (System.currentTimeMillis() > end) { CrashLog.log("STRESS: step timed out (screen ${AppState.screen})"); return }
            delay(100)
        }
    }

    /** Test builds only (CI): saves [count] sculpted shapes, from light to very dense like TripoSG's. */
    /** Both kinds of the video for sharing, left where adb can fetch them. */
    fun videos() {
        AppState.scope.launch {
            for (photo in listOf(true, false)) runCatching {
                val (m, icon) = Sculpt.shape(Sculpt.Shape.entries.first(), 60f, 7)
                val f = java.io.File(AppState.app.getExternalFilesDir(null), if (photo) "before_after.mp4" else "turn.mp4")
                val t0 = System.currentTimeMillis()
                TurntableVideo.render(AppState.app, m, f, if (photo) icon else null) { }
                CrashLog.log("QA video ${f.name}: ${f.length()} bytes in ${System.currentTimeMillis() - t0} ms")
            }.onFailure { CrashLog.error("QA video", it) }
            CrashLog.log("QA videos done")
        }
    }

    fun seed(count: Int) {
        AppState.scope.launch {
            CrashLog.log("QA seed: making ${count} projects")
            val shapes = Sculpt.Shape.entries
            for (i in 0 until count) {
                runCatching {
                    val levels = listOf(6, 7, 8)[i % 3]
                    val (m, icon) = Sculpt.shape(shapes[i % shapes.size], 60f, levels)
                    AppState.saveProject(m, icon, "sculpt", "", 0.0, emptyMap(), name = "QA ${i + 1}", kind = "sculpt")
                }.onFailure { CrashLog.error("QA seed", it) }
                delay(20)
            }
            CrashLog.log("QA seed done · ${CrashLog.memFull()}")
        }
    }
}
