package com.pulsehrv.app.mobile.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.UserProfile
import kotlinx.coroutines.launch

// Settings → Health Connect section: the connection to Samsung Health data, and the profile used for calories.

@Composable
internal fun HealthConnectCard() {
    val context = LocalContext.current
    val hcConnected by HealthConnectRepository.connected.collectAsState()
    val hcScope = rememberCoroutineScope()
    val hcAvailable = remember { HealthConnectRepository.isAvailable(context) }
    val hcLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        HealthConnectRepository.permissionContract()
    ) { _ -> hcScope.launch { HealthConnectRepository.refresh(context) } }
    LaunchedEffect(Unit) { HealthConnectRepository.refresh(context) }
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Sleep and workouts from Samsung Health", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                when {
                    !hcAvailable -> "Health Connect isn't installed or needs an update on this phone. Install it from the Play Store, then come back."
                    hcConnected -> "Connected. Night recovery uses your real sleep times and workouts appear in the daily summary. In Samsung Health, turn on sharing to Health Connect for Sleep and Exercise."
                    else -> "Let PulseHRV read sleep and exercise sessions, and optionally save each reading's HRV (RMSSD). In Samsung Health, also turn on sharing to Health Connect."
                },
                color = HealthColors.bodyColor, fontSize = 14.sp
            )
            if (hcAvailable && !hcConnected) {
                Button(
                    onClick = { hcLauncher.launch(HealthConnectRepository.permissions) },
                    colors = ButtonDefaults.buttonColors(containerColor = HealthColors.teal, contentColor = HealthColors.onAccent),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Connect Health Connect", fontWeight = FontWeight.SemiBold) }
            }
            val hrvWrite by HealthConnectRepository.hrvWriteAllowed.collectAsState()
            if (hcAvailable && hcConnected) {
                Text(
                    if (hrvWrite) "✓ New readings save their HRV (RMSSD) to Health Connect."
                    else "Save HRV: new readings can also store their RMSSD in Health Connect, so other health apps can use it.",
                    color = HealthColors.subtitleColor, fontSize = 13.sp
                )
                if (!hrvWrite) {
                    OutlinedButton(
                        onClick = { hcLauncher.launch(HealthConnectRepository.permissions) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Allow saving HRV", color = HealthColors.teal) }
                }
            }
        }
    }
}

// Profile for calorie estimates: weight and height from Health Connect, age and sex entered once here
@Composable
internal fun ProfileCard() {
    val context = LocalContext.current
    val hcConnected by HealthConnectRepository.connected.collectAsState()
    val hcProfile by HealthConnectRepository.profile.collectAsState()
    val pScope = rememberCoroutineScope()
    val bodyLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        HealthConnectRepository.permissionContract()
    ) { _ -> pScope.launch { HealthConnectRepository.refresh(context) } }
    val prefs = remember { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE) }
    var ageText by remember { mutableStateOf(prefs.getInt(UserProfile.PREF_AGE, 0).takeIf { it > 0 }?.toString() ?: "") }
    var sex by remember { mutableStateOf(prefs.getString(UserProfile.PREF_SEX, "") ?: "") }
    Surface(shape = RoundedCornerShape(16.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your profile (for exercise calories)", color = HealthColors.titleColor, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(
                "Weight: ${hcProfile.weightKg?.let { "%.1f kg".format(it) + " · from Health Connect" } ?: "not available"}\n" +
                    "Height: ${hcProfile.heightCm?.let { "${it.toInt()} cm · from Health Connect" } ?: "not available"}",
                color = HealthColors.bodyColor, fontSize = 14.sp
            )
            if (hcConnected && (hcProfile.weightKg == null || hcProfile.heightCm == null)) {
                OutlinedButton(onClick = { bodyLauncher.launch(HealthConnectRepository.permissions) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Allow weight and height", color = HealthColors.teal)
                }
            }
            Text("Health Connect has no age or sex, so enter them once:", color = HealthColors.subtitleColor, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ageText,
                    onValueChange = { v ->
                        ageText = v.filter { it.isDigit() }.take(3)
                        prefs.edit().putInt(UserProfile.PREF_AGE, ageText.toIntOrNull() ?: 0).apply()
                    },
                    label = { Text("Age") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    modifier = Modifier.width(96.dp)
                )
                listOf("M" to "Male", "F" to "Female").forEach { (key, label) ->
                    FilterChip(
                        selected = sex == key,
                        onClick = { sex = key; prefs.edit().putString(UserProfile.PREF_SEX, key).apply() },
                        label = { Text(label) }
                    )
                }
            }
        }
    }
}
