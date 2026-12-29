package com.triposr.mobile

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Changes a finished model for printing: stands it on a plate with a name, or cuts it into parts
 * that fit a small printer and join with pins. Both start from the repaired, print-ready copy
 * ([Printability.prepare]): millimetres, Z up, front toward -y.
 */
object PrintTools {
    /** Denser models are simplified first: the cut outlines are triangulated in quadratic time. */
    private const val MAX_TRIANGLES = 400_000

    private fun solid(m: Mesh, baseCutMm: Float): Mesh {
        val light = if (m.triangleCount <= MAX_TRIANGLES) m
            else MeshTools.simplify(m, (1f - MAX_TRIANGLES.toFloat() / m.triangleCount).coerceAtMost(0.9f))
        return Printability.prepare(light, m.sizeMm ?: Printability.TARGET_MM, baseCutMm).mesh
    }

    private class Box(p: FloatArray) {
        val lo = FloatArray(3) { Float.MAX_VALUE }; val hi = FloatArray(3) { -Float.MAX_VALUE }
        init { for (i in p.indices) { val c = i % 3; if (p[i] < lo[c]) lo[c] = p[i]; if (p[i] > hi[c]) hi[c] = p[i] } }
        fun size(c: Int) = hi[c] - lo[c]
        fun mid(c: Int) = (lo[c] + hi[c]) / 2
    }

    // ---------------------------------------------------------------- base with a name

    /** The model standing on a rounded plate; [text] is raised on the plate, in front of the model. */
    fun onBase(mesh: Mesh, text: String, baseCutMm: Float = 0f): Mesh {
        val m = solid(mesh, baseCutMm)
        val p = m.positions
        val all = Box(p)
        val size = max(all.size(0), max(all.size(1), all.size(2)))
        // The footprint is what stands near the ground; raised arms don't widen the plate.
        val low = Box(FloatList().also { f ->
            for (v in 0 until p.size / 3) if (p[v * 3 + 2] < all.size(2) * 0.15f) { f.add(p[v * 3]); f.add(p[v * 3 + 1]); f.add(p[v * 3 + 2]) }
        }.toArray())
        val margin = (size * 0.05f).coerceIn(2.5f, 8f)
        val thick = (size * 0.045f).coerceIn(3f, 7f)
        val name = text.trim()
        val letter = if (name.isEmpty()) 0f else (size * 0.09f).coerceIn(5f, 18f)
        val strip = if (name.isEmpty()) 0f else letter * 1.35f
        // Wide enough to hold the model up: at least 60% of its full width and depth.
        val w = max(low.size(0) + 2 * margin, all.size(0) * 0.6f)
        val back = max(low.size(1) + 2 * margin, all.size(1) * 0.6f)
        var cell = max(0.3f, max(w, back + strip) / 420f)
        var wide = w
        var mask: Templates.Mask? = null
        if (name.isNotEmpty()) {
            // A long name may widen the plate up to a third; past that the letters shrink.
            wide = max(w, min(w * 1.35f, Creations.textMask(name, (letter * 1.4f / cell).toInt()).cropped().w * cell + 2 * margin))
            cell = max(cell, wide / 420f)
            mask = Crafts.fitText(name, letter, wide - 2 * margin, cell)
        }
        val s = Crafts.Sheet((wide / cell).roundToInt() + 2, ((back + strip) / cell).roundToInt() + 2, cell)
        val r = min(margin * 1.5f, min(wide, back + strip) / 3) / cell
        val iw = s.w - 2f; val ih = s.h - 2f
        for (i in s.top.indices) {
            val x = i % s.w - 1f; val y = i / s.w - 1f
            if (x < 0 || y < 0 || x > iw - 1 || y > ih - 1) continue
            val dx = max(0f, max(r - x, x - (iw - 1 - r))); val dy = max(0f, max(r - y, y - (ih - 1 - r)))
            if (dx * dx + dy * dy <= r * r) s.top[i] = thick
        }
        mask?.let { s.raiseCentered(it, s.w / 2, s.h - 1 - ((strip * 0.5f + margin * 0.35f) / cell).roundToInt(), 1.2f) }
        val plate = s.done().first

        // Back from viewer space to the model's millimetres, the back area centred under the feet.
        val k = plate.sizeMm!! / Box(plate.positions).let { max(it.size(0), max(it.size(1), it.size(2))) }
        val q = FloatArray(plate.positions.size)
        for (v in 0 until plate.vertexCount) {
            q[v * 3] = plate.positions[v * 3] * k; q[v * 3 + 1] = -plate.positions[v * 3 + 2] * k; q[v * 3 + 2] = plate.positions[v * 3 + 1] * k
        }
        val b = Box(q)
        val sink = min(1.5f, thick * 0.4f)
        val ox = low.mid(0) - b.mid(0); val oy = low.mid(1) + back / 2 - b.hi[1]; val oz = -b.lo[2] - thick + sink
        for (v in 0 until q.size / 3) { q[v * 3] += ox; q[v * 3 + 1] += oy; q[v * 3 + 2] += oz }
        val nv = p.size / 3
        return Heightfield.toViewer(p + q, m.colors + plate.colors, m.indices + IntArray(plate.indices.size) { plate.indices[it] + nv })
    }

    /**
     * The model as a game piece: on a round foot [footMm] wide, [heightMm] tall with it, and not
     * much wider than it, so it stands in its square. At most about [triangles] triangles.
     */
    fun onFoot(mesh: Mesh, heightMm: Float, footMm: Float, triangles: Int): Mesh {
        val light = if (mesh.triangleCount <= triangles) mesh
            else MeshTools.simplify(mesh, (1f - triangles.toFloat() / mesh.triangleCount).coerceAtMost(0.97f))
        val m = Printability.prepare(light, 100f, 1.5f).mesh
        val all = Box(m.positions)
        val thick = 5f; val sink = 1.2f
        val k = min((heightMm - thick + sink) / all.size(2), footMm * 1.35f / max(all.size(0), all.size(1)))
        // It stands on its feet, not on the middle of its outstretched arms.
        val low = Box(FloatList().also { f ->
            for (v in 0 until m.vertexCount) if (m.positions[v * 3 + 2] < all.lo[2] + all.size(2) * 0.15f) for (c in 0..2) f.add(m.positions[v * 3 + c])
        }.toArray())
        val p = FloatArray(m.positions.size) { i -> when (i % 3) {
            0 -> (m.positions[i] - low.mid(0)) * k
            1 -> (m.positions[i] - low.mid(1)) * k
            else -> (m.positions[i] - all.lo[2]) * k + thick - sink
        } }
        val r = footMm / 2
        val foot = turned(listOf(0f to r - 0.4f, 0.4f to r, 2.2f to r, 3f to r * 0.92f, thick - 0.4f to r * 0.86f, thick to r * 0.84f), 64)
        val nv = m.vertexCount
        return Heightfield.toViewer(p + foot.first, m.colors + foot.second, m.indices + IntArray(foot.third.size) { foot.third[it] + nv })
    }

    // ---------------------------------------------------------------- parts with pins

    enum class Axis { HEIGHT, WIDTH, DEPTH }

    /** The printed size along [axis] of [r] split into [n]. */
    fun partMm(r: PrintReport, axis: Axis, n: Int) = when (axis) { Axis.HEIGHT -> r.sizeMm[2]; Axis.WIDTH -> r.sizeMm[0]; Axis.DEPTH -> r.sizeMm[1] } / n

    class Parts(val mesh: Mesh, val pins: Int)

    private const val PLAY_MM = 0.15f   // added to the hole's radius, so a printed pin goes in
    private const val PIN_SIDES = 28

    /** [mesh] cut into [n] slices, each laid on its cut face, with loose pins that join them. */
    fun inParts(mesh: Mesh, n: Int, axis: Axis, baseCutMm: Float = 0f): Parts {
        val m = solid(mesh, baseCutMm)
        val src = m.positions
        // The cut direction becomes z (a cyclic swap keeps the faces outward).
        val shift = when (axis) { Axis.HEIGHT -> 0; Axis.WIDTH -> 1; Axis.DEPTH -> 2 }
        val p = FloatArray(src.size) { src[it - it % 3 + (it % 3 + shift) % 3] }
        val box = Box(p)
        val size = max(box.size(0), max(box.size(1), box.size(2)))
        val r = (size * 0.016f).coerceIn(1.5f, 4f)
        val depth = (size * 0.045f).coerceIn(4f, 12f)
        val cuts = (1 until n).map { quietHeight(p, box.lo[2] + box.size(2) * it / n, size * 0.01f) }
        val pegs = cuts.map { z -> pegs(p, m.indices, z, r + PLAY_MM, depth) }
        CrashLog.log("Parts: $n along $axis, pin r=%.1f depth=%.1f, holes per cut ${pegs.map { it.size }}".format(r, depth))

        val solids = ArrayList<Triple<FloatArray, FloatArray, IntArray>>()
        for (i in 0 until n) {
            var q = p; var t = m.indices
            if (i > 0) Printability.cutBelow(q, t, cuts[i - 1], pegs[i - 1], depth).let { q = it.first; t = it.second }
            if (i < n - 1) {
                val u = Printability.cutBelow(over(q), t, -cuts[i], pegs[i].map { Printability.Hole(it.x, -it.y, it.r) }, depth)
                q = over(u.first); t = u.second
            }
            val c = Printability.dropUnused(q, t)
            if (c.second.isEmpty()) continue
            val col = Printability.transferColors(Mesh(p, m.normals, m.colors, m.indices), c.first) { x, y, z, o -> o[0] = x; o[1] = y; o[2] = z }
            // Along the height the lowest part stands as before; on other axes it turns onto its cut.
            solids += Triple(if (i == 0 && axis != Axis.HEIGHT) over(c.first) else c.first, col, c.second)
        }
        val pins = pegs.sumOf { it.size }
        repeat(pins) { solids += pin(r, depth * 2 - 1f) }
        return Parts(onPlate(solids, 6f), pins)
    }

    /** The height near [z] with the fewest corners of the mesh right on it: they would make needle-thin triangles. */
    private fun quietHeight(p: FloatArray, z: Float, reach: Float): Float {
        val near = (0 until p.size / 3).map { p[it * 3 + 2] }.filter { abs(it - z) < reach * 1.1f }
        return (-12..12).map { z + reach * it / 12f }.minBy { h -> near.count { abs(it - h) < 0.01f } * 1000f + abs(h - z) }
    }

    /** Turned over (half a turn around x). */
    private fun over(p: FloatArray) = FloatArray(p.size) { if (it % 3 == 0) p[it] else -p[it] }

    /** A round pin with a slightly narrower tip at both ends, standing up. */
    private fun pin(r: Float, length: Float): Triple<FloatArray, FloatArray, IntArray> {
        return turned(listOf(0f to r * 0.8f, r * 0.4f to r, length - r * 0.4f to r, length to r * 0.8f), PIN_SIDES)
    }

    /** A solid of revolution standing on z = 0: [rings] of height and radius, bottom to top, closed at both ends. */
    private fun turned(rings: List<Pair<Float, Float>>, sides: Int): Triple<FloatArray, FloatArray, IntArray> {
        val length = rings.last().first
        val pos = FloatList(); val tri = IntList()
        for ((z, rr) in rings) for (k in 0 until sides) {
            val a = 2 * Math.PI * k / sides
            pos.add((rr * cos(a)).toFloat()); pos.add((rr * sin(a)).toFloat()); pos.add(z)
        }
        val low = rings.size * sides; val high = low + 1
        pos.add(0f); pos.add(0f); pos.add(0f); pos.add(0f); pos.add(0f); pos.add(length)
        for (k in 0 until sides) {
            val j = (k + 1) % sides
            for (l in 0 until rings.size - 1) {
                val a = l * sides + k; val b = l * sides + j; val c = a + sides; val d = b + sides
                tri.add(a); tri.add(b); tri.add(d); tri.add(a); tri.add(d); tri.add(c)
            }
            tri.add(low); tri.add(j); tri.add(k)
            val top = (rings.size - 1) * sides
            tri.add(high); tri.add(top + k); tri.add(top + j)
        }
        return Triple(pos.toArray(), FloatArray(pos.size) { 0.7f }, tri.toArray())
    }

    /** Gives flat cut faces corners of their own, so they are lit flat instead of blending into the sides. */
    private fun crisp(s: Triple<FloatArray, FloatArray, IntArray>): Triple<FloatArray, FloatArray, IntArray> {
        val (p, col, src) = s
        val b = Box(p); val tri = src.copyOf()
        val pos = FloatList(p.size); val c2 = FloatList(p.size)
        for (x in p) pos.add(x); for (x in col) c2.add(x)
        for (level in floatArrayOf(b.lo[2], b.hi[2])) {
            val copy = HashMap<Int, Int>()
            for (t in 0 until tri.size / 3) {
                if ((0..2).any { abs(p[src[t * 3 + it] * 3 + 2] - level) > 1e-3f }) continue
                for (e in 0..2) { val v = src[t * 3 + e]; tri[t * 3 + e] = copy.getOrPut(v) {
                    for (c in 0..2) { pos.add(p[v * 3 + c]); c2.add(col[v * 3 + c]) }
                    pos.size / 3 - 1
                } }
            }
        }
        return Triple(pos.toArray(), c2.toArray(), tri)
    }

    /** The solids side by side on the bed, in rows about as wide as they are deep. */
    private fun onPlate(shared: List<Triple<FloatArray, FloatArray, IntArray>>, gap: Float): Mesh {
        val solids = shared.map { crisp(it) }
        val boxes = solids.map { Box(it.first) }
        val rowMax = max(boxes.maxOf { it.size(0) }, kotlin.math.sqrt(boxes.sumOf { ((it.size(0) + gap) * (it.size(1) + gap)).toDouble() }).toFloat() * 1.15f)
        val pos = FloatArray(solids.sumOf { it.first.size }); val col = FloatArray(pos.size); val tri = IntArray(solids.sumOf { it.third.size })
        var x = 0f; var y = 0f; var row = 0f; var pi = 0; var ti = 0
        for ((i, s) in solids.withIndex()) {
            val b = boxes[i]
            if (x > 0f && x + b.size(0) > rowMax) { x = 0f; y -= row + gap; row = 0f }
            val first = pi / 3
            for (v in 0 until s.first.size / 3) {
                pos[pi] = s.first[v * 3] - b.lo[0] + x
                pos[pi + 1] = s.first[v * 3 + 1] - b.hi[1] + y
                pos[pi + 2] = s.first[v * 3 + 2] - b.lo[2]
                for (c in 0..2) col[pi + c] = s.second[v * 3 + c]
                pi += 3
            }
            for (t in s.third) tri[ti++] = t + first
            x += b.size(0) + gap; row = max(row, b.size(1))
        }
        return Heightfield.toViewer(pos, col, tri)
    }

    // ---------------------------------------------------------------- many small products on one bed

    /** A common printer bed, with room for the edges. */
    const val BED_MM = 200f

    /**
     * [items] (flat products in viewer space) laid out in reading order on as many beds as they
     * need, [gap] mm apart, so the slicer sees each as an object of its own.
     */
    fun beds(items: List<Mesh>, gap: Float = 6f, maxTriangles: Int = 1_500_000): List<Mesh> {
        class Bed { val pos = ArrayList<FloatArray>(); val col = ArrayList<FloatArray>(); val tri = ArrayList<IntArray>(); var n = 0; var count = 0 }
        val beds = arrayListOf(Bed())
        var x = 0f; var y = 0f; var row = 0f
        for (m in items) {
            val v = Box(m.positions)
            val k = (m.sizeMm ?: Printability.TARGET_MM) / max(v.size(0), max(v.size(1), v.size(2)))
            val w = v.size(0) * k; val d = v.size(2) * k
            if (x > 0f && x + w > BED_MM) { x = 0f; y += row + gap; row = 0f }
            if (beds.last().n > 0 && (y + d > BED_MM || beds.last().count + m.triangleCount > maxTriangles)) { beds += Bed(); x = 0f; y = 0f; row = 0f }
            val bed = beds.last()
            // Viewer space back to millimetres, Z up; the far side of the bed comes first.
            val q = FloatArray(m.positions.size)
            for (i in 0 until m.vertexCount) {
                q[i * 3] = (m.positions[i * 3] - v.lo[0]) * k + x
                q[i * 3 + 1] = -(m.positions[i * 3 + 2] - v.lo[2]) * k - y
                q[i * 3 + 2] = (m.positions[i * 3 + 1] - v.lo[1]) * k
            }
            bed.pos += q; bed.col += m.colors
            val first = bed.n
            bed.tri += IntArray(m.indices.size) { m.indices[it] + first }
            bed.n += m.vertexCount; bed.count += m.triangleCount
            x += w + gap; row = max(row, d)
        }
        return beds.filter { it.n > 0 }.map { b ->
            val pos = FloatArray(b.n * 3); val col = FloatArray(b.n * 3); val tri = IntArray(b.count * 3)
            var p = 0; var t = 0
            for (i in b.pos.indices) {
                b.pos[i].copyInto(pos, p); b.col[i].copyInto(col, p); p += b.pos[i].size
                b.tri[i].copyInto(tri, t); t += b.tri[i].size
            }
            Heightfield.toViewer(pos, col, tri)
        }
    }

    // ---------------------------------------------------------------- where the pins go

    /** The outline of the mesh at height [z]: segments x1, y1, x2, y2, solid on their left. */
    private fun section(p: FloatArray, tris: IntArray, z: Float): FloatArray {
        val out = FloatList()
        val xs = FloatArray(4)
        for (t in 0 until tris.size / 3) {
            var n = 0; var entersFirst = false
            for (e in 0..2) {
                val a = tris[t * 3 + e] * 3; val b = tris[t * 3 + (e + 1) % 3] * 3
                val ua = p[a + 2] > z; val ub = p[b + 2] > z
                if (ua == ub || n == 2) continue
                val k = (z - p[a + 2]) / (p[b + 2] - p[a + 2])
                xs[n * 2] = p[a] + k * (p[b] - p[a]); xs[n * 2 + 1] = p[a + 1] + k * (p[b + 1] - p[a + 1])
                if (n == 0) entersFirst = ub
                n++
            }
            if (n < 2) continue
            // Seen from outside the triangle turns left, so going up on the first crossing fixes the direction.
            if (entersFirst) { out.add(xs[2]); out.add(xs[3]); out.add(xs[0]); out.add(xs[1]) }
            else { out.add(xs[0]); out.add(xs[1]); out.add(xs[2]); out.add(xs[3]) }
        }
        return out.toArray()
    }

    private const val GRID = 64

    /** For each point of a grid over [b], how far inside the outline it is (negative = outside). */
    private fun clearance(seg: FloatArray, b: Box): FloatArray {
        val out = FloatArray(GRID * GRID) { -1f }
        val n = seg.size / 4
        for (j in 0 until GRID) for (i in 0 until GRID) {
            val x = b.lo[0] + b.size(0) * (i + 0.5f) / GRID; val y = b.lo[1] + b.size(1) * (j + 0.5f) / GRID
            var wind = 0; var near = Float.MAX_VALUE
            for (s in 0 until n) {
                val x1 = seg[s * 4]; val y1 = seg[s * 4 + 1]; val x2 = seg[s * 4 + 2]; val y2 = seg[s * 4 + 3]
                if ((y1 > y) != (y2 > y) && x < (x2 - x1) * (y - y1) / (y2 - y1) + x1) wind += if (y2 > y1) 1 else -1
                val dx = x2 - x1; val dy = y2 - y1; val l = dx * dx + dy * dy
                val k = if (l < 1e-12f) 0f else (((x - x1) * dx + (y - y1) * dy) / l).coerceIn(0f, 1f)
                val ex = x1 + k * dx - x; val ey = y1 + k * dy - y
                near = min(near, ex * ex + ey * ey)
            }
            if (wind != 0 && n > 0) out[j * GRID + i] = kotlin.math.sqrt(near)
        }
        return out
    }

    /** Up to two holes for the cut at [z], where the material is thick enough on both sides of it. */
    private fun pegs(p: FloatArray, tris: IntArray, z: Float, r: Float, depth: Float): List<Printability.Hole> {
        val b = Box(p)
        val room = FloatArray(GRID * GRID) { Float.MAX_VALUE }
        // At the cut, half way in and past the end of the hole, both ways.
        for (d in floatArrayOf(-depth - 1.2f, -depth / 2, -0.05f, 0.05f, depth / 2, depth + 1.2f)) {
            val c = clearance(section(p, tris, z + d), b)
            for (i in room.indices) room[i] = min(room[i], c[i])
        }
        fun x(i: Int) = b.lo[0] + b.size(0) * (i % GRID + 0.5f) / GRID
        fun y(i: Int) = b.lo[1] + b.size(1) * (i / GRID + 0.5f) / GRID
        fun hole(i: Int) = Printability.Hole(x(i), y(i), r)
        // Every separate piece of the cut (two legs, an arm beside the body) gets a pin of its own.
        val piece = IntArray(room.size) { -1 }
        val pieces = ArrayList<List<Int>>()
        val whole = clearance(section(p, tris, z), b)
        for (s in room.indices) {
            if (whole[s] < 0f || piece[s] >= 0) continue
            val stack = ArrayDeque(listOf(s)); val mine = ArrayList<Int>(); piece[s] = pieces.size
            while (stack.isNotEmpty()) {
                val i = stack.removeLast(); mine += i
                val x = i % GRID; val y = i / GRID
                for (j in intArrayOf(if (x > 0) i - 1 else -1, if (x < GRID - 1) i + 1 else -1, i - GRID, i + GRID))
                    if (j in room.indices && whole[j] >= 0f && piece[j] < 0) { piece[j] = pieces.size; stack.addLast(j) }
            }
            pieces += mine
        }
        val largest = pieces.maxOfOrNull { it.size } ?: return emptyList()
        return pieces.filter { it.size >= 6 }.flatMap { mine ->
            val ok = mine.filter { room[it] >= r + 1.2f }
            when {
                ok.isEmpty() -> emptyList()
                pieces.count { q -> q.size >= largest / 3 } > 1 || mine.size < largest / 3 -> listOf(hole(ok.maxBy { room[it] }))
                else -> twoPins(ok, room, ::x, ::y, r).map { hole(it) }
            }
        }
    }

    private fun twoPins(ok: List<Int>, room: FloatArray, x: (Int) -> Float, y: (Int) -> Float, r: Float): List<Int> {
        // Two pins as far apart as they go stop the parts from turning; with no room, one in the thickest place.
        val roomy = ok.filter { room[it] >= r + 2f }.ifEmpty { ok }
        var best = 0f; var pair: Pair<Int, Int>? = null
        val some = if (roomy.size > 600) roomy.filterIndexed { k, _ -> k % (roomy.size / 600 + 1) == 0 } else roomy
        for (a in some.indices) for (c in a + 1 until some.size) {
            val dx = x(some[a]) - x(some[c]); val dy = y(some[a]) - y(some[c]); val d = dx * dx + dy * dy
            if (d > best) { best = d; pair = some[a] to some[c] }
        }
        val apart = 2 * r + 3f
        return pair?.takeIf { best >= apart * apart }?.let { listOf(it.first, it.second) } ?: listOf(ok.maxBy { room[it] })
    }
}
