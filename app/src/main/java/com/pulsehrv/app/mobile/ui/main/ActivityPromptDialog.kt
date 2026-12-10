package com.pulsehrv.app.mobile.ui.main

import android.os.Bundle
import com.pulsehrv.app.mobile.ui.settings.SettingsScreen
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
import com.pulsehrv.app.mobile.*

// -------------------------------------------------------------------------------------------------
// ACTIVITY PROMPT DIALOG (Tags User's Activity Before Manual Reading)
// -------------------------------------------------------------------------------------------------
@Composable
fun ActivityPromptDialog(
    onDismiss: () -> Unit,
    onActivitySelected: (String) -> Unit
) {
    val activities = listOf(
        Triple("MORNING_REST", "🌅 Morning Rest / Awakening", "Basal autonomic tone upon waking up"),
        Triple("WORK_FOCUS", "💼 Work Focus & Mental Task", "Desk work, meetings, or cognitive focus"),
        Triple("EXERCISE", "🏃 Exercise / High Exertion", "Cardio workout, gym training, or cooldown"),
        Triple("AFTERNOON_BREAK", "☕ Afternoon Break", "Midday relaxation or decompression"),
        Triple("EVENING_UNWIND", "🛋️ Evening Unwind", "Post-work relaxation, dinner, or leisure"),
        Triple("NIGHT_REST", "🌙 Night / Bedtime Rest", "Pre-sleep quiet time or resting in bed"),
        Triple("REST", "🧘 General Rest / Spot Check", "Standard seated resting measurement")
    )
    var tags by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(Unit) { TelemetryRepository.setPendingTags("") }

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(HealthColors.cardBackground)
                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "What are you doing right now?",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = HealthColors.titleColor
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = HealthColors.captionColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tagging your activity helps PulseHRV generate an accurate stage-by-stage daily summary and timeline.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    ),
                    color = HealthColors.subtitleColor
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text("Tags (optional)", color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                TagPicker(tags) { tags = it }
                Spacer(modifier = Modifier.height(14.dp))
                Text("Then pick what you're doing to start", color = HealthColors.titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activities.forEach { (code, title, desc) ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(HealthColors.innerSurface)
                                .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    // Tags are handed over only when a reading is actually requested.
                                    TelemetryRepository.setPendingTags(ReadingTags.join(tags))
                                    onActivitySelected(code)
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = HealthColors.titleColor
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = HealthColors.bodyColor
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = HealthColors.subtitleColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

