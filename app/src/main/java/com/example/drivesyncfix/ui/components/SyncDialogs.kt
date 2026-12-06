package com.example.drivesyncfix.ui.components

import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.drivesyncfix.data.ThemeMode
import com.example.drivesyncfix.domain.DriveLinkParser
import com.example.drivesyncfix.ui.theme.MonoPathStyle
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFolderSourceSheet(
    onDismiss: () -> Unit,
    onOpenDeviceBrowser: () -> Unit,
    onSelectPresetFolder: (File) -> Unit,
    onOpenSystemPicker: () -> Unit,
    onEnterManualPath: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Select Folder to Sync",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            Text(
                text = "Choose a quick device folder or browse internal storage",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))

            val presets: List<Triple<String, ImageVector, () -> Unit>> = listOf(
                Triple("Browse Device Folders…", Icons.Rounded.FolderOpen, onOpenDeviceBrowser),
                Triple(
                    "Camera (DCIM)",
                    Icons.Rounded.CameraAlt,
                    { onSelectPresetFolder(File(Environment.getExternalStorageDirectory(), "DCIM")) }
                ),
                Triple(
                    "Downloads",
                    Icons.Rounded.Download,
                    { onSelectPresetFolder(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)) }
                ),
                Triple(
                    "Pictures",
                    Icons.Rounded.PhotoLibrary,
                    { onSelectPresetFolder(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)) }
                ),
                Triple(
                    "Documents",
                    Icons.Rounded.Description,
                    { onSelectPresetFolder(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)) }
                ),
                Triple(
                    "Internal Storage (Root)",
                    Icons.Rounded.SdStorage,
                    { onSelectPresetFolder(Environment.getExternalStorageDirectory()) }
                ),
                Triple("System File Picker…", Icons.Rounded.CreateNewFolder, onOpenSystemPicker),
                Triple("Enter Path Manually…", Icons.Rounded.Edit, onEnterManualPath)
            )

            presets.forEachIndexed { index, (label, icon, action) ->
                ListItem(
                    headlineContent = {
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    },
                    leadingContent = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            action()
                        }
                        .testTag("folder_source_option_$index")
                )
            }
        }
    }
}

@Composable
fun DeviceFolderBrowserDialog(
    initialDirectory: File,
    onDismiss: () -> Unit,
    onSelectFolder: (File) -> Unit
) {
    val rootDir = remember { Environment.getExternalStorageDirectory() }
    var currentDir by remember(initialDirectory) {
        mutableStateOf(
            if (initialDirectory.exists() && initialDirectory.isDirectory) initialDirectory else rootDir
        )
    }

    val subDirs = remember(currentDir) {
        (currentDir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") } ?: emptyArray())
            .sortedBy { it.name.lowercase() }
    }

    val canGoUp = currentDir.path != rootDir.path &&
        currentDir.parentFile != null &&
        currentDir.path.startsWith("/storage")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (currentDir.path == rootDir.path) "Internal Storage" else currentDir.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = currentDir.path,
                    style = MonoPathStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    if (canGoUp) {
                        item(key = "go_up") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { currentDir.parentFile?.let { currentDir = it } }
                                    .padding(vertical = 12.dp, horizontal = 4.dp)
                                    .testTag("browser_go_up"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Parent folder",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = ".. (Go up)",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }

                    if (subDirs.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = "No subfolders in this directory.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    } else {
                        items(subDirs, key = { it.path }) { dir ->
                            val itemCount = remember(dir) { dir.listFiles()?.size ?: 0 }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { currentDir = dir }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = dir.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$itemCount items",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelectFolder(currentDir) },
                modifier = Modifier.testTag("browser_select_folder_button")
            ) {
                Text("Select This Folder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ManualPathDialog(
    onDismiss: () -> Unit,
    onConfirmPath: (File) -> Unit
) {
    val defaultPrefix = remember { Environment.getExternalStorageDirectory().path + "/" }
    var pathInput by remember { mutableStateOf(defaultPrefix) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter Folder Path") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Type or paste the full device path of the folder you want to sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pathInput,
                    onValueChange = {
                        pathInput = it
                        errorText = null
                    },
                    singleLine = true,
                    label = { Text("Local folder path") },
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_path_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = pathInput.trim()
                    val folder = File(trimmed)
                    if (!folder.exists() || !folder.isDirectory) {
                        errorText = "Folder not found: $trimmed"
                    } else {
                        onConfirmPath(folder)
                    }
                },
                modifier = Modifier.testTag("manual_path_next_button")
            ) {
                Text("Next")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DriveDestinationDialog(
    localFolder: File,
    defaultSyncMode: com.example.drivesyncfix.domain.SyncMode = com.example.drivesyncfix.domain.SyncMode.TWO_WAY,
    isSignedIn: Boolean,
    driveBrowserState: com.example.drivesyncfix.ui.DriveBrowserUiState,
    onNavigateIntoFolder: (com.example.drivesyncfix.DriveFolderItem) -> Unit,
    onNavigateUp: () -> Unit,
    onBreadcrumbClick: (Int) -> Unit,
    onRetryLoad: () -> Unit,
    onCreateDriveFolder: (String) -> Unit,
    onSignInClick: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (
        localFolder: File,
        driveFolderId: String,
        driveFolderName: String,
        syncMode: com.example.drivesyncfix.domain.SyncMode
    ) -> Unit
) {
    var useManualUrlFallback by remember { mutableStateOf(false) }
    var rawInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var selectedMode by remember(defaultSyncMode) { mutableStateOf(defaultSyncMode) }
    var showModePicker by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    val extractedId = remember(rawInput) { DriveLinkParser.extractDriveFolderId(rawInput) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Destination for \"${localFolder.name}\"",
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (useManualUrlFallback) {
                            "Paste a Drive folder URL or ID:"
                        } else {
                            "Browse and select a Google Drive folder:"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            useManualUrlFallback = !useManualUrlFallback
                            validationError = null
                        },
                        modifier = Modifier.testTag("drive_toggle_manual_url")
                    ) {
                        Text(
                            text = if (useManualUrlFallback) "Browse Drive" else "Paste URL/ID",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                if (useManualUrlFallback) {
                    OutlinedTextField(
                        value = rawInput,
                        onValueChange = {
                            rawInput = it
                            validationError = null
                        },
                        singleLine = true,
                        label = { Text("Drive folder link or ID") },
                        placeholder = { Text("https://drive.google.com/drive/folders/…") },
                        isError = validationError != null,
                        supportingText = validationError?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_folder_input")
                    )

                    if (extractedId.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Detected Folder ID",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = extractedId,
                                    style = MonoPathStyle,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else if (!isSignedIn) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Sign in with Google to browse your Drive folders interactively.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onSignInClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("drive_picker_sign_in_button")
                            ) {
                                Text("Sign In with Google")
                            }
                        }
                    }
                } else {
                    // Selected Drive destination summary banner
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_selected_folder_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Destination Folder",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = driveBrowserState.breadcrumbPath,
                                    style = MonoPathStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { showCreateFolderDialog = true },
                                enabled = !driveBrowserState.isCreatingFolder,
                                modifier = Modifier.testTag("drive_new_folder_button")
                            ) {
                                Text("+ New", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    // Clickable breadcrumb bar
                    if (driveBrowserState.breadcrumbs.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            driveBrowserState.breadcrumbs.forEachIndexed { index, crumb ->
                                if (index > 0) {
                                    Text(
                                        text = "›",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = crumb.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (index == driveBrowserState.breadcrumbs.lastIndex) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clickable { onBreadcrumbClick(index) }
                                        .padding(vertical = 4.dp, horizontal = 2.dp)
                                )
                            }
                        }
                    }

                    // Interactive subfolder list
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        when {
                            driveBrowserState.isLoading || driveBrowserState.isCreatingFolder -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (driveBrowserState.isCreatingFolder) {
                                            "Creating folder…"
                                        } else {
                                            "Loading Drive folders…"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            driveBrowserState.errorMessage != null -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = driveBrowserState.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    TextButton(
                                        onClick = onRetryLoad,
                                        modifier = Modifier.testTag("drive_browser_retry_button")
                                    ) {
                                        Text("Retry")
                                    }
                                }
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp, max = 210.dp)
                                        .testTag("drive_folder_browser_list")
                                ) {
                                    if (driveBrowserState.canGoUp) {
                                        item(key = "drive_go_up") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(onClick = onNavigateUp)
                                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                                    .testTag("drive_browser_go_up"),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                    contentDescription = "Parent Drive folder",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = ".. (Go up)",
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }

                                    if (driveBrowserState.subfolders.isEmpty()) {
                                        item(key = "drive_empty") {
                                            Text(
                                                text = "No subfolders inside \"${driveBrowserState.currentFolder.name}\". Tap the confirm button below to select this folder, or tap + New.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                    } else {
                                        items(driveBrowserState.subfolders, key = { it.id }) { folder ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onNavigateIntoFolder(folder) }
                                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                                    .testTag("drive_folder_row_${folder.id}"),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Folder,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = folder.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sync Mode picker row
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showModePicker = true }
                        .testTag("drive_destination_mode_picker")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = syncModeIcon(selectedMode),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sync Type: ${selectedMode.title}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = selectedMode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (useManualUrlFallback) {
                Button(
                    onClick = {
                        if (!DriveLinkParser.isValidDriveFolderId(extractedId)) {
                            validationError = "Please enter a valid Drive folder link or ID"
                        } else {
                            onConfirm(localFolder, extractedId, extractedId, selectedMode)
                        }
                    },
                    modifier = Modifier.testTag("drive_destination_add_button")
                ) {
                    Text("Add Pair")
                }
            } else {
                Button(
                    onClick = {
                        val selected = driveBrowserState.currentFolder
                        onConfirm(localFolder, selected.id, selected.name, selectedMode)
                    },
                    enabled = isSignedIn && !driveBrowserState.isLoading && !driveBrowserState.isCreatingFolder,
                    modifier = Modifier.testTag("drive_destination_add_button")
                ) {
                    Text(
                        text = "Select \"${driveBrowserState.currentFolder.name}\"",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (showModePicker) {
        SyncModePickerDialog(
            title = "Select Sync Type",
            currentMode = selectedMode,
            onDismiss = { showModePicker = false },
            onSelectMode = { selectedMode = it }
        )
    }

    if (showCreateFolderDialog) {
        CreateDriveFolderDialog(
            parentName = driveBrowserState.currentFolder.name,
            onDismiss = { showCreateFolderDialog = false },
            onCreate = { folderName ->
                showCreateFolderDialog = false
                onCreateDriveFolder(folderName)
            }
        )
    }
}

@Composable
private fun CreateDriveFolderDialog(
    parentName: String,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var folderName by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Drive Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Create a subfolder inside \"$parentName\":",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = folderName,
                    onValueChange = {
                        folderName = it
                        nameError = null
                    },
                    singleLine = true,
                    label = { Text("Folder name") },
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_drive_folder_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = folderName.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "Folder name cannot be blank"
                    } else {
                        onCreate(trimmed)
                    }
                },
                modifier = Modifier.testTag("create_drive_folder_confirm")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.testTag("confirm_dialog_accept")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("confirm_dialog_cancel")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ThemePickerDialog(
    currentMode: ThemeMode,
    onDismiss: () -> Unit,
    onSelectMode: (ThemeMode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("App Theme") },
        text = {
            Column {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectMode(mode)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp)
                            .testTag("theme_option_${mode.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = mode == currentMode,
                            onClick = {
                                onSelectMode(mode)
                                onDismiss()
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = mode.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun IntervalPickerDialog(
    currentHours: Int,
    onDismiss: () -> Unit,
    onSelectHours: (Int) -> Unit
) {
    val options = listOf(
        1 to "Every 1 hour",
        3 to "Every 3 hours",
        6 to "Every 6 hours",
        12 to "Every 12 hours",
        24 to "Every 24 hours (Daily)"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sync Frequency") },
        text = {
            Column {
                options.forEach { (hours, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectHours(hours)
                                onDismiss()
                            }
                            .padding(vertical = 8.dp)
                            .testTag("interval_option_${hours}h"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = hours == currentHours,
                            onClick = {
                                onSelectHours(hours)
                                onDismiss()
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun OAuthSetupDialog(
    packageName: String,
    sha1Fingerprint: String?,
    onCopyText: (label: String, value: String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google OAuth Setup Required") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Google Sign-In returned error 10 (DEVELOPER_ERROR). Google Cloud requires an Android OAuth 2.0 Client ID matching this APK's package name and SHA-1 fingerprint:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Package Name",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = packageName,
                            style = MonoPathStyle
                        )
                        if (!sha1Fingerprint.isNullOrBlank()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "APK SHA-1 Fingerprint",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = sha1Fingerprint,
                                style = MonoPathStyle
                            )
                        }
                    }
                }

                Text(
                    text = "1. Open Google Cloud Console → APIs & Services → Enable Google Drive API.\n" +
                        "2. Configure OAuth Consent Screen and add your email under Test Users.\n" +
                        "3. Create Credentials → OAuth Client ID (Android) with the package name and SHA-1 above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (!sha1Fingerprint.isNullOrBlank()) {
                Button(
                    onClick = { onCopyText("SHA-1 fingerprint", sha1Fingerprint) },
                    modifier = Modifier.testTag("oauth_dialog_copy_sha1")
                ) {
                    Text("Copy SHA-1")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("oauth_dialog_close")
            ) {
                Text("Close")
            }
        }
    )
}
