package com.triposr.mobile.ui

import com.triposr.mobile.Gallery
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.AppState
import com.triposr.mobile.Chess
import com.triposr.mobile.Creations
import com.triposr.mobile.Project
import com.triposr.mobile.tr

/** A chess set of one's own: which saved model plays which piece. */
@Composable
fun ChessScreen(start: Map<Chess.Role, Project> = emptyMap()) {
    val chosen = remember { mutableStateMapOf<Chess.Role, Project>().also { it.putAll(start) } }
    var picking by remember { mutableStateOf<Chess.Role?>(null) }
    val busy = Creations.busy
    Column(Modifier.fillMaxSize()) {
        TopBar(tr("שח אישי"), onBack = { AppState.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(tr("בחר דגם לכל כלי. כל אחד מקבל גובה ובסיס עגול של סט שח רגיל. מדפיסים פעמיים, בשני צבעים: צד לכל שחקן."),
                color = C.Sub, fontSize = 14.sp, lineHeight = 20.sp)
            for (row in Chess.Role.entries.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (r in row) {
                    val p = chosen[r]
                    Column(Modifier.weight(1f).glass(RoundedCornerShape(22.dp)).pressable { if (busy == null) picking = r }.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                            val pic = p?.let { rememberThumb(it) }
                            if (pic != null) Image(pic.asImageBitmap(), null, Modifier.fillMaxSize())
                            else Icon(Icons.Rounded.Add, null, tint = C.Faint, modifier = Modifier.size(36.dp))
                        }
                        Text(if (r.count > 1) r.label + " × " + r.count else r.label, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(p?.name ?: tr("בחר דגם"), color = if (p == null) C.Violet else C.Sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Creations.error?.let { StatusBanner(it, BannerKind.ERROR) }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            if (busy != null) StatusBanner(busy, BannerKind.BUSY, Modifier.padding(bottom = 8.dp))
            GradientButton(tr("צור {0} כלים", chosen.keys.sumOf { it.count }), Modifier.fillMaxWidth(), Icons.Rounded.EmojiEvents,
                enabled = chosen.isNotEmpty() && busy == null) { Creations.chess(chosen.toMap()) }
        }
    }
    picking?.let { r ->
        PickModel(r.label, tr("עוד אין דגמים. קודם צור דגם מתמונה."), Gallery.projects.filter { it.group != "craft" || it.kind == "SCULPT" }, { picking = null }) { chosen[r] = it }
    }
}
