package com.pulsehrv.app.mobile.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.HealthConnectRepository
import com.pulsehrv.app.mobile.Space
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.*
import com.pulsehrv.app.mobile.ui.today.LastNight
import com.pulsehrv.app.mobile.ui.today.NightGist
import com.pulsehrv.app.mobile.insights.NightInsight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

private fun at(day: Long, hour: Int, shift: Int = 0) = Calendar.getInstance().apply { timeInMillis = day; add(Calendar.DAY_OF_YEAR, shift); set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0) }.timeInMillis

private class Night(val words: String?, val windows: List<StrapSession.Window>)

/** The strap's figures for the night that ended on [day], cut to the watch's sleep when that is known. */
@Composable
private fun strapNight(day: Long, watch: Pair<Long, Long>?): Night? {
    val context = LocalContext.current
    val running by StrapNightService.on.collectAsState()
    val night by produceState<Night?>(null, day, watch, running) {
        value = withContext(Dispatchers.IO) {
            val pieces = StrapBeats.all(context).filter { it.kind == "Night" && it.end > at(day, 0) && it.start < at(day, 10) && it.start >= at(day, 17, -1) }
                .map { n -> watch?.let { n.between(it.first, it.second) } ?: n }.filter { it.beats.isNotEmpty() }.sortedBy { it.start }
            val part = pieces.takeIf { it.isNotEmpty() }?.let { p -> p.first().joined(p.drop(1)) }
            part?.let { n -> Night(n.figures()?.let { f -> "Polar H10: heart average ${f.average}, lowest ${f.lowest} bpm" + (n.nightHrv()?.let { ", HRV $it ms" } ?: "") + (watch?.let { n.captured(it.first, it.second) } ?: n.captured()).let { (got, all) -> ". Captured $got of $all minutes" + if (got * 10 < all * 8) ", too patchy to rely on." else "." } }, n.windows()) }
        }
    }
    return night
}

@Composable
private fun NightStrap(night: Night, stages: List<HealthConnectRepository.Stage>) {
    night.words?.let { Line(it) }
    NightGraph(night.windows, stages)
}

@Composable
private fun CardBox(content: @Composable ColumnScope.() -> Unit) = Surface(Modifier.padding(start = Space.l, end = Space.l, top = Space.s).fillMaxWidth(),
    shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground) { Column(Modifier.padding(horizontal = 20.dp, vertical = Space.m), content = content) }

@Composable
private fun Line(text: String, quiet: Boolean = false) = Text(text, color = if (quiet) HealthColors.subtitleColor else HealthColors.titleColor, fontSize = TypeScale.body)

/** Today: last night from the watch and the strap; while the watch has not synced, the strap alone and a note. */
@Composable
internal fun SleepBoth(day: Long, night: NightInsight.SleepInfo?, gist: NightGist?, hasWatch: Boolean, onOpen: () -> Unit) {
    val strap = strapNight(day, night?.let { it.start to it.end })
    val slept by HealthConnectRepository.sleep.collectAsState()
    val stages = night?.let { n -> slept.firstOrNull { it.start < n.end && it.end > n.start && it.timeline != null }?.timeline }.orEmpty()
    val waiting = night == null && hasWatch && Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 13
    if (night == null && strap == null && !waiting) return
    CardBox {
        if (night != null) LastNight(night, gist, onOpen, divider = false) else Text("Last night", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        strap?.let { NightStrap(it, stages) }
        if (night == null && hasWatch) Line("Waiting for watch: sleep stages and score come after it syncs.", quiet = true)
    }
}

/** History: the strap's line for a night, under the watch's sleep card (or alone while that is missing). */
@Composable
internal fun StrapSleepLine(day: Long, watch: Pair<Long, Long>?, stages: List<HealthConnectRepository.Stage> = emptyList()) {
    val strap = strapNight(day, watch) ?: return
    CardBox {
        if (watch == null) Text("Last night", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.Medium)
        NightStrap(strap, stages)
        if (watch == null) Line("Waiting for watch.", quiet = true)
    }
}

/** A day's strap exercise, with the watch's heart beside it for the same minutes. */
@Composable
internal fun StrapExerciseCard(day: Long) {
    val context = LocalContext.current
    val run by StrapExerciseService.run.collectAsState()
    val mine = remember(day, run.done) { StrapExercises.read(context).filter { it.start in at(day, 0) until at(day, 0, 1) } }
    mine.forEach { e ->
        val watch by produceState<List<Pair<Long, Int>>?>(null, e) { value = HealthConnectRepository.watchHeart(context, e.start, e.end) }
        val strap = e.samples.map { it[1] }
        CardBox {
            Text("Exercise, ${maxOf(1, (e.end - e.start) / 60_000)} min", color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            Line("Polar H10: average ${strap.average().toInt()}, highest ${strap.maxOrNull()} bpm" + (e.recovery?.takeIf { it > 0 }?.let { ", fell $it in a minute" } ?: ""))
            watch?.let { w -> if (w.size > 2) Line("Watch: average ${w.map { it.second }.average().toInt()}, highest ${w.maxOf { it.second }} bpm") else if (System.currentTimeMillis() - e.end < 12 * 3_600_000L && com.pulsehrv.app.mobile.data.AppSetup.state(context).value.hasWatch) Line("Waiting for watch.", quiet = true) }
        }
    }
}
