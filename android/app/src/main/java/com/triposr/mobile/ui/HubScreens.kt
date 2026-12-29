package com.triposr.mobile.ui

import com.triposr.mobile.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Approval
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.FilterFrames
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Signpost
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.AppState
import com.triposr.mobile.Backend
import com.triposr.mobile.Capabilities
import com.triposr.mobile.Creations
import com.triposr.mobile.Extras
import com.triposr.mobile.Generator
import com.triposr.mobile.ModelStore
import com.triposr.mobile.DeviceTier.Tier
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.triposr.mobile.CrashLog
import com.triposr.mobile.Screen
import com.triposr.mobile.Settings
import com.triposr.mobile.Support

fun Creations.Kind.icon(): ImageVector = when (this) {
    Creations.Kind.LITHOPHANE -> Icons.Rounded.Lightbulb
    Creations.Kind.RELIEF -> Icons.Rounded.Terrain
    Creations.Kind.QR -> Icons.Rounded.QrCode2
    Creations.Kind.NAME -> Icons.Rounded.Key
    Creations.Kind.COOKIE -> Icons.Rounded.Cookie
    Creations.Kind.STAMP -> Icons.Rounded.Approval
    Creations.Kind.MOLD -> Icons.Rounded.Science
    Creations.Kind.STENCIL -> Icons.Rounded.ContentCut
    Creations.Kind.MAGNET -> Icons.Rounded.Kitchen
    Creations.Kind.STAND -> Icons.Rounded.PhoneAndroid
    Creations.Kind.FRAME -> Icons.Rounded.FilterFrames
    Creations.Kind.TOPPER -> Icons.Rounded.Cake
    Creations.Kind.PENDANT -> Icons.Rounded.Diamond
    Creations.Kind.SIGN -> Icons.Rounded.Signpost
    Creations.Kind.BOOKMARK -> Icons.Rounded.Bookmark
    Creations.Kind.MEDAL -> Icons.Rounded.MilitaryTech
    Creations.Kind.PLANTER -> Icons.Rounded.LocalFlorist
    Creations.Kind.NIGHT -> Icons.Rounded.Nightlight
    Creations.Kind.PUZZLE -> Icons.Rounded.Extension
    Creations.Kind.SEAL -> Icons.Rounded.Verified
    Creations.Kind.PETTAG -> Icons.Rounded.Pets
    Creations.Kind.BOX -> Icons.Rounded.Inventory2
    Creations.Kind.TOY -> Icons.Rounded.Toys
}

fun Creations.Kind.blurb(): String = when (this) {
    Creations.Kind.LITHOPHANE -> tr("תמונה שנגלית באור")
    Creations.Kind.RELIEF -> tr("תמונה בולטת בצבע")
    Creations.Kind.QR -> tr("קישור, Wi‑Fi, וואטסאפ")
    Creations.Kind.NAME -> tr("שם עם חור לטבעת")
    Creations.Kind.COOKIE -> tr("מציור או מתמונה")
    Creations.Kind.STAMP -> tr("לבצק, חימר ושעווה")
    Creations.Kind.MOLD -> tr("לנרות, סבון, גבס וסיליקון")
    Creations.Kind.STENCIL -> tr("לריסוס ולקישוט")
    Creations.Kind.MAGNET -> tr("למקרר, מתמונה")
    Creations.Kind.STAND -> tr("עם שם")
    Creations.Kind.FRAME -> tr("עם כיתוב")
    Creations.Kind.TOPPER -> tr("שם או צורה")
    Creations.Kind.PENDANT -> tr("או זוג עגילים")
    Creations.Kind.SIGN -> tr("לדלת או לחדר")
    Creations.Kind.BOOKMARK -> tr("עם שם")
    Creations.Kind.MEDAL -> tr("פנים כתבליט")
    Creations.Kind.PLANTER -> tr("תבליט מסביב")
    Creations.Kind.NIGHT -> tr("ליתופן עם בסיס")
    Creations.Kind.PUZZLE -> tr("מתמונה")
    Creations.Kind.SEAL -> tr("למכתבים")
    Creations.Kind.PETTAG -> tr("שם וטלפון")
    Creations.Kind.BOX -> tr("שם על המכסה")
    Creations.Kind.TOY -> tr("ציור של ילד הופך לבובה")
}

private val legalFiles get() = if (com.triposr.mobile.I18n.english)
    listOf("legal/terms_en.txt", "legal/privacy_en.txt", "third_party_licenses.txt")
else listOf("legal/terms_he.txt", "legal/privacy_he.txt", "third_party_licenses.txt")

/** Terms of use, privacy policy and open-source licenses, as tabs. */
@Composable
fun LegalScreen() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(AppState.legalTab) }
    val text = remember(tab) {
        fun read(name: String) = runCatching { ctx.assets.open(name).bufferedReader().readText() }.getOrDefault("")
        // The QNN runtime's third-party notices go with it (Qualcomm's redistribution terms).
        read(legalFiles[tab]) + if (tab == 2) "\n\n==== Qualcomm AI Engine Direct (QNN) notices ====\n\n" + read("qnn_NOTICE.txt") else ""
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("משפטי"), onBack = { AppState.back() })
        Box(Modifier.padding(horizontal = 20.dp)) {
            Segmented(listOf(0, 1, 2), tab, { listOf(tr("תנאי שימוש"), tr("פרטיות"), tr("רישיונות"))[it] }, { tab = it })
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (tab == 2) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(text, color = C.Sub, fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                    modifier = Modifier.fillMaxWidth().glass().padding(14.dp))
            } else LegalText(text)
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Plain-text legal document: first line is the title, numbered lines are headings. */
@Composable
private fun LegalText(text: String) {
    val lines = text.lines()
    Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEachIndexed { i, line ->
            when {
                i == 0 -> GradientText(line, 22.sp)
                line.isBlank() -> Spacer(Modifier.height(4.dp))
                line.first().isDigit() -> Text(line, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp))
                line.startsWith("- ") -> Row {
                    Text("•", color = C.Violet, fontSize = 14.sp, modifier = Modifier.width(14.dp))
                    Text(line.removePrefix("- "), color = C.Sub, fontSize = 14.sp, lineHeight = 21.sp)
                }
                else -> Text(line, color = C.Sub, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
    }
}

/** Shown once, before the first use: short summary of the terms with links to the full text. */
@Composable
fun TermsDialog(onAccept: () -> Unit) {
    AlertDialog(
        onDismissRequest = {}, containerColor = C.CardHigh,
        icon = { Icon(Icons.Rounded.CheckCircle, null, tint = C.Violet) },
        title = { Text(tr("לפני שמתחילים"), color = C.Text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (line in listOf(
                    tr("התמונות שלך לא יוצאות מהטלפון: הכל מעובד במכשיר."),
                    tr("אתה אחראי למה שאתה יוצר. דמויות, לוגואים ומותגים (למשל של דיסני) שייכים לבעליהם: אל תמכור הדפסות שלהם בלי רשות."),
                    tr("המודלים נוצרים בבינה מלאכותית ועלולים להיות לא מדויקים. בדוק לפני הדפסה."),
                )) Row {
                    Text("•", color = C.Violet, modifier = Modifier.width(14.dp))
                    Text(line, color = C.Sub, fontSize = 14.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(tr("תנאי שימוש"), color = C.Violet, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { AppState.openLegal(0) })
                    Text(tr("מדיניות פרטיות"), color = C.Violet, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { AppState.openLegal(1) })
                }
            }
        },
        confirmButton = { TextButton(onAccept) { Text(tr("מסכים, בוא נתחיל"), color = C.Violet, fontWeight = FontWeight.Bold) } },
    )
}

/** Shown over everything when the public config switched this build off; it cannot be dismissed. */
@Composable
fun RetiredScreen(r: com.triposr.mobile.RemoteConfig.Retired) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = {}, containerColor = C.CardHigh,
        icon = { Icon(Icons.Rounded.Bolt, null, tint = C.Violet) },
        title = { Text(tr("צריך לעדכן"), color = C.Text, fontWeight = FontWeight.Bold) },
        text = { Text(r.message, color = C.Sub, fontSize = 14.sp) },
        confirmButton = {
            if (r.url.isNotBlank()) TextButton({
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(r.url))) }
            }) { Text(tr("להתקנה"), color = C.Violet, fontWeight = FontWeight.Bold) }
        },
    )
}

/** True when this screen shows the bottom navigation bar. */
val Screen.isRoot: Boolean get() = this in listOf(Screen.Home, Screen.Make, Screen.Projects, Screen.More)

/** "Waiting for Wi-Fi", with a way to use mobile data instead, under a download in progress. */
@Composable
fun WifiWait(status: ModelStore.Status, pack: com.triposr.mobile.Pack) {
    if (status !is ModelStore.Status.Downloading || !status.waitingForWifi) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.veil(0x12)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("ממתין לוויי־פיי. ההורדה תתחיל לבד כשתתחבר."), color = C.Sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(tr("בנתונים סלולריים"), color = C.Violet, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).pressable {
                scope.launch { runCatching { ModelStore.startDownload(ctx, pack, mobile = true) }.onFailure { CrashLog.error("model download", it) } }
            }.padding(6.dp))
    }
}

