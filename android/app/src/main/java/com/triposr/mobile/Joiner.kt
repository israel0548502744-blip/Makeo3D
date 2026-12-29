package com.triposr.mobile

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Two models as one: [b] is placed on [a] and moved until it sits right. Overlapping solids print
 * as one piece (slicers join them). Both keep their own corner colors; the sharp texture of
 * either can't cover the other, so it goes.
 */
class Joiner(private val a: Mesh, private val b: Mesh) {
    enum class Spot { TOP, SIDE, FRONT }

    /** Where [b] stands: its size against [a], its middle and floor in a's space, and its turn in degrees. */
    data class Place(val scale: Float, val x: Float, val y: Float, val z: Float, val turn: Float)

    private class Box(p: FloatArray) {
        val lo = FloatArray(3) { Float.MAX_VALUE }; val hi = FloatArray(3) { -Float.MAX_VALUE }
        init { for (i in p.indices) { val c = i % 3; lo[c] = min(lo[c], p[i]); hi[c] = max(hi[c], p[i]) } }
        fun size(c: Int) = hi[c] - lo[c]
        fun mid(c: Int) = (lo[c] + hi[c]) / 2
        val span get() = max(size(0), max(size(1), size(2)))
    }
    private val ba = Box(a.positions); private val bb = Box(b.positions)
    /** How far the sliders reach. */
    val reach = ba.span
    val low = ba.lo[1]
    val high = ba.hi[1]
    val middleX = ba.mid(0)
    val middleZ = ba.mid(2)

    /** A first place, a little sunk in so that the two hold together. */
    fun at(spot: Spot, scale: Float): Place {
        val k = scale * ba.span / bb.span
        val h = bb.size(1) * k; val w = bb.size(0) * k; val d = bb.size(2) * k
        return when (spot) {
            Spot.TOP -> {
                // On what is highest at the middle, not on a raised arm beside it.
                var top = -Float.MAX_VALUE; val r = max(0.03f * ba.span, min(w, d) * 0.25f)
                for (v in 0 until a.vertexCount) {
                    val x = a.positions[v * 3] - ba.mid(0); val z = a.positions[v * 3 + 2] - ba.mid(2)
                    if (x * x + z * z < r * r) top = max(top, a.positions[v * 3 + 1])
                }
                if (top < ba.lo[1]) top = ba.hi[1]
                Place(scale, ba.mid(0), top - min(h * 0.08f, 0.04f * ba.span), ba.mid(2), 0f)
            }
            Spot.SIDE -> Place(scale, edge(0, 2, d, h) + w * 0.42f, ba.lo[1], ba.mid(2), 0f)
            Spot.FRONT -> Place(scale, ba.mid(0), ba.lo[1], edge(2, 0, w, h) + d * 0.42f, 0f)
        }
    }

    /** How far [a] reaches along [axis] where the other model will stand: at its height and width, not at a raised arm above it. */
    private fun edge(axis: Int, across: Int, width: Float, height: Float): Float {
        var far = -Float.MAX_VALUE
        for (v in 0 until a.vertexCount) if (a.positions[v * 3 + 1] <= ba.lo[1] + height && kotlin.math.abs(a.positions[v * 3 + across] - ba.mid(across)) <= width / 2)
            far = max(far, a.positions[v * 3 + axis])
        return if (far < ba.lo[axis]) ba.hi[axis] else far
    }

    /** The two together, in [a]'s space (for showing while it is moved). */
    fun together(p: Place): Mesh {
        val k = p.scale * ba.span / bb.span
        val c = cos(Math.toRadians(p.turn.toDouble())).toFloat(); val s = sin(Math.toRadians(p.turn.toDouble())).toFloat()
        val na = a.positions.size
        val pos = a.positions.copyOf(na + b.positions.size); val nor = a.normals.copyOf(pos.size)
        for (v in 0 until b.vertexCount) {
            val i = v * 3; val x = (b.positions[i] - bb.mid(0)) * k; val z = (b.positions[i + 2] - bb.mid(2)) * k
            pos[na + i] = x * c + z * s + p.x; pos[na + i + 1] = (b.positions[i + 1] - bb.lo[1]) * k + p.y; pos[na + i + 2] = z * c - x * s + p.z
            val nx = b.normals[i]; val nz = b.normals[i + 2]
            nor[na + i] = nx * c + nz * s; nor[na + i + 1] = b.normals[i + 1]; nor[na + i + 2] = nz * c - nx * s
        }
        val tri = a.indices.copyOf(a.indices.size + b.indices.size)
        for (i in b.indices.indices) tri[a.indices.size + i] = b.indices[i] + a.vertexCount
        return Mesh(pos, nor, a.colors + b.colors, tri)
    }

    /** The finished model: centered, in the size the first one had, with room for what was added. */
    fun done(p: Place): Mesh {
        val m = together(p); val box = Box(m.positions); val k = ba.span / box.span
        val pos = FloatArray(m.positions.size) { (m.positions[it] - box.mid(it % 3)) * k }
        return Mesh(pos, m.normals, m.colors, m.indices).also { it.sizeMm = (a.sizeMm ?: Printability.TARGET_MM) / k }
    }
}
