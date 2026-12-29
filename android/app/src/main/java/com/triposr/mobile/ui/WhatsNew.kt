package com.triposr.mobile.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Toys
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.BuildConfig
import com.triposr.mobile.tr

/**
 * "What's new", on the whole screen, once after an update that brings something worth telling.
 * Someone who installs fresh gets the tour instead, so it is marked as seen for them.
 * Bump [NOTES] and rewrite [items] when a release has news.
 */
object WhatsNew {
    /** Which notes these are; shown when the phone has seen an older number. */
    const val NOTES = 5

    var show by mutableStateOf(false)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun showIfNew(ctx: Context) {
        val p = prefs(ctx)
        if (p.getInt("whats_new_seen", 0) >= NOTES) return
        if (p.getBoolean("tour_done", false)) show = true
        else p.edit().putInt("whats_new_seen", NOTES).apply()
    }

    fun close(ctx: Context) {
        show = false
        prefs(ctx).edit().putInt("whats_new_seen", NOTES).apply()
    }

    class Item(val icon: ImageVector, val title: String, val text: String)

    fun items() = listOf(
        Item(Icons.Rounded.Toys, tr("צעצוע מציור, ושח אישי"), tr("ציור של ילד על דף הופך לבובה, והדגמים שלך הופכים לכלי שח. שניהם במסך יצירה.")),
        Item(Icons.Rounded.Brush, tr("צביעה באצבע"), tr("משנים צבע לכל חלק בדגם, או לוקחים צבע מהדגם עצמו.")),
        Item(Icons.Rounded.Apps, tr("סגנונות וחיבור"), tr("הופכים דגם לקוביות או ללבני משחק, ומחברים שני דגמים, כמו כובע על דמות.")),
        Item(Icons.Rounded.ContentCut, tr("הדפסה חכמה יותר"), tr("בוחרים גודל ורואים כמה חומר, זמן ומחיר. אפשר להוסיף בסיס עם שם, או לחתוך דגם גדול לחלקים עם פינים.")),
        Item(Icons.Rounded.Collections, tr("כמה דברים בבת אחת"), tr("בוחרים כמה תמונות והן נהפכות לדגמים אחת אחרי השנייה. רשימת שמות נהפכת למחזיקי מפתחות או שלטים על לוח אחד.")),
        Item(Icons.Rounded.Movie, tr("סרטון לפני ואחרי"), tr("הסרטון לרשתות נפתח בתמונה שלך, והדגם מחליף אותה.")),
        Item(Icons.Rounded.Save, tr("גיבוי, אלבומים ושכפול"), tr("כל הפרויקטים לקובץ אחד ובחזרה, מההגדרות. בתפריט של כל פרויקט: אלבום ושכפול.")),
        Item(Icons.Rounded.CheckCircle, tr("בדיקת תמונה והשוואה"), tr("האפליקציה אומרת לפני היצירה אם התמונה מתאימה, ואפשר להשוות בין שני המודלים.")),
    )
}

@Composable
fun WhatsNewOverlay() {
    if (!WhatsNew.show) return
    val ctx = LocalContext.current
    BackHandler { WhatsNew.close(ctx) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C.SheetTop, C.Bg))).pointerInput(Unit) { detectTapGestures { } }) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp, vertical = 20.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(52)
                    Spacer(Modifier.width(14.dp))
                    Text(tr("מה חדש"), color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(BuildConfig.VERSION_NAME, color = C.Violet, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(C.Violet.copy(alpha = 0.18f))
                            .padding(horizontal = 10.dp, vertical = 4.dp))
                }
                WhatsNew.items().forEach {
                    Row(verticalAlignment = Alignment.Top) {
                        IconTile(it.icon, 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(it.title, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(it.text, color = C.Sub, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            GradientButton(tr("מעולה, בוא נתחיל"), Modifier.fillMaxWidth()) { WhatsNew.close(ctx) }
        }
    }
}
