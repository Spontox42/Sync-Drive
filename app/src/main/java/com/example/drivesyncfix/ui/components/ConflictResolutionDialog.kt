package com.example.drivesyncfix.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.drivesyncfix.SyncConflict
import com.example.drivesyncfix.domain.ConflictResolutionChoice
import com.example.drivesyncfix.domain.FormatUtils
import com.example.drivesyncfix.ui.theme.LocalTelemetryColors
import com.example.drivesyncfix.ui.theme.MonoMetricStyle
import com.example.drivesyncfix.ui.theme.MonoPathStyle

@Composable
fun PendingConflictsBanner(
    conflictCount: Int,
    onReviewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (conflictCount <= 0) return
    val telemetry = LocalTelemetryColors.current

    Surface(
        color = telemetry.skippedContainer.copy(alpha = 0.72f),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, telemetry.warningBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onReviewClick)
            .testTag("pending_conflicts_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Two-way sync conflicts detected",
                tint = telemetry.skipped,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (conflictCount == 1) {
                        "1 Two-Way Conflict Needs Review"
                    } else {
                        "$conflictCount Two-Way Conflicts Need Review"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Accept newest-wins default or manually override Device vs. Drive copy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onReviewClick,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("pending_conflicts_review_button")
            ) {
                Text("Review")
            }
        }
    }
}

@Composable
fun ConflictResolutionDialog(
    pendingConflicts: List<SyncConflict>,
    isSignedIn: Boolean,
    onResolveConflict: (conflictId: Long, choice: ConflictResolutionChoice) -> Unit,
    onResolveAllDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val telemetry = LocalTelemetryColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = telemetry.skipped
            )
        },
        title = {
            Text(
                text = if (pendingConflicts.size <= 1) {
                    "Resolve Two-Way Conflict"
                } else {
                    "Resolve ${pendingConflicts.size} Sync Conflicts"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "These files changed on both your device and Google Drive. Accept the newest-wins default or override it manually below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!isSignedIn) {
                    Surface(
                        color = telemetry.failedContainer,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, telemetry.failed.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "Sign in with Google to apply conflict overrides.",
                            style = MaterialTheme.typography.bodySmall,
                            color = telemetry.failed,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }

                if (pendingConflicts.isEmpty()) {
                    Text(
                        text = "All Two-Way Sync conflicts have been resolved.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .testTag("conflict_resolution_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(pendingConflicts, key = { it.id }) { conflict ->
                            ConflictItemCard(
                                conflict = conflict,
                                enabled = isSignedIn,
                                onResolve = { choice -> onResolveConflict(conflict.id, choice) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (pendingConflicts.size > 1) {
                Button(
                    onClick = {
                        onResolveAllDefault()
                        onDismiss()
                    },
                    enabled = isSignedIn,
                    modifier = Modifier.testTag("conflict_resolve_all_default_button")
                ) {
                    Text("Use Newest for All (${pendingConflicts.size})")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("conflict_dialog_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConflictItemCard(
    conflict: SyncConflict,
    enabled: Boolean,
    onResolve: (ConflictResolutionChoice) -> Unit
) {
    val telemetry = LocalTelemetryColors.current
    val defaultChoice = conflict.defaultResolutionChoice()
    val defaultWinnerLabel = when (defaultChoice) {
        ConflictResolutionChoice.KEEP_LOCAL -> "Device copy is newer"
        ConflictResolutionChoice.KEEP_REMOTE -> "Google Drive copy is newer"
        else -> "Newest copy wins"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("conflict_card_${conflict.id}"),
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = conflict.fileName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${conflict.pairName} • ${conflict.relativePath}",
                style = MonoPathStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Side-by-side Device vs Drive metadata comparison
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConflictVersionSideCard(
                    title = "Device",
                    icon = Icons.Rounded.PhoneAndroid,
                    sizeBytes = conflict.localSize,
                    modifiedMs = conflict.localModifiedMs,
                    isNewerDefault = defaultChoice == ConflictResolutionChoice.KEEP_LOCAL,
                    modifier = Modifier.weight(1f)
                )
                ConflictVersionSideCard(
                    title = "Google Drive",
                    icon = Icons.Rounded.CloudQueue,
                    sizeBytes = conflict.remoteSize,
                    modifiedMs = conflict.remoteModifiedMs,
                    isNewerDefault = defaultChoice == ConflictResolutionChoice.KEEP_REMOTE,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                color = telemetry.skippedContainer.copy(alpha = 0.6f),
                shape = CircleShape
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = telemetry.skipped,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Newest-Wins Default: $defaultWinnerLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Button(
                onClick = { onResolve(ConflictResolutionChoice.KEEP_NEWER_DEFAULT) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("conflict_use_default_${conflict.id}")
            ) {
                Text(
                    if (defaultChoice == ConflictResolutionChoice.KEEP_LOCAL) {
                        "Use Newest (Keep Device)"
                    } else {
                        "Use Newest (Keep Drive)"
                    }
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = { onResolve(ConflictResolutionChoice.KEEP_LOCAL) },
                    enabled = enabled,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("conflict_keep_local_${conflict.id}")
                ) {
                    Text("Keep Device", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onResolve(ConflictResolutionChoice.KEEP_REMOTE) },
                    enabled = enabled,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("conflict_keep_remote_${conflict.id}")
                ) {
                    Text("Keep Drive", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onResolve(ConflictResolutionChoice.KEEP_BOTH) },
                    enabled = enabled,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("conflict_keep_both_${conflict.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Keep Both", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ConflictVersionSideCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    sizeBytes: Long,
    modifiedMs: Long,
    isNewerDefault: Boolean,
    modifier: Modifier = Modifier
) {
    val telemetry = LocalTelemetryColors.current
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(
            width = if (isNewerDefault) 1.5.dp else 1.dp,
            color = if (isNewerDefault) telemetry.uploaded else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isNewerDefault) telemetry.uploaded else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = FormatUtils.formatFileSize(sizeBytes),
                style = MonoMetricStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (modifiedMs > 0L) FormatUtils.formatLogTimestamp(modifiedMs) else "Unknown time",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isNewerDefault) {
                Text(
                    text = "Newer",
                    style = MaterialTheme.typography.labelSmall,
                    color = telemetry.uploaded
                )
            }
        }
    }
}
