package com.pulsehrv.app.mobile.ui.pranayama

import android.content.Context
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.*
import com.pulsehrv.app.mobile.ui.common.*

/** A breathing exercise's own page: Start and "Change time or speed" on top, then rows that open and close. */
@Composable
fun ExerciseInfoScreen(modifier: Modifier, practiceId: String, onBack: () -> Unit, onStart: () -> Unit, onSettings: () -> Unit = onStart,
    /** Null while the saved settings load. */ measureHrv: Boolean? = null, onMeasureHrv: (Boolean) -> Unit = {}) {
    val p = PranayamaCatalog.byId(practiceId) ?: return
    val info = ExerciseInfos.of(practiceId) ?: return
    val links = LocalUriHandler.current
    val context = LocalContext.current
    // Benefits and How to do it are open the first time an exercise is opened, closed afterwards.
    val first = rememberSaveable(practiceId) {
        val prefs = context.getSharedPreferences("practice_pages", Context.MODE_PRIVATE)
        val seen = prefs.getBoolean(practiceId, false)
        if (!seen) prefs.edit().putBoolean(practiceId, true).apply()
        !seen
    }
    Column(modifier) {
        BackBar("Breathing exercises", onBack)
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Text(p.name, color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold)
                    Text("${info.otherName} · ${p.section.label}", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
                }
            }
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        BreathLine(p, Modifier.fillMaxWidth().height(64.dp))
                        if (measureHrv != null) Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).toggleable(measureHrv, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onMeasureHrv),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Measure HRV", color = HealthColors.titleColor, fontSize = TypeScale.body, modifier = Modifier.weight(1f))
                            androidx.compose.material3.Switch(checked = measureHrv, onCheckedChange = null)
                        }
                        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(practiceTime(p), color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                                Text(timing(p), color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp)
                                doneLine(p.id)?.let { Text(it, color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 22.sp) }
                            }
                            Button(onClick = onStart, modifier = Modifier.padding(start = 12.dp).heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent)) {
                                Text("Start", fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                            }
                        }
                        OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp)) {
                            Text("Change time or speed", color = HealthColors.teal, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
            item {
                Fold("Benefits", openAtFirst = first, key = practiceId) {
                    Text("Good for: ${info.goodFor}", color = HealthColors.subtitleColor, fontSize = TypeScale.body, lineHeight = 24.sp, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                    Ticks(info.benefits)
                }
            }
            item { Fold("How to do it", openAtFirst = first, key = practiceId) { Steps(info.howTo) } }
            // Only where a study of this exercise is listed; without one the section is left out (owner, 21 Dec).
            if (info.studiedItself) {
                item {
                    Fold("What research shows", key = practiceId) {
                        Text(info.evidence.text, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
                        if (info.evidence != Evidence.NONE) Text(info.research, color = HealthColors.titleColor, fontSize = TypeScale.body, lineHeight = 24.sp)
                    }
                }
                if (info.references.isNotEmpty()) item {
                    Fold("References", key = practiceId) {
                        info.references.forEach { r ->
                            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { runCatching { links.openUri(r.url) } }, contentAlignment = Alignment.CenterStart) {
                                Text(r.title, color = HealthColors.teal, fontSize = TypeScale.body, lineHeight = 21.sp, textDecoration = TextDecoration.Underline)
                            }
                        }
                    }
                }
            }
            item {
                val n = info.restrictions.size
                Fold("Restrictions", note = "$n ${if (n == 1) "caution" else "cautions"}: tap to read", key = practiceId) { Restrictions(info.restrictions) }
            }
        }
    }
}

/** A titled card that opens and closes; the arrow says which. */
@Composable
private fun Fold(title: String, key: String, openAtFirst: Boolean = false, note: String? = null, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(key, title) { mutableStateOf(openAtFirst) }
    Surface(shape = RoundedCornerShape(22.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close" else "Open") { open = !open }
                .semantics { stateDescription = if (open) "Open" else "Closed" }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
                    if (!open && note != null) Text(note, color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
                }
                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = HealthColors.subtitleColor)
            }
            if (open) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 14.dp), content = content)
        }
    }
}
