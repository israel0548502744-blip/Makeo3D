package com.triposr.mobile

import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

object TestShapes {
    /** A standing figure with legs, arms and a rough skin, dense like a real reconstruction. */
    fun figure(res: Int): Mesh {
        val r = 1f; val step = 2 * r / (res - 1)
        fun capsule(x: Float, y: Float, z: Float, ax: Float, ay: Float, bx: Float, by: Float, rad: Float): Float {
            val dx = bx - ax; val dy = by - ay
            val k = (((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy + 1e-9f)).coerceIn(0f, 1f)
            val ex = x - ax - k * dx; val ey = y - ay - k * dy
            return rad - sqrt(ex * ex + ey * ey + z * z)
        }
        val f = FloatArray(res * res * res) { i ->
            val x = -r + i / (res * res) * step; val y = -r + i / res % res * step; val z = -r + i % res * step
            val d = max(max(capsule(x, y, z, 0f, 0.62f, 0f, 0.62f, 0.2f), capsule(x, y, z, 0f, 0.3f, 0f, -0.1f, 0.24f)),
                max(max(capsule(x, y, z, -0.13f, -0.2f, -0.16f, -0.75f, 0.11f), capsule(x, y, z, 0.13f, -0.2f, 0.16f, -0.75f, 0.11f)),
                    max(capsule(x, y, z, -0.2f, 0.3f, -0.6f, 0.5f, 0.07f), capsule(x, y, z, 0.2f, 0.3f, 0.6f, 0.5f, 0.07f))))
            d + 0.004f * sin(x * 60) * sin(y * 55) * sin(z * 50)
        }
        return SurfaceNets.extract(f, res, r)
    }
}
