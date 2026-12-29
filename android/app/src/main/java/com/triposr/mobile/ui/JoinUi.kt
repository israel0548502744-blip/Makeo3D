package com.triposr.mobile.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.triposr.mobile.AppState
import com.triposr.mobile.Joiner
import com.triposr.mobile.Project
import com.triposr.mobile.tr
import kotlin.math.roundToInt

/** Which of the other models to join with this one. */
@Composable
fun JoinDialog(self: Project, onClose: () -> Unit, onPick: (Project) -> Unit) {
    val others = AppState.projects.filter { it.id != self.id }
    PickModel(tr("חיבור דגם נוסף"), tr("אין עוד דגמים לחבר. קודם צור דגם נוסף."), others, onClose, onPick)
}

/** A grid of saved models to pick one from; [none] is shown when there are none. */
@Composable
fun PickModel(title: String, none: String, list: List<Project>, onClose: () -> Unit, onPick: (Project) -> Unit) {
    ToolDialog(title, null, onClose, {}) {
        if (list.isEmpty()) Text(none, color = C.Sub, fontSize = 14.sp)
        else LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxWidth().heightIn(max = 420.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { p ->
                Column(Modifier.pressable { onClose(); onPick(p) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).glass(RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        rememberThumb(p)?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().padding(6.dp)) }
                    }
                    Text(p.name, color = C.Text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The sliders that place the second model, with the result on show above them. */
@Composable
fun JoinPanel(j: Joiner, place: Joiner.Place, busy: Boolean, onPlace: (Joiner.Place) -> Unit, onCancel: () -> Unit, onDone: () -> Unit) {
    var spot by remember { mutableStateOf<Joiner.Spot?>(Joiner.Spot.TOP) }
    // Right on the slider is right on the screen, also in a right-to-left language.
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("איפה לחבר?"), color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            CloseX(onCancel)
        }
        Pills(Joiner.Spot.entries.toList(), spot, { when (it) { Joiner.Spot.TOP -> tr("למעלה"); Joiner.Spot.SIDE -> tr("בצד"); Joiner.Spot.FRONT -> tr("לפנים"); null -> "" } }) {
            spot = it; if (it != null) onPlace(j.at(it, place.scale))
        }
        val r = j.reach
        Column(Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState())) {
        ValueSlider(tr("גודל: {0}%", (place.scale * 100).roundToInt()), place.scale, { onPlace(place.copy(scale = it)) }, 0.05f..1.5f)
        ValueSlider(tr("ימינה ושמאלה"), place.x * way, { spot = null; onPlace(place.copy(x = it * way)) }, (j.middleX * way - r)..(j.middleX * way + r))
        ValueSlider(tr("למעלה ולמטה"), place.y, { spot = null; onPlace(place.copy(y = it)) }, (j.low - r / 2)..(j.high + r / 4))
        ValueSlider(tr("קדימה ואחורה"), place.z, { spot = null; onPlace(place.copy(z = it)) }, (j.middleZ - r)..(j.middleZ + r))
        ValueSlider(tr("סיבוב: {0}°", place.turn.roundToInt()), place.turn, { onPlace(place.copy(turn = it)) }, -180f..180f)
        }
        Text(tr("כדאי שהדגמים ייכנסו מעט זה בזה, כדי שיודפסו כחלק אחד."), color = C.Sub, fontSize = 12.sp, lineHeight = 17.sp)
        GradientButton(tr("חבר"), Modifier.fillMaxWidth(), enabled = !busy) { onDone() }
    }
}
