package com.example.drivesyncfix.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.drivesyncfix.SyncLog
import com.example.drivesyncfix.domain.FormatUtils
import com.example.drivesyncfix.domain.SyncMode
import com.example.drivesyncfix.ui.theme.LocalTelemetryColors
import com.example.drivesyncfix.ui.theme.MonoMetricStyle
import com.example.drivesyncfix.ui.theme.MonoPathStyle

fun syncModeIcon(mode: SyncMode): ImageVector = when (mode) {
    SyncMode.TWO_WAY -> Icons.Rounded.Sync
    SyncMode.UPLOAD_ONLY -> Icons.Rounded.CloudUpload
    SyncMode.DOWNLOAD_ONLY -> Icons.Rounded.CloudDownload
    SyncMode.MOVE_TO_DRIVE -> Icons.Rounded.DriveFileMove
    SyncMode.MOVE_TO_LOCAL -> Icons.Rounded.MoveToInbox
}

@Composable
fun SyncModePickerDialog(
    title: String,
    currentMode: SyncMode,
    onDismiss: () -> Unit,
    onSelectMode: (SyncMode) -> Unit
) {
    val telemetry = LocalTelemetryColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SyncMode.entries.forEach { mode ->
                    val isSelected = mode == currentMode
                    val borderColor = when {
                        isSelected && mode.isDestructiveMove -> telemetry.warningBorder
                        isSelected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectMode(mode)
                                onDismiss()
                            }
                            .testTag("sync_mode_option_${mode.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    onSelectMode(mode)
                                    onDismiss()
                                }
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = syncModeIcon(mode),
                                        contentDescription = null,
                                        tint = if (mode.isDestructiveMove) telemetry.skipped else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = mode.title,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (mode.isDestructiveMove) {
                                    Text(
                                        text = "Removes source files after verified transfer",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = telemetry.skipped
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("sync_mode_dialog_cancel")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun BatteryOptimizationInfoDialog(
    isIgnoringOptimizations: Boolean,
    onOpenBatterySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val telemetry = LocalTelemetryColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.BatteryChargingFull,
                contentDescription = null,
                tint = if (isIgnoringOptimizations) telemetry.uploaded else telemetry.skipped
            )
        },
        title = { Text("Disable Battery Optimization") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isIgnoringOptimizations) telemetry.uploadedContainer else telemetry.skippedContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isIgnoringOptimizations) telemetry.uploaded.copy(alpha = 0.4f) else telemetry.warningBorder
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isIgnoringOptimizations) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (isIgnoringOptimizations) telemetry.uploaded else telemetry.skipped,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isIgnoringOptimizations) {
                                "Unrestricted — SyncDrive is exempt from Doze throttling."
                            } else {
                                "Optimized — Android may defer scheduled WorkManager syncs while sleeping."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Text(
                    text = "Android's Doze mode and OEM battery savers can pause periodic background sync jobs managed by WorkManager when the screen is off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "How to enable unrestricted background sync",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "1. Tap \"Open Battery Settings\" below.\n" +
                                "2. Allow SyncDrive to run in the background without battery restrictions.\n" +
                                "3. If your device opens App Info instead, go to Battery → Unrestricted (or Don't optimize).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onOpenBatterySettings()
                    onDismiss()
                },
                modifier = Modifier.testTag("battery_dialog_open_settings")
            ) {
                Text("Open Battery Settings")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("battery_dialog_close")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
fun SyncLogDetailDialog(
    log: SyncLog,
    onDismiss: () -> Unit
) {
    val telemetry = LocalTelemetryColors.current
    val (actionLabel, isError) = when (log.action) {
        "uploaded" -> "Uploaded to Drive" to false
        "downloaded" -> "Downloaded to Device" to false
        "moved_to_drive" -> "Moved to Drive (Local Deleted)" to false
        "moved_to_local" -> "Moved to Device (Drive Trashed)" to false
        "skipped" -> "Already Up to Date" to false
        "conflict" -> "Two-Way Conflict (Pending Review)" to false
        "failed" -> "Transfer Failed" to true
        else -> log.action.replaceFirstChar { it.uppercase() } to false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = log.fileName,
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow("Status", actionLabel)
                DetailRow("Timestamp", FormatUtils.formatFullTimestamp(log.timestamp))
                DetailRow("File Size", FormatUtils.formatFileSize(log.fileSize))
                if (log.syncPairName.isNotBlank()) {
                    DetailRow("Sync Folder", log.syncPairName)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "File Path",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = log.filePath,
                        style = MonoPathStyle,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (isError && !log.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = telemetry.failedContainer,
                        border = BorderStroke(1.dp, telemetry.failed.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = telemetry.failed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = log.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = telemetry.failed
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("log_detail_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MonoMetricStyle,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
