package com.example.drivesyncfix.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.drivesyncfix.R
import com.example.drivesyncfix.SyncPair
import com.example.drivesyncfix.domain.SyncMode
import com.example.drivesyncfix.ui.components.ConfirmActionDialog
import com.example.drivesyncfix.ui.components.SyncModePickerDialog
import com.example.drivesyncfix.ui.components.syncModeIcon
import com.example.drivesyncfix.ui.theme.LocalTelemetryColors
import com.example.drivesyncfix.ui.theme.MonoPathStyle

@Composable
fun FoldersScreen(
    pairs: List<SyncPair>,
    isSignedIn: Boolean,
    isSyncing: Boolean,
    onAddFolderClick: () -> Unit,
    onPairClick: (SyncPair) -> Unit,
    onQuickSyncPair: (SyncPair) -> Unit,
    onChangeSyncMode: (SyncPair, SyncMode) -> Unit,
    onRemovePairConfirmed: (SyncPair) -> Unit,
    modifier: Modifier = Modifier
) {
    var pairPendingDelete by remember { mutableStateOf<SyncPair?>(null) }
    var pairEditingMode by remember { mutableStateOf<SyncPair?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(top = 16.dp, bottom = 10.dp)
        ) {
            Text(
                text = "Synced Folder Pairs",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Tap a folder to inspect files, tap its sync badge to change sync mode, or quick-sync.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (pairs.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CreateNewFolder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Text(
                        text = "No Sync Folders Configured",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Link a local device folder to a Google Drive folder and choose Two-Way, Upload, Download, or Move sync.",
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
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(pairs, key = { it.id }) { pair ->
                    SyncPairCard(
                        pair = pair,
                        canQuickSync = isSignedIn && !isSyncing,
                        onClick = { onPairClick(pair) },
                        onModeBadgeClick = { pairEditingMode = pair },
                        onQuickSync = { onQuickSyncPair(pair) },
                        onDeleteClick = { pairPendingDelete = pair }
                    )
                }
            }
        }

        Button(
            onClick = onAddFolderClick,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(vertical = 14.dp)
                .height(52.dp)
                .testTag("add_sync_folder_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.add_sync_folder),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }

    pairEditingMode?.let { pair ->
        val folderName = pair.localPath.substringAfterLast("/").ifEmpty { "Internal Storage" }
        SyncModePickerDialog(
            title = "Sync Type for \"$folderName\"",
            currentMode = pair.resolvedSyncMode(),
            onDismiss = { pairEditingMode = null },
            onSelectMode = { selectedMode ->
                onChangeSyncMode(pair, selectedMode)
            }
        )
    }

    pairPendingDelete?.let { pair ->
        val folderName = pair.localPath.substringAfterLast("/").ifEmpty { "Internal Storage" }
        ConfirmActionDialog(
            title = "Remove Folder Pair?",
            message = "Stop syncing \"$folderName\" with Google Drive? No files on your device or in Google Drive will be deleted.",
            confirmLabel = "Remove",
            isDestructive = true,
            onDismiss = { pairPendingDelete = null },
            onConfirm = { onRemovePairConfirmed(pair) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncPairCard(
    pair: SyncPair,
    canQuickSync: Boolean,
    onClick: () -> Unit,
    onModeBadgeClick: () -> Unit,
    onQuickSync: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val telemetry = LocalTelemetryColors.current
    val mode = pair.resolvedSyncMode()
    val folderName = pair.localPath.substringAfterLast("/").ifEmpty { "Internal Storage" }
    val driveLabel = if (pair.driveFolderName.length > 22) {
        "${pair.driveFolderName.take(22)}…"
    } else {
        pair.driveFolderName
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("sync_pair_card_${pair.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folderName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = pair.localPath,
                    style = MonoPathStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(7.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Tappable Sync Mode Badge
                    Surface(
                        color = if (mode.isDestructiveMove) {
                            telemetry.skippedContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = CircleShape,
                        border = if (mode.isDestructiveMove) {
                            BorderStroke(1.dp, telemetry.warningBorder)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .clickable(onClick = onModeBadgeClick)
                            .testTag("pair_sync_mode_badge_${pair.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = syncModeIcon(mode),
                                contentDescription = "Change sync mode for $folderName",
                                tint = if (mode.isDestructiveMove) {
                                    telemetry.skipped
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = mode.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (mode.isDestructiveMove) {
                                    telemetry.skipped
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }
                    }

                    // Drive destination pill
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudQueue,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = driveLabel,
                                style = MonoPathStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            FilledTonalIconButton(
                onClick = onQuickSync,
                enabled = canQuickSync,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("quick_sync_pair_${pair.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = "Quick sync $folderName",
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("remove_pair_${pair.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove $folderName",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
