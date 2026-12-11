package com.pulsehrv.app.mobile.ui.settings

import com.pulsehrv.app.mobile.TypeScale

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsehrv.app.mobile.HealthColors

// Settings → Sync and backup section. These cards only draw; the screen passes in what to show and what to do on tap.

/** Who is signed in to Google, for the account card. Null when signed out. */
data class SignedInUser(val displayName: String?, val email: String?)

@Composable
internal fun GoogleAccountCard(
    user: SignedInUser?,
    avatar: ImageBitmap?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Google Account",
                style = MaterialTheme.typography.titleMedium,
                color = HealthColors.titleColor
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (user == null) {
                Text(
                    text = "Sign in with Google to back up and restore your PulseHRV history on Google Drive",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HealthColors.bodyColor
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onSignIn,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HealthColors.neutral,
                        contentColor = HealthColors.onPrimaryDark
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sign in with Google",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (avatar != null) {
                        Image(
                            bitmap = avatar,
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .border(1.dp, HealthColors.optimal.copy(alpha = 0.6f), CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(HealthColors.innerSurface)
                                .border(1.dp, HealthColors.cardBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (user.displayName ?: user.email ?: "G")
                                    .first().uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = HealthColors.neutral
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = user.displayName ?: "Google User",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = HealthColors.titleColor,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(HealthColors.optimal.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Connected",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = TypeScale.caption),
                                    color = HealthColors.optimal,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(
                            text = user.email ?: "",
                            style = MaterialTheme.typography.labelMedium,
                            color = HealthColors.subtitleColor,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, HealthColors.cardBorder),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Sign Out",
                            style = MaterialTheme.typography.labelSmall,
                            color = HealthColors.strained
                        )
                    }
                }
            }
        }
    }
}

// GOOGLE DRIVE SYNC & BACKUP CARD
@Composable
internal fun DriveSyncCard(
    syncTimeText: String,
    hasSynced: Boolean,
    shownSessionCount: Int,
    isSyncing: Boolean,
    autoSyncEnabled: Boolean,
    canBackUp: Boolean,
    onAutoSyncChange: (Boolean) -> Unit,
    onBackUpNow: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Google Drive Sync & Backup",
                        style = MaterialTheme.typography.titleMedium,
                        color = HealthColors.titleColor,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Last synced: $syncTimeText • $shownSessionCount sessions",
                        style = MaterialTheme.typography.labelMedium,
                        color = HealthColors.subtitleColor,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = HealthColors.neutral
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = if (hasSynced) HealthColors.optimal else HealthColors.captionColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(HealthColors.innerSurface)
                    .border(1.dp, HealthColors.cardBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Sync",
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = TypeScale.body),
                        color = HealthColors.titleColor
                    )
                    Text(
                        text = "Auto-backup new readings to Google Drive",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthColors.subtitleColor,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = autoSyncEnabled,
                    onCheckedChange = onAutoSyncChange
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onBackUpNow,
                enabled = canBackUp,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HealthColors.neutral,
                    contentColor = HealthColors.onPrimaryDark,
                    disabledContainerColor = HealthColors.innerSurface,
                    disabledContentColor = HealthColors.captionColor
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Backup,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSyncing) "Backing Up..." else "Back Up Now",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

// DATA RESTORE & LOCAL FALLBACK CARD
@Composable
internal fun RestoreCard(
    onRestoreFromDrive: () -> Unit,
    onExportLocal: () -> Unit,
    onImportLocal: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HealthColors.cardBackground,
        border = BorderStroke(1.dp, HealthColors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Data Restore & Local Fallback",
                style = MaterialTheme.typography.titleMedium,
                color = HealthColors.titleColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Restore snapshots from Google Drive or manage offline JSON backups in Documents/PulseHRV.",
                style = MaterialTheme.typography.bodySmall,
                color = HealthColors.subtitleColor
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onRestoreFromDrive,
                border = BorderStroke(1.dp, HealthColors.neutral.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    tint = HealthColors.neutral,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Restore from Google Drive",
                    color = HealthColors.neutral,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExportLocal,
                    border = BorderStroke(1.dp, HealthColors.cardBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SaveAlt,
                        contentDescription = null,
                        tint = HealthColors.teal,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Export Local JSON",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthColors.titleColor,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onImportLocal,
                    border = BorderStroke(1.dp, HealthColors.cardBorder),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = HealthColors.neutral,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Import Local JSON",
                        style = MaterialTheme.typography.labelSmall,
                        color = HealthColors.titleColor,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
