package com.triposr.mobile

import android.graphics.Bitmap
import android.graphics.Color
import com.triposr.mobile.Templates.Mask
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A drawing on paper as a puffy toy in its own colors. The photo is evened out first (a page is
 * never lit the same all over), what is not paper is the drawing, and what its lines enclose is
 * the body: thick where the drawing is wide, thin at the arms, round at the edges.
 */
object Toy {
    private const val SAMPLES = 300

    /** The drawing found on a page: its pixels as if evenly lit, and its body. */
    class Found(val w: Int, val h: Int, val px: IntArray, val body: Mask)

    fun make(src: Bitmap, text: String, o: Creations.Options): Pair<Mesh, Bitmap> {
        val f = find(src)
        val b = f.body.bounds()!!
        val cell = o.sizeMm / max(b[2] - b[0] + 1, b[3] - b[1] + 1)
        val pad = 2
        val s = Crafts.Sheet(b[2] - b[0] + 1 + 2 * pad, b[3] - b[1] + 1 + 2 * pad, cell)
        val rgb = IntArray(s.w * s.h).also { s.rgb = it }
        val inside = Mask(s.w, s.h, BooleanArray(s.w * s.h) { f.body[it % s.w - pad + b[0], it / s.w - pad + b[1]] })
        val puff = puff(inside, (o.sizeMm * 0.1f).coerceIn(3f, 11f) / cell)
        val edge = 0.9f  // mm of straight side, so the rim is not a knife
        val high = edge + (puff.maxOrNull() ?: 0f) * cell
        for (i in s.top.indices) if (inside.cells[i]) {
            val t = edge + puff[i] * cell
            if (o.alt) { s.top[i] = high + t; s.bot[i] = high - t } else s.top[i] = edge + t
            rgb[i] = f.px[(i / s.w - pad + b[1]) * f.w + i % s.w - pad + b[0]] or (0xFF shl 24)
        }
        val (flat, thumb) = s.done()
        if (!o.alt) return flat to thumb
        // Standing up, facing the front, on a plate that holds it.
        val p = flat.positions
        val up = FloatArray(p.size) { when (it % 3) { 0 -> p[it]; 1 -> -p[it + 1]; else -> p[it - 1] } }
        val standing = Mesh(up, MeshTools.normals(up, flat.indices), flat.colors, flat.indices).also { it.sizeMm = flat.sizeMm }
        return PrintTools.onBase(standing, text, baseCutMm = (o.sizeMm * 0.015f).coerceIn(0.8f, 2f)) to thumb
    }

    /** How far the body swells at each sample (in samples): a quarter circle [r] wide from the edge in. */
    private fun puff(m: Mask, r: Float): FloatArray {
        val d = Templates.distanceOutside(Mask(m.w, m.h, BooleanArray(m.cells.size) { !m.cells[it] }))
        val round = FloatArray(d.size) { if (!m.cells[it]) 0f else { val k = 1 - min(d[it] / r, 1f); r * sqrt(1 - k * k) } }
        // The ridge along the middle of narrow parts becomes round.
        val n = (r * 0.3f).roundToInt().coerceIn(1, 8)
        var a = round
        repeat(2) { a = blur(a, m.w, m.h, n) }
        // The blur lifts the rim into a wall: there the quarter circle stays.
        return FloatArray(a.size) { min(a[it], round[it]) }
    }

    private fun blur(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        fun pass(src: FloatArray, len: Int, lines: Int, at: (Int, Int) -> Int): FloatArray {
            val out = FloatArray(src.size)
            for (l in 0 until lines) {
                var sum = 0f
                for (k in -r..r) sum += src[at(l, k.coerceIn(0, len - 1))]
                for (i in 0 until len) {
                    out[at(l, i)] = sum / (2 * r + 1)
                    sum += src[at(l, (i + r + 1).coerceAtMost(len - 1))] - src[at(l, (i - r).coerceAtLeast(0))]
                }
            }
            return out
        }
        return pass(pass(a, w, h) { l, i -> l * w + i }, h, w) { l, i -> i * w + l }
    }

    // ---------------------------------------------------------------- finding the drawing

    fun find(src: Bitmap): Found {
        val k = SAMPLES.toFloat() / max(src.width, src.height)
        val w = (src.width * k).toInt().coerceAtLeast(16); val h = (src.height * k).toInt().coerceAtLeast(16)
        // Halved step by step: one big step skips pixels, and thin lines come out dashed.
        var small = src
        while (small.width >= w * 2 && small.height >= h * 2) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
        val px = IntArray(w * h).also { Bitmap.createScaledBitmap(small, w, h, true).getPixels(it, 0, w, 0, 0, w, h) }
        for (i in px.indices) if (Color.alpha(px[i]) < 128) px[i] = Color.WHITE
        val even = evenLight(px, w, h)
        val ink = BooleanArray(w * h) {
            val c = even[it]
            val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
            val hi = max(r, max(g, b)); val lo = min(r, min(g, b))
            hi < 190 || (hi - lo) > hi * 0.2f
        }
        dropRuling(even, ink, w, h)
        // The table around the page, its shadow and fingers come in from the edge of the photo.
        val all = ink.copyOf()
        dropFromEdge(ink, w, h)
        // A drawing that reaches the edge itself is better than none.
        val lines = Mask(w, h, if (ink.count { it } >= 60) ink else all)
        if (lines.count() < 60) throw IllegalStateException(tr("לא מצאתי ציור על הדף. צלם מלמעלה, באור טוב, כשהציור ממלא את התמונה."))
        // A line that does not quite meet leaves the body open: close gaps, no wider than it takes.
        val tries = floatArrayOf(0.006f, 0.012f, 0.02f, 0.032f).map { body(lines, it * SAMPLES) }
        val most = tries.maxOf { it.count() }
        val body = tries.first { it.count() >= most * 0.8f }
        if (body.count() < 200) throw IllegalStateException(tr("לא מצאתי ציור על הדף. צלם מלמעלה, באור טוב, כשהציור ממלא את התמונה."))
        return Found(w, h, even, body)
    }

    /** The biggest shape the [lines] make once gaps up to twice [r] are closed, filled in. */
    private fun body(lines: Mask, r: Float): Mask {
        val pad = r.toInt() + 2
        val wide = Templates.fillHoles(Templates.dilate(lines.padded(pad), r))
        val out = Templates.distanceOutside(Mask(wide.w, wide.h, BooleanArray(wide.cells.size) { !wide.cells[it] }))
        val back = Mask(lines.w, lines.h, BooleanArray(lines.w * lines.h) { out[(it / lines.w + pad) * wide.w + it % lines.w + pad] > r })
        // Whiskers thinner than a millimetre or so would not print.
        return Templates.largest(back)
    }

    /**
     * Takes the printed lines or squares of a notebook page off [ink], and off [px] so the toy is
     * not striped. They are what is thin, pale and straight, many times over in one direction.
     */
    private fun dropRuling(px: IntArray, ink: BooleanArray, w: Int, h: Int) {
        val dark = IntArray(px.size) { 250 - min(Color.red(px[it]), min(Color.green(px[it]), Color.blue(px[it]))) }
        // Filled areas are thick: pale or not, they are drawing.
        val some = Mask(w, h, BooleanArray(px.size) { dark[it] > 18 })
        val deep = Templates.distanceOutside(Mask(w, h, BooleanArray(px.size) { !some.cells[it] }))
        val thick = Templates.dilate(Mask(w, h, BooleanArray(px.size) { some.cells[it] && deep[it] > 2.5f }), 2.5f)
        val pale = BooleanArray(px.size) { some.cells[it] && !thick.cells[it] && dark[it] < 130 }
        val clean = px.indices.filter { dark[it] <= 18 }
        if (clean.isEmpty()) return
        val paper = Color.rgb(clean.map { Color.red(px[it]) }.average().roundToInt(), clean.map { Color.green(px[it]) }.average().roundToInt(), clean.map { Color.blue(px[it]) }.average().roundToInt())
        val reach = SAMPLES / 15
        for (down in listOf(false, true)) {
            var best = IntList()
            for (slant in -14..14 step 2) {
                val s = kotlin.math.tan(slant * Math.PI / 180).toFloat()
                val found = IntList()
                for (i in px.indices) {
                    if (!pale[i]) continue
                    val x = i % w; val y = i / w
                    var hit = 0; var seen = 0
                    for (t in -reach..reach) {
                        val across = (t * s).roundToInt()
                        val u = if (down) x + across else x + t; val v = if (down) y + t else y + across
                        if (u !in 1 until w - 1 || v !in 1 until h - 1) continue
                        val at = v * w + u; val side = if (down) 1 else w
                        // The pen crossing a printed line hides it: that says nothing.
                        if (thick.cells[at] || dark[at] >= 130) continue
                        seen++
                        if (pale[at] || pale[at - side] || pale[at + side]) hit++
                    }
                    if (seen > reach && hit > seen * 0.85f) found.add(i)
                }
                if (found.size > best.size) best = found
            }
            if (best.size < SAMPLES * 2) continue
            val rows = best.toArray()
            val usual = rows.map { dark[it] }.sorted()[rows.size / 2]
            for (i in rows) {
                val x = i % w; val y = i / w
                for (o in -1..1) {
                    val u = if (down) x + o else x; val v = if (down) y else y + o
                    if (u !in 0 until w || v !in 0 until h) continue
                    val at = v * w + u
                    if (thick.cells[at] || dark[at] > usual * 1.7f + 12) continue
                    ink[at] = false
                    px[at] = paper
                }
            }
        }
    }

    private fun dropFromEdge(ink: BooleanArray, w: Int, h: Int) {
        val stack = ArrayDeque<Int>()
        fun push(i: Int) { if (ink[i]) { ink[i] = false; stack.addLast(i) } }
        for (x in 0 until w) { push(x); push((h - 1) * w + x) }
        for (y in 0 until h) { push(y * w); push(y * w + w - 1) }
        while (stack.isNotEmpty()) {
            val i = stack.removeLast(); val x = i % w; val y = i / w
            if (x > 0) push(i - 1); if (x < w - 1) push(i + 1); if (y > 0) push(i - w); if (y < h - 1) push(i + w)
        }
    }

    /** Every channel divided by the paper's brightness around it, so the paper is white everywhere. */
    private fun evenLight(px: IntArray, w: Int, h: Int): IntArray {
        val n = 10  // squares along each side
        val lum = Heightfield.luminance(px)
        val paper = Array(3) { FloatArray(n * n) }
        for (gy in 0 until n) for (gx in 0 until n) {
            // A window wider than its square: a big dark patch still has paper around it.
            val x0 = ((gx - 1) * w / n).coerceAtLeast(0); val x1 = ((gx + 2) * w / n).coerceAtMost(w)
            val y0 = ((gy - 1) * h / n).coerceAtLeast(0); val y1 = ((gy + 2) * h / n).coerceAtMost(h)
            val at = ArrayList<Int>()
            for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) at += y * w + x
            at.sortByDescending { lum[it] }
            val top = at.subList(at.size / 20, at.size / 5 + 1)
            paper[0][gy * n + gx] = top.map { Color.red(px[it]) }.average().toFloat()
            paper[1][gy * n + gx] = top.map { Color.green(px[it]) }.average().toFloat()
            paper[2][gy * n + gx] = top.map { Color.blue(px[it]) }.average().toFloat()
        }
        // Where the brightest thing around is clearly not paper (a filled area), use the page as a whole.
        val page = FloatArray(3) { c -> paper[c].sorted()[n * n * 3 / 4] }
        for (i in 0 until n * n) if ((0..2).any { paper[it][i] < page[it] * 0.55f }) for (c in 0..2) paper[c][i] = page[c]
        fun light(c: Int, x: Int, y: Int): Float {
            val fx = ((x + 0.5f) * n / w - 0.5f).coerceIn(0f, n - 1f); val fy = ((y + 0.5f) * n / h - 0.5f).coerceIn(0f, n - 1f)
            val ix = fx.toInt().coerceAtMost(n - 2); val iy = fy.toInt().coerceAtMost(n - 2); val ax = fx - ix; val ay = fy - iy
            val p = paper[c]
            return (p[iy * n + ix] * (1 - ax) + p[iy * n + ix + 1] * ax) * (1 - ay) + (p[(iy + 1) * n + ix] * (1 - ax) + p[(iy + 1) * n + ix + 1] * ax) * ay
        }
        return IntArray(w * h) {
            val x = it % w; val y = it / w; val c = px[it]
            fun ch(v: Int, k: Int) = (v * 250f / light(k, x, y).coerceAtLeast(20f)).toInt().coerceIn(0, 255)
            Color.rgb(ch(Color.red(c), 0), ch(Color.green(c), 1), ch(Color.blue(c), 2))
        }
    }
}
