package com.pulsehrv.app.mobile

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val optimal get() = pick(0xFF34D399, 0xFF0B7A5C)
    val moderate get() = pick(0xFFFBBF24, 0xFF9A5B00)
    val strained get() = pick(0xFFFF8A5B, 0xFFB43C0C)
    val neutral get() = pick(0xFF38BDF8, 0xFF0369A1)
    val teal get() = pick(0xFF2DD4BF, 0xFF0F766E)
    val accent get() = pick(0xFFA78BFA, 0xFF6D28D9)

    // Text
    val titleColor get() = pick(0xFFF1F5F9, 0xFF0F172A)
    val subtitleColor get() = pick(0xFFA3B1C2, 0xFF475569)
    val bodyColor get() = pick(0xFFCBD5E1, 0xFF1E293B)
    val captionColor get() = pick(0xFF94A3B8, 0xFF5B6778)   // >= 4.5:1 on cards in both themes

    // Surfaces
    val background get() = pick(0xFF0D1117, 0xFFF4F6F8)
    val surface get() = background
    val cardBackground get() = pick(0xFF161B22, 0xFFFFFFFF)
    val innerSurface get() = pick(0xFF1C222B, 0xFFEEF1F4)
    val cardBorder get() = pick(0xFF2D3643, 0xFFDCE1E7)
    val divider get() = pick(0xFF26303D, 0xFFE3E7EC)
    val onSurface get() = titleColor
    val onSurfaceVariant get() = subtitleColor
    val onSurfaceMuted get() = captionColor
    val onAccent get() = pick(0xFF0D1117, 0xFFFFFFFF)
    val onPrimaryDark = Color(0xFF042F4B)            // text on the blue primary button
    val selected = Color(0xFF1F6F5B)                 // a chosen chip (white text on it)
    val danger get() = pick(0xFFDC2626, 0xFFB91C1C)   // stop / delete
}

/** Spacing scale (4 dp base) and corner radii, so screens share one rhythm. */
/**
 * The app's five text sizes. Every screen picks one of these, never a raw number, so text looks
 * the same everywhere. Smallest is 13 sp (older eyes: nothing smaller).
 */
object TypeScale {
    val caption = 13.sp    // labels, units, footnotes
    val body = 15.sp       // sentences and list rows
    val title = 18.sp      // card titles
    val section = 20.sp    // section headings (one step above cards)
    val headline = 24.sp   // screen titles, key numbers in cards
    val display = 32.sp    // the one main number on a screen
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
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    SideEffect { HealthColors.isDark = systemDark }
    val darkColors = if (!systemDark) lightColorScheme(
        primary = HealthColors.neutral,
        secondary = HealthColors.teal,
        tertiary = HealthColors.moderate,
        error = HealthColors.strained,
        background = HealthColors.background,
        onBackground = HealthColors.onSurface,
        surface = HealthColors.surface,
        onSurface = HealthColors.onSurface,
        surfaceVariant = HealthColors.cardBackground,
        onSurfaceVariant = HealthColors.onSurfaceVariant,
        outlineVariant = HealthColors.cardBorder
    ) else darkColorScheme(
        primary = HealthColors.neutral,
        onPrimary = Color(0xFF042F4B),
        primaryContainer = Color(0xFF1E3A5F),
        onPrimaryContainer = Color(0xFFE0F2FE),
        secondary = HealthColors.teal,
        onSecondary = Color(0xFF052E28),
        secondaryContainer = Color(0xFF134E4A),
        onSecondaryContainer = Color(0xFFCCFBF1),
        tertiary = HealthColors.moderate,
        onTertiary = Color(0xFF422006),
        error = HealthColors.strained,
        onError = Color(0xFF450A0A),
        background = HealthColors.background,
        onBackground = HealthColors.onSurface,
        surface = HealthColors.surface,
        onSurface = HealthColors.onSurface,
        surfaceVariant = HealthColors.cardBackground,
        onSurfaceVariant = HealthColors.onSurfaceVariant,
        outline = Color(0xFF3E4554),
        outlineVariant = HealthColors.cardBorder
    )
    MaterialTheme(
        colorScheme = darkColors,
        typography = PulseHrvTypography,
        content = content
    )
}

