package com.pulsehrv.app.mobile.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulsehrv.app.mobile.DriveBackupFile
import com.pulsehrv.app.mobile.HealthColors

// Restore dialogs for Settings → Sync and backup. They only draw; the screen does the restore.

/** Step 1 lists the Drive backups; step 2 (once [chosen] is set) asks Merge or Replace. */
@Composable
internal fun DriveRestoreDialog(
    isLoading: Boolean,
    backups: List<DriveBackupFile>,
    chosen: DriveBackupFile?,
    onChoose: (DriveBackupFile) -> Unit,
    onMerge: (DriveBackupFile) -> Unit,
    onReplace: (DriveBackupFile) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HealthColors.cardBackground,
        title = {
            Text(
                text = if (chosen == null) "Google Drive Backups" else "Restore Strategy",
                color = HealthColors.titleColor,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            if (chosen == null) {
                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = HealthColors.neutral)
                    }
                } else if (backups.isEmpty()) {
                    Text(
                        text = "No PulseHRV backups found in your Google Drive app folder yet.",
                        color = HealthColors.bodyColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        backups.take(8).forEach { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(HealthColors.innerSurface)
                                    .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(10.dp))
                                    .clickable { onChoose(item) }
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = HealthColors.titleColor,
                                    fontWeight = FontWeight.SemiBold,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.deviceModel} • ${item.sessionCount} sessions • ${item.createdTime.take(16).replace('T', ' ')}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HealthColors.subtitleColor,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Restore ${chosen.sessionCount} sessions from ${chosen.name} (${chosen.deviceModel})?",
                    color = HealthColors.bodyColor,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            if (chosen != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onMerge(chosen) }) {
                        Text("Merge", color = HealthColors.neutral, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = { onReplace(chosen) }) {
                        Text("Replace All Data", color = HealthColors.strained, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = HealthColors.subtitleColor)
            }
        }
    )
}

/** Asks Merge or Replace for a local JSON backup; [summary] is the "name (N sessions, device)" line. */
@Composable
internal fun LocalImportDialog(
    summary: String,
    onMerge: () -> Unit,
    onReplace: () -> Unit,
    onOther: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HealthColors.cardBackground,
        title = {
            Text(
                text = "Import Local Backup",
                color = HealthColors.titleColor,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = summary,
                    color = HealthColors.bodyColor,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Choose Merge (keep existing + add missing) or Replace All Data.",
                    color = HealthColors.subtitleColor,
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = onOther, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Choose another file", color = HealthColors.neutral, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onMerge) {
                    Text("Merge", color = HealthColors.neutral, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onReplace) {
                    Text("Replace All Data", color = HealthColors.strained, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = HealthColors.subtitleColor)
            }
        }
    )
}
