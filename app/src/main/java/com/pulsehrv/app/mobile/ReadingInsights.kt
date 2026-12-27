package com.pulsehrv.app.mobile

import com.pulsehrv.app.mobile.insights.NightInsight
import kotlin.math.roundToInt

/**
 * Plain-language interpretation of HRV readings.
 *
 * Everything here is wellness guidance built from the user's own last 30 days of good-quality readings
 * ([PersonalNormal]). Until there are enough of them, typical adult ranges are used.
 */
object ReadingInsights {

    /**
     * The only four words used for a reading, on every screen, report and widget. The rule is in [state].
     * [meaning] + [advice] is the one sentence shown with it, so two screens can never say different things.
     * It is about this moment only: advice for the day comes from ReadyCheck, never from one reading (owner, 26 Dec 2026).
     */
    enum class State(val title: String, val tone: Tone, val meaning: String, val advice: String) {
        RECOVERED("Recovered", Tone.GOOD, "Your body is in rest-and-repair mode.", "Nothing you need to do now."),
        BALANCED("Balanced", Tone.GOOD, "Your calm and alert sides are in step.", "Nothing you need to do now."),
        BUSY("Busy", Tone.MID, "You are a little more alert than usual.", "Take a short break when you can."),
        STRAINED("Strained", Tone.LOW, "Your body is working hard to keep up.", "Rest for a while now.");

        val sentence: String get() = "$meaning $advice"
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
        /** Your 30-day middle-half ranges ("your normal"), null until 7 clean readings exist. */
        val normal: PersonalNormal.Ranges? = null,
        /** The same middle-half range for the other measures, by [bandKey]; used for every chart's shaded band. */
        val bands: Map<String, PersonalNormal.Range> = emptyMap()
    ) {
        val isPersonal: Boolean get() = normal != null

        /** The range this reading is judged by: morning with morning, daytime with daytime, night with night. */
        fun referenceFor(s: MeasurementSession) = PersonalNormal.reference(PersonalNormal.kindOf(s), normal)
    }

    /** Typical healthy-adult resting values, used until there are enough personal readings. */
    private val populationBaseline = Baseline(
        rmssd = 42f, sdnn = 50f, pnn50 = 18f, hr = 66f, stress = 40f, breathing = 14f, si = 120f, days = 0
    )

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /**
     * Your usual values: the middle value of your clean daytime readings over the last 30 days (all clean
     * readings until there are 7 daytime ones). RMSSD of one reading is judged by [Baseline.referenceFor].
     */
    fun baseline(all: List<MeasurementSession>, now: Long = System.currentTimeMillis()): Baseline {
        val normal = PersonalNormal.ranges(all, now) ?: return populationBaseline
        val clean = PersonalNormal.clean(all, now)
        val window = clean.filter { PersonalNormal.kindOf(it) == PersonalNormal.Kind.DAYTIME }
            .takeIf { it.size >= PersonalNormal.MIN_READINGS } ?: clean
        // pNN50 of 0 is a real measurement (no beat pair differed by >50 ms); for the others 0 means missing.
        fun values(zeroValid: Boolean, sel: (MeasurementSession) -> Float) = window.map(sel).filter { if (zeroValid) it >= 0f else it > 0f }
        fun med(v: List<Float>): Float = if (v.isEmpty()) 0f else v.sorted()[v.size / 2]
        val v = mapOf(
            "RMSSD" to values(false) { it.rmssdStandard }, "SDNN" to values(false) { it.sdnnStandard },
            "pNN50" to values(true) { it.pnn50Standard }, "Heart rate" to values(false) { it.heartRateAvg.toFloat() },
            "Stress" to values(false) { it.stressBaevsky.toFloat() }, "Breathing" to values(false) { it.breathingRateAvg },
            "SI" to values(false) { it.baevskySi }, "LF/HF" to values(false) { it.lfHfRatio },
            "Energy" to values(false) { it.energyWelltory.toFloat() }, "Coherence" to values(false) { it.coherenceScore.toFloat() }
        )
        return Baseline(
            rmssd = med(v.getValue("RMSSD")), sdnn = med(v.getValue("SDNN")), pnn50 = med(v.getValue("pNN50")),
            hr = med(v.getValue("Heart rate")), stress = med(v.getValue("Stress")), breathing = med(v.getValue("Breathing")),
            si = med(v.getValue("SI")), days = normal.rmssd.days, normal = normal,
            bands = v.mapNotNull { (k, list) -> PersonalNormal.range(list)?.let { k to it } }.toMap()
        )
    }

    /** Percent change of [value] against [ref]; 0 when there is no reference. */
    fun pct(value: Float, ref: Float): Int = if (ref <= 0f) 0 else ((value - ref) / ref * 100f).roundToInt()

    /**
     * The one rule for the word on a reading, from HRV (RMSSD) against your own normal range for that time
     * of day, with stress as a second check:
     *  - Strained: HRV a quarter or more below the bottom of your range, or below it with high stress (65 %+)
     *  - Busy: HRV below your range, or high stress
     *  - Recovered: HRV above your range
     *  - Balanced: HRV inside your range
     */
    fun state(s: MeasurementSession, b: Baseline): State {
        val range = b.referenceFor(s).range
        val below = range.place(s.rmssdStandard) == PersonalNormal.Place.BELOW
        val highStress = s.stressBaevsky >= HIGH_STRESS
        return when {
            s.rmssdStandard <= range.low * 0.75f || (below && highStress) -> State.STRAINED
            below || highStress -> State.BUSY
            range.place(s.rmssdStandard) == PersonalNormal.Place.ABOVE -> State.RECOVERED
            else -> State.BALANCED
        }
    }

    const val HIGH_STRESS = 65

    /** The sentence under the word. Busy inside the normal range comes from stress alone, so it says that (owner's video, 26 Dec 2026). */
    fun sentence(s: MeasurementSession, b: Baseline): String {
        val st = state(s, b)
        if (st != State.BUSY || b.referenceFor(s).range.place(s.rmssdStandard) == PersonalNormal.Place.BELOW) return st.sentence
        return "Your stress was high, ${s.stressBaevsky}%, though your HRV is fine. ${st.advice}"
    }

    /** "Above your 30-day morning normal, 38–46 ms" */
    fun placeText(s: MeasurementSession, b: Baseline): String {
        val ref = b.referenceFor(s)
        val where = when (ref.range.place(s.rmssdStandard)) {
            PersonalNormal.Place.ABOVE -> "Above"; PersonalNormal.Place.BELOW -> "Below"; PersonalNormal.Place.WITHIN -> "Within"
        }
        return "$where ${ref.name}, ${ref.range.low.roundToInt()}–${ref.range.high.roundToInt()}\u00A0ms"
    }

    private fun signed(p: Int) = if (p >= 0) "+$p%" else "$p%"

    private fun refWord(b: Baseline) = if (b.isPersonal) "your normal" else "typical adult values"

    /** Executive summary: one paragraph covering every captured parameter. */
    fun executiveSummary(s: MeasurementSession, b: Baseline): String {
        val rm = s.rmssdStandard.roundToInt()
        val ref = b.referenceFor(s)
        val d = pct(s.rmssdStandard, ref.range.mid)
        val hrDiff = (s.heartRateAvg - b.hr).roundToInt()
        val hrText = when {
            hrDiff >= 6 -> "${s.heartRateAvg} bpm, $hrDiff above ${refWord(b)}"
            hrDiff <= -4 -> "${s.heartRateAvg} bpm, lower than usual"
            else -> "${s.heartRateAvg} bpm, normal for you"
        }
        val hrvText = when {
            d >= 5 -> "healthy beat-to-beat variation (RMSSD $rm ms, ${signed(d)} vs ${ref.name})"
            d > -10 -> "steady beat-to-beat variation (RMSSD $rm ms, close to ${ref.name})"
            else -> "reduced beat-to-beat variation (RMSSD $rm ms, ${signed(d)} vs ${ref.name})"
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
        val st = state(s, b)
        val verdict = "${st.title}: ${st.sentence}"
        return "Your heart is beating at $hrText with $hrvText. $balance$breath $verdict"
    }

    /** What to do now; always starts with the state's own advice. */
    fun recommendation(state: State): String = state.advice + when (state) {
        State.RECOVERED, State.BALANCED -> " Keep fluids up, and measure again after any hard effort."
        State.BUSY -> " Try 5 minutes of slow breathing (in 4 s, out 8 s), drink water and take a short walk."
        State.STRAINED -> " Pause demanding tasks, breathe slowly for 5 to 10 minutes and take another reading in 30 minutes. " +
            "If it stays low for 3 or more days with symptoms, check with a doctor."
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
            "Recovery · RMSSD", "${s.rmssdStandard.roundToInt()} ms (${signed(pct(s.rmssdStandard, b.referenceFor(s).range.mid))})",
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

    /**
     * The reading that stands for a day: its latest clean morning reading, else its latest clean reading.
     * Every "how is today" word and advice comes from this one reading.
     */
    fun mainReading(day: List<MeasurementSession>): MeasurementSession? {
        val good = day.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }
        return good.maxByOrNull { it.timestamp } // the latest clear one, as on top of Today
    }

    data class Briefing(val headline: String, val night: String, val day: String, val recommended: String)

    /** [night] is the same [NightInsight.Summary] the Night view shows, so the two can't disagree. */
    fun dailyBriefing(today: List<MeasurementSession>, night: NightInsight.Summary, b: Baseline, now: Long = System.currentTimeMillis()): Briefing {
        val fmt = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
        val day = today.filter { !it.isLowQuality && !it.isExercise && it.rmssdStandard > 0f }.sortedBy { it.timestamp }
        val nightText = "${night.title}. ${night.text}"

        val dayStartMs = java.util.Calendar.getInstance().apply {
            timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val sleepText = night.sleep?.let { sl ->
            " Asleep ${NightInsight.hm(sl.asleepMinutes)}, in bed ${NightInsight.hm(sl.minutes)} (${fmt.format(Date(sl.start))}–${fmt.format(Date(sl.end))})."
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

        val st = mainReading(today)?.let { state(it, b) }
        val headline = st?.let { "${it.title}. ${it.sentence}" } ?: "No clean reading for this day yet."
        val rec = st?.let(::recommendation) ?: "Take a 3-minute reading to see how you are today."
        return Briefing(headline, nightText + sleepText, dayText + workoutText, rec)
    }

    private fun Date(ts: Long) = java.util.Date(ts)

    /** Which measure a chart or table name is about. */
    private fun bandKey(name: String): String? = when {
        name.contains("RMSSD") -> "RMSSD"; name.contains("SDNN") -> "SDNN"; name.contains("pNN50") -> "pNN50"
        name.contains("SI") || name.contains("index", ignoreCase = true) -> "SI"
        name.startsWith("Stress") -> "Stress"; name.startsWith("Breathing") -> "Breathing"
        name.startsWith("HR") || name.startsWith("Heart rate") -> "Heart rate"
        name.contains("LF/HF") -> "LF/HF"; name.startsWith("Energy") -> "Energy"; name.startsWith("Coherence") -> "Coherence"
        else -> null
    }

    /**
     * Shaded "normal" band of a chart: your own 30-day range from [b]. Only without enough readings is a
     * band around a typical value used (percent bands suit ms/bpm; stress and breathing need fixed widths).
     */
    fun normalBand(name: String, base: Float, b: Baseline): Pair<Float, Float> {
        b.bands[bandKey(name)]?.let { return it.low to it.high }
        return when {
            base <= 0f -> 0f to 0f
            name.startsWith("Stress") && bandKey(name) == "Stress" -> (base - 15f).coerceAtLeast(0f) to (base + 15f).coerceAtMost(100f)
            name.startsWith("Breathing") -> (base - 2f).coerceAtLeast(0f) to base + 2f
            bandKey(name) == "SI" -> base * 0.7f to base * 1.3f
            else -> base * 0.85f to base * 1.15f
        }
    }
}
