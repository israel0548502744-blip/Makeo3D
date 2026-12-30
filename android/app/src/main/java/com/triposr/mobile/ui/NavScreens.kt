package com.triposr.mobile.ui

import com.triposr.mobile.Maker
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.AppState
import com.triposr.mobile.Creations
import com.triposr.mobile.Creations.Kind
import com.triposr.mobile.Screen
import com.triposr.mobile.tr

/** One thing the user can make: what the lists, the search and "used lately" all show. */
class Entry(val id: String, val icon: ImageVector, val group: Category?, val label: () -> String, val blurb: () -> String, val open: () -> Unit)

/** The groups on the Make screen. Texts are Hebrew keys, translated when read. */
enum class Category(private val labelHe: String, private val blurbHe: String, val icon: ImageVector) {
    PHOTO("מתמונה להדפסה", "ליתופן, מגנט, פאזל, תליון ועוד", Icons.Rounded.Image),
    TEXT("שם וטקסט", "מחזיק מפתחות, שלט, סימנייה ועוד", Icons.Rounded.TextFields),
    MOLD("תבניות יציקה", "נרות, סבון, גבס וסיליקון", Icons.Rounded.Science),
    HOME("לבית ולשולחן", "מעמד לטלפון, מסגרת, קופסה", Icons.Rounded.PhoneAndroid);

    val label get() = tr(labelHe)
    val blurb get() = tr(blurbHe)
    /** The group's own color, wherever it or its products show up. */
    val color: Color get() = when (this) { PHOTO -> C.Blue; TEXT -> C.Pink; MOLD -> C.Orange; HOME -> C.Teal }
}

/** Everything that can be made, grouped. Nothing is listed anywhere else. */
object Catalog {
    private fun of(k: Kind) = Entry(k.name, k.icon(), groupOf(k), { k.label }, { k.blurb() }) { AppState.openExtra(k) }

    private fun groupOf(k: Kind): Category = when (k) {
        in photoKinds -> Category.PHOTO
        in textKinds -> Category.TEXT
        Kind.MOLD -> Category.MOLD
        else -> Category.HOME
    }
    private val photoKinds get() = listOf(Kind.TOY, Kind.LITHOPHANE, Kind.RELIEF, Kind.MAGNET, Kind.PENDANT, Kind.MEDAL, Kind.PUZZLE, Kind.PLANTER,
        Kind.NIGHT, Kind.STENCIL, Kind.COOKIE)
    private val textKinds get() = listOf(Kind.NAME, Kind.QR, Kind.SIGN, Kind.BOOKMARK, Kind.PETTAG, Kind.TOPPER, Kind.STAMP, Kind.SEAL)

    val photo3d = Entry("PHOTO3D", Icons.Rounded.ViewInAr, null, { tr("תמונה לתלת־ממד") }, { tr("מודל מלא מכל זווית, מתמונה אחת") }) { Maker.startNew() }

    val sculpt = Entry("SCULPT", Icons.Rounded.Edit, null, { tr("ציור ופיסול") }, { tr("מצורה או מציור באצבע, ומעצבים במגע") }) {
        AppState.navigate(Screen.Sculpt)
    }

    private val siliconeMaster = Entry("MOLD_MASTER", Icons.Rounded.Science, Category.MOLD, { tr("תבנית־אם לסיליקון") },
        { tr("יוצקים סיליקון ומקבלים תבנית גמישה") }) {
        AppState.draft = AppState.Draft(Kind.MOLD, "", Creations.Options(sizeMm = 80f, reliefMm = 12f, moldMaster = true), null)
        AppState.openExtra(Kind.MOLD)
    }
    private val chess = Entry("CHESS", Icons.Rounded.EmojiEvents, Category.HOME, { tr("שח אישי") }, { tr("סט כלים מהדגמים שיצרת") }) {
        AppState.navigate(Screen.Chess)
    }
    private val twoHalves = Entry("MOLD2", Icons.Rounded.ViewInAr, Category.MOLD, { tr("תבנית משני חצאים") },
        { tr("לדגם תלת־ממד קיים: בחר דגם מהפרויקטים") }) {
        AppState.navigateRoot(Screen.Projects)
        Actions.toast(AppState.app, tr("בחר דגם תלת־ממד, לחץ \"עריכה\" ואז \"תבנית יציקה משני חצאים\""))
    }

    fun entries(c: Category): List<Entry> = when (c) {
        Category.PHOTO -> photoKinds.map { of(it) }
        Category.TEXT -> textKinds.map { of(it) }
        Category.MOLD -> listOf(of(Kind.MOLD), siliconeMaster, twoHalves)
        Category.HOME -> listOf(Kind.STAND, Kind.FRAME, Kind.BOX).map { of(it) } + chess
    }

    fun all(): List<Entry> = listOf(photo3d, sculpt) + Category.entries.flatMap { entries(it) }

    fun find(id: String): Entry? = all().firstOrNull { it.id == id }

    /** Entries whose name or description contains [query]. */
    fun search(query: String, within: List<Entry> = all()): List<Entry> {
        val q = query.trim()
        return within.filter { it.label().contains(q, ignoreCase = true) || it.blurb().contains(q, ignoreCase = true) }
    }
}

@Composable
fun SearchField(query: String, placeholder: String, onChange: (String) -> Unit) {
    OutlinedTextField(query, onChange, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(18.dp),
        placeholder = { Text(placeholder, color = C.Sub, fontSize = 14.sp) },
        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = C.Sub) },
        trailingIcon = { if (query.isNotEmpty()) Icon(Icons.Rounded.Close, tr("נקה"), tint = C.Sub, modifier = Modifier.pressable { onChange("") }) },
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = C.Violet, unfocusedBorderColor = C.Stroke,
            focusedTextColor = C.Text, unfocusedTextColor = C.Text, cursorColor = C.Violet,
            focusedContainerColor = C.veil(0x14), unfocusedContainerColor = C.veil(0x0D)))
}

/** A row that opens something: icon, title, a description that wraps, and a chevron. */
@Composable
fun OpenRow(icon: ImageVector, title: String, detail: String, tint: Color = C.Violet, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp)).pressable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, 44.dp, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (detail.isNotEmpty()) Text(detail, color = C.Sub, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = C.Faint, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun EntryRow(e: Entry) = OpenRow(e.icon, e.label(), e.blurb(), e.group?.color ?: C.Violet, onClick = e.open)

/** The main action: a photo into a 3D model. */
@Composable
fun PhotoHero(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.Primary)
        .pressable { Maker.startNew() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ViewInAr, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("תמונה לתלת־ממד"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(tr("מודל מלא מכל זווית, מתמונה אחת"), color = Color(0xE6FFFFFF), fontSize = 13.sp)
        }
        Icon(Icons.Rounded.AddPhotoAlternate, null, tint = Color.White)
    }
}

/** Search results, or a line saying there are none. */
@Composable
fun SearchResults(query: String, within: List<Entry> = Catalog.all()) {
    val hits = Catalog.search(query, within)
    if (hits.isEmpty()) Text(tr("לא נמצאו תוצאות"), color = C.Sub, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
    hits.forEach { EntryRow(it) }
}

/** One place for "working", "done" and "something went wrong", the same on every screen. */
enum class BannerKind { BUSY, OK, ERROR }

@Composable
fun StatusBanner(text: String, kind: BannerKind, modifier: Modifier = Modifier) {
    val color = when (kind) { BannerKind.BUSY -> C.Violet; BannerKind.OK -> C.Green; BannerKind.ERROR -> C.Red }
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (kind) {
            BannerKind.BUSY -> androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = color, strokeWidth = 2.dp)
            BannerKind.OK -> Icon(Icons.Rounded.CheckCircle, null, tint = color, modifier = Modifier.size(20.dp))
            BannerKind.ERROR -> Icon(Icons.Rounded.Warning, null, tint = color, modifier = Modifier.size(20.dp))
        }
        Text(text, color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

/** A group of less-used options that opens and closes. */
@Composable
fun Advanced(title: String = tr("מתקדם"), content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).pressable { open = !open }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = C.Violet, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(if (open) tr("הסתר") else tr("הצג"), color = C.Sub, fontSize = 13.sp)
    }
    if (open) content()
}

/** Make: everything on one screen, in groups; the pills on top show one group, the search finds anything. */
@Composable
fun MakeScreen() {
    var query by remember { mutableStateOf("") }
    val only = Category.entries.firstOrNull { it.name == AppState.category }
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("יצירה"))
        Box(Modifier.padding(horizontal = 20.dp)) { SearchField(query, tr("חיפוש יצירה… למשל \"מגנט\"")) { query = it } }
        if (query.isBlank()) Pills(listOf<Category?>(null) + Category.entries, only, { it?.label ?: tr("הכול") },
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { AppState.category = it?.name ?: "" }
        else Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (query.isNotBlank()) SearchResults(query)
            else {
                if (only == null) {
                    PhotoHero()
                    EntryRow(Catalog.sculpt)
                }
                for (c in Category.entries) {
                    if (only != null && c != only) continue
                    if (only == null) GroupTitle(c.label)
                    for (row in Catalog.entries(c).chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (e in row) ToolTile(e.icon, e.label(), c.color, Modifier.weight(1f), e.open)
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
