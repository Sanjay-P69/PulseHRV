package com.pulsehrv.app.mobile.ui.main

import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.ui.common.AppIcons

/** The three places in the app. Settings opens from the gear on Today. */
enum class MainTab(val label: String, val icon: ImageVector) {
    TODAY("Today", AppIcons.home),
    BREATHE("Breathe", AppIcons.breathe),
    HISTORY("History", AppIcons.chart)
}

/** Why the watch can't start a reading now; null when it can. */
fun watchBlocker(connected: Boolean, charging: Boolean, onWrist: Boolean): String? = when {
    !connected -> "Watch not connected"; charging -> "Watch is charging"; !onWrist -> "Watch is not on your wrist"; else -> null
}

/**
 * The floating bar with its one Measure button, drawn over the screen. Measure opens two choices, the watch
 * or the phone camera; while a reading runs the same button stops it and shows the time left.
 */
@Composable
fun FloatingNav(
    tab: MainTab, onTab: (MainTab) -> Unit,
    /** Text on the button while a reading runs ("1:20"), else null. */
    measuring: String?,
    watchBlocker: String?,
    onStop: () -> Unit,
    /** One reading, from the strap when it answers, else from the watch. */
    onReading: () -> Unit, onMeasureCamera: () -> Unit,
    onExerciseStrap: () -> Unit = {},
    onEcg: () -> Unit = {},
    /** A strap is set up on this phone, so a reading does not need the watch. */
    hasStrap: Boolean = false,
    /** Neither watch nor strap is connected: the camera comes first. */
    cameraFirst: Boolean = false,
    modifier: Modifier = Modifier, startOpen: Boolean = false,
    /** Without a supported watch or a strap there is no "Reading" choice, only the camera for a reading. */
    hasWatch: Boolean = true,
    /** Only the current place and the button, while the page is scrolled down. */
    small: Boolean = false,
    /** Slid out of sight while the page is scrolled down. */
    hidden: Boolean = false,
    /** A tap on the small bar brings the whole bar back. */
    onExpand: () -> Unit = {}
) {
    var open by remember { mutableStateOf(startOpen) }
    if (open) androidx.activity.compose.BackHandler { open = false }
    LaunchedEffect(measuring != null) { if (measuring != null) open = false }
    val tall by animateDpAsState(if (small && !open && measuring == null) 48.dp else 64.dp, label = "bar")
    val low = small && !open && measuring == null
    // Never out of sight while a reading runs or the menu is open.
    val down by animateDpAsState(if (hidden && !open && measuring == null) 160.dp else 0.dp, label = "hide")
    Box(modifier.fillMaxSize()) {
        if (open) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close menu") { open = false })
        else if (!hidden || measuring != null) Fade(Modifier.align(Alignment.BottomCenter), tall + 72.dp)
        if (open) Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 100.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            val first = remember { cameraFirst } // as it was when the menu opened
            val camera = @Composable { Choice(Icons.Outlined.PhotoCamera, "Camera reading", null) { open = false; onMeasureCamera() } }
            // Offered only while the strap answers, or while an exercise is already being recorded.
            val recording by com.pulsehrv.app.mobile.strap.StrapExerciseService.run.collectAsState()
            if (com.pulsehrv.app.mobile.ui.today.rememberStrapHere() || recording.running) Choice(Icons.Outlined.DirectionsRun, "Exercise with the strap", null) { open = false; onExerciseStrap() }
            if (first) camera()
            if (hasStrap || hasWatch) Choice(AppIcons.pulse, "Reading, 3 min", watchBlocker.takeUnless { hasStrap }) { open = false; onReading() }
            Choice(AppIcons.heart, "ECG from the strap", null) { open = false; onEcg() }
            if (!first) camera()
        }
        Row(Modifier.align(Alignment.BottomCenter).offset { androidx.compose.ui.unit.IntOffset(0, down.roundToPx()) }.navigationBarsPadding().padding(bottom = if (low) Space.s else Space.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Surface(shape = CircleShape, color = HealthColors.teal, shadowElevation = 3.dp) {
                Row(Modifier.height(tall).padding(if (low) 0.dp else 4.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MainTab.entries.forEach { t ->
                        val on = t == tab
                        val pill by animateColorAsState(if (on) HealthColors.background else HealthColors.teal, label = "tab")
                        val ink = if (on) HealthColors.teal else HealthColors.onAccent
                        val grow by animateFloatAsState(if (on) 1.15f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "icon")
                        AnimatedVisibility(visible = on || !low, modifier = Modifier.fillMaxHeight()) {
                            Row(
                                Modifier.fillMaxHeight().clip(CircleShape).background(pill).selectable(on, role = Role.Tab) { open = false; if (low) onExpand() else onTab(t) }
                                    .semantics { contentDescription = t.label }.widthIn(min = 56.dp).padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(t.icon, null, Modifier.graphicsLayer { scaleX = grow; scaleY = grow }, tint = ink)
                                AnimatedVisibility(visible = on && !low, enter = expandHorizontally(spring(dampingRatio = 0.7f)) + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                                    Text(t.label, color = ink, fontSize = TypeScale.body, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(start = Space.s))
                                }
                            }
                        }
                    }
                }
            }
            val corner by animateDpAsState(if (open) 32.dp else 20.dp, label = "corner")
            Surface(
                onClick = { if (measuring != null) onStop() else open = !open },
                shape = RoundedCornerShape(corner), shadowElevation = 3.dp,
                color = if (measuring != null) HealthColors.strained else if (open) HealthColors.teal else HealthColors.measure,
                contentColor = if (measuring != null || open) HealthColors.onAccent else HealthColors.onMeasure,
                modifier = Modifier.height(tall).widthIn(min = tall).semantics { contentDescription = if (measuring != null) "Stop reading, $measuring left" else if (open) "Close menu" else "Measure" }
            ) {
                if (measuring != null) Column(Modifier.padding(horizontal = Space.m), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Stop", fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                    Text(measuring, fontSize = TypeScale.body, style = TextStyle(fontFeatureSettings = "tnum"))
                } else Box(contentAlignment = Alignment.Center) { Icon(if (open) AppIcons.close else AppIcons.pulse, null, Modifier.size(28.dp)) }
            }
        }
    }
}

@Composable
private fun Choice(icon: ImageVector, label: String, blocker: String?, onClick: () -> Unit) = Surface(
    onClick = onClick, shape = CircleShape, shadowElevation = 3.dp,
    color = if (blocker == null) HealthColors.measure else HealthColors.innerSurface,
    contentColor = if (blocker == null) HealthColors.onMeasure else HealthColors.titleColor
) {
    Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(22.dp))
        Column {
            Text(label, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
            blocker?.let { Text(it, fontSize = TypeScale.caption) }
        }
    }
}

/** Screen text fades out behind the bar, so the two never mix. */
@Composable
private fun Fade(modifier: Modifier, height: androidx.compose.ui.unit.Dp = 136.dp) = Box(
    modifier.fillMaxWidth().height(height).background(Brush.verticalGradient(0f to HealthColors.background.copy(alpha = 0f), 0.5f to HealthColors.background.copy(alpha = 0.96f)))
)

/** Settings and a reading's page aren't one of the three places, so they show the way back instead of the bar. */
@Composable
fun BackToToday(onClick: () -> Unit, modifier: Modifier = Modifier, text: String = "Today") = Box(modifier.fillMaxSize()) {
    Fade(Modifier.align(Alignment.BottomCenter))
    Surface(onClick = onClick, shape = CircleShape, color = HealthColors.teal, contentColor = HealthColors.onAccent, shadowElevation = 3.dp,
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = Space.l)) {
        Row(Modifier.height(64.dp).padding(start = 20.dp, end = 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.l)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
            Text(text, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
        }
    }
}
