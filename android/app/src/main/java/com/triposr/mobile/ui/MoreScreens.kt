package com.triposr.mobile.ui

import com.triposr.mobile.Gallery
import com.triposr.mobile.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import com.triposr.mobile.tr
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import com.triposr.mobile.Health
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.AppState
import com.triposr.mobile.BuildConfig
import com.triposr.mobile.CrashLog
import com.triposr.mobile.Project
import com.triposr.mobile.Screen
import com.triposr.mobile.Settings
import com.triposr.mobile.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import com.triposr.mobile.I18n
import androidx.compose.material.icons.rounded.ViewInAr

@Composable
internal fun sliderColors() = SliderDefaults.colors(thumbColor = if (C.dark) Color.White else C.Violet, activeTrackColor = C.Violet,
    inactiveTrackColor = C.veil(0x22), activeTickColor = Color(0x66FFFFFF), inactiveTickColor = C.veil(0x33))

@Composable
fun RenameDialog(p: Project, onDone: () -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = C.CardHigh,
        title = { Text(tr("שם המודל"), color = C.Text) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, colors = fieldColors()) },
        confirmButton = { TextButton({ if (name.isNotBlank()) Gallery.rename(p, name.trim()); onDone() }) { Text(tr("שמור"), color = C.Violet) } },
        dismissButton = { TextButton(onDone) { Text(tr("ביטול"), color = C.Sub) } },
    )
}

@Composable
internal fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = C.Violet, unfocusedBorderColor = C.Stroke, focusedTextColor = C.Text,
    unfocusedTextColor = C.Text, cursorColor = C.Violet, focusedContainerColor = C.veil(0x14),
    unfocusedContainerColor = C.veil(0x0D))

/** Everything made so far. Tap to open; the rest (name, favorite, delete) is in each card's menu. */
@Composable
fun ProjectsScreen() {
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("") }
    fun inTab(p: Project, key: String) = key.isEmpty() || when {
        key == "fav" -> p.favorite
        key.startsWith("album:") -> p.album == key.removePrefix("album:")
        else -> p.group == key
    }
    // Only filters that hold something; a filter that emptied goes back to everything.
    val tabs = (listOf("" to tr("הכול"), "fav" to tr("אהבתי")) + Gallery.albums.map { "album:$it" to it } + listOf("sg" to tr("מדויק"), "sr" to tr("מהיר"), "craft" to tr("להדפסה")))
        .filter { (k, _) -> k.isEmpty() || Gallery.projects.any { inTab(it, k) } }
    val at = tabs.firstOrNull { it.first == tab } ?: tabs.first()
    val list = Gallery.projects.filter { inTab(it, at.first) && (query.isBlank() || it.name.contains(query, ignoreCase = true)) }
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("הפרויקטים שלי"))
        // Search and filters appear once there is enough to look through.
        if (Gallery.projects.size > 3) {
            Box(Modifier.padding(horizontal = 20.dp)) { SearchField(query, tr("חיפוש פרויקטים…")) { query = it } }
            if (tabs.size > 1) Pills(tabs, at, { it.second }, Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) { tab = it.first }
        }
        if (list.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Logo(72)
                Spacer(Modifier.height(16.dp))
                Text(if (Gallery.projects.isEmpty()) tr("עוד אין מודלים") else tr("לא נמצאו תוצאות"), color = C.Text,
                    fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (Gallery.projects.isEmpty()) {
                    Text(tr("כל מודל שתיצור יישמר כאן"), color = C.Sub, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    GradientButton(tr("צור מודל חדש"), icon = Icons.Rounded.AddCircle) { AppState.openCategory("") }
                }
            }
        } else {
            LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 4.dp, bottom = 16.dp)) {
                items(list, key = { it.id }) { p ->
                    ProjectThumb(p, if (p.id == list.first().id) Modifier.fillMaxWidth().tourTarget("project") else Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** Puts a project in an album: one that exists, a new one, or none. */
@Composable
fun AlbumDialog(p: Project, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val albums = Gallery.albums
    fun put(a: String) { Gallery.setAlbum(p, a.trim()); onDone() }
    ToolDialog(tr("אלבום"), tr("שמור"), onDone, { if (name.isNotBlank()) put(name) }, enabled = name.isNotBlank()) {
        if (albums.isNotEmpty()) Pills(albums, p.album, { it }) { put(it) }
        OutlinedTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(tr("אלבום חדש")) }, colors = fieldColors())
        if (p.album.isNotEmpty()) SoftButton(tr("הוצא מהאלבום"), Modifier.fillMaxWidth()) { put("") }
    }
}

@Composable
fun DeleteDialog(p: Project, onDone: () -> Unit) = AlertDialog(
    onDismissRequest = onDone, containerColor = C.CardHigh,
    title = { Text(tr("למחוק את \"{0}\"?", p.name), color = C.Text) },
    text = { Text(tr("אי אפשר לשחזר אחרי המחיקה."), color = C.Sub, fontSize = 14.sp) },
    confirmButton = { TextButton({ onDone(); Gallery.delete(p) }) { Text(tr("מחק"), color = C.Red) } },
    dismissButton = { TextButton(onDone) { Text(tr("ביטול"), color = C.Sub) } },
)

/** Settings, and everything that is not making or projects: one screen, every row in it once. */
@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var updateMsg by remember { mutableStateOf<String?>(null) }
    val errors = remember(Health.tick.intValue) { Health.errorCount() }

    Column(Modifier.fillMaxSize()) {
        TopBar(tr("הגדרות"))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            UpdateCard()
            Group(tr("מודלים")) {
                NavRow(Icons.Rounded.ViewInAr, tr("המודלים שלי"), tr("הורדה, מחיקה ובחירת ברירת מחדל")) { AppState.navigate(Screen.Models) }
                RowDivider()
                var wifiOnly by remember { mutableStateOf(Settings.wifiOnly(ctx)) }
                Box(Modifier.padding(vertical = 10.dp)) {
                    ToggleRow(tr("להוריד רק בוויי־פיי"), tr("כדי לא לגמור את חבילת הגלישה"), wifiOnly) { wifiOnly = it; Settings.setWifiOnly(ctx, it) }
                }
            }
            Section(title = tr("מראה ושפה")) {
                Label(tr("מראה"))
                Pills(listOf(Look.AUTO, Look.DARK, Look.LIGHT), Appearance.look,
                    { when (it) { Look.DARK -> tr("כהה"); Look.LIGHT -> tr("בהיר"); else -> tr("לפי המכשיר") } }) { Appearance.set(ctx, it) }
                RowDivider()
                Label("שפה · Language")
                LanguagePicker()
            }
            Section(title = tr("יצירה ופרויקטים")) {
                var texture by remember { mutableStateOf(Settings.bakeTexture(ctx)) }
                ToggleRow(tr("צבעים חדים"), tr("פנים, בגדים והדפסים חדים יותר · מוסיף כמה שניות"), texture) {
                    texture = it; Settings.setBakeTexture(ctx, it)
                }
                RowDivider()
                var keep by remember { mutableStateOf(Settings.keepProjects(ctx)) }
                Label(tr("כמה פרויקטים לשמור"))
                Pills((listOf(10, 20, 50, 100, 0) + keep).distinct(), keep, { if (it == 0) tr("הכול") else it.toString() }) { keep = it; Settings.setKeepProjects(ctx, it) }
                Text(tr("כשיש יותר, הישנים נמחקים לבד. פרויקט שסימנת בלב או שמת באלבום לא נמחק אף פעם."), color = C.Sub, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Group(tr("גיבוי ומעבר לטלפון חדש")) {
                val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) Backup.save(ctx, u) }
                val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) Backup.restore(ctx, u) }
                val busy = Backup.status
                NavRow(Icons.Rounded.Save, busy ?: tr("גיבוי כל הפרויקטים"), tr("קובץ אחד לשמירה בדרייב או במחשב")) {
                    if (busy == null) { if (Gallery.projects.isEmpty()) Actions.toast(ctx, tr("עוד אין מודלים")) else save.launch(Backup.fileName()) }
                }
                RowDivider()
                NavRow(Icons.Rounded.Restore, tr("שחזור מגיבוי"), Backup.result ?: tr("הפרויקטים שכבר כאן נשארים"), tint = C.Teal) {
                    if (busy == null) load.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed"))
                }
            }
            Group(tr("עזרה")) {
                val waiting = CrashLog.pendingReport != null || errors > 0
                NavRow(Icons.Rounded.BugReport, tr("דיווח על תקלה"),
                    if (waiting) tr("נשמר דוח תקלה · לחץ כדי לשלוח לנו") else tr("דוח מצב שעוזר לתקן מהר"),
                    badge = if (waiting) "${maxOf(1, errors)}" else null, badgeColor = C.Red, tint = C.Red) {
                    // The store app writes to support in one tap; the test build shows the reports first.
                    if (BuildConfig.STORE) reportProblem(ctx) else AppState.navigate(Screen.Diagnostics)
                }
                RowDivider()
                NavRow(Icons.Rounded.Lightbulb, tr("הצעה לשיפור"), tr("רעיון לפיצ'ר או משהו שיכול להיות טוב יותר"), tint = C.Amber) {
                    Actions.email(ctx, tr("הצעה לשיפור"), "")
                }
                RowDivider()
                NavRow(Icons.Rounded.Email, tr("צור קשר"), Actions.SUPPORT_EMAIL, tint = C.Blue) { Actions.email(ctx, tr("פנייה"), "") }
                RowDivider()
                NavRow(Icons.Rounded.TouchApp, tr("הצג את הסיור שוב"), tr("הסבר קצר על כל אזור באפליקציה"), tint = C.Teal) { Tour.start() }
                RowDivider()
                NavRow(Icons.Rounded.AutoAwesome, tr("מה חדש"), tr("מה נוסף באפליקציה לאחרונה"), tint = C.Pink) { WhatsNew.show = true }
            }
            Group(tr("אודות")) {
                if (!BuildConfig.STORE) {
                    NavRow(Icons.Rounded.Refresh, if (checking) tr("בודק…") else tr("בדוק עדכונים"),
                        updateMsg ?: tr("גרסה {0} (build {1})", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), tint = C.Green) {
                        if (!checking) {
                            checking = true
                            scope.launch {
                                updateMsg = runCatching { Updater.check() }.fold(
                                    { u -> AppState.update = u; if (u == null) tr("אתה בגרסה האחרונה") else null },
                                    { tr("הבדיקה נכשלה: {0}", it.message) })
                                checking = false
                            }
                        }
                    }
                    RowDivider()
                }
                NavRow(Icons.Rounded.Gavel, tr("תנאי שימוש"), null, tint = C.Sub) { AppState.openLegal(0) }
                RowDivider()
                NavRow(Icons.Rounded.PrivacyTip, tr("מדיניות פרטיות"), tr("התמונות לא יוצאות מהטלפון"), tint = C.Sub) { AppState.openLegal(1) }
                RowDivider()
                NavRow(Icons.Rounded.Description, tr("רישיונות קוד פתוח"), null, tint = C.Sub) { AppState.openLegal(2) }
            }
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sculpzy · " + tr("גרסה {0} (build {1})", BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), color = C.Sub, fontSize = 13.sp)
                Text(tr("עובד בכל טלפון אנדרואיד 13 ומעלה. בטלפונים בלי מאיץ בינה מלאכותית (NPU) החישוב רץ על המעבד ") +
                    tr("ולוקח יותר זמן, ובטלפון עם מעט זיכרון מודל כבד עלול להיכשל. TripoSG זמין רק בטלפונים עם ") +
                    "Snapdragon 8 Elite.", color = C.Faint, fontSize = 12.sp, lineHeight = 17.sp)
                Text(tr("© 2026 Sculpzy. כל הזכויות שמורות. הקוד, העיצוב, השם והמודלים המומרים שייכים ל-Sculpzy; ") +
                    tr("רכיבי קוד פתוח שייכים לבעליהם ומופיעים ברישיונות."), color = C.Faint, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun reportProblem(ctx: android.content.Context) = Actions.email(ctx, tr("דיווח על תקלה"), tr("מה קרה? (כמה מילים עוזרות מאוד)\n\n"),
    (CrashLog.pendingReport?.let { it + "\n\n" } ?: "") + CrashLog.diagnostics())

@Composable
private fun Label(text: String) = Text(text, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun LanguagePicker() {
    val ctx = LocalContext.current
    var lang by remember { mutableStateOf(I18n.choice(ctx)) }
    Pills(listOf(I18n.Choice.AUTO, I18n.Choice.HE, I18n.Choice.EN), lang,
        { when (it) { I18n.Choice.HE -> "עברית"; I18n.Choice.EN -> "English"; else -> tr("אוטומטי") } }) { lang = it; I18n.setChoice(ctx, it) }
    val now = when (lang) {
        I18n.Choice.HE -> false
        I18n.Choice.EN -> true
        else -> java.util.Locale.getDefault().language !in setOf("he", "iw")
    }
    if (now != I18n.english) SoftButton("הפעל מחדש כדי להחליף שפה · Restart to switch", Modifier.fillMaxWidth()) {
        // A fresh process reads the new language from the start.
        val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        ctx.startActivity(i)
        CrashLog.markRestart("language switch")
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

@Composable
fun DiagnosticsScreen() {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    val healthTick = Health.tick.intValue
    val report = remember(tick, healthTick) { CrashLog.diagnostics() }
    val crash = remember(tick) { CrashLog.pendingReport }
    val lastError = remember(tick, healthTick) { CrashLog.lastError }
    val problems = remember(tick, healthTick) { Health.problems() }
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("דוחות ותקלות"), onBack = { AppState.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Section {
                Text(tr("כל תקלה שהאפליקציה מזהה נרשמת כאן: בדיקה אוטומטית בכל הפעלה (ספריות, מודלים, אחסון, מעבדים) ") +
                    tr("וכל שגיאה בזמן עבודה. העתק ושלח לי את הדוח המלא."), color = C.Sub, fontSize = 13.sp)
                GradientButton(tr("העתק דוח מלא"), Modifier.fillMaxWidth(), Icons.Rounded.ContentCopy) {
                    Actions.copy(ctx, (crash?.let { it + "\n\n" } ?: "") + report, tr("הדוח"))
                }
                SoftButton(tr("שלח במייל"), Modifier.fillMaxWidth(), Icons.Rounded.Email) { reportProblem(ctx) }
            }
            HeatSection()
            Section(title = tr("בדיקת עומס")) {
                Text(tr("פותחת את כל הפרויקטים שוב ושוב (בסבב האחרון מהר, כמו לחיצות רצופות) ורושמת זיכרון אחרי כל צעד. ") +
                    tr("אם האפליקציה נסגרת באמצע, בהפעלה הבאה יופיע כאן דוח עם הצעד האחרון."), color = C.Sub, fontSize = 13.sp)
                val st = com.triposr.mobile.StressTest
                if (st.status.isNotBlank()) Text(st.status, color = C.Text, fontSize = 13.sp)
                if (st.running) SoftButton(tr("עצור בדיקה"), Modifier.fillMaxWidth(), Icons.Rounded.Delete, color = C.Red) { st.stop() }
                else GradientButton(tr("הרץ בדיקת עומס ({0} פרויקטים)", Gallery.projects.size), Modifier.fillMaxWidth(), Icons.Rounded.Refresh) {
                    st.start(3) { tick++ }
                }
            }
            Section(title = if (problems.isEmpty()) null else tr("תקלות שזוהו ({0})", problems.size)) {
                if (problems.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = C.Green)
                    Spacer(Modifier.width(8.dp))
                    Text(tr("לא זוהו תקלות"), color = C.Green, fontWeight = FontWeight.SemiBold)
                }
                problems.asReversed().forEach { p ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(if (p.level == Health.Level.ERROR) Icons.Rounded.Error else Icons.Rounded.Warning, null,
                            tint = if (p.level == Health.Level.ERROR) C.Red else C.Amber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${p.area} · ${p.time}", color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(p.message, color = C.Sub, fontSize = 12.sp)
                        }
                    }
                }
            }
            if (crash != null) ReportSection(tr("קריסה מהפעלה קודמת"), crash, C.Red)
            if (lastError != null) ReportSection(tr("שגיאה אחרונה"), lastError, C.Orange)
            ReportSection(tr("דוח מצב מלא"), report, C.Violet)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton(tr("רענן"), Modifier.weight(1f), Icons.Rounded.Refresh) { tick++ }
                SoftButton(tr("נקה דוחות"), Modifier.weight(1f), Icons.Rounded.Delete, color = C.Red) { confirmClear = true }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false }, containerColor = C.CardHigh,
        title = { Text(tr("לנקות את כל הדוחות?"), color = C.Text) },
        text = { Text(tr("היומן, דוח הקריסה ורשימת התקלות יימחקו. אם יש תקלה שעוד לא שלחת, העתק אותה קודם."), color = C.Sub) },
        confirmButton = { TextButton({ CrashLog.clear(); confirmClear = false; tick++ }) { Text(tr("נקה"), color = C.Red) } },
        dismissButton = { TextButton({ confirmClear = false }) { Text(tr("ביטול"), color = C.Sub) } },
    )
}

@Composable
private fun ReportSection(title: String, text: String, color: Color) {
    val ctx = LocalContext.current
    Section {
        Text(title, color = color, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradientButton(tr("העתק"), Modifier.weight(1f), Icons.Rounded.ContentCopy) { Actions.copy(ctx, text) }
            SoftButton(tr("שתף"), Modifier.weight(1f), Icons.Rounded.Share) { Actions.shareText(ctx, text) }
        }
        // Logs are English/code: show them left-to-right in a monospace font.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            SelectionContainer {
                Text(text.take(12000), color = C.Sub, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
                    lineHeight = 14.sp, modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp))
                        .background(C.Bg).verticalScroll(rememberScrollState()).padding(10.dp))
            }
        }
    }
}


/** Live heat and battery readings, with the peaks of this run (see Thermal). */
@Composable
private fun HeatSection() {
    var r by remember { mutableStateOf(com.triposr.mobile.Thermal.last) }
    LaunchedEffect(Unit) {
        while (true) {
            r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.triposr.mobile.Thermal.read() }.getOrNull() }
            kotlinx.coroutines.delay(2000)
        }
    }
    val th = com.triposr.mobile.Thermal
    Section(title = tr("חום וסוללה")) {
        Text(tr("האפליקציה בודקת כל הזמן את חום הטלפון והסוללה. אם הטלפון מתחמם מדי בזמן יצירת מודל, ") +
            tr("העבודה נעצרת לבד עד שהוא מתקרר, כדי לא לפגוע בסוללה."), color = C.Sub, fontSize = 13.sp)
        val x = r
        if (x == null) Text(tr("קורא..."), color = C.Sub, fontSize = 13.sp)
        else {
            val lv = th.level(x)
            val (word, color) = when (lv) {
                com.triposr.mobile.Thermal.Level.OK -> tr("תקין") to C.Green
                com.triposr.mobile.Thermal.Level.WARM -> tr("חמים") to C.Text
                com.triposr.mobile.Thermal.Level.HOT -> tr("חם, העבודה נעצרת") to C.Red
                com.triposr.mobile.Thermal.Level.CRITICAL -> tr("חם מאוד") to C.Red
            }
            Text(tr("מצב: {0}", word), color = color, fontWeight = FontWeight.SemiBold)
            Text(tr("סוללה: {0} · {1}%{2}",
                if (x.batteryC.isNaN()) "?" else "%.1f°C".format(x.batteryC), x.level,
                if (x.charging) " · " + tr("בטעינה") else ""), color = C.Text, fontSize = 13.sp)
            Text(tr("מערכת: {0} · מרווח לפני האטה: {1}", th.statusName(x.status),
                if (x.headroom.isNaN()) "?" else "%.0f%%".format((1f - x.headroom).coerceAtLeast(0f) * 100)), color = C.Text, fontSize = 13.sp)
        }
        Text(tr("שיא בהפעלה הזו: סוללה {0} · הפסקות קירור: {1} ({2} שניות)",
            if (th.peakBattery.isNaN()) "?" else "%.1f°C".format(th.peakBattery), th.pauses, th.pausedMs / 1000), color = C.Sub, fontSize = 12.sp)
        th.waiting?.let { Text(it, color = C.Red, fontSize = 13.sp) }
    }
}
