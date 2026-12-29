package com.triposr.mobile

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tan

/** How far the camera must stand for a whole model to stay in the picture. */
object Framing {
    /** The viewer's vertical field of view, in degrees. */
    const val FOV = 40f

    /**
     * The smallest camera distance at which [mesh], tilted by [pitch] and turned all the way round,
     * stays inside the picture. [aspect] is width by height; [side], [top] and [bottom] are the
     * shares of the half width and half height it may use.
     */
    fun distance(mesh: Mesh, aspect: Float, pitch: Float, side: Float = 0.92f, top: Float = 0.9f, bottom: Float = 0.9f): Float {
        val n = mesh.vertexCount
        if (n == 0 || !(aspect > 0f)) return 2.4f
        val t = tan(FOV / 2 * PI / 180).toFloat()
        val cp = cos(pitch * PI / 180).toFloat(); val sp = sin(pitch * PI / 180).toFloat()
        val p = mesh.positions
        val step = max(1, n / 4000)
        var d = 0f
        for (a in 0 until 24) {
            val c = cos(a * PI / 12).toFloat(); val s = sin(a * PI / 12).toFloat()
            var v = 0
            while (v < n) {
                val x0 = p[v * 3]; val y0 = p[v * 3 + 1]; val z0 = p[v * 3 + 2]
                val x = c * x0 + s * z0; val z1 = -s * x0 + c * z0
                val y = cp * y0 - sp * z1; val z = sp * y0 + cp * z1
                d = max(d, z + max(abs(x) / (t * aspect * side), if (y > 0) y / (t * top) else -y / (t * bottom)))
                v += step
            }
        }
        return d.coerceIn(1.4f, 8f)
    }
}
