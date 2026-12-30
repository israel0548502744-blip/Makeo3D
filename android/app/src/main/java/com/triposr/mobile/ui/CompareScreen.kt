package com.triposr.mobile.ui

import com.triposr.mobile.Maker
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.triposr.mobile.AppState
import com.triposr.mobile.CrashLog
import com.triposr.mobile.Generator
import com.triposr.mobile.Mesh
import com.triposr.mobile.MeshTools
import com.triposr.mobile.MeshView
import com.triposr.mobile.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** The same photo as each model built it. Turning one turns the other, so the same side always shows. */
@Composable
fun CompareScreen() {
    val ctx = LocalContext.current
    val pair = Maker.compared
    if (pair.size != 2) { LaunchedEffect(Unit) { AppState.back() }; return }
    // Colors hide shape differences, so the comparison opens without them.
    var colors by remember { mutableStateOf(false) }
    val views = remember { arrayOfNulls<MeshView>(2) }
    val meshes = remember(pair) { mutableStateListOf<Mesh?>(null, null) }
    LaunchedEffect(pair) {
        for (i in 0..1) meshes[i] = AppState.mesh?.takeIf { AppState.project?.id == pair[i].id } ?: withContext(Dispatchers.IO) {
            // One after the other: two dense models loading at once can run out of memory.
            runCatching { MeshTools.load(File(pair[i].dir(ctx), "mesh.bin")) }.onFailure { CrashLog.error("compare", it) }.getOrNull()
        } ?: run { AppState.notice = tr("לא הצלחתי לפתוח את הפרויקט: {0}", pair[i].name); AppState.back(); return@LaunchedEffect }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("השוואה בין המודלים"), onBack = { AppState.back() }) {
            CircleIcon(Icons.Rounded.Palette, tr("צבע"), tint = if (colors) C.Violet else C.Text) { colors = !colors }
        }
        Column(Modifier.weight(1f).padding(horizontal = 20.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (i in 0..1) key(pair[i].id) {
                val p = pair[i]; val m = meshes[i]
                Box(Modifier.fillMaxWidth().weight(1f).glass(RoundedCornerShape(24.dp))) {
                    if (LocalInspectionMode.current) rememberThumb(p)?.let { Image(it.asImageBitmap(), null, modifier = Modifier.fillMaxSize().padding(40.dp)) }
                    else if (m == null) CircularProgressIndicator(Modifier.size(28.dp).align(Alignment.Center), color = C.Violet, strokeWidth = 2.dp)
                    else AndroidView(
                        factory = { MeshView(it).also { v ->
                            views[i] = v
                            views[1 - i]?.let { o -> v.partner = o; o.partner = v }
                        } },
                        modifier = Modifier.fillMaxSize(),
                        update = { v -> v.setMesh(m); v.setOptions(colors, false, true, true, false) },
                        onRelease = { it.onPause(); views[i] = null; views[1 - i]?.partner = null },
                    )
                    Column(Modifier.align(Alignment.TopStart).padding(12.dp).glass(RoundedCornerShape(14.dp), strong = true).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(ModelInfo.title(if (p.group == "sg") Generator.TRIPOSG else Generator.TRIPOSR), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(tr("{0} שנ׳", p.seconds.roundToInt()) + " · " + tr("{0} פוליגונים", shortCount(p.triangles)), color = C.Sub, fontSize = 12.sp)
                    }
                    SoftButton(tr("בחר בזה"), Modifier.align(Alignment.BottomEnd).padding(12.dp).width(130.dp), Icons.Rounded.Check, enabled = m != null) {
                        m?.let { Maker.chooseCompared(p, it) }
                    }
                }
            }
        }
    }
}
