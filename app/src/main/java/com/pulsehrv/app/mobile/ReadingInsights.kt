package com.pulsehrv.app.mobile

import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Plain-language interpretation of HRV readings.
 *
 * Everything here is wellness guidance built from the user's own 7-day baseline (median of the
 * last 7 days of good-quality readings). Before 7 days of data exist, typical adult ranges are used.
 */
object ReadingInsights {

    enum class State(val title: String, val tone: Tone) {
        CALM("Calm and recovered", Tone.GOOD),
        BALANCED("Balanced", Tone.GOOD),
        BUSY("Mildly busy", Tone.MID),
        STRAINED("Strained", Tone.LOW),
        LOW_RECOVERY("Low recovery", Tone.LOW)
    }

    enum class Tone { GOOD, MID, LOW }

    data class Baseline(
        val rmssd: Float,
        val sdnn: Float,
        val pnn50: Float,
        val hr: Float,
        val stress: Float,
        val breathing: Float,
        val si: Float,
        val days: Int,
        val fromMorning: Boolean = false,
        /** Your 30-day middle-half ranges ("your normal"), null until 7 clean readings exist. */
        val normal: PersonalNormal.Ranges? = null
    ) {
        val isPersonal: Boolean get() = days >= 7 || fromMorning
    }

    /** Typical healthy-adult resting values, used until 7 days of personal data exist. */
    private val populationBaseline = Baseline(
        rmssd = 42f, sdnn = 50f, pnn50 = 18f, hr = 66f, stress = 40f, breathing = 14f, si = 120f, days = 0
    )

    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun baseline(all: List<MeasurementSession>, now: Long = System.currentTimeMillis()): Baseline {
        val clean = all.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f && it.timestamp <= now }
        // Morning readings are the most comparable (same time, same state): use them once 3 exist (last 14 days).
        val morning = clean.filter { it.isMorning && it.timestamp >= now - 14 * DAY_MS }
        val window = if (morning.size >= 3) morning else clean.filter { it.timestamp >= now - 7 * DAY_MS }
        val normal = PersonalNormal.ranges(all, now)
        if (window.size < (if (morning.size >= 3) 3 else 5)) return populationBaseline.copy(normal = normal)
        val spanDays = ((now - window.minOf { it.timestamp }) / DAY_MS).toInt() + 1
        // pNN50 of 0 is a real measurement (no beat pair differed by >50 ms); for the others 0 means missing.
        fun med(zeroValid: Boolean = false, sel: (MeasurementSession) -> Float): Float {
            val v = window.map(sel).filter { if (zeroValid) it >= 0f else it > 0f }.sorted()
            return if (v.isEmpty()) 0f else v[v.size / 2]
        }
        return Baseline(
            rmssd = med { it.rmssdStandard },
            sdnn = med { it.sdnnStandard },
            pnn50 = med(zeroValid = true) { it.pnn50Standard },
            hr = med { it.heartRateAvg.toFloat() },
            stress = med { it.stressBaevsky.toFloat() },
            breathing = med { it.breathingRateAvg },
            si = med { it.baevskySi },
            days = spanDays,
            fromMorning = morning.size >= 3,
            normal = normal
        )
    }

    /** Percent change of [value] against [ref]; 0 when there is no reference. */
    fun pct(value: Float, ref: Float): Int = if (ref <= 0f) 0 else ((value - ref) / ref * 100f).roundToInt()

    /** Label that matches the Energy score shown in the hero ring. */
    fun scoreState(score: Int): State = when {
        score >= 80 -> State.CALM
        score >= 65 -> State.BALANCED
        score >= 45 -> State.BUSY
        else -> State.STRAINED
    }

    fun state(s: MeasurementSession, b: Baseline): State {
        val d = pct(s.rmssdStandard, b.rmssd)
        val stress = s.stressBaevsky
        return when {
            d <= -25 && stress >= 50 -> State.LOW_RECOVERY
            stress >= 65 || d <= -25 -> State.STRAINED
            stress >= 45 || d <= -10 -> State.BUSY
            d >= 5 && stress < 35 -> State.CALM
            else -> State.BALANCED
        }
    }

    private fun signed(p: Int) = if (p >= 0) "+$p%" else "$p%"

    private fun refWord(b: Baseline) = if (b.isPersonal) "your 7‑day normal" else "typical adult values"

    /** Executive summary: one paragraph covering every captured parameter. */
    fun executiveSummary(s: MeasurementSession, b: Baseline): String {
        val rm = s.rmssdStandard.roundToInt()
        val d = pct(s.rmssdStandard, b.rmssd)
        val hrDiff = (s.heartRateAvg - b.hr).roundToInt()
        val hrText = when {
            hrDiff >= 6 -> "${s.heartRateAvg} bpm, $hrDiff above ${refWord(b)}"
            hrDiff <= -4 -> "${s.heartRateAvg} bpm, lower than usual"
            else -> "${s.heartRateAvg} bpm, normal for you"
        }
        val hrvText = when {
            d >= 5 -> "healthy beat-to-beat variation (RMSSD $rm ms, ${signed(d)} vs ${refWord(b)})"
            d > -10 -> "steady beat-to-beat variation (RMSSD $rm ms, close to ${refWord(b)})"
            else -> "reduced beat-to-beat variation (RMSSD $rm ms, ${signed(d)} vs ${refWord(b)})"
        }
        val balance = when {
            s.stressBaevsky < 35 -> "The calming branch of your nervous system (the vagus nerve) is in charge and stress load is low (${s.stressBaevsky}%)."
            s.stressBaevsky < 65 -> "Calming and alerting systems are sharing control; stress load is moderate (${s.stressBaevsky}%)."
            else -> "The alerting (sympathetic) system is dominant; stress load is high (${s.stressBaevsky}%)."
        }
        val br = s.breathingRateAvg
        val breath = when {
            br <= 0f -> ""
            br < 10f -> " Breathing is very slow at ${"%.0f".format(br)} per minute, which boosts recovery."
            br <= 16f -> " Breathing is calm at ${"%.0f".format(br)} per minute."
            else -> " Breathing is quick at ${"%.0f".format(br)} per minute, often a sign of stress or effort."
        }
        val verdict = when (state(s, b)) {
            State.CALM -> "Overall: well recovered, with good capacity for effort or focus."
            State.BALANCED -> "Overall: balanced and ready for a normal day."
            State.BUSY -> "Overall: a little more alert than usual; a short reset will help."
            State.STRAINED -> "Overall: under strain right now; ease off and recover."
            State.LOW_RECOVERY -> "Overall: recovery is low; plan a lighter day."
        }
        return "Your heart is beating at $hrText with $hrvText. $balance$breath $verdict"
    }

    fun recommendation(state: State): String = when (state) {
        State.CALM, State.BALANCED ->
            "No action needed. Use this window for demanding work or training, keep fluids up, and re-measure after any hard effort."
        State.BUSY ->
            "Take 5 minutes of slow breathing (in 4 s, out 6 s), drink water and take a short walk."
        State.STRAINED ->
            "Pause demanding tasks, breathe slowly for 5 to 10 minutes and take another reading in 30 minutes."
        State.LOW_RECOVERY ->
            "Keep today light, go to bed earlier, and limit alcohol and late caffeine. If it stays low for 3 or more days with symptoms, check with a doctor."
    }

    data class ParamNote(val name: String, val value: String, val whatItIs: String, val physiology: String, val objective: String, val ifOff: String)

    fun parameterNotes(s: MeasurementSession, b: Baseline): List<ParamNote> = listOf(
        ParamNote(
            "Heart rate", "${s.heartRateAvg} bpm (${s.heartRateMin}–${s.heartRateMax})",
            "Beats per minute averaged over the reading.",
            "Set by the balance of the accelerator (sympathetic) and brake (vagal) nerves on the heart's pacemaker. Lower resting HR usually means more vagal tone and fitness.",
            "Stable or slightly below your normal (${b.hr.roundToInt()} bpm). Most adults rest at 50 to 80 bpm.",
            "5+ bpm above normal at rest often follows poor sleep, dehydration, alcohol, stress or oncoming illness. Rest, hydrate, re-measure."
        ),
        ParamNote(
            "Recovery · RMSSD", "${s.rmssdStandard.roundToInt()} ms (${signed(pct(s.rmssdStandard, b.rmssd))})",
            "Root mean square of successive differences between beats. The main HRV number.",
            "Tracks fast beat-to-beat changes driven almost entirely by the vagus nerve. Higher means rest-and-recover mode.",
            "At or above your baseline (${b.rmssd.roundToInt()} ms). Your own trend matters more than population figures.",
            "More than 15% below baseline suggests incomplete recovery or acute stress. Slow breathing raises it short term; sleep and fitness long term."
        ),
        ParamNote(
            "Variability · SDNN", "${s.sdnnStandard.roundToInt()} ms",
            "Standard deviation of all beat intervals in the reading.",
            "Total variability from both nervous-system branches; in short readings mostly breathing and vagal activity.",
            "Stable or rising over weeks. Short-reading values above about 40 ms are typical for healthy adults.",
            "A falling weekly trend signals accumulated load; review sleep, training and stress."
        ),
        ParamNote(
            "Rhythm · pNN50", "${s.pnn50Standard.roundToInt()}%",
            "Share of successive beats that differ by more than 50 ms.",
            "A second vagal marker; rises with relaxed breathing and falls quickly with stress, effort or fatigue.",
            "Near or above your baseline (${b.pnn50.roundToInt()}%). It varies widely between people.",
            "Very low values together with high HR mean strong sympathetic drive. Try paced breathing and re-measure."
        ),
        ParamNote(
            "Stress index · Baevsky SI", "${s.baevskySi.roundToInt()} (stress load ${s.stressBaevsky}%)",
            "Score from the shape of the beat-interval histogram (mode, AMo50, range).",
            "High SI means intervals cluster tightly: central, sympathetic control dominates. Low SI means flexible, relaxed regulation.",
            "Roughly 50 to 150 at rest. 150 to 500 is raised tension; over 500 is high strain.",
            "Pause, breathe slowly for 5 minutes, avoid caffeine and re-measure. Persistently high SI suggests overload."
        ),
        ParamNote(
            "Breathing rate", if (s.breathingRateAvg > 0f) "${"%.1f".format(s.breathingRateAvg)} /min" else "n/a",
            "Breaths per minute estimated from the rhythmic rise and fall of heart rate.",
            "Each in-breath speeds the heart and each out-breath slows it (respiratory sinus arrhythmia). Slow breathing amplifies vagal activity.",
            "About 10 to 16 per minute at rest; 6 per minute during breathing exercises maximises HRV.",
            "Above 20 at rest often accompanies stress or anxiety; practise slow, exhale-led breathing."
        ),
        ParamNote(
            "Balance · LF/HF", if (s.lfHfRatio > 0f) "%.2f".format(s.lfHfRatio) else "n/a",
            "Ratio of low- to high-frequency power in the HRV spectrum.",
            "Higher leans sympathetic, lower leans vagal, but breathing rate also shapes it, so it is a supporting indicator only.",
            "Read it alongside RMSSD and stress index.",
            "Ignore a single high value; act only if stress index and RMSSD agree."
        ),
        ParamNote(
            "Energy score", "${s.energyWelltory}/100",
            "PulseHRV's 0 to 100 summary of RMSSD, stress index and heart rate.",
            "Combines vagal recovery, regulation strain and cardiac load into one figure.",
            "70+ ready, 40 to 70 moderate, under 40 take it easy.",
            "Follow the recommended step and watch the trend across days, not one reading."
        )
    )

    data class Quality(val label: String, val cleanPct: Int, val short: String, val explain: String)

    /**
     * How trustworthy a reading is, from the watch's beat-to-beat (IBI) quality gate:
     * share of beats kept after artifact filtering, and how many clean beats there were.
     */
    fun quality(s: MeasurementSession): Quality {
        val clean = ((1f - s.artifactRatio.coerceIn(0f, 1f)) * 100f).roundToInt()
        val beats = s.validIbiCount
        val label = when {
            s.isLowQuality -> "Low"
            beats == 0 -> "Unknown"
            clean >= 95 && beats >= 150 -> "High"
            clean >= 85 -> "Good"
            else -> "Fair"
        }
        val short = if (label == "Unknown") "Quality n/a" else "Quality $label"
        val explain = when (label) {
            "Unknown" -> "This reading was saved before quality tracking was added."
            "Low" -> "Only $clean% of beats were clean ($beats usable). Too few for reliable HRV, so it is left out of averages. Re-measure sitting still with the watch snug."
            else -> "$clean% of beats were clean ($beats usable beats). " + when (label) {
                "High" -> "Precise enough to trust every number."
                "Good" -> "Reliable; small movements removed a few beats."
                else -> "Usable, but RMSSD and pNN50 may be a little off. Keep still for the next one."
            }
        }
        return Quality(label, clean, short, explain)
    }

    // ---------------------------------------------------------------- Night recovery and daily briefing

    data class NightRecovery(
        val count: Int,
        val firstTs: Long,
        val lastTs: Long,
        val avgRmssd: Float,
        val rmssdVsBaseline: Int,
        val lowestHr: Int,
        val lowestHrTs: Long,
        val peakRmssdTs: Long,
        val avgSi: Float
    )

    /** Readings from 10 PM yesterday to 6 AM today. */
    fun nightRecovery(all: List<MeasurementSession>, b: Baseline, now: Long = System.currentTimeMillis()): NightRecovery? {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 6); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        // Use the real sleep window from Health Connect when available, else 22:00–06:00.
        val sleep = HealthConnectRepository.lastNight(cal.timeInMillis - 6 * 60 * 60 * 1000L)
        val end = sleep?.end ?: cal.timeInMillis
        val start = sleep?.start ?: (end - 8 * 60 * 60 * 1000L)
        val night = all.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f && it.timestamp in start..end }.sortedBy { it.timestamp }
        if (night.isEmpty()) return null
        val avg = night.map { it.rmssdStandard }.average().toFloat()
        val minHr = night.filter { it.heartRateAvg > 0 }.minByOrNull { it.heartRateAvg } ?: night.first()
        val peak = night.maxBy { it.rmssdStandard }
        return NightRecovery(
            count = night.size,
            firstTs = night.first().timestamp,
            lastTs = night.last().timestamp,
            avgRmssd = avg,
            rmssdVsBaseline = pct(avg, b.rmssd),
            lowestHr = minHr.heartRateAvg,
            lowestHrTs = minHr.timestamp,
            peakRmssdTs = peak.timestamp,
            avgSi = night.map { it.baevskySi }.average().toFloat()
        )
    }

    data class Briefing(val headline: String, val night: String, val day: String, val recommended: String)

    fun dailyBriefing(today: List<MeasurementSession>, all: List<MeasurementSession>, b: Baseline, now: Long = System.currentTimeMillis()): Briefing {
        val fmt = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
        val n = nightRecovery(all, b, now)
        val day = today.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.sortedBy { it.timestamp }

        val nightText = if (n == null) {
            "No readings during the night. Turn on night auto-readings to see overnight recovery."
        } else {
            val quality = when {
                n.rmssdVsBaseline >= 5 -> "the pattern of deep, restorative rest"
                n.rmssdVsBaseline > -10 -> "a normal night of recovery"
                else -> "recovery that fell short of your usual"
            }
            (if (n.count == 1) "1 reading at ${fmt.format(Date(n.firstTs))}. "
            else "${n.count} readings from ${fmt.format(Date(n.firstTs))} to ${fmt.format(Date(n.lastTs))}. ") +
                "Night RMSSD averaged ${n.avgRmssd.roundToInt()} ms, ${signed(n.rmssdVsBaseline)} vs ${refWord(b)}. " +
                "Heart rate bottomed at ${n.lowestHr} bpm at ${fmt.format(Date(n.lowestHrTs))} and HRV peaked around ${fmt.format(Date(n.peakRmssdTs))}: $quality. " +
                "Night stress index averaged ${n.avgSi.roundToInt()}."
        }

        val dayStartMs = java.util.Calendar.getInstance().apply {
            timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val sleep = HealthConnectRepository.lastNight(dayStartMs)
        val sleepText = sleep?.let { sl ->
            val h = sl.durationMin / 60; val m = sl.durationMin % 60
            val stages = listOf("Deep", "REM", "Light", "Awake").mapNotNull { k -> sl.stages[k]?.let { "$k ${it} min" } }.joinToString(", ")
            " Sleep from Samsung Health: ${fmt.format(Date(sl.start))}–${fmt.format(Date(sl.end))} (${h} h ${m} min${if (stages.isNotEmpty()) "; $stages" else ""})."
        } ?: ""
        val workouts = HealthConnectRepository.workouts.value.filter { it.start in dayStartMs until dayStartMs + 24 * 3600_000L }
        val workoutText = if (workouts.isEmpty()) "" else
            " Workouts: " + workouts.sortedBy { it.start }.joinToString(", ") { "${it.type} ${fmt.format(Date(it.start))} (${it.durationMin} min)" } + "."
        val dayText = if (day.isEmpty()) {
            "No daytime readings yet."
        } else {
            val avgSi = day.map { it.baevskySi }.average().roundToInt()
            val avgBr = day.map { it.breathingRateAvg }.filter { it > 0f }.average()
            val worst = day.maxBy { it.stressBaevsky }
            val spike = if (worst.stressBaevsky >= 65)
                " One strained moment at ${fmt.format(Date(worst.timestamp))} (HR ${worst.heartRateAvg}, RMSSD ${worst.rmssdStandard.roundToInt()} ms)."
            else ""
            val siWord = when { avgSi < 150 -> "normal"; avgSi < 500 -> "raised"; else -> "high" }
            "${day.size} ${if (day.size == 1) "reading" else "readings"}. Average RMSSD ${day.map { it.rmssdStandard }.average().roundToInt()} ms, heart rate ${day.map { it.heartRateAvg }.average().roundToInt()} bpm, stress index $siWord (avg $avgSi).$spike" +
                (if (!avgBr.isNaN()) " Breathing averaged ${"%.0f".format(avgBr)} per minute." else "")
        }

        val nightGood = n != null && n.rmssdVsBaseline > -10
        val dayStrained = day.isNotEmpty() && day.map { it.stressBaevsky }.average() >= 55
        val headline = when {
            n == null && day.isEmpty() -> "No readings recorded for this day yet."
            n != null && n.rmssdVsBaseline <= -15 -> "Overnight recovery was low. Plan a lighter day."
            nightGood && !dayStrained -> "You recovered well overnight and are ready for a normal-to-hard day."
            nightGood && dayStrained -> "Good night, but today is running hot. Build in recovery breaks."
            dayStrained -> "Today is running hot. Build in recovery breaks."
            else -> "A steady day so far."
        }
        val rec = when {
            n != null && n.rmssdVsBaseline <= -15 -> "Keep training easy, go to bed 30 minutes earlier, and skip alcohol and late caffeine tonight."
            dayStrained -> "Add two 5‑minute slow-breathing sessions (6 breaths per minute) before your busiest hours, and drink water."
            else -> "Keep tonight's bedtime the same and add one 5‑minute slow-breathing session before your busiest hour."
        }
        return Briefing(headline, nightText + sleepText, dayText + workoutText, rec)
    }

    private fun Date(ts: Long) = java.util.Date(ts)

    /** Normal band around a personal baseline. Percent bands suit ms/bpm values; stress and
     *  breathing need absolute widths or nearly every reading falls outside. */
    fun normalBand(name: String, base: Float): Pair<Float, Float> = when {
        base <= 0f -> 0f to 0f
        name.startsWith("Stress") -> (base - 15f).coerceAtLeast(0f) to (base + 15f).coerceAtMost(100f)
        name.startsWith("Breathing") -> (base - 2f).coerceAtLeast(0f) to base + 2f
        name.contains("SI") -> base * 0.7f to base * 1.3f
        else -> base * 0.85f to base * 1.15f
    }
}
