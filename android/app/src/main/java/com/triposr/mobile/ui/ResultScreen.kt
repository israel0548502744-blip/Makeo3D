package com.triposr.mobile.ui

import com.triposr.mobile.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.AppState
import androidx.compose.material3.CircularProgressIndicator
import com.triposr.mobile.PrintModel
import com.triposr.mobile.Printability
import com.triposr.mobile.ExportFormat
import com.triposr.mobile.MeshView
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Print

internal const val PRINT_CHECK_MAX_TRIANGLES = 300_000
internal val printCheckLock = kotlinx.coroutines.sync.Mutex()

/** What the panel under the model shows. Closed, the model has the whole screen. */
enum class Panel(val titleHe: String) { VIEW("תצוגה"), EDIT("עריכה"), SHARE("שיתוף וייצוא"), PRINT("הדפסה"), INFO("פרטים"); val title get() = tr(titleHe) }

/**
 * One finished model: the model itself, one line about it, and one row of actions. Each action
 * opens a panel under the model, with an X; nothing else is on the screen until it is asked for.
 */
@Composable
fun ResultScreen(start: Panel? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val mesh = AppState.mesh
    val project = AppState.project
    if (mesh == null || project == null) {
        LaunchedEffect(Unit) { AppState.back() }
        return
    }
    // Another model starts afresh: its own viewer, nothing left open from the one before.
    key(project.id) { remember { ResultState(mesh, project, start, ctx, scope) }.Content() }
}

@Composable
private fun ResultState.Content() {
    androidx.activity.compose.BackHandler { goBack() }
    Work()
    if (format !in formats) format = ExportFormat.GLB
    Column(Modifier.fillMaxSize()) {
        val editing = clean != null
        if (editing) TouchBar() else ModelBar()
        ModelBox(Modifier.fillMaxWidth().padding(horizontal = if (editing) 8.dp else 20.dp).weight(1f))
        val j = joining; val p = place
        if (editing) {
            if (tool == MeshView.Tool.PAINT || tool == MeshView.Tool.SAMPLE) PaintPanel() else TouchPanel()
            Leaving(asking, { asking = null }, discard = { asking = null; leaveClean() }, save = null)
            return@Column
        }
        if (j != null && p != null) { JoinPlace(j, p); return@Column }
        if (big) return@Column
        ModelLine()
        val open = panel
        if (open != null) Column(Modifier.fillMaxWidth().heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.46f).dp)
            .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(C.Card)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(open.title, color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                CloseX { panel = null }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (open) {
                    Panel.VIEW -> ViewPanel()
                    Panel.EDIT -> EditPanel()
                    Panel.SHARE -> SharePanel()
                    Panel.PRINT -> PrintPanel()
                    Panel.INFO -> InfoPanel()
                }
            }
        }
        // One row of actions, always in the same place.
        Row(Modifier.fillMaxWidth().background(if (open != null) C.Card else Color.Transparent).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            DockButton(Icons.Rounded.Visibility, tr("תצוגה"), open == Panel.VIEW) { panel = if (open == Panel.VIEW) null else Panel.VIEW }
            DockButton(Icons.Rounded.Edit, tr("עריכה"), open == Panel.EDIT) { panel = if (open == Panel.EDIT) null else Panel.EDIT }
            DockButton(Icons.Rounded.Share, tr("שיתוף"), open == Panel.SHARE) { panel = if (open == Panel.SHARE) null else Panel.SHARE }
            Spacer(Modifier.width(6.dp))
            GradientButton(if (open == Panel.PRINT) tr("שלח להדפסה") else tr("הדפסה"), Modifier.weight(1f), Icons.Rounded.Print, enabled = !busy) {
                if (open != Panel.PRINT) panel = Panel.PRINT
                else export(quick) { Actions.share(ctx, it, quick) }
            }
        }
    }

    // While touching up, leaving asks about the touch-up alone (above).
    if (clean == null) Leaving(asking, { asking = null }, discard = { asking = null; discard(); AppState.back() }, save = { asking = null; save { AppState.back() } })
    ToolDialogs()
}

/** "Keep the changes?", when leaving with some that were not saved. [asking]: null = not asked now. */
@Composable
private fun Leaving(asking: Boolean?, onStay: () -> Unit, discard: () -> Unit, save: (() -> Unit)?) {
    if (asking == null) return
    AlertDialog(
        onDismissRequest = onStay, containerColor = C.CardHigh,
        title = { Text(if (save != null) tr("לשמור את השינויים?") else tr("לצאת בלי להחיל את העריכה?"), color = C.Text, fontWeight = FontWeight.Bold) },
        text = { Text(if (save != null) tr("ערכת את הדגם ועוד לא שמרת.") else tr("כדי לשמור אותה לחץ על ה־✓ למעלה."), color = C.Sub, fontSize = 14.sp) },
        confirmButton = { if (save != null) TextButton(save) { Text(tr("שמור"), color = C.Violet, fontWeight = FontWeight.Bold) }
            else TextButton(onStay) { Text(tr("המשך לערוך"), color = C.Violet, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(discard) { Text(if (save != null) tr("אל תשמור") else tr("צא"), color = C.Red) } },
    )
}

/** One action of the row under the model: icon and word, lit while its panel is open. */
@Composable
private fun DockButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(62.dp).clip(ButtonShape).background(if (on) C.Violet.copy(alpha = 0.18f) else Color.Transparent)
        .pressable(onClick = onClick).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(icon, label, tint = if (on) C.Violet else C.Text, modifier = Modifier.size(22.dp))
        Text(label, color = if (on) C.Text else C.Sub, fontSize = 12.sp, maxLines = 1)
    }
}

/** A switch drawn as an icon with its name; lit when on. */
@Composable
internal fun BrushSize(value: Float, onChange: (Float) -> Unit, onDone: () -> Unit) =
    ValueSlider(tr("גודל המברשת: {0}", value.roundToInt()), value, onChange, 15f..220f, onDone = onDone)

@Composable
internal fun ViewToggle(icon: ImageVector, label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.pressable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(if (on) C.Violet.copy(alpha = 0.22f) else C.veil(0x12)),
            contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (on) C.Violet else C.Sub, modifier = Modifier.size(21.dp))
        }
        Text(label, color = if (on) C.Text else C.Sub, fontSize = 12.sp, maxLines = 1)
    }
}

/** Print-readiness report: size, repairs, watertightness, wall thickness, and print exports. */
@Composable
internal fun PrintSection(print: PrintModel?, showThin: Boolean, baseCut: Float = 0f,
                         onBaseCut: (Float) -> Unit = {}, onShowThin: (Boolean) -> Unit,
                         format: ExportFormat = ExportFormat.THREE_MF, onFormat: (ExportFormat) -> Unit = {},
                         sizeMm: Float? = null, onSize: (Float) -> Unit = {}, tools: (@Composable () -> Unit)? = null) {
    val ctx = LocalContext.current
    var sizeDraft by remember(sizeMm) { mutableFloatStateOf(sizeMm ?: 0f) }
    var perKg by remember { mutableFloatStateOf(com.triposr.mobile.PrintCost.perKg(ctx)) }
    var cutDraft by remember(baseCut) { mutableFloatStateOf(if (baseCut > 0f) baseCut else 3f) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (sizeMm != null) ValueSlider(tr("גודל בהדפסה: {0} ס״מ", "%.1f".format(sizeDraft / 10)), sizeDraft,
            { sizeDraft = (it / 5).roundToInt() * 5f }, 20f..300f) { if (sizeDraft != sizeMm) onSize(sizeDraft) }
        if (print == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), color = C.Violet, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(tr("בודק את המודל להדפסה…"), color = C.Sub, fontSize = 13.sp)
            }
            return@Column
        }
        val r = print.report
        fun mm(x: Float) = "%.0f".format(x)
        val cost = com.triposr.mobile.PrintCost.of(r)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.veil(0x0E)).padding(vertical = 12.dp)) {
            Fact(tr("{0} גרם", cost.grams.roundToInt().coerceAtLeast(1)), tr("חומר"), Modifier.weight(1f))
            Fact(com.triposr.mobile.PrintCost.time(cost.minutes), tr("זמן"), Modifier.weight(1f))
            Fact(com.triposr.mobile.PrintCost.currency + "%.1f".format(cost.price(perKg)), tr("עלות"), Modifier.weight(1f))
        }
        val wallOk = r.minWallMm.isNaN() || r.minWallMm >= Printability.THIN_MM
        // All well: one line. Something to know: it is said here, with the switch that shows where.
        if (r.watertight && wallOk) PrintRow(true, tr("תקין להדפסה"), tr("אטום, בלי חורים ובלי דפנות דקות"))
        if (!r.watertight) PrintRow(false, tr("המודל לא אטום לגמרי"), tr("אפשר לתקן בעריכה: תיקון אוטומטי"))
        if (!wallOk) {
            PrintRow(false, tr("יש חלקים דקים מדי: %.1f מ״מ").format(r.minWallMm), tr("הגדלת הדגם מעבה אותם"))
            ToggleRow(tr("הצג אזורים דקים"), tr("אדום: פחות מ-1 מ״מ · כתום: 1–2 מ״מ"), showThin, onShowThin)
        }
        if (tools != null) Column { RowDivider(); tools(); RowDivider() }
        ToggleRow(tr("בסיס שטוח"), tr("חותך את התחתית כדי שהמודל יעמוד יציב על המגש"), baseCut > 0f) { on -> onBaseCut(if (on) cutDraft else 0f) }
        if (baseCut > 0f) {
            ValueSlider(tr("גובה החיתוך: %.0f מ״מ").format(cutDraft), cutDraft, { cutDraft = it.roundToInt().toFloat() }, 1f..20f) { onBaseCut(cutDraft) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("סוג הקובץ"), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Pills(listOf(ExportFormat.THREE_MF, ExportFormat.STL), format, { it.label }, onSelect = onFormat)
        }
        Text(tr("עומד על הבסיס, ציר Z למעלה, במילימטרים. 3MF נפתח ישירות ב-Bambu Studio, PrusaSlicer ו-Cura."),
            color = C.Sub, fontSize = 12.sp)
        RowDivider()
        Advanced(tr("פרטי הבדיקה")) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrintRow(true, tr("גודל: {0} × {1} × {2} מ״מ", mm(r.sizeMm[0]), mm(r.sizeMm[1]), mm(r.sizeMm[2])),
                tr("הצלע הארוכה {0} מ״מ · נפח %.1f סמ״ק", mm(r.sizeMm.max())).format(r.volumeCm3))
            PrintRow(r.watertight, if (r.watertight) tr("אטום ותקין להדפסה") else tr("המודל לא אטום לגמרי"),
                listOfNotNull(
                    r.nonManifoldBefore.takeIf { it > 0 }?.let { tr("תוקנו {0} צלעות לא תקינות", it) },
                    r.holesFilled.takeIf { it > 0 }?.let { tr("נסגרו {0} פתחים", it) },
                    r.floatersRemoved.takeIf { it > 0 }?.let { tr("הוסרו {0} חלקים צפים", it) },
                    r.openEdgesAfter.takeIf { it > 0 }?.let { tr("נשארו {0} צלעות פתוחות", it) },
                ).joinToString(" · ").ifEmpty { tr("לא נדרש תיקון") })
            PrintRow(wallOk, if (r.minWallMm.isNaN()) tr("עובי דפנות: לא נמדד") else tr("דופן מינימלית: %.1f מ״מ").format(r.minWallMm),
                if (r.thinShare > 0f) tr("%.1f%% מהמשטח דק מ-%.0f מ״מ (באדום)").format(r.thinShare * 100, Printability.THIN_MM)
                else tr("אין אזורים דקים מ-%.0f מ״מ").format(Printability.THIN_MM))
            if (wallOk) ToggleRow(tr("הצג אזורים דקים"), tr("אדום: פחות מ-1 מ״מ · כתום: 1–2 מ״מ"), showThin, onShowThin)
        } }
        RowDivider()
        Advanced(tr("איך חושב המחיר")) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ValueSlider(tr("מחיר לקילו חומר: {0}", com.triposr.mobile.PrintCost.currency + perKg.roundToInt()), perKg,
                { perKg = (it / 5).roundToInt() * 5f }, com.triposr.mobile.PrintCost.range) { com.triposr.mobile.PrintCost.setPerKg(ctx, perKg) }
            Text(tr("הערכה למדפסת ביתית: PLA, שכבות 0.2 מ״מ, מילוי 15%, בלי תמיכות. המספר המדויק מופיע בתוכנת ההדפסה."), color = C.Sub, fontSize = 12.sp)
        } }
    }
}

/** A number and what it is, for a row of three. */
@Composable
private fun Fact(value: String, label: String, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    Text(label, color = C.Sub, fontSize = 12.sp)
}

@Composable
private fun PrintRow(ok: Boolean, title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, null,
            tint = if (ok) C.Green else C.Amber, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = C.Sub, fontSize = 12.sp)
        }
    }
}

