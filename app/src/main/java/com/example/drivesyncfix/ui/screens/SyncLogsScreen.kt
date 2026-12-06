package com.example.drivesyncfix.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.drivesyncfix.R
import com.example.drivesyncfix.SyncLog
import com.example.drivesyncfix.domain.FormatUtils
import com.example.drivesyncfix.ui.SyncLogFilter
import com.example.drivesyncfix.ui.components.ConfirmActionDialog
import com.example.drivesyncfix.ui.components.SyncLogDetailDialog
import com.example.drivesyncfix.ui.theme.LocalTelemetryColors
import com.example.drivesyncfix.ui.theme.MonoMetricStyle

@Composable
fun SyncLogsScreen(
    logs: List<SyncLog>,
    selectedFilter: SyncLogFilter,
    searchQuery: String,
    failedFileCount: Int,
    isSyncing: Boolean,
    onFilterChange: (SyncLogFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRetryFailedClick: () -> Unit,
    onClearLogsConfirmed: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    var selectedLog by remember { mutableStateOf<SyncLog?>(null) }
    val telemetry = LocalTelemetryColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Live Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            singleLine = true,
            placeholder = { Text(stringResource(R.string.search_history_placeholder)) },
            leadingIcon = {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.testTag("sync_logs_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Clear search"
                        )
                    }
                }
            },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(top = 12.dp)
                .testTag("sync_logs_search_input")
        )

        // Filter Chips (All, Uploaded, Downloaded, Moved, Up to date, Failed)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SyncLogFilter.entries.forEach { filter ->
                FilterChip(
                    selected = filter == selectedFilter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("sync_logs_filter_${filter.name.lowercase()}")
                )
            }
        }

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = if (searchQuery.isNotBlank() || selectedFilter != SyncLogFilter.ALL) {
                            "No Matching Sync Logs"
                        } else {
                            "No Sync Logs Yet"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (searchQuery.isNotBlank() || selectedFilter != SyncLogFilter.ALL) {
                            "Try clearing the search query or selecting a different status filter."
                        } else {
                            "Run a sync to inspect recent uploads, downloads, moved files, timestamps, and errors here."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .testTag("sync_logs_list"),
                contentPadding = PaddingValues(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(logs, key = { it.id }) { log ->
                    SyncLogRowCard(
                        log = log,
                        onClick = { selectedLog = log }
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedVisibility(visible = failedFileCount > 0 && !isSyncing) {
                OutlinedButton(
                    onClick = onRetryFailedClick,
                    border = BorderStroke(1.dp, telemetry.failed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = telemetry.failed),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retry_failed_logs_button")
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

            TextButton(
                onClick = { showClearConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("clear_sync_logs_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Clear Sync Logs")
            }
        }
    }

    selectedLog?.let { log ->
        SyncLogDetailDialog(
            log = log,
            onDismiss = { selectedLog = null }
        )
    }

    if (showClearConfirm) {
        ConfirmActionDialog(
            title = "Clear Sync Logs?",
            message = "This removes all recorded upload, download, move, and error logs from this device. Your synced files and folder pairs are not affected.",
            confirmLabel = "Clear All",
            isDestructive = true,
            onDismiss = { showClearConfirm = false },
            onConfirm = onClearLogsConfirmed
        )
    }
}

private data class LogVisualStyle(
    val icon: ImageVector,
    val statusBadgeIcon: ImageVector,
    val tint: Color,
    val container: Color,
    val summary: String,
    val statusDescription: String
)

@Composable
private fun SyncLogRowCard(
    log: SyncLog,
    onClick: () -> Unit
) {
    val telemetry = LocalTelemetryColors.current
    val sizeLabel = FormatUtils.formatFileSize(log.fileSize)
    val style = when (log.action) {
        "uploaded" -> LogVisualStyle(
            icon = Icons.Rounded.CloudUpload,
            statusBadgeIcon = Icons.Rounded.CheckCircle,
            tint = telemetry.uploaded,
            container = telemetry.uploadedContainer,
            summary = "Uploaded • $sizeLabel",
            statusDescription = "Success: uploaded"
        )
        "downloaded" -> LogVisualStyle(
            icon = Icons.Rounded.CloudDownload,
            statusBadgeIcon = Icons.Rounded.CheckCircle,
            tint = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.primaryContainer,
            summary = "Downloaded • $sizeLabel",
            statusDescription = "Success: downloaded"
        )
        "moved_to_drive" -> LogVisualStyle(
            icon = Icons.Rounded.DriveFileMove,
            statusBadgeIcon = Icons.Rounded.CheckCircle,
            tint = telemetry.skipped,
            container = telemetry.skippedContainer,
            summary = "Moved to Drive • $sizeLabel",
            statusDescription = "Success: moved to Drive"
        )
        "moved_to_local" -> LogVisualStyle(
            icon = Icons.Rounded.MoveToInbox,
            statusBadgeIcon = Icons.Rounded.CheckCircle,
            tint = telemetry.skipped,
            container = telemetry.skippedContainer,
            summary = "Moved to Device • $sizeLabel",
            statusDescription = "Success: moved to device"
        )
        "skipped" -> LogVisualStyle(
            icon = Icons.Rounded.CheckCircle,
            statusBadgeIcon = Icons.Rounded.CheckCircle,
            tint = telemetry.uploaded,
            container = telemetry.uploadedContainer,
            summary = "Up to date • $sizeLabel",
            statusDescription = "Up to date"
        )
        "failed" -> LogVisualStyle(
            icon = Icons.Rounded.ErrorOutline,
            statusBadgeIcon = Icons.Rounded.ErrorOutline,
            tint = telemetry.failed,
            container = telemetry.failedContainer,
            summary = log.errorMessage ?: "Transfer failed",
            statusDescription = "Error: failed"
        )
        else -> LogVisualStyle(
            icon = Icons.Rounded.ReceiptLong,
            statusBadgeIcon = Icons.Rounded.CheckCircle,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            container = MaterialTheme.colorScheme.surfaceVariant,
            summary = "${log.action} • $sizeLabel",
            statusDescription = log.action
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("sync_log_item_${log.id}"),
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (log.action == "failed") telemetry.failed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = style.container,
                shape = CircleShape,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = style.statusDescription,
                        tint = style.tint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = style.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (log.action == "failed") style.tint else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (log.syncPairName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = log.syncPairName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = FormatUtils.formatLogTimestamp(log.timestamp),
                    style = MonoMetricStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = style.statusBadgeIcon,
                    contentDescription = style.statusDescription,
                    tint = if (log.action == "failed") telemetry.failed else telemetry.uploaded,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
