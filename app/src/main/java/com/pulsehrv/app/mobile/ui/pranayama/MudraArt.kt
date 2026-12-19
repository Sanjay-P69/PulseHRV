package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.pranayama.Mudra
import com.pulsehrv.app.mobile.pranayama.MudraInfos

/**
 * A mudra's picture on its card: drawn on white in the light theme (res/drawable-nodpi/mudra_<id>.webp), on black in the dark
 * one (res/drawable-night-nodpi); both have the hand in exactly the same place. With [ring], a ring marks
 * where the fingertips meet, growing a little with the breath ([lift], 0 = empty to 1 = full).
 */
@Composable
fun MudraPicture(mudra: Mudra, modifier: Modifier = Modifier, corner: Dp = 24.dp, ring: Boolean = false, lift: Float = 0f) {
    val context = LocalContext.current
    val resId = remember(mudra.id) { context.resources.getIdentifier("mudra_${mudra.id}", "drawable", context.packageName) }
    val ringColor = HealthColors.mudraRing
    val touch = MudraInfos.of(mudra.id)?.touch
    Box(modifier.clip(RoundedCornerShape(corner)).background(HealthColors.mudraCard)) {
        if (resId != 0) Image(painterResource(resId), null, Modifier.fillMaxSize())
        if (ring && touch != null) Canvas(Modifier.fillMaxSize()) {
            drawCircle(ringColor, size.width * (0.055f + 0.02f * lift), Offset(touch.first * size.width, touch.second * size.height),
                alpha = 0.6f + 0.4f * lift, style = Stroke(2.5.dp.toPx()))
        }
    }
}
