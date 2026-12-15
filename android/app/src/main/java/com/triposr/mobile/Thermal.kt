package com.triposr.mobile

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * Heat and battery guard. Generation runs the NPU/CPU flat out for minutes, which heats the phone;
 * a hot battery ages faster (above ~30°C) and phone makers keep it under ~45–60°C. This object
 * reads Android's thermal status and headroom (the system's own forecast, 1.0 = severe throttling)
 * and the battery temperature, logs them to the diagnostics log, and pauses heavy work between
 * steps until the phone cools down. Nothing is ever forced: the user can still cancel while waiting.
 *
 * Thresholds follow Google's ADPF guidance (headroom ≥ 0.95 ≈ moderate → back off before severe)
 * plus a stricter battery limit while charging (charging adds its own heat).
 */
object Thermal {
    data class Reading(
        val status: Int,          // PowerManager.THERMAL_STATUS_*; -1 unknown
        val headroom: Float,      // NaN when the phone does not report it
        val batteryC: Float,      // NaN when unknown
        val level: Int,           // battery %
        val charging: Boolean,
        val plug: String,         // "", "AC", "USB", "wireless"
        val currentNow: Int,      // battery current as the phone reports it (µA on most phones)
    )

    enum class Level { OK, WARM, HOT, CRITICAL }

    // Limits (°C / headroom). Pause at HOT, resume only when clearly cooler (hysteresis).
    const val BATTERY_PAUSE = 42f
    const val BATTERY_PAUSE_CHARGING = 40f
    const val BATTERY_CRITICAL = 45f
    const val BATTERY_RESUME = 39f
    const val BATTERY_RESUME_CHARGING = 37f
    const val HEADROOM_PAUSE = 0.95f
    const val HEADROOM_RESUME = 0.85f
    const val CHARGING_WARN = 38f

    /** Pure decision, kept free of Android calls so it can be unit-tested. */
    fun level(status: Int, headroom: Float, batteryC: Float, charging: Boolean): Level = when {
        status >= 4 /* CRITICAL */ || (!batteryC.isNaN() && batteryC >= BATTERY_CRITICAL) || (!headroom.isNaN() && headroom >= 1.0f) -> Level.CRITICAL
        status >= 3 /* SEVERE */ || (!headroom.isNaN() && headroom >= HEADROOM_PAUSE) ||
            (!batteryC.isNaN() && batteryC >= if (charging) BATTERY_PAUSE_CHARGING else BATTERY_PAUSE) -> Level.HOT
        status >= 1 /* LIGHT */ || (!headroom.isNaN() && headroom >= 0.75f) ||
            (!batteryC.isNaN() && batteryC >= 37f) -> Level.WARM
        else -> Level.OK
    }

    /** True once the phone has cooled enough to continue after a pause. */
    fun cooled(status: Int, headroom: Float, batteryC: Float, charging: Boolean): Boolean =
        status <= 1 && (headroom.isNaN() || headroom < HEADROOM_RESUME) &&
            (batteryC.isNaN() || batteryC < if (charging) BATTERY_RESUME_CHARGING else BATTERY_RESUME)

    fun level(r: Reading) = level(r.status, r.headroom, r.batteryC, r.charging)
    fun cooled(r: Reading) = cooled(r.status, r.headroom, r.batteryC, r.charging)

    // Shown in the diagnostics screen and the processing screen.
    var last by mutableStateOf<Reading?>(null); private set
    var waiting by mutableStateOf<String?>(null); private set

    @Volatile var peakBattery = Float.NaN; private set
    @Volatile var peakHeadroom = Float.NaN; private set
    @Volatile var worstStatus = 0; private set
    @Volatile var pauses = 0; private set
    @Volatile var pausedMs = 0L; private set

    private lateinit var app: Context
    private var pm: PowerManager? = null
    private var headroomAt = 0L
    private var headroomLast = Float.NaN
    private var chargingWarned = false

    fun init(ctx: Context) {
        app = ctx.applicationContext
        pm = app.getSystemService(PowerManager::class.java)
        runCatching {
            pm?.addThermalStatusListener { s ->
                if (s > worstStatus) worstStatus = s
                CrashLog.log("Heat: system status → ${statusName(s)} · ${describe(read())}")
            }
        }
        startWatch()
    }

    private var readAt = 0L

    /** A fresh reading at most once a second (the generation loops ask far more often). */
    @Synchronized
    fun read(): Reading {
        val cached = last
        if (cached != null && System.currentTimeMillis() - readAt < 1000) return cached
        readAt = System.currentTimeMillis()
        val p = pm
        val status = runCatching { p?.currentThermalStatus ?: -1 }.getOrDefault(-1)
        // The system answers NaN when asked more often than about once a second.
        val now = System.currentTimeMillis()
        if (now - headroomAt >= 2000) {
            headroomAt = now
            val h = runCatching { p?.getThermalHeadroom(10) ?: Float.NaN }.getOrDefault(Float.NaN)
            if (!h.isNaN() && h > 0f) headroomLast = h
        }
        val b = runCatching { app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val t = b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (t == Int.MIN_VALUE || t <= -400) Float.NaN else t / 10f
        val lvl = b?.let { val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100); if (l < 0) -1 else l * 100 / s } ?: -1
        val plugged = b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plug = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
            0 -> ""
            else -> "other"
        }
        val current = runCatching { app.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrDefault(0)
        val r = Reading(status, headroomLast, tempC, lvl, plugged != 0, plug, current)
        if (!tempC.isNaN() && (peakBattery.isNaN() || tempC > peakBattery)) peakBattery = tempC
        if (!headroomLast.isNaN() && (peakHeadroom.isNaN() || headroomLast > peakHeadroom)) peakHeadroom = headroomLast
        if (status > worstStatus) worstStatus = status
        last = r
        return r
    }

    fun statusName(s: Int) = when (s) {
        0 -> "none"; 1 -> "light"; 2 -> "moderate"; 3 -> "severe"; 4 -> "critical"; 5 -> "emergency"; 6 -> "shutdown"
        else -> "unknown"
    }

    fun describe(r: Reading): String = buildString {
        append("battery ").append(if (r.batteryC.isNaN()) "?" else "%.1f°C".format(r.batteryC))
        append(", status ").append(statusName(r.status))
        append(", headroom ").append(if (r.headroom.isNaN()) "?" else "%.2f".format(r.headroom))
        append(", ").append(r.level).append("%")
        if (r.charging) append(" charging (").append(r.plug).append(")")
        append(", current ").append(r.currentNow)
        append(" → ").append(level(r))
    }

    fun summary(): String = "peak battery ${if (peakBattery.isNaN()) "?" else "%.1f°C".format(peakBattery)}, " +
        "peak headroom ${if (peakHeadroom.isNaN()) "?" else "%.2f".format(peakHeadroom)}, worst status ${statusName(worstStatus)}, " +
        "cooling pauses ${pauses} (${pausedMs / 1000}s)"

    private val heavy get() = AppState.isRunning || StressTest.running

    /** Logs a reading every minute during heavy work, and whenever the level or battery degree changes. */
    private fun startWatch() {
        Thread({
            var lastLevel: Level? = null
            var lastTemp = Float.NaN
            var lastLog = 0L
            while (true) {
                runCatching {
                    val busy = heavy
                    val r = read()
                    val lv = level(r)
                    val now = System.currentTimeMillis()
                    val moved = !r.batteryC.isNaN() && (lastTemp.isNaN() || kotlin.math.abs(r.batteryC - lastTemp) >= 1f)
                    if (lv != lastLevel || (busy && (moved || now - lastLog >= 60_000))) {
                        CrashLog.log("Heat${if (busy) " (working)" else ""}: ${describe(r)}")
                        lastLevel = lv; lastTemp = r.batteryC; lastLog = now
                    }
                    if (busy && r.charging && !r.batteryC.isNaN() && r.batteryC >= CHARGING_WARN && !chargingWarned) {
                        chargingWarned = true
                        CrashLog.log("Heat: warm while charging")
                        AppState.notice = tr("הטלפון בטעינה ומתחמם. עדיף לנתק מהמטען בזמן יצירת מודל, כדי לשמור על הסוללה.")
                    }
                    if (!busy) chargingWarned = false
                    Thread.sleep(if (busy) 5000 else 30_000)
                }.onFailure { Thread.sleep(10_000) }
            }
        }, "heat-watch").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    private fun waitText(r: Reading) = tr("הטלפון חם ({0}). עוצר רגע כדי לשמור על הסוללה וימשיך לבד כשיתקרר.",
        if (r.batteryC.isNaN()) statusName(r.status) else "%.0f°C".format(r.batteryC))

    /**
     * Called between heavy steps on a worker thread: returns at once when the phone is fine,
     * otherwise blocks until it cools (or the job is cancelled).
     */
    fun gate(cancelled: () -> Boolean, onWait: (String?) -> Unit = {}) {
        if (!::app.isInitialized) return
        var r = read()
        if (level(r) < Level.HOT) return
        val t0 = System.currentTimeMillis()
        pauses++
        CrashLog.log("Heat: pausing work · ${describe(r)}")
        try {
            while (!cancelled()) {
                val text = waitText(r)
                waiting = text; onWait(text)
                Thread.sleep(3000)
                r = read()
                if (cooled(r)) break
            }
        } finally {
            val ms = System.currentTimeMillis() - t0
            pausedMs += ms
            waiting = null; onWait(null)
            CrashLog.log("Heat: resuming after ${ms / 1000}s · ${describe(r)}")
        }
    }

    /** The same for coroutines (the stress test). */
    suspend fun gateSuspend(cancelled: () -> Boolean = { false }) {
        if (!::app.isInitialized) return
        var r = read()
        if (level(r) < Level.HOT) return
        val t0 = System.currentTimeMillis()
        pauses++
        CrashLog.log("Heat: pausing stress test · ${describe(r)}")
        try {
            while (!cancelled()) {
                waiting = waitText(r)
                delay(3000)
                r = read()
                if (cooled(r)) break
            }
        } finally {
            pausedMs += System.currentTimeMillis() - t0
            waiting = null
            CrashLog.log("Heat: resuming stress test · ${describe(r)}")
        }
    }
}
