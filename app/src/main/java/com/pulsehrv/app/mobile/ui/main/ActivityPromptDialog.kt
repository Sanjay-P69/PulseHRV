package com.pulsehrv.app.mobile.ui.main

import com.pulsehrv.app.mobile.TypeScale

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.TagPicker

// -------------------------------------------------------------------------------------------------
// ACTIVITY PROMPT DIALOG (Tags User's Activity Before Manual Reading)
// -------------------------------------------------------------------------------------------------
@Composable
fun ActivityPromptDialog(
    onDismiss: () -> Unit,
    onActivitySelected: (activity: String, tags: Set<String>) -> Unit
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
                            fontSize = TypeScale.title,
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
                        fontSize = TypeScale.caption,
                        lineHeight = 18.sp
                    ),
                    color = HealthColors.subtitleColor
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text("Tags (optional)", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                TagPicker(tags) { tags = it }
                Spacer(modifier = Modifier.height(14.dp))
                Text("Then pick what you're doing to start", color = HealthColors.titleColor, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold)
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
                                    onActivitySelected(code, tags)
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
                                            fontSize = TypeScale.body,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = HealthColors.titleColor
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = TypeScale.caption),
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

