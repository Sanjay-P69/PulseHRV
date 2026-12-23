package com.pulsehrv.app.mobile.ui.pranayama

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.Mudra
import com.pulsehrv.app.mobile.pranayama.MudraCatalog
import com.pulsehrv.app.mobile.ui.common.*

/** Between Start and the count: tap a mudra and the 5 seconds begin. */
@Composable
internal fun MudraStep(title: String, mudras: List<Mudra>, onBack: () -> Unit, onPick: (Mudra?) -> Unit) {
    var all by remember { mutableStateOf(false) }
    BackHandler(enabled = all) { all = false }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar(title, { if (all) all = false else onBack() }, strong = true)
        Text("Choose your mudra", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text("Tap one and the 5 second count starts", color = HealthColors.subtitleColor, fontSize = TypeScale.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp))
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(if (all) MudraCatalog.all else mudras, key = { it.id }) { m ->
                Column(Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onPick(m) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    MudraPicture(m, Modifier.fillMaxWidth().aspectRatio(1f))
                    Text(m.name.removeSuffix(" Mudra"), color = HealthColors.titleColor, fontSize = TypeScale.body, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        Column(Modifier.padding(16.dp)) {
            FilledTonalButton(onClick = { onPick(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = HealthColors.tile, contentColor = HealthColors.onTile)) { Text("Start without a mudra", fontSize = TypeScale.title) }
            if (!all) TextButton(onClick = { all = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("All hand positions", color = HealthColors.teal, fontSize = TypeScale.body) }
        }
    }
}
