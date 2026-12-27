package com.pulsehrv.app.mobile.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.MeasurementHistoryRepository
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.data.AppSetup
import com.pulsehrv.app.mobile.data.DailyLog
import com.pulsehrv.app.mobile.data.DayGuide
import com.pulsehrv.app.mobile.data.EffortBook
import com.pulsehrv.app.mobile.fitify.FitifyStore
import com.pulsehrv.app.mobile.insights.Days
import com.pulsehrv.app.mobile.insights.HelpsYou
import com.pulsehrv.app.mobile.insights.PracticeReadings
import com.pulsehrv.app.mobile.pranayama.PracticeStore
import com.pulsehrv.app.mobile.ui.common.*
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "What helps you", worked out in the background; null while it is. */
@Composable
internal fun rememberHelps(): HelpsYou.Report? {
    val context = LocalContext.current
    val report by produceState<HelpsYou.Report?>(null) {
        value = withContext(Dispatchers.Default) {
            val setup = AppSetup.current(context)
            val practices = PracticeStore(context).data.value.history
            DayGuide.helps(MeasurementHistoryRepository.sessions.value.filterNot { PracticeReadings.isDuring(it, practices) }, HealthConnectRepository.sleep.value, practices,
                DailyLog.read(context), EffortBook.of(context, FitifyStore(context).data.value.workouts), Days.startOf(System.currentTimeMillis()), setup.hasWatch, setup.workouts)
        }
    }
    return report
}

/** Opened only from places that show it once [HelpsYou.Report.hasResult]. */
@Composable
internal fun HelpsDialog(onClose: () -> Unit) {
    val report = rememberHelps()
    FullPage("What helps you", onClose) { if (report == null) Body("Working it out…") else HelpsContent(report) }
}

@Composable
internal fun ColumnScope.HelpsContent(r: HelpsYou.Report) {
    Body("Your average HRV on the morning after, from ${r.mornings} mornings in the last ${HelpsYou.WINDOW_DAYS} days.", Modifier.padding(horizontal = Space.xs))
    r.clear.forEach { Pair(it) }
    if (r.noDifference.isNotEmpty()) PageCard {
        Text("No clear difference", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
        Body(r.noDifference.joinToString(", "))
    }
    Small("This shows a pattern, not proof. Several things can happen on the same day. A small gap is called no clear difference, because HRV moves from day to day by itself.", Modifier.padding(horizontal = Space.xs))
}

@Composable
private fun Pair(r: HelpsYou.Result) = PageCard {
    val up = r.diff > 0; val colour = if (up) HealthColors.optimal else HealthColors.moderate
    Text(r.name, color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
    Text("${abs(r.diff)} ms ${if (up) "higher" else "lower"}", color = colour, fontSize = TypeScale.title, fontWeight = FontWeight.SemiBold)
    val top = maxOf(r.with, r.without).toFloat()
    Line("With it", r.with, r.withDays, r.with / top, colour)
    Line("Without it", r.without, r.withoutDays, r.without / top, HealthColors.divider)
}

@Composable
private fun Line(name: String, ms: Int, days: Int, part: Float, colour: Color) = Column(Modifier.padding(top = Space.s).semantics(mergeDescendants = true) { }) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth(part).height(20.dp).clip(RoundedCornerShape(8.dp)).background(colour)) }
        Text("$ms ms", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = Space.s))
    }
    Small("$name, $days days")
}
