package com.pulsehrv.app.mobile

import com.pulsehrv.app.mobile.ReadingInsights.State
import com.pulsehrv.app.mobile.ReadingInsights.Tone

/**
 * One plain sentence linking what the owner was doing (a tag) to how this reading came out.
 * Pure logic, no Android. Physiology: slow breathing raises vagal (rest-and-digest) activity;
 * a meal lowers HRV and raises heart rate for 1–2 h while the body digests; sleep and naps are recovery.
 */
object TagContext {
    private enum class Kind { BREATHING, MEAL, SLEEP, EXERCISE, CAFFEINE, ALCOHOL }

    private val kinds = mapOf(
        "pranayam" to Kind.BREATHING, "meditation" to Kind.BREATHING, "breathing" to Kind.BREATHING,
        "breakfast" to Kind.MEAL, "lunch" to Kind.MEAL, "dinner" to Kind.MEAL, "meal" to Kind.MEAL,
        "sleep" to Kind.SLEEP, "nap" to Kind.SLEEP,
        "exercise" to Kind.EXERCISE, "walk" to Kind.EXERCISE,
        "coffee" to Kind.CAFFEINE, "tea" to Kind.CAFFEINE,
        "alcohol" to Kind.ALCOHOL
    )

    fun sentence(tags: List<String>, state: State): String? {
        val tag = tags.map { it.trim().lowercase() }.firstOrNull { it in kinds } ?: return null
        val good = state.tone == Tone.GOOD
        val after = if (tag == "nap") "After your nap" else "After $tag"
        return when (kinds.getValue(tag)) {
            Kind.BREATHING -> if (good) "$after, your rest-and-digest side is working well. The calm is showing in your heartbeat."
                else "$after, your body has not fully settled yet. A few more minutes of slow breathing may help."
            Kind.MEAL -> if (good) "$after, your body is handling digestion comfortably."
                else "$after, your body is busy digesting, so a small dip is normal. It usually passes within 1 to 2 hours."
            Kind.SLEEP -> if (good) "$after, you look well rested."
                else "$after, your body is still catching up. Recovery may need more time."
            Kind.EXERCISE -> if (good) "$after, you have recovered well."
                else "$after, your body is still recovering from the effort. That is normal for a while."
            Kind.CAFFEINE -> if (good) "$after, your system is staying steady."
                else "$after, the stimulant may be keeping you a little more alert than usual."
            Kind.ALCOHOL -> if (good) "$after, your body is coping well."
                else "$after, your body is working harder than usual. Alcohol often lowers HRV for hours."
        }
    }
}
