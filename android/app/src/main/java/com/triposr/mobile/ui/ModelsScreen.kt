package com.triposr.mobile.ui

import com.triposr.mobile.Maker
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.triposr.mobile.AppState
import com.triposr.mobile.Backend
import com.triposr.mobile.Capabilities
import com.triposr.mobile.CrashLog
import com.triposr.mobile.DeviceTier
import com.triposr.mobile.Extras
import com.triposr.mobile.Generator
import com.triposr.mobile.ModelStore
import com.triposr.mobile.NpuPack
import com.triposr.mobile.Settings
import com.triposr.mobile.Support
import com.triposr.mobile.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How the two photo-to-3D models are presented, the same everywhere: TripoSG is the main one, TripoSR the fast one. */
object ModelInfo {
    fun title(g: Generator) = when (g) { Generator.TRIPOSG -> tr("המודל הראשי"); Generator.TRIPOSR -> tr("המודל המהיר") }
    fun line(g: Generator) = when (g) {
        Generator.TRIPOSG -> tr("צורה חדה ומדויקת · כדקה וחצי")
        Generator.TRIPOSR -> tr("דגם צבעוני תוך כמה שניות")
    }
    fun size(g: Generator) = when (g) {
        Generator.TRIPOSG -> tr("כ־2.7GB")
        Generator.TRIPOSR -> if (NpuPack.chip() != null) tr("כ־0.9GB") else tr("כ־1.7GB")
    }
    fun icon(g: Generator) = when (g) { Generator.TRIPOSG -> Icons.Rounded.ViewInAr; Generator.TRIPOSR -> Icons.Rounded.Bolt }

    /** The models this phone can run (or already has), the main one first. */
    fun possible(ctx: Context, advice: DeviceTier.Advice): List<Generator> =
        listOf(Generator.TRIPOSG, Generator.TRIPOSR).filter { it != Generator.TRIPOSG || advice.sgPossible || it.ready(ctx) }

    /** What to download first on this phone. */
    fun recommended(advice: DeviceTier.Advice): Generator =
        if (advice.sgPossible && advice.tier != DeviceTier.Tier.WEAK) Generator.TRIPOSG else Generator.TRIPOSR
}

/** The size of a pack on its way down or on the phone: "1.7GB", "320MB". */
fun sizeText(bytes: Long): String = if (bytes >= 1L shl 30) "%.1fGB".format(bytes / (1024f * 1024f * 1024f)) else "${maxOf(1, bytes shr 20)}MB"

/**
 * One model on one card, with the one thing that can be done with it now: download, follow the
 * download, or (when it is here) see that it is ready. [extra] is for the models screen.
 */
@Composable
fun ModelTile(g: Generator, recommended: Boolean, modifier: Modifier = Modifier, extra: @Composable () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val raw = rememberModelStatus(g.pack)
    // TripoSR also runs from its CPU/GPU backup alone.
    val status = if (raw !is ModelStore.Status.Downloading && g.ready(ctx)) ModelStore.Status.Ready else raw
    var error by remember { mutableStateOf<String?>(null) }
    fun download() {
        error = null
        scope.launch {
            runCatching { ModelStore.startDownload(ctx, g.pack) }.onFailure {
                CrashLog.error("model download ${g.pack.key}", it)
                error = if (it is ModelStore.UserError) it.message else tr("לא הצלחתי להתחיל הורדה: {0}", it.message)
            }
        }
    }
    Column(modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(ModelInfo.icon(g), 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(ModelInfo.title(g), color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (recommended) Chip(tr("מומלץ"), C.Green)
                }
                Text(ModelInfo.line(g), color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        when (status) {
            ModelStore.Status.Ready -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.CheckCircle, null, tint = C.Green, modifier = Modifier.size(18.dp))
                Text(tr("מותקן") + " · ${g.label} · " + sizeText(ModelStore.sizeOnDisk(ctx, g.pack)), color = C.Sub, fontSize = 13.sp)
            }
            is ModelStore.Status.Downloading -> {
                DownloadLine(status) { ModelStore.cancel(ctx, g.pack) }
                WifiWait(status, g.pack)
            }
            else -> {
                if (status is ModelStore.Status.Failed) Text(status.message, color = C.Red, fontSize = 13.sp)
                val label = if (status is ModelStore.Status.Failed) tr("נסה שוב") else tr("הורד") + " · " + ModelInfo.size(g)
                if (recommended) GradientButton(label, Modifier.fillMaxWidth(), Icons.Rounded.CloudDownload) { download() }
                else SoftButton(label, Modifier.fillMaxWidth(), Icons.Rounded.CloudDownload) { download() }
            }
        }
        error?.let { Text(it, color = C.Red, fontSize = 13.sp) }
        extra()
    }
}

/** A download's bar, how far it is, and an X that stops it. */
@Composable
fun DownloadLine(status: ModelStore.Status.Downloading, onCancel: () -> Unit) {
    val part = status.done.toFloat() / status.total.coerceAtLeast(1)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("מוריד {0}%", (part * 100).toInt()) + " · ${sizeText(status.done)} / ${sizeText(status.total)}", color = C.Text, fontSize = 13.sp)
            GlowBar(part, Modifier.fillMaxWidth())
        }
        CloseX(onCancel)
    }
}

/**
 * Asked for only when a photo is about to become a model and there is no model to do it: what to
 * download, with an X for "not now". Nothing about models is shown before that.
 */
@Composable
fun ModelNeededCard(wanted: Generator, options: List<Generator>, advice: DeviceTier.Advice, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(C.Bg).verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("קודם מורידים מודל"), color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            CloseX(onClose)
        }
        Text(tr("פעם אחת בלבד. אחר כך הכול עובד בלי אינטרנט. אפשר לסגור, ההורדה ממשיכה ברקע."), color = C.Sub, fontSize = 14.sp, lineHeight = 20.sp)
        for (g in options.sortedByDescending { it == wanted }) ModelTile(g, g == ModelInfo.recommended(advice))
    }
}

@Composable
fun ModelNeededDialog(wanted: Generator, options: List<Generator>, advice: DeviceTier.Advice, onClose: () -> Unit) =
    Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.padding(16.dp)) { ModelNeededCard(wanted, options, advice, onClose) }
    }

/** The models, one card each, then the optional extras and, folded away, the technical part. */
@Composable
fun ModelsScreen() {
    val ctx = LocalContext.current
    val advice = remember { DeviceTier.advice(ctx) }
    val sr = rememberModelStatus()
    val sg = rememberModelStatus(ModelStore.TRIPOSG)
    val backup = rememberModelStatus(ModelStore.FULL)
    val options = remember(sg) { ModelInfo.possible(ctx, advice) }
    val ready = remember(sr, sg, backup) { options.filter { it.ready(ctx) } }
    var chosen by remember(ready) { mutableStateOf(Settings.generator(ctx)) }
    var deleting by remember { mutableStateOf<Generator?>(null) }
    // Files two packs share are counted once.
    val packs = listOf(ModelStore.MAIN, ModelStore.FULL, ModelStore.TRIPOSG).distinct() + Extras.all.map { it.pack }
    val used = remember(sr, sg, backup) {
        runCatching { packs.flatMap { it.files() }.distinct().sumOf { ModelStore.file(ctx, it).length() } }.getOrDefault(0L)
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(tr("מודלים"), onBack = { AppState.back() }, subtitle = if (used > 0) tr("{0} בטלפון · הכול עובד בלי אינטרנט", sizeText(used)) else null)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.tourTarget("models_rec"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (g in options) ModelTile(g, recommended = g == ModelInfo.recommended(advice) && g !in ready) {
                    if (g in ready) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (ready.size > 1) SoftButton(if (g == chosen) tr("ברירת המחדל") else tr("קבע כברירת מחדל"), Modifier.weight(1f),
                                if (g == chosen) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                color = if (g == chosen) C.Violet else C.Text) { chosen = g; Settings.setGenerator(ctx, g) }
                            if (!Maker.isRunning) SoftButton(tr("מחק"), if (ready.size > 1) Modifier.width(110.dp) else Modifier.fillMaxWidth(),
                                Icons.Rounded.Delete, color = C.Red) { deleting = g }
                        }
                    }
                }
            }
            if (!advice.sgPossible && Generator.TRIPOSG !in options) Text(
                if (advice.sgBlockedByRegion) tr("המודל המדויק (TripoSG) עוד לא זמין באזור שלך.")
                else tr("המודל המדויק (TripoSG) בנוי לשבב Snapdragon 8 Elite, ולכן לא זמין בטלפון הזה."),
                color = C.Faint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))

            ExtrasSection()

            Section(title = tr("למתקדמים")) {
                Advanced(tr("המעבדים בטלפון")) { Processors(sr is ModelStore.Status.Ready) }
                if (sr is ModelStore.Status.Ready && NpuPack.chip() != null) { RowDivider(); Advanced(tr("גיבוי למעבד רגיל (CPU / GPU)")) { BackupCard(backup) } }
                if (Generator.TRIPOSG in options && NpuPack.chip() != null) { RowDivider(); Advanced(tr("המודל הראשי: בדיקה וייבוא קבצים")) { SgTools(sg) } }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    deleting?.let { g ->
        AlertDialog(
            onDismissRequest = { deleting = null }, containerColor = C.CardHigh,
            title = { Text(tr("למחוק את {0}?", ModelInfo.title(g)), color = C.Text, fontWeight = FontWeight.Bold) },
            text = { Text(tr("יתפנו {0}. כדי להשתמש בו שוב תצטרך להוריד אותו מחדש. הפרויקטים השמורים נשארים.",
                sizeText(ModelStore.sizeOnDisk(ctx, g.pack))), color = C.Sub, fontSize = 14.sp) },
            confirmButton = { TextButton({
                if (g == Generator.TRIPOSR) { Maker.resetEngine(); ModelStore.delete(ctx); Capabilities.reset(ctx) }
                else ModelStore.delete(ctx, g.pack)
                deleting = null
            }) { Text(tr("מחק"), color = C.Red) } },
            dismissButton = { TextButton({ deleting = null }) { Text(tr("ביטול"), color = C.Sub) } },
        )
    }
}

/** What runs on this phone: NPU, GPU and CPU, with a new check on request. */
@Composable
private fun Processors(modelReady: Boolean) {
    val ctx = LocalContext.current
    var crashTick by remember { mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · ${android.os.Build.SOC_MODEL}" +
            if (Capabilities.isSnapdragon()) " (Snapdragon)" else tr(" (לא Snapdragon — רק CPU)"), color = C.Text, fontSize = 13.sp)
        val results = remember(ProbeUi.tick, crashTick) { Capabilities.results(ctx) }
        for (r in results.values) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(when (r.support) {
                    Support.OK -> C.Green; Support.UNKNOWN -> C.Faint; else -> C.Orange
                }))
                Spacer(Modifier.width(10.dp))
                Text(r.backend.label, color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Chip(r.support.label + if (r.ms > 0) " · %.0f ms".format(r.ms) else "",
                    if (r.support == Support.OK) C.Green else if (r.support == Support.UNKNOWN) C.Sub else C.Orange)
            }
            if (r.detail.isNotEmpty() && r.support != Support.OK) Text(r.detail.take(160), color = C.Sub, fontSize = 12.sp)
        }
        if (ProbeUi.running) Text(ProbeUi.status, color = C.Violet, fontSize = 12.sp)
        SoftButton(if (ProbeUi.running) tr("בודק…") else tr("בדוק שוב את המעבדים"), Modifier.fillMaxWidth(), Icons.Rounded.Bolt,
            enabled = !ProbeUi.running && modelReady) {
            Backend.entries.forEach { AppState.clearCrashed(it) }
            crashTick++
            startProbe(ctx)
        }
    }
}

/** The main model's technical tools: a loading test on the NPU, and installing from files downloaded elsewhere. */
@Composable
private fun SgTools(status: ModelStore.Status) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pack = ModelStore.TRIPOSG
    var err by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val probe = rememberModelStatus(ModelStore.SG_PROBE)
    var probeSize by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { probeSize = runCatching { ModelStore.availableSize(ModelStore.SG_PROBE) }.getOrNull() }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@rememberLauncherForActivityResult
        err = null
        scope.launch {
            importing = tr("בודק את התיקייה…")
            runCatching { ModelStore.importFrom(ctx, pack, tree) { importing = it } }
                .onSuccess { bad ->
                    err = if (bad.isEmpty()) null else tr("חסרים או לא שלמים {0} קבצים: {1}", bad.size, bad.take(4).joinToString()) +
                        if (bad.size > 4) "…" else ""
                }
                .onFailure { CrashLog.error("TripoSG import", it); err = tr("הייבוא נכשל: {0}", it.message) }
            importing = null
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (status is ModelStore.Status.Ready) {
            SoftButton(if (testing) tr("בודק טעינה…") else tr("בדיקת טעינה ל-NPU"), Modifier.fillMaxWidth(), enabled = !testing && !Maker.isRunning) {
                testing = true
                scope.launch {
                    testResult = withContext(Dispatchers.Default) {
                        runCatching { com.triposr.mobile.SgEngine(ctx).use { it.loadTest() } }.getOrElse { tr("הבדיקה נכשלה: {0}", it.message) }
                    }
                    testing = false
                }
            }
            testResult?.let { Text(it + tr("\n(נשמר גם בדוח המלא)"), color = C.Sub, fontSize = 12.sp) }
            when (probe) {
                ModelStore.Status.Ready -> Text(tr("קבצי הבדיקה מותקנים ונכללים בבדיקה"), color = C.Faint, fontSize = 12.sp)
                is ModelStore.Status.Downloading -> DownloadLine(probe) { ModelStore.cancel(ctx, ModelStore.SG_PROBE) }
                else -> SoftButton(tr("הורד קבצי בדיקה") + (probeSize?.let { " · " + sizeText(it) } ?: ""), Modifier.fillMaxWidth(), enabled = probeSize != null) {
                    scope.launch {
                        runCatching { ModelStore.startDownload(ctx, ModelStore.SG_PROBE) }
                            .onFailure { CrashLog.error("TripoSG probe download", it); err = it.message }
                    }
                }
            }
        } else if (importing != null) Text(importing!!, color = C.Sub, fontSize = 13.sp)
        else {
            Text(tr("מעדיף להוריד עם אפליקציית הורדות (למשל 1DM)? העתק את הקישורים, הורד את כל הקבצים לתיקייה אחת ובחר אותה."),
                color = C.Sub, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("העתק קישורים"), Modifier.weight(1f)) {
                    ctx.getSystemService(android.content.ClipboardManager::class.java)
                        .setPrimaryClip(android.content.ClipData.newPlainText("TripoSG", ModelStore.links(pack).joinToString("\n")))
                    Actions.toast(ctx, tr("{0} קישורים הועתקו", pack.files().size))
                }
                SoftButton(tr("ייבוא מתיקייה"), Modifier.weight(1f)) { pickFolder.launch(null) }
            }
        }
        err?.let { Text(it, color = C.Red, fontSize = 13.sp) }
        Text(tr("רישיון: MIT (VAST-AI-Research). חלקים מקוד המודל מבוססים על Tencent Hunyuan."), color = C.Faint, fontSize = 12.sp)
    }
}
