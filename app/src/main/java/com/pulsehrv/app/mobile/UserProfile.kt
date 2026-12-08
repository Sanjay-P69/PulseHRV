package com.pulsehrv.app.mobile

import android.content.Context
import kotlin.math.roundToInt

/** Body profile for estimates: weight/height from Health Connect, age/sex entered once in Settings. */
data class UserProfile(val ageYears: Int?, val male: Boolean?, val weightKg: Float?, val heightCm: Float?) {

    /**
     * Exercise energy from heart rate (Keytel et al., 2005), in kcal. Null when age, sex or weight
     * is missing, or the heart rate is too low to be exercise.
     */
    fun caloriesKeytel(avgHr: Int, minutes: Int): Int? {
        val age = ageYears ?: return null
        val isMale = male ?: return null
        val w = weightKg ?: return null
        if (avgHr < 80 || minutes <= 0) return null
        val perMinKj = if (isMale) -55.0969 + 0.6309 * avgHr + 0.1988 * w + 0.2017 * age
        else -20.4022 + 0.4472 * avgHr - 0.1263 * w + 0.074 * age
        val kcal = perMinKj / 4.184 * minutes
        return kcal.roundToInt().takeIf { it > 0 }
    }

    companion object {
        const val PREF_AGE = "profile_age"
        const val PREF_SEX = "profile_sex"

        fun load(context: Context, hc: HealthConnectRepository.Profile): UserProfile {
            val p = context.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
            val sex = p.getString(PREF_SEX, "")
            return UserProfile(
                ageYears = p.getInt(PREF_AGE, 0).takeIf { it in 10..110 },
                male = when (sex) { "M" -> true; "F" -> false; else -> null },
                weightKg = hc.weightKg,
                heightCm = hc.heightCm
            )
        }
    }
}
