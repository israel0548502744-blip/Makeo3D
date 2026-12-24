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
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.TouchApp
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
    const val NOTES = 2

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
        Item(Icons.Rounded.AutoAwesome, tr("עיצוב חדש ומסודר"), tr("כל דבר במקום אחד: בית נקי, כל היצירות במסך אחד, וכל ההגדרות במסך אחד.")),
        Item(Icons.Rounded.ViewInAr, tr("המודל המדויק הוא הראשי"), tr("הוא בונה צורה חדה יותר. המודל המהיר נשאר לתוצאה בשניות, ובוחרים ביניהם לפני כל יצירה.")),
        Item(Icons.Rounded.TouchApp, tr("מסך תוצאה נקי"), tr("הדגם על כל המסך, וארבע פעולות למטה: תצוגה, עריכה, שיתוף והדפסה.")),
        Item(Icons.Rounded.CheckCircle, tr("שינויים לא הולכים לאיבוד"), tr("אם ערכת ולא שמרת, האפליקציה תשאל לפני שיוצאים.")),
        Item(Icons.Rounded.Draw, tr("ציור על כל המסך"), tr("לוח ציור גדול שלא זז בזמן שמציירים, ורואים את עובי הקו לפני.")),
        Item(Icons.Rounded.BatteryChargingFull, tr("פחות סוללה"), tr("הרקע והכפתורים כבר לא זזים כל הזמן.")),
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
