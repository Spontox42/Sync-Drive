package com.example.drivesyncfix

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.drivesyncfix.domain.TreeUriParser
import com.example.drivesyncfix.ui.FolderDetailViewModel
import com.example.drivesyncfix.ui.MainViewModel
import com.example.drivesyncfix.ui.components.AddFolderSourceSheet
import com.example.drivesyncfix.ui.components.ConflictResolutionDialog
import com.example.drivesyncfix.ui.components.DeviceFolderBrowserDialog
import com.example.drivesyncfix.ui.components.DriveDestinationDialog
import com.example.drivesyncfix.ui.components.ManualPathDialog
import com.example.drivesyncfix.ui.components.OAuthSetupDialog
import com.example.drivesyncfix.ui.components.ThemePickerDialog
import com.example.drivesyncfix.ui.navigation.FolderDetailRoute
import com.example.drivesyncfix.ui.navigation.FoldersRoute
import com.example.drivesyncfix.ui.navigation.SettingsRoute
import com.example.drivesyncfix.ui.navigation.StatusRoute
import com.example.drivesyncfix.ui.navigation.SyncLogsRoute
import com.example.drivesyncfix.ui.screens.FolderDetailScreen
import com.example.drivesyncfix.ui.screens.FoldersScreen
import com.example.drivesyncfix.ui.screens.SettingsScreen
import com.example.drivesyncfix.ui.screens.StatusScreen
import com.example.drivesyncfix.ui.screens.SyncLogsScreen
import com.example.drivesyncfix.ui.theme.SyncDriveTheme
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class MainActivity : ComponentActivity() {

    private val _openConflictsTrigger = MutableStateFlow(false)

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(ConflictNotificationHelper.EXTRA_OPEN_CONFLICTS, false) == true) {
            _openConflictsTrigger.value = true
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val mainViewModel: MainViewModel = viewModel()
            val settings by mainViewModel.settings.collectAsStateWithLifecycle()

            SyncDriveTheme(themeMode = settings.themeMode) {
                SyncDriveAppRoot(
                    viewModel = mainViewModel,
                    useNavRail = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact,
                    openConflictsTrigger = _openConflictsTrigger.asStateFlow(),
                    onConsumeOpenConflicts = { _openConflictsTrigger.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ConflictNotificationHelper.EXTRA_OPEN_CONFLICTS, false)) {
            _openConflictsTrigger.value = true
        }
    }
}

private data class TopLevelTab(
    val labelRes: Int,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncDriveAppRoot(
    viewModel: MainViewModel,
    useNavRail: Boolean,
    openConflictsTrigger: StateFlow<Boolean>,
    onConsumeOpenConflicts: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val signedInEmail by viewModel.signedInEmail.collectAsStateWithLifecycle()
    val needsStoragePermission by viewModel.needsStoragePermission.collectAsStateWithLifecycle()
    val isBatteryUnrestricted by viewModel.isBatteryUnrestricted.collectAsStateWithLifecycle()
    val deviceStorage by viewModel.deviceStorage.collectAsStateWithLifecycle()
    val driveQuotaState by viewModel.driveQuotaState.collectAsStateWithLifecycle()
    val driveBrowserState by viewModel.driveBrowserState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val pairs by viewModel.pairs.collectAsStateWithLifecycle()
    val filteredLogs by viewModel.filteredLogs.collectAsStateWithLifecycle()
    val logFilter by viewModel.logFilter.collectAsStateWithLifecycle()
    val filterCounts by viewModel.logFilterCounts.collectAsStateWithLifecycle()
    val logSearchQuery by viewModel.logSearchQuery.collectAsStateWithLifecycle()
    val failedFileCount by viewModel.failedFileCount.collectAsStateWithLifecycle()
    val pendingConflicts by viewModel.pendingConflicts.collectAsStateWithLifecycle()
    val openConflictsRequested by openConflictsTrigger.collectAsStateWithLifecycle()

    // Modal & dialog states
    var showThemeDialog by remember { mutableStateOf(false) }
    var showAddFolderSheet by remember { mutableStateOf(false) }
    var showFolderBrowser by remember { mutableStateOf(false) }
    var showManualPathDialog by remember { mutableStateOf(false) }
    var showSafRestrictedDialog by remember { mutableStateOf(false) }
    var showOAuthSetupDialog by remember { mutableStateOf(false) }
    var showConflictResolutionDialog by remember { mutableStateOf(false) }
    var pendingDriveDestinationFolder by remember { mutableStateOf<File?>(null) }
    var requestedNotificationPermThisSession by remember { mutableStateOf(false) }

    val appSigningSha1 = remember(context) { AuthManager.getAppSigningSha1(context) }

    val copyToClipboard: (String, String) -> Unit = { label, value ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        viewModel.emitMessage("Copied $label")
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.emitMessage("Notification alerts disabled — conflict banners still appear in-app")
        }
    }

    val ensureNotificationPermissionIfNeeded: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !requestedNotificationPermThisSession) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestedNotificationPermThisSession = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Open Conflict Resolution Dialog when launched from Android notification
    LaunchedEffect(openConflictsRequested) {
        if (openConflictsRequested) {
            showConflictResolutionDialog = true
            onConsumeOpenConflicts()
        }
    }

    // Auto-load Drive root folder contents whenever the Drive Destination Picker opens while signed in
    LaunchedEffect(pendingDriveDestinationFolder, signedInEmail) {
        if (pendingDriveDestinationFolder != null && signedInEmail != null) {
            viewModel.openDriveBrowserRoot()
        }
    }

    // Refresh account, storage permission, battery optimization, and device storage on resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Collect ViewModel snackbar messages
    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val signInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        runCatching { task.getResult(ApiException::class.java) }
            .onSuccess {
                viewModel.refreshSystemState()
                viewModel.emitMessage("Connected to Google Drive")
                ensureNotificationPermissionIfNeeded()
            }
            .onFailure { err ->
                val apiException = err as? ApiException
                when (apiException?.statusCode) {
                    CommonStatusCodes.DEVELOPER_ERROR -> {
                        showOAuthSetupDialog = true
                    }
                    GoogleSignInStatusCodes.SIGN_IN_CANCELLED,
                    CommonStatusCodes.CANCELED -> {
                        viewModel.emitMessage("Sign-in cancelled")
                    }
                    CommonStatusCodes.NETWORK_ERROR -> {
                        viewModel.emitMessage("Network error during Google Sign-In")
                    }
                    else -> {
                        viewModel.emitMessage("Sign-in failed (${apiException?.statusCode ?: "error"}): ${err.message ?: "Unknown error"}")
                    }
                }
            }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val treeUri = result.data?.data ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val localFile = TreeUriParser.resolveTreeUriToFile(context, treeUri)
        if (localFile == null || !localFile.exists()) {
            showSafRestrictedDialog = true
        } else {
            pendingDriveDestinationFolder = localFile
        }
    }

    val requestAllFilesAccess: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            } else {
                viewModel.emitMessage("Storage access already granted")
            }
        }
    }

    val tabs = remember {
        listOf(
            TopLevelTab(R.string.tab_status, StatusRoute, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_tab_status"),
            TopLevelTab(R.string.tab_folders, FoldersRoute, Icons.Rounded.Folder, Icons.Outlined.Folder, "nav_tab_folders"),
            TopLevelTab(R.string.tab_sync_logs, SyncLogsRoute, Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_tab_sync_logs")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevelScreen = currentDestination == null ||
        currentDestination.hasRoute<StatusRoute>() ||
        currentDestination.hasRoute<FoldersRoute>() ||
        currentDestination.hasRoute<SyncLogsRoute>()

    val subtitleText = when {
        currentDestination?.hasRoute<FoldersRoute>() == true -> "Synced Folder Pairs"
        currentDestination?.hasRoute<SyncLogsRoute>() == true -> "Recent Sync Logs"
        else -> signedInEmail ?: stringResource(R.string.app_subtitle_default)
    }

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (isTopLevelScreen) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_syncdrive_logo),
                                contentDescription = "SyncDrive logo",
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1
                                )
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                ensureNotificationPermissionIfNeeded()
                                viewModel.triggerSyncNow()
                            },
                            enabled = signedInEmail != null && !syncState.isSyncing,
                            modifier = Modifier.testTag("header_quick_sync_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Quick sync"
                            )
                        }
                        IconButton(
                            onClick = { showThemeDialog = true },
                            modifier = Modifier.testTag("header_theme_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Contrast,
                                contentDescription = "Switch theme"
                            )
                        }
                        IconButton(
                            onClick = { navController.navigate(SettingsRoute) },
                            modifier = Modifier.testTag("header_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open settings"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        },
        bottomBar = {
            if (isTopLevelScreen && !useNavRail) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    tabs.forEach { tab ->
                        val selected = currentDestination?.hasRoute(tab.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isTopLevelScreen && useNavRail) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    tabs.forEach { tab ->
                        val selected = currentDestination?.hasRoute(tab.route::class) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = StatusRoute,
                modifier = Modifier.weight(1f)
            ) {
                composable<StatusRoute> {
                    StatusScreen(
                        signedInEmail = signedInEmail,
                        needsStoragePermission = needsStoragePermission,
                        deviceStorage = deviceStorage,
                        driveQuotaState = driveQuotaState,
                        syncState = syncState,
                        failedFileCount = failedFileCount,
                        pendingConflictsCount = pendingConflicts.size,
                        settings = settings,
                        onSignInClick = {
                            signInLauncher.launch(AuthManager.getSignInClient(context).signInIntent)
                        },
                        onSignOutConfirm = viewModel::signOut,
                        onGrantStorageClick = requestAllFilesAccess,
                        onRefreshStorageClick = viewModel::refreshStorageTelemetry,
                        onReviewConflictsClick = { showConflictResolutionDialog = true },
                        onSyncNowClick = {
                            ensureNotificationPermissionIfNeeded()
                            viewModel.triggerSyncNow()
                        },
                        onCancelSyncClick = viewModel::cancelSync,
                        onRetryFailedClick = viewModel::retryFailedFiles,
                        onPeriodicToggle = { enabled ->
                            if (enabled) ensureNotificationPermissionIfNeeded()
                            viewModel.setPeriodicEnabled(enabled)
                        },
                        onPeriodicIntervalChange = viewModel::setPeriodicInterval,
                        onPeriodicWifiOnlyChange = viewModel::setPeriodicWifiOnly,
                        onPeriodicChargingChange = viewModel::setPeriodicRequiresCharging,
                        onPeriodicBatterySafeChange = viewModel::setPeriodicRequiresBatteryNotLow
                    )
                }

                composable<FoldersRoute> {
                    FoldersScreen(
                        pairs = pairs,
                        isSignedIn = signedInEmail != null,
                        isSyncing = syncState.isSyncing,
                        onAddFolderClick = { showAddFolderSheet = true },
                        onPairClick = { pair ->
                            navController.navigate(
                                FolderDetailRoute(
                                    pairId = pair.id,
                                    localPath = pair.localPath,
                                    driveFolderId = pair.driveFolderId
                                )
                            )
                        },
                        onQuickSyncPair = { pair ->
                            ensureNotificationPermissionIfNeeded()
                            viewModel.triggerSyncNow(targetPairId = pair.id)
                            navigateToTab(StatusRoute)
                        },
                        onChangeSyncMode = { pair, mode ->
                            viewModel.updatePairSyncMode(pair.id, mode)
                        },
                        onRemovePairConfirmed = viewModel::removeSyncPair
                    )
                }

                composable<SyncLogsRoute> {
                    SyncLogsScreen(
                        logs = filteredLogs,
                        selectedFilter = logFilter,
                        filterCounts = filterCounts,
                        searchQuery = logSearchQuery,
                        failedFileCount = failedFileCount,
                        pendingConflicts = pendingConflicts,
                        isSyncing = syncState.isSyncing,
                        onFilterChange = viewModel::setLogFilter,
                        onSearchQueryChange = viewModel::setLogSearchQuery,
                        onSyncAllClick = {
                            ensureNotificationPermissionIfNeeded()
                            viewModel.triggerSyncNow()
                        },
                        onRetryFailedClick = {
                            viewModel.retryFailedFiles()
                            navigateToTab(StatusRoute)
                        },
                        onReviewConflictsClick = { showConflictResolutionDialog = true },
                        onClearLogsConfirmed = viewModel::clearHistory
                    )
                }

                composable<FolderDetailRoute> { backStackEntry ->
                    val route: FolderDetailRoute = backStackEntry.toRoute()
                    val detailViewModel: FolderDetailViewModel = viewModel()
                    val detailUiState by detailViewModel.uiState.collectAsStateWithLifecycle()

                    LaunchedEffect(route.localPath, route.driveFolderId) {
                        detailViewModel.loadFolder(route.localPath, route.driveFolderId)
                    }

                    FolderDetailScreen(
                        uiState = detailUiState,
                        canQuickSync = signedInEmail != null && !syncState.isSyncing,
                        onBackClick = { navController.popBackStack() },
                        onRefreshClick = {
                            detailViewModel.loadFolder(
                                route.localPath,
                                route.driveFolderId,
                                forceReload = true
                            )
                        },
                        onQuickSyncClick = {
                            ensureNotificationPermissionIfNeeded()
                            viewModel.triggerSyncNow(targetPairId = route.pairId)
                            navController.popBackStack()
                            navigateToTab(StatusRoute)
                        },
                        onFilterChange = detailViewModel::setFilter,
                        onSearchQueryChange = detailViewModel::setSearchQuery
                    )
                }

                composable<SettingsRoute> {
                    SettingsScreen(
                        settings = settings,
                        signedInEmail = signedInEmail,
                        isSyncing = syncState.isSyncing,
                        isBatteryUnrestricted = isBatteryUnrestricted,
                        packageName = context.packageName,
                        sha1Fingerprint = appSigningSha1,
                        onBackClick = { navController.popBackStack() },
                        onThemeModeChange = viewModel::setThemeMode,
                        onDefaultSyncModeChange = viewModel::setDefaultSyncMode,
                        onPauseOnConflictChange = viewModel::setPauseOnTwoWayConflict,
                        onParallelUploadsChange = viewModel::setParallelUploads,
                        onAddExcludedDir = viewModel::addCustomExcludedDir,
                        onRemoveExcludedDir = viewModel::removeCustomExcludedDir,
                        onAddExcludedExtension = viewModel::addCustomExcludedExtension,
                        onRemoveExcludedExtension = viewModel::removeCustomExcludedExtension,
                        onResetCustomExclusions = viewModel::resetCustomExclusions,
                        onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
                        onForceFullResyncConfirmed = {
                            ensureNotificationPermissionIfNeeded()
                            viewModel.triggerSyncNow(forceSync = true)
                        },
                        onSignOutConfirmed = viewModel::signOut,
                        onCopyFingerprint = { sha1 -> copyToClipboard("SHA-1 fingerprint", sha1) }
                    )
                }
            }
        }
    }

    // ═══════ Dialogs & Bottom Sheets ═══════

    if (showThemeDialog) {
        ThemePickerDialog(
            currentMode = settings.themeMode,
            onDismiss = { showThemeDialog = false },
            onSelectMode = viewModel::setThemeMode
        )
    }

    if (showAddFolderSheet) {
        AddFolderSourceSheet(
            onDismiss = { showAddFolderSheet = false },
            onOpenDeviceBrowser = { showFolderBrowser = true },
            onSelectPresetFolder = { folder -> pendingDriveDestinationFolder = folder },
            onOpenSystemPicker = {
                folderPickerLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE))
            },
            onEnterManualPath = { showManualPathDialog = true }
        )
    }

    if (showFolderBrowser) {
        DeviceFolderBrowserDialog(
            initialDirectory = Environment.getExternalStorageDirectory(),
            onDismiss = { showFolderBrowser = false },
            onSelectFolder = { selected ->
                showFolderBrowser = false
                pendingDriveDestinationFolder = selected
            }
        )
    }

    if (showManualPathDialog) {
        ManualPathDialog(
            onDismiss = { showManualPathDialog = false },
            onConfirmPath = { folder ->
                showManualPathDialog = false
                pendingDriveDestinationFolder = folder
            }
        )
    }

    if (showSafRestrictedDialog) {
        AlertDialog(
            onDismissRequest = { showSafRestrictedDialog = false },
            title = { Text("Folder Access Restricted") },
            text = {
                Text(
                    "Android's system file picker restricted access to that folder.\n\n" +
                        "Would you like to select the folder using the built-in Device Folder Browser instead?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSafRestrictedDialog = false
                        showFolderBrowser = true
                    }
                ) {
                    Text("Open Folder Browser")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSafRestrictedDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingDriveDestinationFolder?.let { localFolder ->
        DriveDestinationDialog(
            localFolder = localFolder,
            defaultSyncMode = settings.defaultSyncMode,
            isSignedIn = signedInEmail != null,
            driveBrowserState = driveBrowserState,
            onNavigateIntoFolder = viewModel::navigateIntoDriveFolder,
            onNavigateUp = viewModel::navigateDriveUp,
            onBreadcrumbClick = viewModel::navigateDriveBreadcrumb,
            onRetryLoad = viewModel::retryDriveFolderLoad,
            onCreateDriveFolder = viewModel::createDriveFolder,
            onSignInClick = {
                signInLauncher.launch(AuthManager.getSignInClient(context).signInIntent)
            },
            onDismiss = { pendingDriveDestinationFolder = null },
            onConfirm = { folder, driveId, driveName, syncMode ->
                pendingDriveDestinationFolder = null
                ensureNotificationPermissionIfNeeded()
                viewModel.addSyncPair(
                    localPath = folder.path,
                    driveFolderId = driveId,
                    driveFolderName = driveName,
                    syncMode = syncMode
                )
            }
        )
    }

    if (showConflictResolutionDialog) {
        ConflictResolutionDialog(
            pendingConflicts = pendingConflicts,
            isSignedIn = signedInEmail != null,
            onResolveConflict = { conflictId, choice ->
                viewModel.resolveConflict(conflictId, choice)
            },
            onResolveAllDefault = {
                viewModel.resolveAllConflictsWithDefault()
            },
            onDismiss = { showConflictResolutionDialog = false }
        )
    }

    if (showOAuthSetupDialog) {
        OAuthSetupDialog(
            packageName = context.packageName,
            sha1Fingerprint = appSigningSha1,
            onCopyText = copyToClipboard,
            onDismiss = { showOAuthSetupDialog = false }
        )
    }
}

@SuppressLint("BatteryLife")
private fun openBatteryOptimizationSettings(context: Context) {
    val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    val launched = runCatching {
        context.startActivity(requestIntent)
        true
    }.getOrDefault(false)

    if (!launched) {
        val fallbackLaunched = runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            true
        }.getOrDefault(false)

        if (!fallbackLaunched) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                )
            }
        }
    }
}
