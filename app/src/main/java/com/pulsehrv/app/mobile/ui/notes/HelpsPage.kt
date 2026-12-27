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
import com.pulsehrv.app.mobile.ui.ready.Progress
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "What helps you", worked out when it opens. */
@Composable
internal fun HelpsDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val report by produceState<HelpsYou.Report?>(null) {
        value = withContext(Dispatchers.Default) {
            val setup = AppSetup.current(context)
            val practices = PracticeStore(context).data.value.history
            DayGuide.helps(MeasurementHistoryRepository.sessions.value.filterNot { PracticeReadings.isDuring(it, practices) }, HealthConnectRepository.sleep.value, practices,
                DailyLog.read(context), EffortBook.of(context, FitifyStore(context).data.value.workouts), Days.startOf(System.currentTimeMillis()), setup.hasWatch, setup.workouts)
        }
    }
    FullPage("What helps you", onClose) { report.let { if (it == null) Body("Working it out…") else HelpsContent(it) } }
}

@Composable
internal fun ColumnScope.HelpsContent(r: HelpsYou.Report) {
    if (!r.ready) PageCard {
        Text("Still collecting", color = HealthColors.titleColor, fontSize = TypeScale.headline, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Body("Results show after ${HelpsYou.MORNINGS} mornings, and only for things with at least ${HelpsYou.EACH} days with it and ${HelpsYou.EACH} days without it.", Modifier.padding(top = Space.xs))
        Bar("Mornings with a reading", r.mornings, HelpsYou.MORNINGS)
    } else {
        Body("Your average HRV on the morning after, from ${r.mornings} mornings in the last ${HelpsYou.WINDOW_DAYS} days.", Modifier.padding(horizontal = Space.xs))
        r.clear.forEach { Pair(it) }
        if (r.clear.isEmpty()) PageCard { Body("No habit has made a clear difference so far.") }
        if (r.noDifference.isNotEmpty()) PageCard {
            Text("No clear difference", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
            Body(r.noDifference.joinToString(", "))
        }
    }
    if (r.waiting.isNotEmpty()) PageCard {
        Text(if (r.ready) "Needs more days" else "Collected so far", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
        r.waiting.forEach { w ->
            Bar(w.name, minOf(w.with, w.without, HelpsYou.EACH), HelpsYou.EACH, "${w.with} days with, ${w.without} without")
        }
    }
    Small(if (r.ready) "This shows a pattern, not proof. Several things can happen on the same day. A small gap is called no clear difference, because HRV moves from day to day by itself."
        else "Until then PulseHRV shows no result, because a few days can mislead you.", Modifier.padding(horizontal = Space.xs))
}

@Composable
private fun Bar(name: String, done: Int, of: Int, words: String = "$done of $of") = Column(Modifier.fillMaxWidth().padding(top = Space.l).semantics(mergeDescendants = true) { }) {
    Text(name, color = HealthColors.titleColor, fontSize = TypeScale.body)
    Small(words)
    Progress(done / of.toFloat(), Modifier.padding(top = Space.xs))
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
