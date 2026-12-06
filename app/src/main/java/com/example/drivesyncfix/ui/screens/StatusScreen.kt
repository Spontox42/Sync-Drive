package com.example.drivesyncfix.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.drivesyncfix.R
import com.example.drivesyncfix.data.SyncSettings
import com.example.drivesyncfix.domain.ActiveTransferSlot
import com.example.drivesyncfix.domain.DriveQuotaState
import com.example.drivesyncfix.domain.FormatUtils
import com.example.drivesyncfix.domain.StorageUsageMetrics
import com.example.drivesyncfix.ui.SyncPhase
import com.example.drivesyncfix.ui.SyncWorkUiState
import com.example.drivesyncfix.ui.components.ConfirmActionDialog
import com.example.drivesyncfix.ui.components.IntervalPickerDialog
import com.example.drivesyncfix.ui.components.PendingConflictsBanner
import com.example.drivesyncfix.ui.components.StorageUsageDonutCard
import com.example.drivesyncfix.ui.theme.LocalTelemetryColors
import com.example.drivesyncfix.ui.theme.MonoMetricStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusScreen(
    signedInEmail: String?,
    needsStoragePermission: Boolean,
    deviceStorage: StorageUsageMetrics,
    driveQuotaState: DriveQuotaState,
    syncState: SyncWorkUiState,
    failedFileCount: Int,
    pendingConflictsCount: Int,
    settings: SyncSettings,
    onSignInClick: () -> Unit,
    onSignOutConfirm: () -> Unit,
    onGrantStorageClick: () -> Unit,
    onRefreshStorageClick: () -> Unit,
    onReviewConflictsClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onCancelSyncClick: () -> Unit,
    onRetryFailedClick: () -> Unit,
    onPeriodicToggle: (Boolean) -> Unit,
    onPeriodicIntervalChange: (Int) -> Unit,
    onPeriodicWifiOnlyChange: (Boolean) -> Unit,
    onPeriodicChargingChange: (Boolean) -> Unit,
    onPeriodicBatterySafeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showIntervalDialog by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    val isSignedIn = signedInEmail != null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Google Account Card
        item(key = "account_card") {
            TelemetryCard(modifier = Modifier.widthIn(max = 640.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_syncdrive_logo),
                        contentDescription = "Google account status",
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Google Account",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = signedInEmail ?: stringResource(R.string.not_signed_in),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!isSignedIn) {
                        FilledTonalButton(
                            onClick = onSignInClick,
                            modifier = Modifier.testTag("sign_in_button")
                        ) {
                            Text(stringResource(R.string.sign_in))
                        }
                    } else {
                        IconButton(
                            onClick = { showSignOutConfirm = true },
                            modifier = Modifier.testTag("status_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. Conditional Storage Permission Card
        item(key = "storage_card") {
            AnimatedVisibility(visible = needsStoragePermission) {
                val telemetry = LocalTelemetryColors.current
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = telemetry.skippedContainer.copy(alpha = 0.6f)
                    ),
                    border = BorderStroke(1.dp, telemetry.warningBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOff,
                                contentDescription = null,
                                tint = telemetry.skipped
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.storage_permission_header),
                                style = MaterialTheme.typography.titleSmall,
                                color = telemetry.skipped
                            )
                        }
                        Text(
                            text = stringResource(R.string.storage_permission_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = onGrantStorageClick,
                            modifier = Modifier.testTag("grant_storage_button")
                        ) {
                            Text(stringResource(R.string.grant_storage_permission))
                        }
                    }
                }
            }
        }

        // 2.5 Pending Two-Way Conflict Alert Banner
        if (pendingConflictsCount > 0) {
            item(key = "pending_conflicts_banner") {
                PendingConflictsBanner(
                    conflictCount = pendingConflictsCount,
                    onReviewClick = onReviewConflictsClick,
                    modifier = Modifier.widthIn(max = 640.dp)
                )
            }
        }

        // 3. Device vs Google Drive Storage Usage Donut Chart Card
        item(key = "storage_donut_card") {
            StorageUsageDonutCard(
                deviceStorage = deviceStorage,
                driveQuota = driveQuotaState,
                onRefreshClick = onRefreshStorageClick,
                onSignInClick = onSignInClick,
                modifier = Modifier.widthIn(max = 640.dp)
            )
        }

        // 4. Live Sync Telemetry Card
        item(key = "telemetry_card") {
            SyncTelemetryCard(
                syncState = syncState,
                failedFileCount = failedFileCount,
                configuredWorkers = settings.parallelUploads,
                onRetryFailedClick = onRetryFailedClick,
                modifier = Modifier.widthIn(max = 640.dp)
            )
        }

        // 5. Primary Sync Now / Cancel Action Button
        item(key = "primary_sync_button") {
            val isSyncing = syncState.isSyncing
            Button(
                onClick = if (isSyncing) onCancelSyncClick else onSyncNowClick,
                enabled = isSignedIn || isSyncing,
                shape = CircleShape,
                colors = if (isSyncing) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .height(54.dp)
                    .testTag("sync_now_button")
            ) {
                Icon(
                    imageVector = if (isSyncing) Icons.Rounded.Cancel else Icons.Rounded.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSyncing) stringResource(R.string.cancel_sync) else stringResource(R.string.sync_now),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        // 5. Periodic Background Sync Scheduler Card
        item(key = "scheduler_card") {
            TelemetryCard(modifier = Modifier.widthIn(max = 640.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Periodic Background Sync",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val statusDesc = if (settings.periodicEnabled) {
                            val interval = FormatUtils.formatIntervalLabel(settings.periodicIntervalHours)
                            val net = if (settings.periodicWifiOnly) "Wi-Fi only" else "Any network"
                            val extras = buildList {
                                if (settings.periodicRequiresCharging) add("Charging")
                                if (settings.periodicRequiresBatteryNotLow) add("Battery safe")
                            }
                            val suffix = if (extras.isEmpty()) "" else " • ${extras.joinToString(", ")}"
                            "Active • $interval ($net)$suffix"
                        } else {
                            "Off • Toggle switch to schedule automatic backups"
                        }
                        Text(
                            text = statusDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (settings.periodicEnabled) {
                                LocalTelemetryColors.current.uploaded
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Switch(
                        checked = settings.periodicEnabled,
                        onCheckedChange = onPeriodicToggle,
                        enabled = isSignedIn,
                        modifier = Modifier.testTag("periodic_sync_switch")
                    )
                }

                AnimatedVisibility(visible = settings.periodicEnabled) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = true,
                                onClick = { showIntervalDialog = true },
                                label = { Text(FormatUtils.formatIntervalLabel(settings.periodicIntervalHours)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("schedule_interval_chip")
                            )
                            FilterChip(
                                selected = settings.periodicWifiOnly,
                                onClick = { onPeriodicWifiOnlyChange(!settings.periodicWifiOnly) },
                                label = { Text(if (settings.periodicWifiOnly) "Wi-Fi Only" else "Any Network") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Wifi,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("schedule_wifi_chip")
                            )
                            FilterChip(
                                selected = settings.periodicRequiresCharging,
                                onClick = { onPeriodicChargingChange(!settings.periodicRequiresCharging) },
                                label = { Text("Charging Only") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.BatteryChargingFull,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("schedule_charging_chip")
                            )
                            FilterChip(
                                selected = settings.periodicRequiresBatteryNotLow,
                                onClick = { onPeriodicBatterySafeChange(!settings.periodicRequiresBatteryNotLow) },
                                label = { Text("Battery Not Low") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.BatteryStd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("schedule_battery_chip")
                            )
                        }
                    }
                }
            }
        }
    }

    if (showIntervalDialog) {
        IntervalPickerDialog(
            currentHours = settings.periodicIntervalHours,
            onDismiss = { showIntervalDialog = false },
            onSelectHours = onPeriodicIntervalChange
        )
    }

    if (showSignOutConfirm) {
        ConfirmActionDialog(
            title = "Sign Out of Google Drive?",
            message = "Active scheduled syncs will be paused until you sign back in. Your configured folder pairs and history stay on this device.",
            confirmLabel = "Sign Out",
            isDestructive = true,
            onDismiss = { showSignOutConfirm = false },
            onConfirm = onSignOutConfirm
        )
    }
}

@Composable
private fun SyncTelemetryCard(
    syncState: SyncWorkUiState,
    failedFileCount: Int,
    configuredWorkers: Int,
    onRetryFailedClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = LocalTelemetryColors.current
    val animatedProgress by animateFloatAsState(
        targetValue = syncState.progressFraction,
        animationSpec = spring(),
        label = "sync_progress"
    )

    TelemetryCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusIcon: ImageVector = when (syncState.phase) {
                SyncPhase.SUCCEEDED -> Icons.Rounded.CheckCircle
                SyncPhase.FAILED -> Icons.Rounded.ErrorOutline
                SyncPhase.CANCELLED -> Icons.Rounded.Cancel
                else -> Icons.Rounded.CloudUpload
            }
            val iconTint = when (syncState.phase) {
                SyncPhase.SUCCEEDED -> telemetry.uploaded
                SyncPhase.FAILED -> telemetry.failed
                SyncPhase.CANCELLED -> telemetry.skipped
                else -> MaterialTheme.colorScheme.primary
            }

            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = syncState.statusLabel,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )

            if (syncState.isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.5.dp
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = CircleShape
                ) {
                    Text(
                        text = "$configuredWorkers workers",
                        style = MonoMetricStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (syncState.isSyncing && syncState.total > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp),
                strokeCap = StrokeCap.Round
            )
        }

        if (syncState.progressSubtitle.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = syncState.progressSubtitle,
                style = MonoMetricStyle,
                color = if (syncState.phase == SyncPhase.FAILED) {
                    telemetry.failed
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }

        if (syncState.currentFile.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = syncState.currentFile,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Dynamic Active Parallel Upload Slots (1..6)
        AnimatedVisibility(visible = syncState.activeSlots.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Active Uploads (${syncState.activeSlots.size} simultaneous)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                syncState.activeSlots.forEach { slot ->
                    ActiveTransferSlotRow(slot = slot)
                }
            }
        }

        val showSummary = syncState.phase == SyncPhase.SYNCING ||
            syncState.phase == SyncPhase.SUCCEEDED ||
            (syncState.phase == SyncPhase.FAILED &&
                (syncState.transferredCount > 0 || syncState.skipped > 0 || syncState.failed > 0))

        AnimatedVisibility(visible = showSummary) {
            val transferLabel = when {
                syncState.downloaded > 0 || syncState.moved > 0 -> "${syncState.transferredCount} synced"
                else -> "${syncState.uploaded} uploaded"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryPill(
                    icon = Icons.Rounded.Sync,
                    label = transferLabel,
                    tint = telemetry.uploaded,
                    container = telemetry.uploadedContainer,
                    modifier = Modifier.weight(1f)
                )
                SummaryPill(
                    icon = Icons.Rounded.SkipNext,
                    label = "${syncState.skipped} current",
                    tint = telemetry.skipped,
                    container = telemetry.skippedContainer,
                    modifier = Modifier.weight(1f)
                )
                SummaryPill(
                    icon = Icons.Rounded.ErrorOutline,
                    label = "${syncState.failed} failed",
                    tint = telemetry.failed,
                    container = telemetry.failedContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        AnimatedVisibility(visible = failedFileCount > 0 && !syncState.isSyncing) {
            OutlinedButton(
                onClick = onRetryFailedClick,
                border = BorderStroke(1.dp, telemetry.failed),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = telemetry.failed),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .testTag("retry_failed_status_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry Failed Files ($failedFileCount)")
            }
        }
    }
}

@Composable
private fun ActiveTransferSlotRow(slot: ActiveTransferSlot) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = slot.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${FormatUtils.formatFileSize(slot.bytesUploaded)} / ${FormatUtils.formatFileSize(slot.totalBytes)} (${slot.progressPercent}%)",
                    style = MonoMetricStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { slot.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                strokeCap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun SummaryPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = container,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MonoMetricStyle,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TelemetryCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            content()
        }
    }
}
