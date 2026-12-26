package com.pulsehrv.app.mobile.ui.sleep

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TypeScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun clock(t: Long): String = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(t))
/** Minutes after 6 PM, as the usual bed and wake times are kept, back to a clock time. */
internal fun eveningClock(minutes: Int): String {
    val m = (18 * 60 + minutes) % 1440
    return "${(m / 60 + 11) % 12 + 1}:${"%02d".format(m % 60)} ${if (m < 720) "am" else "pm"}"
}
internal fun dayName(t: Long): String = SimpleDateFormat("EEE", Locale.getDefault()).format(Date(t))
internal fun hm(min: Long): String = if (min < 60) "$min min" else "${min / 60} h ${"%02d".format(min % 60)}"

internal fun stageColor(name: String?): Color = when (name) {
    "Deep" -> Color(0xFF5E7FF0); "REM" -> HealthColors.accent; "Awake" -> HealthColors.zones[3]; else -> HealthColors.zones[0]
}
internal val good get() = HealthColors.zones[1]
internal val fair get() = HealthColors.zones[2]
internal val poor get() = HealthColors.zones[4]

@Composable
internal fun SleepCard(title: String, note: String? = null, info: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(28.dp), color = HealthColors.cardBackground, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            if (info == null) Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium)
            else Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Text(title, color = HealthColors.titleColor, fontSize = TypeScale.title, fontWeight = FontWeight.Medium); info() }
            if (note != null) Text(note, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 19.sp)
            content()
        }
    }

/** Figures side by side, three to a row. */
@Composable
internal fun Tiles(items: List<Pair<String, String>>) = Column {
    items.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { (name, value) ->
                Surface(shape = RoundedCornerShape(12.dp), color = HealthColors.row, modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.padding(10.dp)) {
                        Text(name, color = HealthColors.subtitleColor, fontSize = 14.sp, lineHeight = 18.sp)
                        Text(value, color = HealthColors.titleColor, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
internal fun Words(text: String, quiet: Boolean = false) = Text(
    text, color = if (quiet) HealthColors.subtitleColor else HealthColors.titleColor,
    fontSize = if (quiet) 14.sp else TypeScale.body, lineHeight = if (quiet) 19.sp else 22.sp, modifier = Modifier.padding(top = 8.dp)
)
