package com.triposr.mobile.ui

import com.triposr.mobile.Maker
import com.triposr.mobile.PhotoInput
import com.triposr.mobile.Gallery
import com.triposr.mobile.tr
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.BuildConfig
import com.triposr.mobile.AppState
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.triposr.mobile.Extras
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Slider
import kotlin.math.roundToInt
import com.triposr.mobile.TripoEngine
import com.triposr.mobile.Backend
import com.triposr.mobile.Capabilities
import com.triposr.mobile.CrashLog
import com.triposr.mobile.Generator
import com.triposr.mobile.ImageIssue
import com.triposr.mobile.ModelStore
import com.triposr.mobile.PhotoQueue
import com.triposr.mobile.Project
import com.triposr.mobile.Quality
import com.triposr.mobile.Screen
import com.triposr.mobile.Settings
import com.triposr.mobile.Stage
import com.triposr.mobile.Support
import com.triposr.mobile.Updater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Polls DownloadManager while visible. */
@Composable
fun rememberModelStatus(pack: com.triposr.mobile.Pack = ModelStore.MAIN): ModelStore.Status {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf(runCatching { ModelStore.status(ctx, pack) }.getOrDefault(ModelStore.Status.Missing)) }
    LaunchedEffect(Unit) {
        while (true) {
            status = runCatching { ModelStore.status(ctx, pack) }.getOrDefault(ModelStore.Status.Missing)
            delay(if (status is ModelStore.Status.Downloading) 600 else 2000)
        }
    }
    return status
}

/** The four main screens. The one on show is lit, icon and word together. */
@Composable
fun BottomNav(current: Screen) {
    val errors = remember(com.triposr.mobile.Health.tick.intValue) { com.triposr.mobile.Health.errorCount() }
    Column(Modifier.fillMaxWidth().background(C.Card)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Stroke))
        Row(Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val m = Modifier.weight(1f)
            NavItem(Icons.Rounded.Home, tr("בית"), current == Screen.Home, "nav_home", m) { AppState.navigateRoot(Screen.Home) }
            NavItem(Icons.Rounded.AddCircle, tr("יצירה"), current == Screen.Make, "nav_make", m) { AppState.openCategory("") }
            NavItem(Icons.Rounded.GridView, tr("הפרויקטים"), current == Screen.Projects, "nav_projects", m) { AppState.navigateRoot(Screen.Projects) }
            NavItem(Icons.Rounded.Settings, tr("הגדרות"), current == Screen.More, "nav_more", m, dot = errors > 0) { AppState.navigateRoot(Screen.More) }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, mark: String, modifier: Modifier, dot: Boolean = false, onClick: () -> Unit) {
    Column(modifier.tourTarget(mark).pressable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(width = 58.dp, height = 30.dp).clip(CircleShape)
            .background(if (selected) C.Violet.copy(alpha = 0.18f) else Color.Transparent), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (selected) C.Violet else C.Faint, modifier = Modifier.size(23.dp))
            if (dot) Box(Modifier.align(Alignment.TopEnd).padding(end = 13.dp, top = 3.dp).size(8.dp).clip(CircleShape).background(C.Red))
        }
        Text(label, color = if (selected) C.Text else C.Faint, fontSize = 12.sp, maxLines = 1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** The Sculpzy mark: a cube being sculpted, on the violet-to-magenta tile (same as the launcher icon). */
@Composable
fun Logo(size: Int = 56) {
    val shape = RoundedCornerShape((size * 40 / 176f).dp)
    Box(
        Modifier.size(size.dp).clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF6D5BFF), Color(0xFFD946EF)))),
    ) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.triposr.mobile.R.drawable.logo_mark), null,
            Modifier.fillMaxSize())
    }
}

/** The card picture: the model itself when drawn ([MeshRender]), else the photo it came from. */
@Composable
fun rememberThumb(p: Project): android.graphics.Bitmap? {
    val ctx = LocalContext.current
    val tick = Gallery.renders
    // Keyed on this project's own picture, so drawing another project's picture reloads nothing.
    val key = remember(p.id, p.triangles, tick) {
        val f = java.io.File(p.dir(ctx), "render.png")
        "${p.id}:${p.triangles}:${if (f.exists()) f.lastModified() else 0}"
    }
    // Decoded off the main thread: a list of cards decoding PNGs while drawing froze the app (ANR).
    return androidx.compose.runtime.produceState(thumbCache.get(key), key) {
        if (value == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { p.render(ctx) ?: p.thumb(ctx) }.getOrNull()?.also { thumbCache.put(key, it) }
        }
    }.value
}

private val thumbCache = object : android.util.LruCache<String, android.graphics.Bitmap>(24 * 1024) {
    override fun sizeOf(key: String, value: android.graphics.Bitmap) = value.byteCount / 1024
}

/** A project card: the model, its name, what it is and when; everything else is in its menu. */
@Composable
fun ProjectThumb(p: Project, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = rememberThumb(p)
    val drawn = remember(p.id, Gallery.renders) { java.io.File(p.dir(ctx), "render.png").exists() }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var albums by remember { mutableStateOf(false) }
    Column(modifier.glass(RoundedCornerShape(20.dp)).pressable { AppState.open(p) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.1f).background(C.veil(0x0A))) {
            if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = if (drawn) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().padding(if (drawn) 10.dp else 0.dp))
            if (p.favorite) Icon(Icons.Rounded.Favorite, tr("אהבתי"), tint = Color(0xFFFF5C8A),
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).size(20.dp))
        }
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(projectDate(p) + " · " + projectKind(p), color = C.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box {
                Box(Modifier.size(38.dp).clip(CircleShape).pressable { menu = true }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MoreVert, tr("אפשרויות"), tint = C.Sub, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(menu, { menu = false }, containerColor = C.CardHigh, shape = RoundedCornerShape(18.dp)) {
                    SourceItem(if (p.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (p.favorite) tr("הסר מאהבתי") else tr("אהבתי")) { menu = false; Gallery.toggleFavorite(p) }
                    SourceItem(Icons.Rounded.Edit, tr("שנה שם")) { menu = false; renaming = true }
                    SourceItem(Icons.Rounded.Folder, if (p.album.isEmpty()) tr("הוסף לאלבום") else tr("אלבום: {0}", p.album)) { menu = false; albums = true }
                    SourceItem(Icons.Rounded.ContentCopy, tr("שכפל")) { menu = false; Gallery.duplicate(p) }
                    SourceItem(Icons.Rounded.Delete, tr("מחק")) { menu = false; deleting = true }
                }
            }
        }
    }
    if (albums) AlbumDialog(p) { albums = false }
    if (renaming) RenameDialog(p) { renaming = false }
    if (deleting) DeleteDialog(p) { deleting = false }
}

/** A small round X that closes a message. */
@Composable
fun CloseX(onClick: () -> Unit) {
    Box(Modifier.size(32.dp).clip(CircleShape).background(C.veil(0x14)).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Close, tr("סגור"), tint = C.Sub, modifier = Modifier.size(18.dp))
    }
}

/** The one look of a message card: icon, title, words, and an X when it can be closed. */
@Composable
fun MessageCard(icon: ImageVector, tint: Color, title: String, text: String?, onClose: (() -> Unit)? = null,
                actions: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null) {
    Section {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, 40.dp, tint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (text != null) Text(text, color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
            }
            if (onClose != null) { Spacer(Modifier.width(8.dp)); CloseX(onClose) }
        }
        actions?.invoke(this)
    }
}

@Composable
fun NoticeCard(text: String, onDismiss: () -> Unit) = MessageCard(Icons.Rounded.Info, C.Amber, tr("לידיעתך"), text, onDismiss)

@Composable
fun CrashCard() {
    // Store users don't get a crash banner: the report waits quietly in Settings, Support.
    if (BuildConfig.STORE) return
    val ctx = LocalContext.current
    var report by remember { mutableStateOf(CrashLog.pendingReport) }
    val r = report ?: return
    MessageCard(Icons.Rounded.BugReport, C.Red, tr("האפליקציה נסגרה בפעם הקודמת בגלל תקלה"),
        tr("העתק את הדוח והדבק אותו בצ'אט כדי שאוכל לתקן."), onClose = { CrashLog.dismissPending(); report = null }) {
        SoftButton(tr("העתק דוח"), Modifier.fillMaxWidth(), icon = Icons.Rounded.ContentCopy) { Actions.copy(ctx, r, tr("דוח הקריסה")) }
    }
}

object UpdateFlow {
    /** The build whose card was closed on Home; Settings still offers it. */
    var closed by mutableIntStateOf(0)
    var downloadId by mutableStateOf<Long?>(null)
    var progress by mutableFloatStateOf(0f)
}

@Composable
fun UpdateCard(dismissible: Boolean = false) {
    val ctx = LocalContext.current
    val u = AppState.update ?: return
    if (dismissible && UpdateFlow.closed == u.build) return
    val id = UpdateFlow.downloadId
    LaunchedEffect(id) {
        if (id == null) return@LaunchedEffect
        while (true) {
            UpdateFlow.progress = Updater.progress(ctx, id)
            if (UpdateFlow.progress >= 1f) { Updater.install(ctx, u); break }
            if (UpdateFlow.progress < 0f) break
            delay(500)
        }
    }
    MessageCard(Icons.Rounded.SystemUpdate, C.Green, tr("גרסה חדשה זמינה"),
        tr("build {0} · {1} MB · המודל לא יורד שוב", u.build, u.sizeMb),
        onClose = if (dismissible && id == null) ({ UpdateFlow.closed = u.build }) else null) {
        when {
            id == null -> GradientButton(tr("עדכן עכשיו"), Modifier.fillMaxWidth(), icon = Icons.Rounded.CloudDownload) {
                UpdateFlow.downloadId = Updater.download(ctx, u)
            }
            UpdateFlow.progress < 0f -> SoftButton(tr("ההורדה נכשלה, נסה שוב"), Modifier.fillMaxWidth()) { UpdateFlow.downloadId = null }
            UpdateFlow.progress >= 1f -> GradientButton(tr("התקן"), Modifier.fillMaxWidth()) { Updater.install(ctx, u) }
            else -> GlowBar(UpdateFlow.progress, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun CreateScreen(onGallery: () -> Unit, onCamera: () -> Unit, onFiles: () -> Unit, onSeveral: () -> Unit = {}) {
    val ctx = LocalContext.current
    LaunchedEffect(PhotoQueue.items.size) { if (PhotoInput.input == null && !Maker.isRunning) PhotoInput.nextPhoto() }
    LaunchedEffect(Unit) { PhotoTips.showOnce(ctx) }
    val srStatus = rememberModelStatus()
    val sgStatus = rememberModelStatus(ModelStore.TRIPOSG)
    val advice = remember { com.triposr.mobile.DeviceTier.advice(ctx) }
    val options = remember(sgStatus) { ModelInfo.possible(ctx, advice) }
    // With no model on the phone yet, the one that suits it is the one picked.
    var generator by remember { mutableStateOf(Settings.generator(ctx).let { if (it.ready(ctx)) it else ModelInfo.recommended(advice) }) }
    val generatorStatus = if (generator == Generator.TRIPOSG) sgStatus else srStatus
    val modelReady = remember(generator, generatorStatus) { generator.ready(ctx) }
    var askModel by remember { mutableStateOf(false) }
    var backend by remember { mutableStateOf(Settings.backendChoice(ctx)) }
    var quality by remember { mutableStateOf(Settings.quality(ctx)) }
    var steps by remember { mutableIntStateOf(Settings.sgSteps(ctx)) }
    var removeBg by remember { mutableStateOf(Settings.removeBackground(ctx)) }
    var smooth by remember { mutableStateOf(Settings.smooth(ctx)) }
    var sourceMenu by remember { mutableStateOf(false) }
    var showOriginal by remember { mutableStateOf(false) }
    var tapMode by remember { mutableStateOf(false) }
    val tapAvailable = rememberModelStatus(Extras.TAP.pack) is ModelStore.Status.Ready
    val image = PhotoInput.input
    val preview = PhotoInput.preview?.takeIf { it.source === image }

    Column(Modifier.fillMaxSize()) {
        TopBar(tr("תמונה לתלת־ממד"), onBack = { AppState.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box {
                Box(
                    Modifier.fillMaxWidth().height(if (image == null) 240.dp else 280.dp).glass(RoundedCornerShape(24.dp))
                        .then(if (tapMode && image != null) Modifier else Modifier.pressable { sourceMenu = true }),
                    contentAlignment = Alignment.Center,
                ) {
                    if (image != null && tapMode && preview != null) {
                        // Tap-to-select: taps land on the work image; outside the selection is dimmed.
                        val shown = preview.selection ?: preview.work
                        Image(shown.asImageBitmap(), null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(14.dp).pointerInput(shown) {
                                detectTapGestures { o ->
                                    val sc = minOf(size.width / shown.width.toFloat(), size.height / shown.height.toFloat())
                                    val x = (o.x - (size.width - shown.width * sc) / 2) / sc
                                    val y = (o.y - (size.height - shown.height * sc) / 2) / sc
                                    if (x in 0f..shown.width.toFloat() && y in 0f..shown.height.toFloat()) PhotoInput.tap(x, y)
                                }
                            })
                        if (PhotoInput.tapPoints.isEmpty() && !PhotoInput.previewBusy) Text(tr("גע באובייקט שתרצה"), color = C.Text, fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).glass(CircleShape, strong = true)
                                .padding(horizontal = 12.dp, vertical = 6.dp))
                        if (PhotoInput.previewBusy) Row(Modifier.align(Alignment.Center).glass(CircleShape, strong = true)
                            .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = C.Violet, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("בוחר…"), color = C.Text, fontSize = 12.sp)
                        }
                    } else if (image != null) {
                        // By default show what the model will get: the cut-out framed on grey.
                        val shown = if (showOriginal || preview == null) image else preview.framed
                        Image(shown.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(14.dp))
                        if (PhotoInput.previewBusy) Row(Modifier.align(Alignment.Center).glass(CircleShape, strong = true)
                            .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = C.Violet, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(if (removeBg) tr("מסיר רקע…") else tr("מכין תצוגה…"), color = C.Text, fontSize = 12.sp)
                        }
                        if (preview != null) Row(Modifier.align(Alignment.BottomCenter).padding(10.dp).glass(CircleShape, strong = true)
                            .padding(3.dp)) {
                            for ((label, original) in listOf(tr("מה שהמודל רואה") to false, tr("מקור") to true)) {
                                val on = showOriginal == original
                                Text(label, color = if (on) Color.White else C.Sub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(CircleShape).then(if (on) Modifier.background(C.Primary) else Modifier)
                                        .clickable { showOriginal = original }.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                        Row(Modifier.align(Alignment.TopStart).padding(12.dp).glass(CircleShape, strong = true)
                            .padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null, tint = C.Text, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("החלף"), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconTile(Icons.Rounded.AddPhotoAlternate, 64.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(tr("העלה תמונה"), color = C.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(tr("גלריה · מצלמה · קבצים"), color = C.Sub, fontSize = 13.sp)
                    }
                }
                DropdownMenu(sourceMenu, { sourceMenu = false }, containerColor = C.CardHigh,
                    shape = RoundedCornerShape(18.dp)) {
                    SourceItem(Icons.Rounded.PhotoLibrary, tr("גלריה")) { sourceMenu = false; onGallery() }
                    SourceItem(Icons.Rounded.Collections, tr("כמה תמונות, אחת אחרי השנייה")) { sourceMenu = false; onSeveral() }
                    SourceItem(Icons.Rounded.PhotoCamera, tr("מצלמה")) { sourceMenu = false; onCamera() }
                    SourceItem(Icons.Rounded.FolderOpen, tr("קבצים")) { sourceMenu = false; onFiles() }
                }
            }

            if (PhotoQueue.items.isNotEmpty()) QueueStrip()

            if (tapAvailable && image != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(if (tapMode) tr("סיום בחירה") else tr("בחר אובייקט בנגיעה"), Modifier.weight(1f), Icons.Rounded.TouchApp) {
                    tapMode = !tapMode
                }
                if (PhotoInput.tapPoints.isNotEmpty()) SoftButton(tr("נקה"), Modifier.weight(0.5f)) { PhotoInput.clearTaps() }
            }
            if (preview != null && !PhotoInput.previewBusy) PhotoCard(preview.issues)

            if (image == null) Row(Modifier.fillMaxWidth().pressable { PhotoTips.show = true }.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lightbulb, null, tint = C.Violet, modifier = Modifier.size(18.dp))
                Text(tr("4 טיפים לצילום שיוצא מושלם"), color = C.Violet, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = C.Violet, modifier = Modifier.size(18.dp))
            }

            // Two decisions in plain sight: which model, and how detailed. The rest waits under "more options".
            if (options.size > 1) {
                GroupTitle(tr("איזה מודל?"))
                ChoiceCards(options, generator, { ModelInfo.title(it) }, { generator = it; Settings.setGenerator(ctx, it) },
                    subtitle = { g -> if (g.ready(ctx)) (if (g == Generator.TRIPOSG) tr("חד ומדויק · כדקה וחצי") else tr("צבעוני · כמה שניות"))
                        else tr("צריך להוריד") + " · " + ModelInfo.size(g) },
                    icon = { ModelInfo.icon(it) })
            }
            GroupTitle(tr("כמה פרטים?"))
            if (generator == Generator.TRIPOSG) Segmented(listOf(Settings.DEFAULT_SG_STEPS, FINE_STEPS), steps,
                { if (it == FINE_STEPS) tr("הכי חד · כ-3.5 דקות") else tr("רגיל · כ-1.5 דקות") }, { steps = it; Settings.setSgSteps(ctx, it) })
            else Segmented(Quality.entries.toList(), quality, { it.label }, { quality = it; Settings.setQuality(ctx, it) })

            Section {
                Advanced(tr("עוד אפשרויות")) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ToggleRow(tr("הסרת רקע אוטומטית"), tr("מומלץ, אלא אם התמונה כבר בלי רקע"), removeBg) {
                            removeBg = it; Settings.setRemoveBackground(ctx, it); PhotoInput.refreshPreview(it)
                        }
                        ToggleRow(tr("החלקת משטח"), tr("מסיר מדרגות קטנות ושומר על הצורה"), smooth) { smooth = it; Settings.setSmooth(ctx, it) }
                        AdvancedOptions(smooth, generator, steps) { steps = it }
                        if (generator == Generator.TRIPOSR) {
                            RowDivider()
                            Text(tr("מעבד"), color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            BackendPicker(backend) { backend = it; Settings.setBackendChoice(ctx, it) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val st = generatorStatus
            if (!modelReady && st is ModelStore.Status.Downloading) {
                DownloadLine(st) { ModelStore.cancel(ctx, generator.pack) }
                WifiWait(st, generator.pack)
                GradientButton(tr("אפשר ליצור כשההורדה תסתיים"), Modifier.fillMaxWidth(), enabled = false) {}
            } else GradientButton(if (image == null) tr("בחר תמונה") else if (PhotoQueue.items.isNotEmpty()) tr("צור {0} מודלים", PhotoQueue.items.size + 1) else tr("צור מודל 3D"), Modifier.fillMaxWidth(),
                if (image == null) Icons.Rounded.AddPhotoAlternate else Icons.Rounded.AutoAwesome, enabled = !Maker.isRunning) {
                when {
                    image == null -> onGallery()
                    // Only now, when a model is really needed, ask for it. The card has an X.
                    !modelReady -> askModel = true
                    else -> { Settings.setGenerator(ctx, generator); Maker.start(backend, quality, removeBg, smooth) }
                }
            }
        }
    }
    if (askModel && !modelReady) ModelNeededDialog(generator, options, advice) { askModel = false }
}

/** TripoSG's finer mode, close to the original's 50 steps. */
private const val FINE_STEPS = 25

/** Settings that measurably change the finish (tested on real reconstructions). */
@Composable
private fun AdvancedOptions(smoothOn: Boolean, generator: Generator, steps: Int, onSteps: (Int) -> Unit) {
    val ctx = LocalContext.current
    var smartGuidance by remember { mutableStateOf(Settings.sgGuidanceInterval(ctx)) }
    var strength by remember { mutableFloatStateOf(Settings.smoothStrength(ctx).toFloat()) }
    var density by remember { mutableFloatStateOf(Settings.densityThreshold(ctx)) }
    if (smoothOn) ValueSlider(tr("עוצמת החלקה: {0}", strength.roundToInt()), strength, { strength = it }, 1f..10f) {
        Settings.setSmoothStrength(ctx, strength.roundToInt())
    }
    if (generator == Generator.TRIPOSG) {
        var draft by remember(steps) { mutableFloatStateOf(steps.toFloat()) }
        ValueSlider(tr("צעדי בנייה: {0}", draft.roundToInt()), draft, { draft = it }, 10f..50f) {
            Settings.setSgSteps(ctx, draft.roundToInt()); onSteps(draft.roundToInt())
        }
        Text(tr("יותר צעדים: צורה נקייה יותר אבל לאט יותר. הזמן עולה בערך ביחס ישר."), color = C.Sub, fontSize = 12.sp)
        ToggleRow(tr("בנייה מהירה יותר"), tr("כ-15% מהר יותר, והצורה כמעט זהה (98–99%)"), smartGuidance) {
            smartGuidance = it; Settings.setSgGuidanceInterval(ctx, it)
        }
    } else {
        ValueSlider(tr("עובי ומילוי: %.0f").format(density), density, { density = it.roundToInt().toFloat() }, 5f..50f) {
            Settings.setDensityThreshold(ctx, density)
        }
        Text(tr("נמוך: מודל מלא יותר וחלקים דקים עבים יותר, טוב להדפסה. גבוה: מודל רזה וחד יותר."), color = C.Sub, fontSize = 12.sp)
    }
    SoftButton(tr("אפס לברירת מחדל"), Modifier.fillMaxWidth()) {
        Settings.resetAdvanced(ctx)
        strength = Settings.DEFAULT_SMOOTH.toFloat(); density = TripoEngine.DENSITY_THRESHOLD
        onSteps(Settings.DEFAULT_SG_STEPS)
    }
}

/** How good the photo is, and what would make it better. Never blocks. */
@Composable
fun PhotoCard(issues: List<ImageIssue>) {
    val level = com.triposr.mobile.ImageCheck.level(issues)
    val tint = when (level) {
        com.triposr.mobile.PhotoLevel.GOOD -> C.Green
        com.triposr.mobile.PhotoLevel.FAIR -> C.Amber
        com.triposr.mobile.PhotoLevel.POOR -> C.Red
    }
    if (issues.isEmpty()) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.CheckCircle, null, tint = tint, modifier = Modifier.size(18.dp))
            Text(tr("תמונה טובה: חדה, מוארת והאובייקט ברור"), color = C.Sub, fontSize = 14.sp)
        }
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(tint.copy(alpha = 0.12f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Warning, null, tint = tint, modifier = Modifier.size(20.dp))
            Text(if (level == com.triposr.mobile.PhotoLevel.POOR) tr("כדאי לבחור תמונה אחרת") else tr("אפשר ליצור, אבל כדאי לשפר"),
                color = C.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(tr("טיפים"), color = C.Violet, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.pressable { PhotoTips.show = true }.padding(4.dp))
        }
        for (i in issues) Column {
            Text(i.title, color = C.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(i.detail, color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

/** The photos waiting behind the one on screen; each can be taken out. */
@Composable
fun QueueStrip() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("בתור: עוד {0}", PhotoQueue.items.size), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in PhotoQueue.items) Box(Modifier.size(72.dp).clip(RoundedCornerShape(16.dp))) {
                Image(i.thumb.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f))
                    .pressable { PhotoQueue.remove(i) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, tr("הסר מהתור"), tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun SourceItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    DropdownMenuItem({ Text(label, color = C.Text, fontSize = 15.sp) }, onClick,
        leadingIcon = { Icon(icon, null, tint = C.Violet) })
}

@Composable
fun ProcessingScreen() {
    val ctx = LocalContext.current
    val job = Maker.job
    if (job == null) {
        LaunchedEffect(Unit) { AppState.back() }
        return
    }
    val img = PhotoInput.framed ?: PhotoInput.input
    val animate = LocalAnimations.current
    val scan = if (animate && job.error == null) rememberInfiniteTransition(label = "scan")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "s").value else 0.5f

    Column(Modifier.fillMaxSize()) {
        TopBar(if (job.error != null) tr("משהו השתבש") else if (job.number + PhotoQueue.items.size > 1) tr("מודל {0} מתוך {1}", job.number, job.number + PhotoQueue.items.size)
            else tr("יוצר את המודל שלך"), onBack = { AppState.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            ProgressRing(if (job.error != null) 0f else job.overall, Modifier.size(230.dp), stroke = 8.dp) {
                Box(Modifier.size(180.dp).clip(CircleShape).background(C.Sink), contentAlignment = Alignment.TopCenter) {
                    if (img != null) Image(img.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (job.error == null) Box(Modifier.fillMaxWidth().height(3.dp).offset(y = (180 * scan).dp)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, C.Violet, Color.Transparent))))
                }
            }

            if (job.error != null) {
                Section {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, null, tint = C.Red)
                        Spacer(Modifier.width(8.dp))
                        Text(tr("היצירה נכשלה"), color = C.Text, fontWeight = FontWeight.Bold)
                    }
                    Text(job.error, color = C.Sub, fontSize = 14.sp)
                    GradientButton(tr("העתק פרטי שגיאה"), Modifier.fillMaxWidth(), icon = Icons.Rounded.ContentCopy) {
                        Actions.copy(ctx, CrashLog.lastError ?: CrashLog.diagnostics(), tr("פרטי השגיאה"))
                    }
                    if (job.backend != Backend.CPU && !ModelStore.fullReady(ctx)) {
                        SoftButton(tr("למסך המודלים"), Modifier.fillMaxWidth(), Icons.Rounded.CloudDownload) {
                            AppState.navigate(Screen.Models)
                        }
                    } else if (job.backend != Backend.CPU && PhotoInput.input != null) {
                        val next = Backend.entries[job.backend.ordinal + 1]
                        SoftButton(tr("נסה שוב עם {0}", next.short), Modifier.fillMaxWidth()) {
                            Settings.setBackendChoice(ctx, next)
                            AppState.back()
                            Maker.start(next, Settings.quality(ctx), Settings.removeBackground(ctx), Settings.smooth(ctx))
                        }
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.enter(1)) {
                    GradientText("${(job.overall * 100).toInt()}%", 46.sp, brush = SolidColor(C.Text))
                    Text(job.status, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    val sec = if (LocalAnimations.current) rememberElapsed(job.startedAt) else 0L
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (job.model.isNotEmpty()) Chip(job.model, C.Violet)
                        Chip(tr("רץ על {0}", job.backend.label), C.Sub)
                        Chip("%d:%02d".format(sec / 60, sec % 60), C.Sub)
                    }
                }
            }

            Section(Modifier.enter(2)) {
                for (s in job.plan) {
                    val st = when {
                        job.done || s.ordinal < job.stage.ordinal -> StepState.DONE
                        s == job.stage && job.error == null -> StepState.ACTIVE
                        else -> StepState.PENDING
                    }
                    StepRow(job.label(s), st, if (st == StepState.ACTIVE && s.ordinal >= Stage.DENOISE.ordinal)
                        "${(job.stageProgress * 100).toInt()}%" else null)
                }
            }
            if (job.error == null) Text(tr("אפשר לצאת מהאפליקציה: העבודה ממשיכה ברקע ותקבל התראה כשהמודל מוכן."),
                color = C.Faint, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        Box(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            if (job.error == null) SoftButton(if (PhotoQueue.items.isNotEmpty()) tr("עצור את התור") else tr("ביטול"), Modifier.fillMaxWidth()) { Maker.cancel() }
            else SoftButton(tr("חזרה"), Modifier.fillMaxWidth()) { Maker.job = null; AppState.back() }
        }
    }
}

object ProbeUi {
    var running by mutableStateOf(false)
    var status by mutableStateOf("")
    var tick by mutableIntStateOf(0)
}

/** Runs the device test once in the background (after the model is downloaded). */
fun startProbe(ctx: android.content.Context) {
    if (ProbeUi.running || Maker.isRunning || !ModelStore.isReady(ctx)) return
    ProbeUi.running = true
    AppState.scope.launch {
        runCatching { Capabilities.probe(ctx) { ProbeUi.status = it } }
            .onFailure { CrashLog.error("device test", it) }
        ProbeUi.running = false
        ProbeUi.tick++
    }
}

@Composable
fun BackendPicker(choice: Backend?, onChoice: (Backend?) -> Unit) {
    val ctx = LocalContext.current
    val results = remember(ProbeUi.tick, ProbeUi.running) { Capabilities.results(ctx) }
    val options = listOf<Backend?>(null) + Backend.entries
    var askBackup by remember { mutableStateOf<Backend?>(null) }
    // CPU and GPU need the 1.6 GB backup model; without it, explain before switching.
    val pick: (Backend?) -> Unit = { b ->
        if (b != null && b != Backend.NPU && !ModelStore.fullReady(ctx)) askBackup = b else onChoice(b)
    }
    askBackup?.let { b -> BackupDialog(b, onDismiss = { askBackup = null }) }
    ChoiceCards(options, choice, { it?.short ?: tr("אוטומטי") }, pick, columns = 4,
        subtitle = { b -> if (b == null) tr("המהיר") else results[b]?.support?.label ?: tr("לא נבדק") },
        icon = { b -> when (b) { null -> Icons.Rounded.AutoAwesome; Backend.NPU -> Icons.Rounded.Bolt
            Backend.GPU -> Icons.Rounded.ViewInAr; Backend.CPU -> Icons.Rounded.Memory } },
        disabled = { it != null && results[it]?.support in listOf(Support.UNSUPPORTED, Support.FAILED, Support.CRASHED) })
    if (choice == null) {
        Text(if (Capabilities.probed(ctx)) tr("ייבחר אוטומטית: {0}, המהיר שעבד בבדיקה", Capabilities.best(ctx).label)
            else tr("בפעם הראשונה האפליקציה תבדוק אילו מעבדים עובדים ותבחר את המהיר"), color = C.Sub, fontSize = 12.sp)
    }
    if (ProbeUi.running) Text(ProbeUi.status.ifEmpty { tr("בודק את המעבדים…") }, color = C.Violet, fontSize = 12.sp)
    if (choice != null && results[choice]?.support != Support.OK && results[choice]?.support != Support.UNKNOWN) {
        Text(tr("{0} לא עובד בטלפון הזה, היצירה עלולה להיכשל. מומלץ אוטומטי.", choice.short), color = C.Amber, fontSize = 12.sp)
    }
}

/** Explains why the CPU/GPU needs another download, and offers it. */
@Composable
fun BackupDialog(b: Backend, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.CardHigh,
        title = { Text(tr("צריך קובץ נוסף"), color = C.Text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("{0} צריך קובץ גיבוי של כ־1.6GB, שלא הורד כדי לחסוך מקום.", b.label), color = C.Text, fontSize = 14.sp)
                Text(tr("הטלפון שלך יוצר מודלים עם מעבד הבינה המלאכותית (NPU), שהוא המהיר ביותר, ולכן בדרך כלל אין צורך בקובץ הזה. ") +
                    tr("מומלץ להשאיר \"אוטומטי\"."), color = C.Sub, fontSize = 13.sp)
                error?.let { Text(it, color = C.Red, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                error = null
                scope.launch {
                    runCatching { ModelStore.startDownload(ctx, ModelStore.FULL) }
                        .onSuccess { onDismiss(); AppState.navigate(Screen.Models) }
                        .onFailure { CrashLog.error("backup model download", it); error = it.message }
                }
            }) { Text(tr("הורד את הגיבוי"), color = C.Violet) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(tr("השאר אוטומטי"), color = C.Sub) } },
    )
}

/**
 * The CPU/GPU backup of TripoSR (1.6 GB), shown on phones whose TripoSR runs from the NPU pack:
 * what it is for, download or delete.
 */
@Composable
fun BackupCard(status: ModelStore.Status) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    if (com.triposr.mobile.NpuPack.chip() == null) return
    var error by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("לא חובה. הטלפון שלך יוצר עם מעבד הבינה המלאכותית (NPU). הגיבוי צריך רק אם תרצה ליצור על המעבד הרגיל, או אם ה-NPU מפסיק לעבוד."),
            color = C.Sub, fontSize = 12.sp)
        when (status) {
            ModelStore.Status.Ready -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = C.Green, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("מותקן · {0} MB", ModelStore.sizeOnDisk(ctx, ModelStore.FULL) shr 20), color = C.Green)
                }
                if (!Maker.isRunning) SoftButton(tr("מחק את הגיבוי ופנה מקום"), Modifier.fillMaxWidth(), Icons.Rounded.Delete, color = C.Red) { confirm = true }
            }
            is ModelStore.Status.Downloading -> { DownloadLine(status) { ModelStore.cancel(ctx, ModelStore.FULL) }; WifiWait(status, ModelStore.FULL) }
            else -> {
                if (status is ModelStore.Status.Failed) Text(status.message, color = C.Red, fontSize = 13.sp)
                SoftButton(tr("הורד גיבוי · כ־1.6GB"), Modifier.fillMaxWidth(), Icons.Rounded.CloudDownload) {
                    error = null
                    scope.launch {
                        runCatching { ModelStore.startDownload(ctx, ModelStore.FULL) }
                            .onFailure { CrashLog.error("backup model download", it); error = it.message }
                    }
                }
            }
        }
        error?.let { Text(it, color = C.Red, fontSize = 13.sp) }
    }
    if (confirm) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirm = false }, containerColor = C.CardHigh,
        title = { Text(tr("למחוק את הגיבוי?"), color = C.Text, fontWeight = FontWeight.Bold) },
        text = { Text(tr("היצירה תמשיך לעבוד עם ה-NPU. אם תצטרך את המעבד הרגיל, אפשר להוריד אותו שוב מכאן."), color = C.Sub, fontSize = 14.sp) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = {
            confirm = false
            Maker.resetEngine()
            ModelStore.delete(ctx, ModelStore.FULL)
        }) { Text(tr("מחק"), color = C.Red) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text(tr("ביטול"), color = C.Sub) } },
    )
}

/** Seconds since [start], ticking every second. */
@Composable
fun rememberElapsed(start: Long): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(start) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    return (now - start) / 1000
}
