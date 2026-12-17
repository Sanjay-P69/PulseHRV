package com.pulsehrv.app.mobile

import com.pulsehrv.app.mobile.ui.main.PulseHrvNavTab
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// -------------------------------------------------------------------------------------------------
// 6. BOTTOM NAVIGATION (Feed, Center Heart Button, Data)
// -------------------------------------------------------------------------------------------------
@Composable
fun PulseHrvBottomNavigation(
    activeTab: PulseHrvNavTab,
    onTabSelected: (PulseHrvNavTab) -> Unit
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = HealthColors.onSurface,
        selectedTextColor = HealthColors.onSurface,
        indicatorColor = HealthColors.teal.copy(alpha = 0.22f),
        unselectedIconColor = HealthColors.onSurfaceMuted,
        unselectedTextColor = HealthColors.onSurfaceMuted
    )
    Column {
        HorizontalDivider(color = HealthColors.cardBorder, thickness = 1.dp)
        NavigationBar(
            containerColor = HealthColors.cardBackground,
            tonalElevation = 0.dp
        ) {
            NavigationBarItem(
                selected = activeTab == PulseHrvNavTab.FEED,
                onClick = { onTabSelected(PulseHrvNavTab.FEED) },
                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                label = { Text("Feed", maxLines = 1) },
                colors = itemColors
            )
            NavigationBarItem(
                selected = activeTab == PulseHrvNavTab.BREATHING,
                onClick = { onTabSelected(PulseHrvNavTab.BREATHING) },
                icon = { Icon(Icons.Default.Air, contentDescription = null) },
                label = { Text("Breathing", maxLines = 1) },
                colors = itemColors
            )
            NavigationBarItem(
                selected = activeTab == PulseHrvNavTab.DATA,
                onClick = { onTabSelected(PulseHrvNavTab.DATA) },
                icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                label = { Text("Data Insights", maxLines = 1) },
                colors = itemColors
            )
            NavigationBarItem(
                selected = activeTab == PulseHrvNavTab.SETTINGS,
                onClick = { onTabSelected(PulseHrvNavTab.SETTINGS) },
                icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                label = { Text("Settings", maxLines = 1) },
                colors = itemColors
            )
        }
    }
}

/** Manual 3-minute reading button. Sits above the navigation bar (Scaffold FAB slot), never inside it. */
@Composable
fun ManualMeasureFab(
    isMeasuring: Boolean,
    remainingSeconds: Int,
    isConnected: Boolean = true,
    isOnBody: Boolean = true,
    isCharging: Boolean = false,
    beats: Int = 0,
    beatTarget: Int = 0,
    onMeasureClicked: () -> Unit
) {
    val running = isMeasuring && remainingSeconds > 0
    // A 300-beat reading (started on the watch) counts beats instead of time.
    val progressText = if (beatTarget > 0) "$beats/$beatTarget"
        else "${remainingSeconds / 60}:${(remainingSeconds % 60).toString().padStart(2, '0')}"
    val canStart = isConnected && isOnBody && !isCharging
    val disabled = !canStart && !running
    val label = when {
        running -> "Stop • $progressText"
        disabled && isCharging -> "Watch charging"
        disabled && !isConnected -> "Watch offline"
        disabled -> "Wear watch"
        else -> "Manual reading"
    }
    val short = when {
        running -> "Stop\n$progressText"
        disabled && isCharging -> "Charging"
        disabled && !isConnected -> "Offline"
        disabled -> "Wear\nwatch"
        else -> "Take\nreading"
    }
    val heart = androidx.compose.foundation.shape.GenericShape { sz, _ ->
        val w = sz.width; val h = sz.height
        moveTo(w / 2f, h * 0.98f)
        cubicTo(w * 0.1f, h * 0.68f, -w * 0.02f, h * 0.38f, w * 0.12f, h * 0.16f)
        cubicTo(w * 0.26f, -h * 0.04f, w * 0.46f, h * 0.02f, w / 2f, h * 0.2f)
        cubicTo(w * 0.54f, h * 0.02f, w * 0.74f, -h * 0.04f, w * 0.88f, h * 0.16f)
        cubicTo(w * 1.02f, h * 0.38f, w * 0.9f, h * 0.68f, w / 2f, h * 0.98f)
        close()
    }
    Surface(
        onClick = onMeasureClicked,
        shape = heart,
        color = if (disabled) HealthColors.innerSurface else HealthColors.danger,
        contentColor = if (disabled) HealthColors.subtitleColor else Color.White,
        shadowElevation = 6.dp,
        modifier = Modifier.size(width = 96.dp, height = 88.dp).semantics { contentDescription = label }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(bottom = 14.dp)) {
            Text(
                short, fontWeight = FontWeight.Bold, fontSize = if (running) TypeScale.title else TypeScale.caption, lineHeight = if (running) 21.sp else 16.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}




