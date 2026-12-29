package com.triposr.mobile

import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turns a model into another look: cubes, toy bricks with studs, or large flat facets. All start
 * from how full each cell of a grid is, so any model works, and the result is always closed.
 */
object Styles {
    enum class Style { PIXELS, BRICKS, FACETS }

    /** [detail] 0..1: how fine. The result keeps the printed size (bricks add their studs). */
    fun apply(mesh: Mesh, style: Style, detail: Float): Mesh {
        val d = detail.coerceIn(0f, 1f)
        val m = Printability.prepare(mesh, mesh.sizeMm ?: Printability.TARGET_MM).mesh
        val t0 = System.nanoTime()
        val out = when (style) {
            Style.PIXELS -> cubes(m, (20 + 44 * d).toInt(), 1f, false)
            Style.BRICKS -> cubes(m, (18 + 32 * d).toInt(), 1.2f, true)
            Style.FACETS -> facets(m, (250 * Math.pow(16.0, d.toDouble())).toInt())
        }
        CrashLog.log("Style $style %.2f: ${m.triangleCount} -> ${out.triangleCount} triangles in %.2fs".format(d, (System.nanoTime() - t0) / 1e9))
        return out
    }

    // ---------------------------------------------------------------- the grid

    /** Cells of [h] across and [hz] up, with one empty cell all around. [full] is 0..1 per cell. */
    internal class Grid(val nx: Int, val ny: Int, val nz: Int, val x0: Float, val y0: Float, val z0: Float, val h: Float, val hz: Float) {
        val full = FloatArray(nx * ny * nz)
        val rgb = FloatArray(nx * ny * nz * 3)
        fun at(x: Int, y: Int, z: Int) = (z * ny + y) * nx + x
    }

    /** Measures [m] (print space, closed) on a grid with [res] cells along its longest side. */
    internal fun grid(m: Mesh, res: Int, tall: Float, fine: Int): Grid {
        val p = m.positions
        val lo = FloatArray(3) { Float.MAX_VALUE }; val hi = FloatArray(3) { -Float.MAX_VALUE }
        for (i in p.indices) { lo[i % 3] = min(lo[i % 3], p[i]); hi[i % 3] = max(hi[i % 3], p[i]) }
        val h = max(hi[0] - lo[0], max(hi[1] - lo[1], (hi[2] - lo[2]) / tall)) / res; val hz = h * tall
        fun n(c: Int, s: Float) = max(1, ceil((hi[c] - lo[c]) / s - 0.02f).toInt()) + 2
        val nx = n(0, h); val ny = n(1, h); val nz = n(2, hz)
        // Centered across, and standing on the floor.
        val g = Grid(nx, ny, nz, (lo[0] + hi[0]) / 2 - nx * h / 2, (lo[1] + hi[1]) / 2 - ny * h / 2, lo[2] - hz, h, hz)
        fill(m, g, fine); color(m, g)
        return g
    }

    /** How full each cell is: vertical lines, [fine] × [fine] per cell, cut by the surface into inside and outside. */
    private fun fill(m: Mesh, g: Grid, fine: Int) {
        val p = m.positions; val w = g.nx * fine; val d = g.ny * fine; val s = g.h / fine
        val first = IntArray(w * d) { -1 }
        val next = IntList(1 shl 16); val zs = FloatList(1 shl 16); val up = IntList(1 shl 16)
        // Where the edge a-b passes the line y, the same whichever triangle asks.
        val hit = FloatArray(2)
        fun cross(a: Int, b: Int, y: Float) {
            val (i, j) = if (p[a * 3 + 1] < p[b * 3 + 1] || p[a * 3 + 1] == p[b * 3 + 1] && a < b) a to b else b to a
            val k = (y - p[i * 3 + 1]) / (p[j * 3 + 1] - p[i * 3 + 1])
            hit[0] = p[i * 3] + k * (p[j * 3] - p[i * 3]); hit[1] = p[i * 3 + 2] + k * (p[j * 3 + 2] - p[i * 3 + 2])
        }
        for (t in 0 until m.triangleCount) {
            val v = intArrayOf(m.indices[t * 3], m.indices[t * 3 + 1], m.indices[t * 3 + 2])
            val ya = p[v[0] * 3 + 1]; val yb = p[v[1] * 3 + 1]; val yc = p[v[2] * 3 + 1]
            val turn = (p[v[1] * 3] - p[v[0] * 3]) * (yc - ya) - (yb - ya) * (p[v[2] * 3] - p[v[0] * 3])
            if (turn == 0f) continue
            val from = max(0, ceil((min(ya, min(yb, yc)) - g.y0) / s - 0.5f).toInt()); val to = min(d - 1, floor((max(ya, max(yb, yc)) - g.y0) / s - 0.5f).toInt())
            for (row in from..to) {
                val y = g.y0 + (row + 0.5f) * s
                var x1 = 0f; var z1 = 0f; var x2 = 0f; var z2 = 0f; var n = 0
                for (e in 0..2) {
                    val a = v[e]; val b = v[(e + 1) % 3]
                    if ((p[a * 3 + 1] <= y) == (p[b * 3 + 1] <= y)) continue
                    cross(a, b, y)
                    if (n++ == 0) { x1 = hit[0]; z1 = hit[1] } else { x2 = hit[0]; z2 = hit[1] }
                }
                if (n < 2 || x1 == x2) continue
                if (x1 > x2) { val x = x1; x1 = x2; x2 = x; val z = z1; z1 = z2; z2 = z }
                val c0 = max(0, ceil((x1 - g.x0) / s - 0.5f).toInt())
                var col = c0
                while (col < w) {
                    val x = g.x0 + (col + 0.5f) * s
                    if (x >= x2) break
                    if (x >= x1) {
                        val i = row * w + col
                        next.add(first[i]); first[i] = zs.size
                        zs.add(z1 + (x - x1) / (x2 - x1) * (z2 - z1)); up.add(if (turn > 0) 1 else 0)
                    }
                    col++
                }
            }
        }
        val link = next.toArray(); val dir = up.toArray()
        val part = 1f / (fine * fine)
        for (i in first.indices) {
            var k = first[i]; if (k < 0) continue
            val hits = ArrayList<Pair<Float, Int>>()
            while (k >= 0) { hits += zs[k] to dir[k]; k = link[k] }
            hits.sortBy { it.first }
            val cell = i / w / fine * g.nx + i % w / fine
            var wind = 0
            for (j in 0 until hits.size - 1) {
                wind += if (hits[j].second == 0) 1 else -1   // a face looking down is an entrance from below
                if (wind <= 0) continue
                val a = (hits[j].first - g.z0) / g.hz; val b = (hits[j + 1].first - g.z0) / g.hz
                for (z in max(0, a.toInt())..min(g.nz - 1, b.toInt())) {
                    val f = min(b, z + 1f) - max(a, z.toFloat())
                    if (f > 0) g.full[z * g.nx * g.ny + cell] += f * part
                }
            }
        }
    }

    /** The surface's color in every cell it passes, spread to the rest from the nearest. */
    private fun color(m: Mesh, g: Grid) {
        val p = m.positions; val c = m.colors; val n = IntArray(g.full.size)
        val queue = IntArray(n.size); var tail = 0
        fun put(x: Float, y: Float, z: Float, r: Float, gr: Float, b: Float) {
            val i = g.at(((x - g.x0) / g.h).toInt().coerceIn(0, g.nx - 1), ((y - g.y0) / g.h).toInt().coerceIn(0, g.ny - 1), ((z - g.z0) / g.hz).toInt().coerceIn(0, g.nz - 1))
            if (n[i]++ == 0) queue[tail++] = i
            g.rgb[i * 3] += r; g.rgb[i * 3 + 1] += gr; g.rgb[i * 3 + 2] += b
        }
        for (t in 0 until m.triangleCount) {
            val a = m.indices[t * 3] * 3; val b = m.indices[t * 3 + 1] * 3; val e = m.indices[t * 3 + 2] * 3
            // Large triangles are sampled at several points, so no cell they pass is missed by much.
            val long = max(abs(p[a] - p[b]) + abs(p[a + 1] - p[b + 1]) + abs(p[a + 2] - p[b + 2]), abs(p[a] - p[e]) + abs(p[a + 1] - p[e + 1]) + abs(p[a + 2] - p[e + 2]))
            val k = ceil(long / g.h * 1.5f).toInt().coerceIn(1, 24)
            for (i in 0 until k) for (j in 0 until k - i) {
                val u = (i + 1 / 3f) / k; val v = (j + 1 / 3f) / k; val w = 1 - u - v
                put(p[a] * w + p[b] * u + p[e] * v, p[a + 1] * w + p[b + 1] * u + p[e + 1] * v, p[a + 2] * w + p[b + 2] * u + p[e + 2] * v,
                    c[a] * w + c[b] * u + c[e] * v, c[a + 1] * w + c[b + 1] * u + c[e + 1] * v, c[a + 2] * w + c[b + 2] * u + c[e + 2] * v)
            }
        }
        for (k in 0 until tail) { val i = queue[k]; for (ch in 0..2) g.rgb[i * 3 + ch] /= n[i].toFloat() }
        var head = 0
        val layer = g.nx * g.ny
        while (head < tail) {
            val i = queue[head++]; val x = i % g.nx; val y = i / g.nx % g.ny; val z = i / layer
            fun go(ok: Boolean, j: Int) { if (ok && n[j] == 0) { n[j] = 1; System.arraycopy(g.rgb, i * 3, g.rgb, j * 3, 3); queue[tail++] = j } }
            go(x > 0, i - 1); go(x < g.nx - 1, i + 1); go(y > 0, i - g.nx); go(y < g.ny - 1, i + g.nx); go(z > 0, i - layer); go(z < g.nz - 1, i + layer)
        }
    }

    // ---------------------------------------------------------------- cubes and bricks

    private fun cubes(m: Mesh, res: Int, tall: Float, studs: Boolean): Mesh {
        val g = grid(m, res, tall, 4)
        val on = BooleanArray(g.full.size) { g.full[it] >= 0.35f }
        fun cell(x: Int, y: Int, z: Int) = x in 0 until g.nx && y in 0 until g.ny && z in 0 until g.nz && on[g.at(x, y, z)]
        // Two cubes that meet only along an edge can't be printed (or closed): one more fills the corner.
        val steps = arrayOf(intArrayOf(1, 0, 0), intArrayOf(0, 1, 0), intArrayOf(0, 0, 1))
        var again = true; var rounds = 0
        while (again && rounds++ < 20) {
            again = false
            for (z in 0 until g.nz) for (y in 0 until g.ny) for (x in 0 until g.nx) for (s in 0..2) {
                val a = steps[s]; val b = steps[(s + 1) % 3]
                val x2 = x + a[0] + b[0]; val y2 = y + a[1] + b[1]; val z2 = z + a[2] + b[2]
                if (x2 >= g.nx || y2 >= g.ny || z2 >= g.nz) continue
                val i = g.at(x, y, z); val j = g.at(x + a[0], y + a[1], z + a[2]); val k = g.at(x + b[0], y + b[1], z + b[2]); val l = g.at(x2, y2, z2)
                if (on[i] && on[l] && !on[j] && !on[k]) { on[if (g.full[j] >= g.full[k]) j else k] = true; again = true }
                else if (!on[i] && !on[l] && on[j] && on[k]) { on[if (g.full[i] >= g.full[l]) i else l] = true; again = true }
            }
        }
        dropSpecks(on, g)
        val pos = FloatList(1 shl 14); val col = FloatList(1 shl 14); val tri = IntList(1 shl 14)
        val shade = FloatArray(3)
        fun corner(x: Float, y: Float, z: Float): Int { pos.add(x); pos.add(y); pos.add(z); for (c in 0..2) col.add(shade[c]); return pos.size / 3 - 1 }
        fun quad(a: Int, b: Int, c: Int, d: Int) { tri.add(a); tri.add(b); tri.add(c); tri.add(a); tri.add(c); tri.add(d) }
        val rim = g.h * 0.3f; val rise = g.h * 0.2f
        for (z in 0 until g.nz) for (y in 0 until g.ny) for (x in 0 until g.nx) {
            if (!cell(x, y, z)) continue
            // Each cube (or brick of two) is a touch lighter or darker, so they can be told apart.
            val id = if (studs) ((x + z % 2) / 2 * 73856093) xor (y * 19349663) xor (z * 83492791) else (x * 73856093) xor (y * 19349663) xor (z * 83492791)
            val k = 1f + (((id * -0x61c88647) ushr 24) / 255f - 0.5f) * 0.09f
            val i = g.at(x, y, z)
            for (c in 0..2) shade[c] = (g.rgb[i * 3 + c] * k).coerceIn(0f, 1f)
            val xa = g.x0 + x * g.h; val xb = g.x0 + (x + 1) * g.h; val ya = g.y0 + y * g.h; val yb = g.y0 + (y + 1) * g.h
            val za = g.z0 + z * g.hz; val zb = g.z0 + (z + 1) * g.hz
            if (!cell(x - 1, y, z)) quad(corner(xa, ya, za), corner(xa, ya, zb), corner(xa, yb, zb), corner(xa, yb, za))
            if (!cell(x + 1, y, z)) quad(corner(xb, ya, za), corner(xb, yb, za), corner(xb, yb, zb), corner(xb, ya, zb))
            if (!cell(x, y - 1, z)) quad(corner(xa, ya, za), corner(xb, ya, za), corner(xb, ya, zb), corner(xa, ya, zb))
            if (!cell(x, y + 1, z)) quad(corner(xa, yb, za), corner(xa, yb, zb), corner(xb, yb, zb), corner(xb, yb, za))
            if (!cell(x, y, z - 1)) quad(corner(xa, ya, za), corner(xa, yb, za), corner(xb, yb, za), corner(xb, ya, za))
            if (cell(x, y, z + 1)) continue
            if (!studs) { quad(corner(xa, ya, zb), corner(xb, ya, zb), corner(xb, yb, zb), corner(xa, yb, zb)); continue }
            // The top around the stud, then its side and its lid.
            val cx = (xa + xb) / 2; val cy = (ya + yb) / 2
            fun ring(h: Float) = IntArray(SIDES) { j -> val a = 2 * Math.PI * (j - SIDES / 8.0) / SIDES; corner(cx + (rim * cos(a)).toFloat(), cy + (rim * sin(a)).toFloat(), h) }
            val foot = ring(zb)
            val sq = intArrayOf(corner(xb, yb, zb), corner(xa, yb, zb), corner(xa, ya, zb), corner(xb, ya, zb))
            for (q in 0..3) {
                val from = q * SIDES / 4
                for (j in from until from + SIDES / 4) { tri.add(sq[q]); tri.add(foot[(j + 1) % SIDES]); tri.add(foot[j]) }
                tri.add(sq[q]); tri.add(sq[(q + 1) % 4]); tri.add(foot[(from + SIDES / 4) % SIDES])
            }
            val a = ring(zb); val b = ring(zb + rise); val lid = ring(zb + rise); val mid = corner(cx, cy, zb + rise)
            for (j in 0 until SIDES) { val n = (j + 1) % SIDES; quad(a[j], a[n], b[n], b[j]); tri.add(mid); tri.add(lid[j]); tri.add(lid[n]) }
        }
        return Heightfield.toViewer(pos.toArray(), col.toArray(), tri.toArray())
    }

    private const val SIDES = 16

    /** Cubes hanging in the air by themselves go, unless they are a real part. */
    private fun dropSpecks(on: BooleanArray, g: Grid) {
        val seen = BooleanArray(on.size); val parts = ArrayList<IntArray>(); val layer = g.nx * g.ny
        for (s in on.indices) {
            if (!on[s] || seen[s]) continue
            val part = IntList(); val stack = ArrayDeque<Int>(); stack.addLast(s); seen[s] = true
            while (stack.isNotEmpty()) {
                val i = stack.removeLast(); part.add(i)
                val x = i % g.nx; val y = i / g.nx % g.ny; val z = i / layer
                fun go(ok: Boolean, j: Int) { if (ok && on[j] && !seen[j]) { seen[j] = true; stack.addLast(j) } }
                go(x > 0, i - 1); go(x < g.nx - 1, i + 1); go(y > 0, i - g.nx); go(y < g.ny - 1, i + g.nx); go(z > 0, i - layer); go(z < g.nz - 1, i + layer)
            }
            parts += part.toArray()
        }
        val most = parts.maxOfOrNull { it.size } ?: return
        for (q in parts) if (q.size < most * 0.02f) for (i in q) on[i] = false
    }

    // ---------------------------------------------------------------- facets

    private fun facets(m: Mesh, target: Int): Mesh {
        val g = grid(m, 72, 1f, 2)
        // The surface where the cells are half full, on a cube of points as SurfaceNets wants it.
        val n = max(g.nx, max(g.ny, g.nz)) + 2; val r = (n - 1) * g.h / 2
        val field = FloatArray(n * n * n) { -0.5f }
        for (z in 0 until g.nz) for (y in 0 until g.ny) for (x in 0 until g.nx) field[((x + 1) * n + y + 1) * n + z + 1] = g.full[g.at(x, y, z)].coerceIn(0f, 1f) - 0.5f
        val net = SurfaceNets.extract(field, n, r)
        if (net.triangleCount == 0) throw IllegalStateException(tr("הדגם דק מדי לסגנון הזה"))
        // From the net's cube back to the grid's millimetres: point 1 is the middle of cell 0.
        val pos = FloatArray(net.positions.size) { i -> net.positions[i] + r - g.h / 2 + when (i % 3) { 0 -> g.x0; 1 -> g.y0; else -> g.z0 } }
        val (p, t) = Collapse(pos, net.indices).run(target)
        // Every facet has corners of its own: flat light and one color.
        val fp = FloatArray(t.size * 3); val fc = FloatArray(t.size * 3)
        for (f in 0 until t.size / 3) {
            val mid = FloatArray(3)
            for (e in 0..2) for (c in 0..2) { val x = p[t[f * 3 + e] * 3 + c]; fp[(f * 3 + e) * 3 + c] = x; mid[c] += x / 3 }
            val i = g.at(((mid[0] - g.x0) / g.h).toInt().coerceIn(0, g.nx - 1), ((mid[1] - g.y0) / g.h).toInt().coerceIn(0, g.ny - 1), ((mid[2] - g.z0) / g.hz).toInt().coerceIn(0, g.nz - 1))
            for (e in 0..2) System.arraycopy(g.rgb, i * 3, fc, (f * 3 + e) * 3, 3)
        }
        return Heightfield.toViewer(fp, fc, IntArray(t.size) { it })
    }

    /**
     * Joins the edge that changes the shape least, over and over (Garland and Heckbert's error
     * quadrics), only where the surface stays closed and no facet turns over.
     */
    internal class Collapse(private val pos: FloatArray, private val idx: IntArray) {
        private val nv = pos.size / 3
        private val q = Array(nv) { DoubleArray(10) }
        private val around = Array(nv) { HashSet<Int>(8) }
        private val alive = BooleanArray(idx.size / 3) { true }
        private val gone = BooleanArray(nv)
        private val stamp = IntArray(nv)
        private class Edge(val a: Int, val b: Int, val cost: Double, val x: Double, val y: Double, val z: Double, val sa: Int, val sb: Int)
        private val heap = PriorityQueue<Edge>(1024) { a, b -> a.cost.compareTo(b.cost) }

        private fun normal(a: DoubleArray, b: DoubleArray, c: DoubleArray): DoubleArray {
            val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]; val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
            return doubleArrayOf(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx)
        }
        private fun at(v: Int) = doubleArrayOf(pos[v * 3].toDouble(), pos[v * 3 + 1].toDouble(), pos[v * 3 + 2].toDouble())
        private fun near(v: Int): Set<Int> { val s = HashSet<Int>(); for (t in around[v]) for (e in 0..2) { val o = idx[t * 3 + e]; if (o != v) s += o }; return s }

        private fun err(k: DoubleArray, x: Double, y: Double, z: Double) = k[0] * x * x + 2 * k[1] * x * y + 2 * k[2] * x * z + 2 * k[3] * x +
            k[4] * y * y + 2 * k[5] * y * z + 2 * k[6] * y + k[7] * z * z + 2 * k[8] * z + k[9]

        private fun offer(a: Int, b: Int) {
            val k = DoubleArray(10) { q[a][it] + q[b][it] }
            val pa = at(a); val pb = at(b)
            val det = k[0] * (k[4] * k[7] - k[5] * k[5]) - k[1] * (k[1] * k[7] - k[5] * k[2]) + k[2] * (k[1] * k[5] - k[4] * k[2])
            val tries = arrayListOf(pa, pb, DoubleArray(3) { (pa[it] + pb[it]) / 2 })
            val len = sqrt((0..2).sumOf { (pa[it] - pb[it]) * (pa[it] - pb[it]) })
            if (abs(det) > 1e-9) {
                val bx = -k[3]; val by = -k[6]; val bz = -k[8]
                val s = doubleArrayOf((bx * (k[4] * k[7] - k[5] * k[5]) - k[1] * (by * k[7] - k[5] * bz) + k[2] * (by * k[5] - k[4] * bz)) / det,
                    (k[0] * (by * k[7] - k[5] * bz) - bx * (k[1] * k[7] - k[5] * k[2]) + k[2] * (k[1] * bz - by * k[2])) / det,
                    (k[0] * (k[4] * bz - by * k[5]) - k[1] * (k[1] * bz - by * k[2]) + bx * (k[1] * k[5] - k[4] * k[2])) / det)
                // Far from the edge it is a spike, not a better corner.
                if ((0..2).sumOf { val d = s[it] - tries[2][it]; d * d } < 4 * len * len) tries += s
            }
            val best = tries.minBy { err(k, it[0], it[1], it[2]) }
            // A little weight on length keeps flat areas from turning into needles.
            heap += Edge(a, b, max(0.0, err(k, best[0], best[1], best[2])) + 1e-4 * len * len * len, best[0], best[1], best[2], stamp[a], stamp[b])
        }

        private fun allowed(e: Edge): Boolean {
            val na = near(e.a); val nb = near(e.b)
            if (na.count { it in nb } != 2) return false
            val to = doubleArrayOf(e.x, e.y, e.z)
            for ((v, other) in listOf(e.a to e.b, e.b to e.a)) for (t in around[v]) {
                val c = IntArray(3) { idx[t * 3 + it] }
                if (other in c) continue
                val before = normal(at(c[0]), at(c[1]), at(c[2]))
                val now = normal(if (c[0] == v) to else at(c[0]), if (c[1] == v) to else at(c[1]), if (c[2] == v) to else at(c[2]))
                val dot = (0..2).sumOf { before[it] * now[it] }; val l = sqrt((0..2).sumOf { before[it] * before[it] }) * sqrt((0..2).sumOf { now[it] * now[it] })
                if (l < 1e-12 || dot < 0.25 * l) return false
            }
            return true
        }

        fun run(target: Int): Pair<FloatArray, IntArray> {
            var left = alive.size
            for (t in alive.indices) {
                val c = IntArray(3) { idx[t * 3 + it] }
                val n = normal(at(c[0]), at(c[1]), at(c[2])); val l = sqrt((0..2).sumOf { n[it] * n[it] })
                for (v in c) around[v] += t
                if (l < 1e-12) continue
                val a = n[0] / l; val b = n[1] / l; val g = n[2] / l; val p = at(c[0]); val d = -(a * p[0] + b * p[1] + g * p[2])
                val k = doubleArrayOf(a * a, a * b, a * g, a * d, b * b, b * g, b * d, g * g, g * d, d * d)
                for (v in c) for (i in 0..9) q[v][i] += k[i] * l
            }
            for (v in 0 until nv) for (o in near(v)) if (v < o) offer(v, o)
            while (left > target) {
                val e = heap.poll() ?: break
                if (gone[e.a] || gone[e.b] || stamp[e.a] != e.sa || stamp[e.b] != e.sb || !allowed(e)) continue
                pos[e.a * 3] = e.x.toFloat(); pos[e.a * 3 + 1] = e.y.toFloat(); pos[e.a * 3 + 2] = e.z.toFloat()
                for (i in 0..9) q[e.a][i] += q[e.b][i]
                for (t in around[e.b].toList()) {
                    val c = (0..2).map { idx[t * 3 + it] }
                    if (e.a in c) { alive[t] = false; left--; for (v in c) around[v] -= t }
                    else { for (i in 0..2) if (idx[t * 3 + i] == e.b) idx[t * 3 + i] = e.a; around[e.a] += t }
                }
                gone[e.b] = true; stamp[e.a]++
                for (o in near(e.a)) offer(e.a, o)
            }
            val map = IntArray(nv) { -1 }; val out = FloatList(); val tri = IntList()
            for (t in alive.indices) if (alive[t]) for (i in 0..2) {
                val v = idx[t * 3 + i]
                if (map[v] < 0) { map[v] = out.size / 3; for (c in 0..2) out.add(pos[v * 3 + c]) }
                tri.add(map[v])
            }
            return out.toArray() to tri.toArray()
        }
    }
}
