package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.pranayama.OwnVersion

/** Versions saved under a name earlier, and Reset to default. */
@Composable
fun MyVersionsRow(
    versions: List<OwnVersion>, remembered: Boolean,
    onApply: (OwnVersion) -> Unit, onDelete: (OwnVersion) -> Unit, onReset: () -> Unit
) = Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
    versions.forEach { v ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            AssistChip(onClick = { onApply(v) }, label = { Text(v.name, fontSize = TypeScale.body) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp))
            TextButton(onClick = { onDelete(v) }) { Text("Remove") }
        }
    }
    var ask by remember { mutableStateOf(false) }
    if (remembered) TextButton(onClick = { ask = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reset to default") }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Reset this practice?") },
        text = { Text("Your seconds, length and build-up steps go back to how the practice started.") },
        confirmButton = { TextButton(onClick = { ask = false; onReset() }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Keep mine") } })
}

/** Advanced practices need a tick before Start works. */
@Composable
fun AdvancedConsent(checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.danger.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = onChange).padding(Space.m),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(androidx.compose.material.icons.Icons.Outlined.WarningAmber, contentDescription = null, tint = HealthColors.danger)
            Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(horizontal = Space.s))
            Text("Advanced practice. I have read the take-care note and I'm not pregnant, and have no heart, blood-pressure, " +
                "eye-pressure or recent surgery problems.", color = HealthColors.bodyColor, fontSize = TypeScale.body)
        }
    }
}
