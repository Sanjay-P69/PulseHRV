package com.pulsehrv.app.mobile.ui.main

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.UserProfile
import com.pulsehrv.app.mobile.data.AppSetup
import com.pulsehrv.app.mobile.data.WatchModel
import com.pulsehrv.app.mobile.ui.common.MainButton

/**
 * The first start: a short note, then three questions (the watch, workouts, age). The app then shows only what fits:
 * no watch screens without a supported watch, no workout cards without workouts. Everything can be changed in Settings.
 */
@Composable
fun FirstStart(onDone: () -> Unit) {
    var introduced by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (!introduced) return HowToUse { introduced = true }
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var watch by remember { mutableStateOf(WatchModel.GALAXY) }
    var workouts by remember { mutableIntStateOf(0) }
    var age by remember { mutableStateOf("") }
    Surface(color = HealthColors.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
            Text(if (step == 0) "Welcome to PulseHRV" else "Question $step of 3", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    0 -> {
                        Title("Your heart's rhythm, in plain words")
                        Body("PulseHRV measures heart rate variability (HRV): the small changes between heartbeats. Higher than your own normal usually means rested; lower, busy or strained.")
                        Surface(shape = RoundedCornerShape(20.dp), color = HealthColors.innerSurface) {
                            Body("PulseHRV is for your own wellbeing, not for diagnosis. See a doctor if you feel unwell. Your readings stay on this phone and in your own Google Drive backup, if you turn it on.", Modifier.padding(16.dp))
                        }
                    }
                    1 -> {
                        Title("How will you take readings?")
                        Choices(WatchModel.entries.map { it to (it.label to it.detail) }, watch) { watch = it }
                    }
                    2 -> {
                        Title("Do you track workouts in an app?")
                        Choices(listOf(0 to ("Fitify" to "Every exercise, its sets and time"), 1 to ("Another app" to "Add it in Settings, Workout apps, with its Play Store link"), 2 to ("No" to "No workout cards")), workouts) { workouts = it }
                    }
                    else -> {
                        Title("Your age")
                        Body("Used for heart-rate zones in workouts and for calories. You can skip it.")
                        OutlinedTextField(age, { t -> age = t.filter(Char::isDigit).take(3) }, label = { Text("Age in years") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton(onClick = { step-- }, modifier = Modifier.heightIn(min = 56.dp)) { Text("Back", fontSize = TypeScale.title) }
                MainButton(if (step < 3) "Next" else "Start using PulseHRV", Modifier.weight(1f)) {
                    if (step < 3) step++ else {
                        age.toIntOrNull()?.takeIf { it in 10..110 }?.let { context.getSharedPreferences("pulse_prefs", android.content.Context.MODE_PRIVATE).edit().putInt(UserProfile.PREF_AGE, it).apply() }
                        AppSetup.update(context) { it.copy(firstStartDone = true, watch = watch, workouts = workouts != 2, fitify = workouts == 0) }
                        onDone()
                    }
                }
            }
        }
    }
}

@Composable private fun Title(t: String) = Text(t, color = HealthColors.titleColor, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium)
@Composable private fun Body(t: String, modifier: Modifier = Modifier) = Text(t, color = HealthColors.bodyColor, fontSize = TypeScale.body, lineHeight = 23.sp, modifier = modifier)

@Composable
private fun <T> Choices(options: List<Pair<T, Pair<String, String>>>, selected: T, onPick: (T) -> Unit) = Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { (v, text) ->
        Surface(shape = RoundedCornerShape(20.dp), color = if (v == selected) HealthColors.tile else HealthColors.cardBackground,
            modifier = Modifier.fillMaxWidth().selectable(v == selected, role = Role.RadioButton) { onPick(v) }) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                RadioButton(selected = v == selected, onClick = null)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(text.first, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
                    Text(text.second, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}
