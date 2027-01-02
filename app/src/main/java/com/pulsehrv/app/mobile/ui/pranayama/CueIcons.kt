package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Thin line pictures for the breath cue: one for each nostril and each shape of the mouth. */
internal object CueIcons {
    private fun icon(name: String, lines: String, filled: String? = null) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        addPath(addPathNodes(lines), stroke = SolidColor(Color.Black), strokeLineWidth = 0.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        filled?.let { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) }
    }.build()

    // The nose seen from the front, as in a mirror. Its sides are separate, so a finger can take the place of one.
    private const val BRIDGE_LEFT = "M10.3 2.5C10.3 7.5 9.8 10 8.4 12.2"
    private const val BRIDGE_RIGHT = "M13.7 2.5C13.7 7.5 14.2 10 15.8 12.2"
    private const val SIDE_LEFT = "M8.4 12.2C6.2 13.6 5 15.2 5.6 16.6C6.2 17.9 7.8 18 8.8 17.2C9.6 18.4 10.8 19 12 19"
    private const val SIDE_RIGHT = "M15.8 12.2C17.8 13.6 19 15.2 18.4 16.6C17.8 17.9 16.2 18 15.2 17.2C14.4 18.4 13.2 19 12 19"
    private const val LEFT = "M7.4 16.2a1.8 1.1 0 1 0 3.6 0a1.8 1.1 0 1 0-3.6 0z"
    private const val RIGHT = "M13 16.2a1.8 1.1 0 1 0 3.6 0a1.8 1.1 0 1 0-3.6 0z"
    /** The right hand's thumb, upright against the right side: broad, with its nail and the folded fingers beside it. */
    private const val THUMB = "M15.2 23.5C15.4 21.5 15.4 19.5 15 18L13.5 13.8C13 12.4 13.2 11 14.2 10.5C15.2 10 16.2 10.7 16.9 12.4C17.9 15 18.8 19 19.2 23.5" +
        "M14.3 11.8C15 11.3 16 12 16.3 13.4C15.8 14.2 14.8 13.8 14.3 11.8zM19 18.6C20.8 18.2 21.8 19.6 20.7 20.8C22 21.2 21.8 23 20.4 23.5M15.3 19.5L18.4 18.8"
    /** The ring finger, upright against the left side: slimmer, with its nail and the little finger beside it. */
    private const val RING_FINGER = "M5.8 23.5L7 13C7.2 11.4 7.9 10.5 8.9 10.6C9.9 10.7 10.4 11.7 10.3 13.2L9.6 23.5" +
        "M7.9 12.1C8.4 11.6 9.4 11.7 9.5 12.6L9.3 14C8.9 14.6 8 14.4 7.8 13.8zM3.4 23.5L4.5 16.4C4.8 15 6 14.8 6.6 15.8M6.6 18.8L9.9 19"

    val nose = icon("nose", BRIDGE_LEFT + BRIDGE_RIGHT + SIDE_LEFT + SIDE_RIGHT + LEFT + RIGHT)
    /** Breathing through the left: the left nostril is filled, the thumb closes the right one. */
    val noseLeft = icon("noseLeft", BRIDGE_LEFT + "M13.7 2.5C13.7 6 13.9 8.5 14.6 10.3" + SIDE_LEFT + THUMB, LEFT)
    /** Breathing through the right: the right nostril is filled, the ring finger closes the left one. */
    val noseRight = icon("noseRight", BRIDGE_RIGHT + "M10.3 2.5C10.3 6 10 8.5 9.3 10.4" + SIDE_RIGHT + RING_FINGER, RIGHT)

    /** Lips softly parted. */
    val mouth = icon("mouth", "M3 12C6 7.5 9 7 12 9.2C15 7 18 7.5 21 12C18 18.5 6 18.5 3 12zM6 12.4C8.5 14.6 15.5 14.6 18 12.4C15.5 11.2 8.5 11.2 6 12.4z")
    /** Open for a long sigh. */
    val sigh = icon("sigh", "M3.5 11C6 4.5 9.5 4 12 6C14.5 4 18 4.5 20.5 11C19 18 16 21 12 21S5 18 3.5 11zM6.5 11.2C8.5 8.8 15.5 8.8 17.5 11.2C16.5 16 14.5 18 12 18S7.5 16 6.5 11.2z")
    /** Pursed lips, air going out. */
    val blow = icon("blow", "M3 12a5 5.5 0 1 0 10 0a5 5.5 0 1 0-10 0zM6.3 12a1.7 2 0 1 0 3.4 0a1.7 2 0 1 0-3.4 0zM15.5 9l5.5-1.5M16 12h6M15.5 15l5.5 1.5")
    /** Wide open, tongue out. */
    val lion = icon("lion", "M7.5 15.5C4.5 14.5 3 11.5 3.5 8C5.5 3 9 2.5 12 4C15 2.5 18.5 3 20.5 8C21 11.5 19.5 14.5 16.5 15.5M6.5 8C10 6.8 14 6.8 17.5 8M8 11.5V18C8 23 16 23 16 18V11.5C13.5 12.8 10.5 12.8 8 11.5M12 14v5")
    /** Round, for chanting. */
    val om = icon("om", "M5 12a7 8.5 0 1 0 14 0a7 8.5 0 1 0-14 0zM8.5 12a3.5 5 0 1 0 7 0a3.5 5 0 1 0-7 0z")
    /** Lips round a tongue rolled into a tube. */
    val curledTongue = icon("curledTongue", "M3.5 11C5.5 5.5 9.5 5 12 7C14.5 5 18.5 5.5 20.5 11C19.5 14.5 18 16 16.5 16.5M3.5 11C4.5 14.5 6 16 7.5 16.5M8 11.5V19.5M16 11.5V19.5M8 11.5C10 14 14 14 16 11.5" +
        "M8 19.5a4 2.3 0 1 0 8 0a4 2.3 0 1 0-8 0zM10 19.5a2 1 0 1 0 4 0a2 1 0 1 0-4 0z")
    /** Lips closed, the sound buzzing. */
    val hum = icon("hum", "M6 12C8 9 10.5 8.8 12 10.2C13.5 8.8 16 9 18 12C15.5 16.5 8.5 16.5 6 12zM6 12h12M3.5 9C2.2 11 2.2 13 3.5 15M20.5 9C21.8 11 21.8 13 20.5 15M2 7.5C0.6 10.5 0.6 13.5 2 16.5M22 7.5C23.4 10.5 23.4 13.5 22 16.5")
}