package com.example.drivesyncfix.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SyncProblem
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.drivesyncfix.FileScanner
import com.example.drivesyncfix.R
import com.example.drivesyncfix.data.SyncSettings
import com.example.drivesyncfix.data.ThemeMode
import com.example.drivesyncfix.domain.SyncMode
import com.example.drivesyncfix.ui.components.BatteryOptimizationInfoDialog
import com.example.drivesyncfix.ui.components.ConfirmActionDialog
import com.example.drivesyncfix.ui.components.SyncModePickerDialog
import com.example.drivesyncfix.ui.components.syncModeIcon
import com.example.drivesyncfix.ui.theme.LocalTelemetryColors
import com.example.drivesyncfix.ui.theme.MonoMetricStyle
import com.example.drivesyncfix.ui.theme.MonoPathStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: SyncSettings,
    signedInEmail: String?,
    isSyncing: Boolean,
    isBatteryUnrestricted: Boolean,
    packageName: String,
    sha1Fingerprint: String?,
    onBackClick: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDefaultSyncModeChange: (SyncMode) -> Unit,
    onPauseOnConflictChange: (Boolean) -> Unit,
    onParallelUploadsChange: (Int) -> Unit,
    onAddExcludedDir: (String) -> Unit,
    onRemoveExcludedDir: (String) -> Unit,
    onAddExcludedExtension: (String) -> Unit,
    onRemoveExcludedExtension: (String) -> Unit,
    onResetCustomExclusions: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onForceFullResyncConfirmed: () -> Unit,
    onSignOutConfirmed: () -> Unit,
    onCopyFingerprint: (String) -> Unit
) {
    var newDirInput by remember { mutableStateOf("") }
    var newExtInput by remember { mutableStateOf("") }
    var showBuiltInDefaults by remember { mutableStateOf(false) }
    var showDefaultModePicker by remember { mutableStateOf(false) }
    var showBatteryInfoDialog by remember { mutableStateOf(false) }
    var showForceResyncConfirm by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Appearance Card
            item(key = "appearance_card") {
                TelemetryCard(modifier = Modifier.widthIn(max = 640.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size
                                ),
                                modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = when (mode) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 1.5 Default Sync Type Card
            item(key = "default_sync_mode_card") {
                TelemetryCard(modifier = Modifier.widthIn(max = 640.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Default Sync Type", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Pre-selected strategy for new folder pairs (customizable per pair)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDefaultModePicker = true }
                            .testTag("settings_default_sync_mode_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = syncModeIcon(settings.defaultSyncMode),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.defaultSyncMode.title,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = settings.defaultSyncMode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Change default sync type",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notify & Review Two-Way Conflicts",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Alert when both copies change so you can accept Newest-Wins or manually override.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = settings.pauseOnTwoWayConflict,
                            onCheckedChange = onPauseOnConflictChange,
                            modifier = Modifier.testTag("settings_pause_on_conflict_switch")
                        )
                    }
                }
            }

            // 1.75 Background Sync & Battery Optimization Card
            item(key = "battery_optimization_card") {
                val telemetry = LocalTelemetryColors.current
                TelemetryCard(modifier = Modifier.widthIn(max = 640.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = if (isBatteryUnrestricted) telemetry.uploaded else telemetry.skipped
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Background Sync & Battery", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Keep WorkManager periodic syncs running reliably in Doze mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        color = if (isBatteryUnrestricted) telemetry.uploadedContainer else telemetry.skippedContainer,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(
                            1.dp,
                            if (isBatteryUnrestricted) telemetry.uploaded.copy(alpha = 0.4f) else telemetry.warningBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isBatteryUnrestricted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (isBatteryUnrestricted) telemetry.uploaded else telemetry.skipped,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isBatteryUnrestricted) {
                                    "Unrestricted — Battery optimization is disabled for SyncDrive"
                                } else {
                                    "Optimized — Android may throttle periodic background sync"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    FilledTonalButton(
                        onClick = { showBatteryInfoDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("battery_optimization_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isBatteryUnrestricted) {
                                "Battery Optimization Guide"
                            } else {
                                "How to Disable Battery Optimization"
                            }
                        )
                    }
                }
            }

            // 2. Parallel Upload Workers Card (1..6)
            item(key = "workers_card") {
                TelemetryCard(modifier = Modifier.widthIn(max = 640.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Parallel Upload Workers", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Simultaneous file uploads to Google Drive",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${settings.parallelUploads} threads",
                                style = MonoMetricStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Slider(
                        value = settings.parallelUploads.toFloat(),
                        onValueChange = { onParallelUploadsChange(it.roundToInt()) },
                        valueRange = SyncSettings.MIN_PARALLEL_UPLOADS.toFloat()..SyncSettings.MAX_PARALLEL_UPLOADS.toFloat(),
                        steps = SyncSettings.MAX_PARALLEL_UPLOADS - SyncSettings.MIN_PARALLEL_UPLOADS - 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parallel_workers_slider")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "1 (Low bandwidth)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "6 (Max throughput)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3. Custom Exclusion Rules Editor Card
            item(key = "exclusions_card") {
                TelemetryCard(modifier = Modifier.widthIn(max = 640.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Custom Exclusion Rules", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Skip additional folders or file extensions during scans",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (settings.customExcludedDirs.isNotEmpty() || settings.customExcludedExtensions.isNotEmpty()) {
                            IconButton(
                                onClick = onResetCustomExclusions,
                                modifier = Modifier.testTag("reset_exclusions_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = "Reset custom exclusions"
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Excluded Folders
                    Text("Excluded Folders or Path Segments", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newDirInput,
                            onValueChange = { newDirInput = it },
                            singleLine = true,
                            placeholder = { Text("e.g. Screenshots or Media/Private") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("excluded_dir_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalIconButton(
                            onClick = {
                                if (newDirInput.isNotBlank()) {
                                    onAddExcludedDir(newDirInput)
                                    newDirInput = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("add_excluded_dir_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add excluded folder"
                            )
                        }
                    }

                    if (settings.customExcludedDirs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            settings.customExcludedDirs.sorted().forEach { dir ->
                                InputChip(
                                    selected = true,
                                    onClick = { onRemoveExcludedDir(dir) },
                                    label = { Text(dir, style = MonoPathStyle) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove $dir",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(14.dp))

                    // Excluded File Extensions
                    Text("Excluded File Extensions", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newExtInput,
                            onValueChange = { newExtInput = it },
                            singleLine = true,
                            placeholder = { Text("e.g. zip, iso, raw") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("excluded_ext_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalIconButton(
                            onClick = {
                                if (newExtInput.isNotBlank()) {
                                    onAddExcludedExtension(newExtInput)
                                    newExtInput = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("add_excluded_ext_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add excluded extension"
                            )
                        }
                    }

                    if (settings.customExcludedExtensions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            settings.customExcludedExtensions.sorted().forEach { ext ->
                                InputChip(
                                    selected = true,
                                    onClick = { onRemoveExcludedExtension(ext) },
                                    label = { Text(".$ext", style = MonoPathStyle) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove .$ext",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = { showBuiltInDefaults = !showBuiltInDefaults },
                        modifier = Modifier.testTag("toggle_builtin_exclusions")
                    ) {
                        Text(
                            if (showBuiltInDefaults) "Hide Built-In Exclusions" else "View Built-In Exclusions"
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showBuiltInDefaults) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(visible = showBuiltInDefaults) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Default folders: ${FileScanner.DEFAULT_EXCLUDED_DIRS.sorted().joinToString(", ")}",
                                    style = MonoPathStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Default extensions: ${FileScanner.DEFAULT_EXCLUDED_EXTENSIONS.sorted().joinToString(", ") { ".$it" }}",
                                    style = MonoPathStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 4. Maintenance & Account Controls Card
            item(key = "maintenance_card") {
                TelemetryCard(modifier = Modifier.widthIn(max = 640.dp)) {
                    Text("Maintenance & Account", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = signedInEmail?.let { "Connected as $it" } ?: "No Google account connected",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    FilledTonalButton(
                        onClick = { showForceResyncConfirm = true },
                        enabled = signedInEmail != null && !isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("force_resync_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SyncProblem,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Force Full Re-Sync")
                    }

                    if (signedInEmail != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showSignOutConfirm = true },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign Out of Google Account")
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Google Cloud OAuth Info", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Package: $packageName",
                                style = MonoPathStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!sha1Fingerprint.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "SHA-1: $sha1Fingerprint",
                                        style = MonoPathStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onCopyFingerprint(sha1Fingerprint) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("settings_copy_sha1_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy SHA-1 fingerprint",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDefaultModePicker) {
        SyncModePickerDialog(
            title = "Default Sync Type",
            currentMode = settings.defaultSyncMode,
            onDismiss = { showDefaultModePicker = false },
            onSelectMode = onDefaultSyncModeChange
        )
    }

    if (showBatteryInfoDialog) {
        BatteryOptimizationInfoDialog(
            isIgnoringOptimizations = isBatteryUnrestricted,
            onOpenBatterySettings = onOpenBatterySettings,
            onDismiss = { showBatteryInfoDialog = false }
        )
    }

    if (showForceResyncConfirm) {
        ConfirmActionDialog(
            title = "Start Force Full Re-Sync?",
            message = "This bypasses Drive existence checks and re-syncs all files across your configured folder pairs. Use this only if you want to refresh copies.",
            confirmLabel = "Force Re-Sync",
            isDestructive = false,
            onDismiss = { showForceResyncConfirm = false },
            onConfirm = {
                onForceFullResyncConfirmed()
                onBackClick()
            }
        )
    }

    if (showSignOutConfirm) {
        ConfirmActionDialog(
            title = "Sign Out of Google Drive?",
            message = "Periodic background sync will be paused until you sign back in.",
            confirmLabel = "Sign Out",
            isDestructive = true,
            onDismiss = { showSignOutConfirm = false },
            onConfirm = onSignOutConfirmed
        )
    }
}
