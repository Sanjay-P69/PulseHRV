package com.pulsehrv.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Watch app design tokens from the "PulseHRV watch app redesign" canvas (Tokens artboard).
 * Named after Wear Compose Material 3 roles so they can move into a ColorScheme later.
 * Screens use these, never raw hex.
 */
object WatchTheme {
    val background = Color(0xFF000000)
    val surfaceContainerLow = Color(0xFF16191B)
    val surfaceContainer = Color(0xFF1F2326)
    val surfaceContainerHigh = Color(0xFF2A2F33)
    val onSurface = Color(0xFFF2F4F5)
    val onSurfaceVariant = Color(0xFFC4CACE)
    val outline = Color(0xFF8F979B)
    val primary = Color(0xFF7FD8CC)
    val onPrimary = Color(0xFF00201C)
    val primaryContainer = Color(0xFF1E4A45)
    val onPrimaryContainer = Color(0xFFBFF1E9)
    /** Heart icon next to live heart rate. */
    val heart = Color(0xFFFF7A59)
    /** The breathing ring and words, beside a reading. */
    val breath = Color(0xFFB7A6F5)

    // State colours: same word, shape and colour as the phone.
    val stateCalm = Color(0xFF86E3D3)
    val stateBalanced = Color(0xFF4FBFB2)
    val stateBusy = Color(0xFFF2B544)
    val stateStrained = Color(0xFFFF7A59)

    fun stateColor(s: WatchState.State): Color = when (s.title) {
        "Calm" -> stateCalm
        "Balanced" -> stateBalanced
        "Busy" -> stateBusy
        else -> stateStrained
    }

    /** One plain sentence per state, used on the result and Latest reading screens. */
    fun stateSentence(s: WatchState.State): String = when (s.title) {
        "Calm" -> "Your body looks well rested."
        "Balanced" -> "Your body is coping well today."
        "Busy" -> "A little busy. Short breaks help."
        else -> "Signs of strain. Go easy today."
    }

    // Type (Roboto, tabular numbers for anything that counts). Nothing below 14 sp.
    private val tnum = "tnum"
    val numeralLarge = TextStyle(fontSize = 50.sp, lineHeight = 50.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp, fontFeatureSettings = tnum)
    val numeralMedium = TextStyle(fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp, fontFeatureSettings = tnum)
    val titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val labelLarge = TextStyle(fontSize = 16.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
    val labelMedium = TextStyle(fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
    val bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = tnum)
}
