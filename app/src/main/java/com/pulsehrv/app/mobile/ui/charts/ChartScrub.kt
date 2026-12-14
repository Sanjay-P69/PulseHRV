package com.pulsehrv.app.mobile.ui.charts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale

/**
 * Which point of a chart the finger is on. [select] gives a small tick (haptic) each time the
 * crosshair moves to a new point, like the detent on a dial.
 */
class ScrubState(private val haptics: HapticFeedback) {
    var index by mutableStateOf<Int?>(null)
        private set

    fun select(i: Int?) {
        if (i != null && i != index) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        index = i
    }

    fun clear() { index = null }
}

@Composable
fun rememberScrubState(vararg keys: Any?): ScrubState {
    val haptics = LocalHapticFeedback.current
    return remember(*keys) { ScrubState(haptics) }
}

/**
 * Tap or drag sideways across a chart to move the crosshair. [pick] turns a finger x (px, in the
 * chart's own space) and the chart width into a point index. Sideways drags only start after the
 * finger has clearly moved sideways (touch slop), so an up/down swipe still scrolls the page, and the
 * chart consumes the sideways drag so a parent pager does not turn the page underneath it.
 */
fun Modifier.scrubGestures(state: ScrubState, pick: State<(x: Float, width: Int) -> Int?>): Modifier = this
    .pointerInput(state) { detectTapGestures { state.select(pick.value(it.x, size.width)) } }
    .pointerInput(state) {
        detectHorizontalDragGestures(
            onDragStart = { state.select(pick.value(it.x, size.width)) }
        ) { change, _ ->
            change.consume()
            state.select(pick.value(change.position.x, size.width))
        }
    }

/**
 * TalkBack: the chart is one picture, so it reads [description] and offers "Next/Previous point"
 * actions that move the crosshair; the card then announces itself (live region).
 */
fun Modifier.scrubSemantics(state: ScrubState, description: String, count: Int, valid: (Int) -> Boolean, noun: String): Modifier =
    semantics {
        contentDescription = description
        fun step(dir: Int): Boolean {
            var i = (state.index ?: if (dir > 0) -1 else count) + dir
            while (i in 0 until count && !valid(i)) i += dir
            if (i !in 0 until count) return false
            state.select(i); return true
        }
        customActions = listOf(
            CustomAccessibilityAction("Next $noun") { step(1) },
            CustomAccessibilityAction("Previous $noun") { step(-1) }
        )
    }

/** The vertical crosshair line and a ring on the selected point. */
fun DrawScope.crosshair(x: Float, y: Float?, top: Float, bottom: Float, color: Color, ring: Color) {
    drawLine(color, Offset(x, top), Offset(x, bottom), strokeWidth = 1.5.dp.toPx())
    if (y != null) {
        drawCircle(ring, 7.dp.toPx(), Offset(x, y))
        drawCircle(color, 4.dp.toPx(), Offset(x, y))
    }
}

/** One line of the tooltip: muted small text, the main value, or a coloured delta. */
data class TipLine(val text: String, val style: Style = Style.CAPTION, val color: Color? = null) {
    enum class Style { CAPTION, VALUE }
}

/**
 * Floating card above the chart, centred on the crosshair at [xPx] (px from the chart's left edge).
 * It lives in a popup window, so it is pushed back inside the screen near the left and right edges
 * instead of being cut off, and it is drawn over whatever is above the chart. Tapping outside closes it.
 */
@Composable
fun ChartTooltip(xPx: Float, lines: List<TipLine>, onDismiss: () -> Unit) {
    val density = LocalDensity.current
    val provider = remember(xPx, density) {
        AboveAnchor(xPx.toInt(), with(density) { 8.dp.roundToPx() }, with(density) { 6.dp.roundToPx() })
    }
    Popup(popupPositionProvider = provider, onDismissRequest = onDismiss, properties = PopupProperties(focusable = false)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = HealthColors.innerSurface,
            border = BorderStroke(1.dp, HealthColors.cardBorder),
            modifier = Modifier.widthIn(max = 280.dp).semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                lines.forEach { l ->
                    when (l.style) {
                        TipLine.Style.VALUE -> Text(l.text, color = l.color ?: HealthColors.titleColor,
                            fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                        TipLine.Style.CAPTION -> Text(l.text, color = l.color ?: HealthColors.subtitleColor,
                            fontSize = TypeScale.caption)
                    }
                }
            }
        }
    }
}

/** Places the popup above the anchor, centred on [x], clamped [margin] px inside the window. */
private data class AboveAnchor(val x: Int, val margin: Int, val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val px = (anchorBounds.left + x - popupContentSize.width / 2).coerceIn(margin, maxX)
        // Chart scrolled out of sight: park the card off-screen rather than float over other content.
        if (anchorBounds.bottom < 0 || anchorBounds.top > windowSize.height) return IntOffset(px, -10_000)
        val above = anchorBounds.top - popupContentSize.height - gap
        // No room above (chart near the top of the screen): show it below the chart instead of over the plot.
        val py = if (above >= margin) above
            else (anchorBounds.bottom + gap).coerceAtMost(windowSize.height - popupContentSize.height - margin)
        return IntOffset(px, py)
    }
}
