package com.pulsehrv.app.mobile.ui.settings

import com.pulsehrv.app.mobile.TypeScale

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors

// Settings → Health Connect section: the connection to Samsung Health data, and the profile used for calories.
// These cards only draw; the screen asks for permissions and SettingsViewModel saves.

@Composable
internal fun HealthConnectCard(
    available: Boolean,
    connected: Boolean,
    hrvWriteAllowed: Boolean,
    spo2Allowed: Boolean,
    onRequestPermissions: () -> Unit
) {
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Sleep and workouts from Samsung Health", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body)
            Text(
                when {
                    !available -> "Health Connect isn't installed or needs an update on this phone. Install it from the Play Store, then come back."
                    connected -> "Connected. Night recovery uses your real sleep times and workouts appear in the daily summary. In Samsung Health, turn on sharing to Health Connect for Sleep and Exercise."
                    else -> "Let PulseHRV read sleep and exercise sessions, and optionally save each reading's HRV (RMSSD). In Samsung Health, also turn on sharing to Health Connect."
                },
                color = HealthColors.bodyColor, fontSize = TypeScale.body
            )
            if (available && !connected) {
                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Connect Health Connect", fontWeight = FontWeight.SemiBold) }
            }
            if (available && connected) {
                Text(
                    if (hrvWriteAllowed) "✓ New readings save their HRV (RMSSD) to Health Connect."
                    else "Save HRV: new readings can also store their RMSSD in Health Connect, so other health apps can use it.",
                    color = HealthColors.subtitleColor, fontSize = TypeScale.caption
                )
                if (!hrvWriteAllowed) {
                    OutlinedButton(
                        onClick = onRequestPermissions,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Allow saving HRV", color = HealthColors.teal) }
                }
                Text(
                    if (spo2Allowed) "✓ Blood oxygen can show on the watch face."
                    else "Blood oxygen: the watch face can show Samsung Health's latest value. Allow blood oxygen and background reading.",
                    color = HealthColors.subtitleColor, fontSize = TypeScale.caption
                )
                if (!spo2Allowed) {
                    OutlinedButton(
                        onClick = onRequestPermissions,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Allow blood oxygen", color = HealthColors.teal) }
                }
            }
        }
    }
}

// Profile for calorie estimates: weight and height from Health Connect, age and sex entered once here
@Composable
internal fun ProfileCard(
    weightKg: Float?,
    heightCm: Float?,
    connected: Boolean,
    ageText: String,
    sex: String,
    onAgeTextChange: (String) -> Unit,
    onSexChange: (String) -> Unit,
    onRequestPermissions: () -> Unit
) {
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your profile (for exercise calories)", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = TypeScale.body)
            Text(
                "Weight: ${weightKg?.let { "%.1f kg".format(it) + " · from Health Connect" } ?: "not available"}\n" +
                    "Height: ${heightCm?.let { "${it.toInt()} cm · from Health Connect" } ?: "not available"}",
                color = HealthColors.bodyColor, fontSize = TypeScale.body
            )
            if (connected && (weightKg == null || heightCm == null)) {
                OutlinedButton(onClick = onRequestPermissions, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Allow weight and height", color = HealthColors.teal)
                }
            }
            Text("Health Connect has no age or sex, so enter them once:", color = HealthColors.subtitleColor, fontSize = TypeScale.caption)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ageText,
                    onValueChange = onAgeTextChange,
                    label = { Text("Age") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
                listOf("M" to "Male", "F" to "Female").forEach { (key, label) ->
                    FilterChip(
                        selected = sex == key,
                        onClick = { onSexChange(key) },
                        label = { Text(label) }
                    )
                }
            }
        }
    }
}
