package com.pulsehrv.app.mobile

import androidx.lifecycle.lifecycleScope
import com.pulsehrv.app.mobile.ui.main.PulseHrvMainScreen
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
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TelemetryRepository.init(this)
        takeBreathingExtra(intent)
        // Not when Android brings the app back: that would start a reading nobody asked for.
        if (savedInstanceState == null) takeReadingExtra(intent)
        // Android 13 and later shows no cards until you allow it; asked once by the system, then remembered.
        if (android.os.Build.VERSION.SDK_INT >= 33 && savedInstanceState == null &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        // The first picture is already in the chosen colours.
        val phoneDark = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        HealthColors.isDark = ThemeChoice.dark(ThemeChoice.read(this), phoneDark)
        window.decorView.setBackgroundColor(HealthColors.background.toArgb())
        setContent {
            PulseHrvTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = HealthColors.background
                ) {
                    PulseHrvMainScreen()
                }
            }
        }
    }

    /** The watch takes its reading schedule from here, and may have been out of reach when it changed. */
    override fun onResume() {
        super.onResume()
        val settings = com.pulsehrv.app.mobile.data.SettingsRepository.get(this)
        settings.resendInterval()
        com.pulsehrv.app.mobile.strap.NightAlarm.catchUp(this)
        com.pulsehrv.app.mobile.strap.NightAlarm.arm(this)
        lifecycleScope.launch {
            // Give the stored readings, and any the watch is still sending, time to arrive.
            kotlinx.coroutines.delay(8_000)
            val auto = MeasurementHistoryRepository.allSessions.value.filter { it.triggerType.contains("HOURLY") }.maxOfOrNull { it.timestamp }
            val missed = SkippedReadings.all.value.maxOfOrNull { it.timestamp }
            settings.restartIfSilent(listOfNotNull(auto, missed).maxOrNull())
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeBreathingExtra(intent)
        takeExerciseExtra(intent)
        takeReadingExtra(intent)
    }

    private fun takeReadingExtra(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(ReadingRequest.EXTRA, false) != true) return
        if (intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        // Once only: a rotated or rebuilt screen must not start another.
        intent.removeExtra(ReadingRequest.EXTRA)
        ReadingRequest.asked.value = true
    }

    private fun takeExerciseExtra(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(com.pulsehrv.app.mobile.strap.StrapExerciseService.EXTRA_OPEN, false) == true)
            com.pulsehrv.app.mobile.strap.StrapExerciseService.open.value = true
    }

    /** A breathing notification's Start: open that practice. */
    private fun takeBreathingExtra(intent: android.content.Intent?) {
        intent?.getStringExtra(BreathingNotices.EXTRA_PRACTICE)?.let {
            BreathingNotices.openPractice.value = it
            BreathingNotices.cancelSuggestion(this)
            intent.removeExtra(BreathingNotices.EXTRA_PRACTICE)
        }
    }
}
