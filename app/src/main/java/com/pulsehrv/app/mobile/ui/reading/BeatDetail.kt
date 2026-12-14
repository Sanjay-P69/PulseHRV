package com.pulsehrv.app.mobile.ui.reading

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.pulsehrv.app.mobile.*

/**
 * Read more: the reading's real beat-to-beat intervals (tachogram) and a button to recalculate it
 * with the current Beat filter setting. Readings taken before beats were stored show a short note.
 * State and actions come from [ReadingDetailViewModel].
 */
@Composable
fun BeatDetailSection(
    session: MeasurementSession,
    beats: BeatsState,
    preview: MeasurementSession?,
    onRecalculate: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Beat-to-beat intervals", color = HealthColors.titleColor, fontWeight = FontWeight.Bold, fontSize = TypeScale.body)
        val data = when (beats) {
            BeatsState.Loading -> return@Column
            BeatsState.NotStored -> {
                Text("Beat intervals are stored for readings taken after this update, so this one can't be drawn or recalculated.",
                    color = HealthColors.captionColor, fontSize = TypeScale.caption)
                return@Column
            }
            is BeatsState.Loaded -> beats
        }
        val tol = data.tolerance
        val cap = data.capMs
        Tachogram(data.beats, data.kept, session.tagList)
        Text("${data.kept.size} of ${data.beats.size} beats kept by the filter (grey dots were removed).",
            color = HealthColors.captionColor, fontSize = TypeScale.caption)
        val p = preview
        if (p == null) {
            OutlinedButton(onClick = onRecalculate, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Recalculate with current filter (${(tol * 100).roundToInt()}%, cap ${if (cap == Double.MAX_VALUE) "off" else "${cap.roundToInt()} ms"})",
                    color = HealthColors.teal)
            }
        } else {
            Text(
                "RMSSD ${session.rmssdStandard.roundToInt()} → ${p.rmssdStandard.roundToInt()} ms · SDNN ${session.sdnnStandard.roundToInt()} → ${p.sdnnStandard.roundToInt()} ms · " +
                    "pNN50 ${session.pnn50Standard.roundToInt()} → ${p.pnn50Standard.roundToInt()}% · Energy ${session.energyWelltory} → ${p.energyWelltory}",
                color = HealthColors.bodyColor, fontSize = TypeScale.body
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSave, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Save new values")
                }
                TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
            }
        }
    }
}
