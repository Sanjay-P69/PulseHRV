package com.pulsehrv.app.mobile.workout

import kotlin.math.roundToInt

/**
 * VO2 max classes by age and sex, as printed in Polar's manuals from Shvartz & Reibold 1990 (Aviat Space Environ Med 61:3-11).
 * https://support.polar.com/e_manuals/vantage-v2/polar-vantage-v2-user-manual-english/fitness-test.htm
 * Ages 20 to 65 only. Pure.
 */
object FitnessBands {
    val names = listOf("Very low", "Low", "Fair", "Moderate", "Good", "Very good", "Elite")

    /** For each age row: the lowest figure of the classes from Low to Elite. */
    private val ages = listOf(20, 25, 30, 35, 40, 45, 50, 55, 60)
    private val men = listOf(
        listOf(32, 38, 44, 51, 57, 63), listOf(31, 36, 43, 49, 54, 60), listOf(29, 35, 41, 46, 52, 57),
        listOf(28, 33, 39, 44, 49, 55), listOf(26, 32, 36, 42, 47, 52), listOf(25, 30, 35, 40, 44, 49),
        listOf(24, 28, 33, 37, 42, 47), listOf(22, 27, 31, 35, 40, 44), listOf(21, 25, 29, 33, 37, 41))
    private val women = listOf(
        listOf(27, 32, 37, 42, 47, 52), listOf(26, 31, 36, 41, 45, 50), listOf(25, 30, 34, 38, 43, 47),
        listOf(24, 28, 32, 36, 41, 45), listOf(22, 26, 30, 34, 38, 42), listOf(21, 24, 28, 32, 36, 39),
        listOf(19, 23, 26, 30, 33, 37), listOf(18, 21, 24, 28, 31, 34), listOf(16, 19, 22, 25, 28, 31))

    data class Rating(val index: Int, val starts: List<Int>, val ageFrom: Int, val ageTo: Int) {
        val name: String get() = names[index]
        /** "35–39" for a class, "under 22" and "44 or more" at the ends. */
        fun range(i: Int): String = when (i) {
            0 -> "under ${starts[0]}"
            names.lastIndex -> "${starts.last()} or more"
            else -> "${starts[i - 1]}–${starts[i] - 1}"
        }
    }

    fun rate(value: Double, age: Int?, male: Boolean?): Rating? {
        if (age == null || male == null || age !in 20..65) return null
        val row = ages.indexOfLast { age >= it }
        val starts = (if (male) men else women)[row]
        val v = value.roundToInt()
        return Rating(starts.count { v >= it }, starts, ages[row], if (row == ages.lastIndex) 65 else ages[row] + 4)
    }
}
