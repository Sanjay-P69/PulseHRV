package com.pulsehrv.app.mobile

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.*

/**
 * Semantic colour tokens. Every screen reads colours from here (or MaterialTheme), never raw hex.
 * Values follow the system light/dark setting through [isDark], which PulseHrvTheme keeps in sync.
 */
object HealthColors {
    var isDark by mutableStateOf(true)
    private fun pick(dark: Long, light: Long) = Color(if (isDark) dark else light)

    // Status (same hue in both themes, darker shade in light for 4.5:1 text contrast).
    // Colour-blind safe: bluish green / amber / vermillion follow the Okabe-Ito hues, which stay
    // apart for red-green colour blindness, and every status also carries a word and a symbol
    // (● ◆ ▲), never colour alone. PaletteContrastTest checks 4.5:1 text contrast on cards.
    val optimal get() = pick(0xFF82D5C8, 0xFF006A60)
    val moderate get() = pick(0xFFF2C14E, 0xFF7A5900)
    val strained get() = pick(0xFFFFB4AB, 0xFFBA1A1A)
    val neutral get() = pick(0xFF9CCBE8, 0xFF2F6079)
    val teal get() = pick(0xFF82D5C8, 0xFF006A60)
    val accent get() = pick(0xFFC9BEEA, 0xFF5B4E8A)

    /** Heart-rate zones, light to very hard (as in Samsung Health: blue, green, yellow, orange, red). Always with words. */
    val zones get() = listOf(pick(0xFF8CC8F0, 0xFF3D8BC0), pick(0xFF7DCB8C, 0xFF2E8540), pick(0xFFF2C14E, 0xFFB48600), pick(0xFFFFA36B, 0xFFD2691E), pick(0xFFFF8FA0, 0xFFC0283E))
    /** A muscle's level 1..5 on the body picture: lightest to darkest teal. */
    fun muscle(level: Int): Color = Color(if (isDark) listOf(0xFF2C5C55, 0xFF3A7D74, 0xFF4F9F93, 0xFF82D5C8, 0xFFB9FFF3)[level - 1] else listOf(0xFFB5DCD5, 0xFF7FC0B6, 0xFF3F9C90, 0xFF006A60, 0xFF003B35)[level - 1])

    // Text
    val titleColor get() = pick(0xFFDEE4E1, 0xFF171D1B)
    val subtitleColor get() = pick(0xFFBEC9C5, 0xFF3F4946)
    val bodyColor get() = pick(0xFFDEE4E1, 0xFF171D1B)
    val captionColor get() = pick(0xFFBEC9C5, 0xFF3F4946)   // >= 4.5:1 on cards in both themes

    // Surfaces
    val background get() = pick(0xFF0E1513, 0xFFF4FBF8)
    val surface get() = background
    val cardBackground get() = pick(0xFF1B2321, 0xFFE9EFEC)
    val innerSurface get() = pick(0xFF29322F, 0xFFE3EAE7)
    val cardBorder get() = pick(0xFF1B2321, 0xFFE9EFEC)
    val divider get() = pick(0xFF4A5552, 0xFFBEC9C5)
    /** List rows, one step lighter than cards; the empty part of a strip; the shaded normal range. */
    val row get() = pick(0xFF18211E, 0xFFEFF5F2)
    val track get() = pick(0xFF38423F, 0xFFDDE4E1)
    val normalBand get() = pick(0xFF3A7D74, 0xFF80B5AD)
    val mudraCard get() = Color.Transparent   // the mudra pictures are lines only, with nothing behind them
    val mudraRing get() = pick(0xFF9EF2E4, 0xFF006A60)
    /** The hand drawings' lines. Painted here, so they follow the app's light or dark choice and not the phone's. */
    val mudraLine get() = pick(0xFF9EF2E4, 0xFF00302B)
    /** The Measure button and its two choices. */
    val measure get() = pick(0xFF005048, 0xFF9EF2E4)
    val onMeasure get() = pick(0xFF9EF2E4, 0xFF00201C)
    /** Quiet buttons and the small picture tiles in lists. */
    val tile get() = pick(0xFF324B47, 0xFFCCE8E2)
    val onTile get() = pick(0xFFCCE8E2, 0xFF051F1C)
    val onSurface get() = titleColor
    val onSurfaceVariant get() = subtitleColor
    val onSurfaceMuted get() = captionColor
    val onAccent get() = pick(0xFF003731, 0xFFFFFFFF)
    val onPrimaryDark get() = onAccent               // text on the primary button
    val selected = Color(0xFF006A60)                 // a chosen chip (white text on it)
    val danger get() = pick(0xFFFFB4AB, 0xFFBA1A1A)   // stop / delete
}

/** Spacing scale (4 dp base) and corner radii, so screens share one rhythm. */
/**
 * The app's text sizes. Every screen picks one of these, never a raw number, so text looks
 * the same everywhere. Smallest is 14 sp (older eyes: nothing smaller).
 */
object TypeScale {
    val caption = 14.sp    // labels, units, footnotes
    val body = 16.sp       // sentences and list rows
    val title = 18.sp      // card titles
    val section = 20.sp    // section headings (one step above cards)
    val headline = 24.sp   // screen titles, key numbers in cards
    val page = 30.sp       // tab and page titles
    val display = 32.sp    // the one main number on a screen
    val count = 56.sp      // the live countdown
    val hero = 44.sp       // the Energy figure in the ring
}

object Space { val xs = 4.dp; val s = 8.dp; val m = 12.dp; val l = 16.dp; val xl = 24.dp }
object Corners { val small = RoundedCornerShape(12.dp); val large = RoundedCornerShape(16.dp) }

private val PulseHrvFontFamily = FontFamily.SansSerif

private val PulseHrvTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        color = HealthColors.titleColor
    ),
    headlineMedium = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum",
        color = HealthColors.titleColor
    ),
    titleLarge = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        color = HealthColors.titleColor
    ),
    titleMedium = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = HealthColors.titleColor
    ),
    titleSmall = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = HealthColors.titleColor
    ),
    bodyMedium = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp,
        color = HealthColors.bodyColor
    ),
    bodySmall = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 18.sp,
        color = HealthColors.bodyColor
    ),
    labelMedium = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        color = HealthColors.subtitleColor
    ),
    labelSmall = TextStyle(
        fontFamily = PulseHrvFontFamily,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = HealthColors.subtitleColor
    )
)

@Composable
fun PulseHrvTheme(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val dark = ThemeChoice.dark(ThemeChoice.read(context), androidx.compose.foundation.isSystemInDarkTheme())
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect {
        HealthColors.isDark = dark
        // The clock and battery at the top must stay readable when the app and the phone differ.
        (view.context as? android.app.Activity)?.window?.let { w ->
            // Before Android 15 the two bars have their own colour; match it, or the icons vanish into it.
            val paper = HealthColors.background.toArgb()
            @Suppress("DEPRECATION")
            run { w.statusBarColor = paper; w.navigationBarColor = if (android.os.Build.VERSION.SDK_INT >= 27) paper else android.graphics.Color.BLACK }
            w.decorView.setBackgroundColor(paper)
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = HealthColors.teal, onPrimary = HealthColors.onAccent,
        primaryContainer = HealthColors.measure, onPrimaryContainer = HealthColors.onMeasure,
        secondary = HealthColors.teal, onSecondary = HealthColors.onAccent,
        secondaryContainer = HealthColors.innerSurface, onSecondaryContainer = HealthColors.titleColor,
        tertiary = HealthColors.moderate, onTertiary = HealthColors.onAccent,
        error = HealthColors.strained, onError = HealthColors.onAccent,
        background = HealthColors.background, onBackground = HealthColors.onSurface,
        surface = HealthColors.background, onSurface = HealthColors.onSurface,
        surfaceVariant = HealthColors.cardBackground, onSurfaceVariant = HealthColors.onSurfaceVariant,
        surfaceContainerLow = HealthColors.row, surfaceContainer = HealthColors.cardBackground,
        surfaceContainerHigh = HealthColors.cardBackground, surfaceContainerHighest = HealthColors.innerSurface,
        outline = HealthColors.captionColor, outlineVariant = HealthColors.divider
    )
    MaterialTheme(
        colorScheme = colors,
        typography = PulseHrvTypography.run {
            // Plain letter spacing everywhere, as in the approved design; Material's default is wider.
            copy(bodyLarge = bodyLarge.copy(letterSpacing = 0.sp), bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
                labelLarge = labelLarge.copy(letterSpacing = 0.sp), titleMedium = titleMedium.copy(letterSpacing = 0.sp))
        },
        content = content
    )
}

/** Inside a full-screen Dialog: clock and battery icons that can be seen on the chosen background. */
@Composable
fun MatchBars() {
    val view = androidx.compose.ui.platform.LocalView.current
    val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: return
    val light = !HealthColors.isDark
    androidx.compose.runtime.SideEffect {
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light }
    }
}
