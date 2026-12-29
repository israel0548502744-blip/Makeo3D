package com.triposr.mobile

import android.content.Context
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A rough answer to "how much plastic, how long, how much money", from the size of the model
 * alone. Assumes a common home printer: PLA, 0.2 mm layers, two walls, 15% infill, no supports.
 * The slicer's own number is the exact one, and the screen says so.
 */
object PrintCost {
    private const val SHELL_CM = 0.09       // two 0.42 mm walls, a little more on tops and bottoms
    private const val INFILL = 0.15
    private const val PLA_G_PER_CM3 = 1.24
    private const val FLOW_MM3_S = 6.0      // average over a whole print, far below the printer's peak
    private const val LAYER_MM = 0.2
    private const val LAYER_OVERHEAD_S = 3.0 // travel, slowing down on small layers

    class Estimate(val grams: Double, val minutes: Int) {
        fun price(perKg: Float) = grams / 1000.0 * perKg
    }

    fun of(volumeCm3: Double, areaCm2: Double, heightMm: Float): Estimate {
        // A thin part is all shell; a thick one is shell plus sparse infill.
        val shell = min(volumeCm3, areaCm2 * SHELL_CM)
        val plastic = shell + (volumeCm3 - shell) * INFILL
        val seconds = plastic * 1000 / FLOW_MM3_S + heightMm / LAYER_MM * LAYER_OVERHEAD_S
        return Estimate(plastic * PLA_G_PER_CM3, max(1, (seconds / 60).roundToInt()))
    }

    fun of(r: PrintReport) = of(r.volumeCm3, r.areaCm2, r.sizeMm[2])

    /** Rounded the way an estimate should be: five minutes, then half hours. */
    fun time(minutes: Int): String {
        if (minutes < 60) return tr("{0} דק׳", max(5, (minutes / 5.0).roundToInt() * 5))
        val halves = (minutes / 30.0).roundToInt()
        return tr("{0} שע׳", if (halves % 2 == 0) "${halves / 2}" else "${halves / 2}.5")
    }

    /** Price of a kilo of filament, in the currency of the app's language. */
    val currency get() = if (I18n.english) "$" else "₪"
    val range get() = if (I18n.english) 10f..60f else 40f..200f
    private val key get() = if (I18n.english) "filament_usd" else "filament_ils"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun perKg(ctx: Context) = prefs(ctx).getFloat(key, if (I18n.english) 20f else 80f)
    fun setPerKg(ctx: Context, v: Float) = prefs(ctx).edit().putFloat(key, v).apply()
}
