package com.triposr.mobile.ui

import com.triposr.mobile.Maker
import com.triposr.mobile.PhotoInput
import com.triposr.mobile.Gallery
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.AppState
import com.triposr.mobile.Capabilities
import com.triposr.mobile.Creations
import com.triposr.mobile.ModelStore
import com.triposr.mobile.Project
import com.triposr.mobile.Screen
import com.triposr.mobile.tr
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Home, in four blocks and nothing twice: what needs attention (only when something does), what the
 * app does best, everything that can be made, and the latest projects.
 */
@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val status = rememberModelStatus()
    val npuStatus = rememberModelStatus(ModelStore.NPU)
    LaunchedEffect(status, npuStatus) {
        if (status is ModelStore.Status.Ready && npuStatus !is ModelStore.Status.Downloading && !Capabilities.probed(ctx)) startProbe(ctx)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Spacer(Modifier.height(4.dp))
        HomeHeader(Modifier.padding(horizontal = 20.dp))
        Attention()
        Showcase()

        BlockTitle(tr("מה ניצור היום?"))
        Column(Modifier.padding(horizontal = 20.dp).tourTarget("cards"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            class Tile(val icon: ImageVector, val label: String, val tint: Color, val open: () -> Unit)
            val tiles = listOf(Tile(Icons.Rounded.Edit, tr("ציור ופיסול"), C.Violet) { Catalog.sculpt.open() }) +
                Category.entries.map { c -> Tile(c.icon, c.label, c.color) { AppState.openCategory(c.name) } } +
                Tile(Icons.Rounded.GridView, tr("כל היצירות"), C.Sub) { AppState.openCategory("") }
            for (row in tiles.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (t in row) ToolTile(t.icon, t.label, t.tint, Modifier.weight(1f), t.open)
            }
        }

        if (Gallery.projects.isNotEmpty()) {
            BlockTitle(tr("המשך מאיפה שעצרת"), tr("הכל ({0})", Gallery.projects.size)) { AppState.navigateRoot(Screen.Projects) }
            LazyRow(Modifier.fillMaxWidth().tourTarget("recent"), contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(Gallery.projects.take(8), key = { it.id }) { p -> ProjectThumb(p, Modifier.width(168.dp)) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Things that need attention, only when there is something to say; each can be closed. */
@Composable
private fun Attention() {
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CrashCard()
        AppState.notice?.let { NoticeCard(it) { AppState.notice = null } }
        UpdateCard(dismissible = true)
        JobCard()
    }
}

/** The logo and name, with the search one tap away. */
@Composable
private fun HomeHeader(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Logo(44)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Sculpzy", color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(tr("הכול קורה בטלפון שלך"), color = C.Sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        CircleIcon(Icons.Rounded.Search, tr("חיפוש")) { AppState.openCategory("") }
    }
}

/** One group of things to make: icon and name, the same size as its neighbours. */
@Composable
fun ToolTile(icon: ImageVector, label: String, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.height(112.dp).glass(RoundedCornerShape(20.dp)).pressable(onClick = onClick).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        IconTile(icon, 44.dp, tint)
        Spacer(Modifier.height(10.dp))
        Text(label, color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            maxLines = 2, lineHeight = 16.sp, overflow = TextOverflow.Ellipsis)
    }
}

private class Slide(val eyebrow: String, val title: String, val text: String, val button: String,
                    val art: Int, val open: () -> Unit)

/** A few big cards to swipe through: what the app does best. */
@Composable
private fun Showcase() {
    val slides = remember {
        listOf(
            Slide(tr("תמונה לתלת־ממד"), tr("דגם תלת־ממד מלא מתמונה אחת"),
                tr("מצלמים חפץ, והבינה המלאכותית בונה אותו מכל הצדדים."), tr("בחר תמונה"), 0) { Maker.startNew() },
            Slide(tr("ציור ופיסול"), tr("מפסלים באצבע, כמו בחימר"),
                tr("מתחילים מקובייה, כדור או ציור, ומעצבים במגע."), tr("התחל לפסל"), 1) { Catalog.sculpt.open() },
            Slide(tr("שם וטקסט"), tr("מחזיק מפתחות עם השם שלך"),
                tr("כותבים שם, בוחרים צורה, ומדפיסים."), tr("צור מחזיק"), 2) { AppState.openExtra(Creations.Kind.NAME) },
        )
    }
    val pager = rememberPagerState { slides.size }
    Column(Modifier.tourTarget("hero"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp) { i ->
            SlideCard(slides[i])
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            for (k in slides.indices) Box(Modifier.padding(horizontal = 3.dp).height(6.dp).width(if (k == pager.currentPage) 18.dp else 6.dp)
                .clip(CircleShape).background(if (k == pager.currentPage) C.Violet else C.veil(0x26)))
        }
    }
}

@Composable
private fun SlideCard(s: Slide) {
    Box(Modifier.fillMaxWidth().height(216.dp).glass(RoundedCornerShape(24.dp)).pressable(onClick = s.open)
        .background(Brush.horizontalGradient(listOf(Color(0x336F56F8), Color(0x08A24DF0))))) {
        // The picture sits on the far side, next to the words.
        Box(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.42f).fillMaxSize()) {
            when (s.art) {
                0 -> WireModel(Modifier.fillMaxSize().padding(8.dp))
                1 -> WireModel(Modifier.fillMaxSize().padding(12.dp), cube = true)
                else -> KeyringPicture("Sculpzy", com.triposr.mobile.Templates.TagStyle.OUTLINE,
                    Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 50.dp))
            }
        }
        Column(Modifier.fillMaxWidth(0.62f).fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(s.eyebrow, color = C.Violet, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(s.title, color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp, maxLines = 3)
            Text(s.text, color = C.Sub, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2)
            Spacer(Modifier.weight(1f))
            Text(s.button, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(ButtonShape).background(C.Primary).padding(horizontal = 18.dp, vertical = 10.dp))
        }
    }
}

/**
 * A slowly turning glowing wireframe (a geodesic ball or a cube) on a floor of light: the
 * "a model is being built" picture of the showcase.
 */
@Composable
private fun WireModel(modifier: Modifier, cube: Boolean = false) {
    val angle = if (LocalAnimations.current) {
        val t = rememberInfiniteTransition(label = "wire")
        val a by t.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart), label = "turn")
        a
    } else 0.6f
    val (verts, edges) = remember(cube) { if (cube) cubeShape() else ballShape() }
    val lineA = Color(0xFF6F56F8); val lineB = if (C.dark) Color(0xFFC4A6FF) else Color(0xFFA24DF0)
    Canvas(modifier) {
        val c = Offset(size.width / 2, size.height * 0.46f)
        val r = size.minDimension * 0.36f
        // Floor: a glowing ellipse and a few rings.
        drawOval(Brush.radialGradient(listOf(Color(0x667C5CFF), Color.Transparent), Offset(c.x, c.y + r * 1.15f), r * 1.3f),
            Offset(c.x - r * 1.3f, c.y + r * 0.85f), Size(r * 2.6f, r * 0.6f))
        val ca = cos(angle); val sa = sin(angle); val tilt = 0.42f; val ct = cos(tilt); val st = sin(tilt)
        val pts = verts.map { v ->
            val x = v[0] * ca + v[2] * sa; val z = -v[0] * sa + v[2] * ca
            val y = v[1] * ct - z * st; val zz = v[1] * st + z * ct
            Triple(c.x + x * r, c.y - y * r, zz)
        }
        for ((a, b) in edges) {
            val p = pts[a]; val q = pts[b]
            val front = ((p.third + q.third) / 2 + 1f) / 2f  // 0 back .. 1 front
            val col = if (front > 0.5f) lineB else lineA
            drawLine(col.copy(alpha = 0.16f * (0.4f + front)), Offset(p.first, p.second), Offset(q.first, q.second), 6f, StrokeCap.Round)
            drawLine(col.copy(alpha = 0.35f + 0.6f * front), Offset(p.first, p.second), Offset(q.first, q.second), 2.2f, StrokeCap.Round)
        }
        val dot = if (C.dark) Color.White else lineB
        for (p in pts) drawCircle(dot.copy(alpha = 0.35f + 0.5f * ((p.third + 1f) / 2f)), 3.2f, Offset(p.first, p.second))
    }
}

/** An icosahedron split once: a round, even net of lines. */
private fun ballShape(): Pair<List<FloatArray>, List<Pair<Int, Int>>> {
    val g = ((1 + sqrt(5.0)) / 2).toFloat()
    val base = listOf(floatArrayOf(-1f, g, 0f), floatArrayOf(1f, g, 0f), floatArrayOf(-1f, -g, 0f), floatArrayOf(1f, -g, 0f),
        floatArrayOf(0f, -1f, g), floatArrayOf(0f, 1f, g), floatArrayOf(0f, -1f, -g), floatArrayOf(0f, 1f, -g),
        floatArrayOf(g, 0f, -1f), floatArrayOf(g, 0f, 1f), floatArrayOf(-g, 0f, -1f), floatArrayOf(-g, 0f, 1f))
    val faces = listOf(intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11),
        intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
        intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9),
        intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1))
    val verts = base.map { norm(it) }.toMutableList()
    val mid = HashMap<Long, Int>()
    fun middle(a: Int, b: Int): Int {
        val key = minOf(a, b).toLong() * 1000 + maxOf(a, b)
        return mid.getOrPut(key) {
            val p = verts[a]; val q = verts[b]
            verts.add(norm(floatArrayOf((p[0] + q[0]) / 2, (p[1] + q[1]) / 2, (p[2] + q[2]) / 2))); verts.size - 1
        }
    }
    val edges = HashSet<Pair<Int, Int>>()
    fun edge(a: Int, b: Int) { edges.add(minOf(a, b) to maxOf(a, b)) }
    for (f in faces) {
        val ab = middle(f[0], f[1]); val bc = middle(f[1], f[2]); val ca = middle(f[2], f[0])
        for (t in listOf(intArrayOf(f[0], ab, ca), intArrayOf(f[1], bc, ab), intArrayOf(f[2], ca, bc), intArrayOf(ab, bc, ca))) {
            edge(t[0], t[1]); edge(t[1], t[2]); edge(t[2], t[0])
        }
    }
    return verts to edges.toList()
}

/** A cube with each face split in a 3×3 grid, like a block of clay ready to shape. */
private fun cubeShape(): Pair<List<FloatArray>, List<Pair<Int, Int>>> {
    val s = 0.72f
    val verts = ArrayList<FloatArray>(); val edges = ArrayList<Pair<Int, Int>>()
    val steps = listOf(-s, -s / 3, s / 3, s)
    // Lines along each axis on the cube's surface.
    for (axis in 0..2) for (u in steps) for (v in steps) {
        if (u != -s && u != s && v != -s && v != s) continue
        val a = FloatArray(3); val b = FloatArray(3)
        val o1 = (axis + 1) % 3; val o2 = (axis + 2) % 3
        a[axis] = -s; b[axis] = s; a[o1] = u; b[o1] = u; a[o2] = v; b[o2] = v
        verts.add(a); verts.add(b); edges.add(verts.size - 2 to verts.size - 1)
    }
    return verts to edges
}

private fun norm(v: FloatArray): FloatArray {
    val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
    return floatArrayOf(v[0] / l, v[1] / l, v[2] / l)
}

/** A block's name on Home, with a link to all of it when there is more. */
@Composable
private fun BlockTitle(title: String, more: String? = null, onMore: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (more != null) Text(more, color = C.Violet, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(CircleShape).pressable(onClick = onMore).padding(horizontal = 8.dp, vertical = 6.dp))
    }
}

/** A model being made, or one that just finished, one tap away. */
@Composable
private fun JobCard() {
    val job = Maker.job ?: return
    val running = Maker.isRunning
    if (!running && !(job.done)) return
    Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp))
        .pressable { if (running) AppState.navigate(Screen.Processing) else Maker.showResult() }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(C.Sink)) {
            (PhotoInput.framed ?: PhotoInput.input)?.let {
                Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (running) Icons.Rounded.ViewInAr else Icons.Rounded.CheckCircle, null,
                    tint = if (running) C.Violet else C.Green, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (running) { val all = job.number + com.triposr.mobile.PhotoQueue.items.size; if (all > 1) tr("יוצר מודל {0} מתוך {1}", job.number, all) else tr("יוצר מודל…") }
                    else if (job.total > 1) tr("{0} מודלים מוכנים!", job.total - job.failed) else tr("המודל מוכן!"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            if (running) GlowBar(job.overall, Modifier.fillMaxWidth())
            Text(if (running) job.status else tr("לחץ לצפייה"), color = C.Sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What kind of thing a project is, for its card. */
fun projectKind(p: Project): String = when {
    p.kind == "SCULPT" -> tr("ציור ופיסול")
    p.kind == "CHESS" -> tr("שח אישי")
    p.kind == "PARTS" -> tr("חלקים להדפסה")
    p.group != "craft" -> tr("תמונה לתלת־ממד")
    else -> runCatching { Creations.Kind.valueOf(p.kind).label }.getOrDefault(tr("יצירה"))
}

/** When a project was made: "today", "yesterday" or the date. */
fun projectDate(p: Project): String {
    val day = 24 * 3_600_000L
    val zone = java.util.TimeZone.getDefault()
    fun dayOf(t: Long) = Math.floorDiv(t + zone.getOffset(t), day)
    return when (dayOf(System.currentTimeMillis()) - dayOf(p.created)) {
        0L -> tr("היום")
        1L -> tr("אתמול")
        else -> java.text.SimpleDateFormat("d.M.yy", java.util.Locale.ROOT).format(java.util.Date(p.created))
    }
}

/** "130K" style counts. */
fun shortCount(n: Int): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000f)
    n >= 1_000 -> "${n / 1000}K"
    else -> n.toString()
}

/** The faint floor grid behind a model's picture on its card. */
@Composable
fun FloorGrid(modifier: Modifier) {
    val line = C.veil(0x16)
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val horizon = h * 0.42f
        for (i in 0..7) {
            val t = i / 7f
            val y = horizon + (h - horizon) * t * t
            drawLine(line, Offset(0f, y), Offset(w, y), 1.5f)
        }
        for (i in -6..6) {
            val x = w / 2 + i * w / 10f
            drawLine(line, Offset(w / 2 + i * w / 40f, horizon), Offset(x + i * w / 6f, h), 1.5f)
        }
    }
}
