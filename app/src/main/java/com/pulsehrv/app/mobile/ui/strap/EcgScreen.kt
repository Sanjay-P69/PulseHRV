package com.pulsehrv.app.mobile.ui.strap

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import com.pulsehrv.app.mobile.strap.EcgFrame
import com.pulsehrv.app.mobile.strap.EcgLink
import com.pulsehrv.app.mobile.strap.savedStrap
import com.pulsehrv.app.mobile.ui.common.BackBar

private const val SHOWN = EcgFrame.PER_SECOND * 5

/** The strap's ECG, live, on screen only. Nothing is saved or judged. */
@Composable
fun EcgScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var trace by remember { mutableStateOf(IntArray(0)) }
    var problem by remember { mutableStateOf<String?>(null) }
    var heard by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val opened = remember { System.currentTimeMillis() }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1_000); now = System.currentTimeMillis() } }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val address = savedStrap(context)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val link = EcgLink(context.applicationContext, { s -> main.post { problem = null; heard = System.currentTimeMillis(); trace = (trace + s).let { it.copyOfRange(maxOf(0, it.size - SHOWN), it.size) } } },
            { p -> main.post { problem = p } })
        if (address == null) problem = "Set up the chest strap first: take a reading with it." else link.connect(address)
        onDispose { view.keepScreenOn = false; link.close() }
    }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar("ECG trace", onClose, strong = true)
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(problem ?: when {
                trace.isNotEmpty() && now - heard < 2_000 -> "Live, the last 5 seconds."
                trace.isNotEmpty() -> "No signal. Wet the pads and keep still."
                now - opened > 15_000 -> "Nothing is arriving. Wet the pads, then close this page and open it again."
                else -> "Connecting. Sit still with the strap on."
            }, color = HealthColors.titleColor, fontSize = TypeScale.body)
            EcgTrace(trace, Modifier.fillMaxWidth().height(260.dp).padding(vertical = 16.dp))
            Text("Not a medical ECG. PulseHRV does not check it for heart problems.", color = HealthColors.subtitleColor, fontSize = TypeScale.body)
        }
    }
}

@Composable
internal fun EcgTrace(trace: IntArray, modifier: Modifier) {
    val line = HealthColors.teal
    Canvas(modifier.clearAndSetSemantics { }) {
        if (trace.size < 2) return@Canvas
        val lo = trace.min(); val range = (trace.max() - lo).coerceAtLeast(500)
        val path = Path()
        trace.forEachIndexed { i, v ->
            val x = i.toFloat() / (SHOWN - 1) * size.width; val y = size.height - (v - lo).toFloat() / range * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, line, style = Stroke(2.dp.toPx()))
    }
}
