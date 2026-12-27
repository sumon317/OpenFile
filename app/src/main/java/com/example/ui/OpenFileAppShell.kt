package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import com.example.core.datastore.PlayerUiTuning
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ConflictResolution
import com.example.core.model.ProviderType
import com.example.core.model.formatPlural
import com.example.ui.components.ConflictResolutionDialog
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.FilePreviewScreen
import com.example.ui.components.FilePropertiesModalSheet
import com.example.ui.components.LocalGesturesEnabled
import com.example.ui.components.CustomizeFolderBottomSheet
import com.example.core.datastore.FolderCustomizationCodec
import com.example.ui.components.MiniPlayer
import com.example.ui.components.MultiPhotoToolsBottomSheet
import com.example.ui.components.OpenWithBottomSheet
import com.example.core.security.BatchCryptoProgressSnapshot
import com.example.ui.components.BatchPasswordProgressBanner
import com.example.ui.components.BatchPasswordProgressDetailsDialog
import com.example.ui.components.BatchPasswordProtectionDialog
import com.example.ui.components.PasswordManagementDialog
import com.example.ui.components.PhotoCollageStudioScreen
import com.example.ui.components.TransferQueueBottomSheet
import com.example.ui.components.UnlockProtectedFileDialog
import com.example.ui.components.toCollagePhotoSources
import com.example.ui.screens.ApplicationsScreen
import com.example.ui.screens.BookmarksScreen
import com.example.ui.screens.FileBrowserScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NetworkScreen
import com.example.ui.screens.ReadingListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StorageAnalysisScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.theme.OpenFileDarkroomTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenFileAppShell(viewModel: OpenFileViewModel) {
    val currentDest by viewModel.currentDestination.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val transferJobs by viewModel.transferJobs.collectAsStateWithLifecycle()
    val conflictPrompt by viewModel.conflictPrompt.collectAsStateWithLifecycle()
    val undoAction by viewModel.latestUndoAction.collectAsStateWithLifecycle()
    val browserState by viewModel.browserState.collectAsStateWithLifecycle()
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    val multiPhotoToolsTargets by viewModel.multiPhotoToolsTargets.collectAsStateWithLifecycle()
    val collageStudioPhotos by viewModel.collageStudioPhotos.collectAsStateWithLifecycle()
    val multiAudioToolsTargets by viewModel.multiAudioToolsTargets.collectAsStateWithLifecycle()
    val multiVideoToolsTargets by viewModel.multiVideoToolsTargets.collectAsStateWithLifecycle()
    val selectionSummaryTargets by viewModel.selectionSummaryTargets.collectAsStateWithLifecycle()
    val propertiesFile by viewModel.propertiesFile.collectAsStateWithLifecycle()
    val passwordDialogState by viewModel.passwordDialogState.collectAsStateWithLifecycle()
    val unlockDialogState by viewModel.unlockDialogState.collectAsStateWithLifecycle()
    val batchPasswordDialogState by viewModel.batchPasswordDialogState.collectAsStateWithLifecycle()
    val batchPasswordProgressState by viewModel.batchPasswordProgressState.collectAsStateWithLifecycle()
    val audioExtractionProgressState by viewModel.audioExtractionProgressState.collectAsStateWithLifecycle()
    val activeLockedManifestSession by viewModel.activeLockedManifestSession.collectAsStateWithLifecycle()
    val manifestExtractionBusy by viewModel.manifestExtractionBusy.collectAsStateWithLifecycle()
    val manifestExtractionProgressText by viewModel.manifestExtractionProgressText.collectAsStateWithLifecycle()
    var showBatchPasswordDetailsDialog by remember { mutableStateOf(false) }
    val showAppUpdateDialog by viewModel.showAppUpdateDialog.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    var showTransferQueueSheet by remember { mutableStateOf(false) }

    // SAF DocumentTree launcher with full persistable + prefix grant flags
    val safTreeLauncher = rememberLauncherForActivityResult(
        contract = remember {
            object : ActivityResultContracts.OpenDocumentTree() {
                override fun createIntent(context: android.content.Context, input: android.net.Uri?): android.content.Intent {
                    return super.createIntent(context, input).apply {
                        addFlags(
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                                android.content.Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                        )
                    }
                }
            }
        }
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onSafTreeGranted(treeUri)
        }
    }

    // Runtime permissions launcher (Media & Notifications)
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshStorageVolumes()
        viewModel.refreshCategoryCountsAndPrewarm(force = true)
        viewModel.refreshCurrentDirectory()
    }

    LaunchedEffect(Unit) {
        val permsToRequest = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VIDEO)
                add(Manifest.permission.READ_MEDIA_AUDIO)
                add(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                    add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }
        }
        runCatching { permissionsLauncher.launch(permsToRequest.toTypedArray()) }
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(msg.second)
        viewModel.clearStatusMessage()
    }

    // Media Playback State - use ViewModel's exposed state flows (must be before BackHandler)
    val mediaIsPlaying by viewModel.mediaIsPlaying.collectAsStateWithLifecycle()
    val mediaCurrentFile by viewModel.mediaCurrentFile.collectAsStateWithLifecycle()
    
    // Connect the media playback controller to start observing service state
    LaunchedEffect(viewModel.mediaPlaybackController) {
        viewModel.mediaPlaybackController.connect()
    }

    // Hardware Back navigation for full-window file preview (highest priority)
    BackHandler(enabled = previewState != null) {
        viewModel.closePreviewDialog()
    }

    // Hardware Back navigation handling for browser stack & sub-destinations (only when no preview is open)
    BackHandler(
        enabled = previewState == null && (
            currentDest != OpenFileDestination.HOME ||
            browserState.isMultiSelectActive ||
            browserState.inspectArchiveFile != null
        )
    ) {
        val handledInBrowser = if (currentDest in setOf(
                OpenFileDestination.INTERNAL_STORAGE,
                OpenFileDestination.DOWNLOADS,
                OpenFileDestination.IMAGES,
                OpenFileDestination.VIDEOS,
                OpenFileDestination.AUDIO,
                OpenFileDestination.DOCUMENTS,
                OpenFileDestination.ARCHIVES,
                OpenFileDestination.LARGE_FILES,
                OpenFileDestination.RECENT_FILES
            )
        ) {
            viewModel.navigateUpInBrowser()
        } else {
            false
        }
        if (!handledInBrowser) {
            viewModel.navigateToDestination(OpenFileDestination.HOME)
        }
    }

    val activeTransferCount = remember(transferJobs) {
        var count = 0
        for (job in transferJobs) {
            if (job.status == "RUNNING" || job.status == "PAUSED" || job.status == "INTERRUPTED") count++
        }
        count
    }

    val activeRunningJob = remember(transferJobs) {
        transferJobs.firstOrNull { it.status == "RUNNING" }
    }

    val onCycleThemeMode: () -> Unit = {
        val currentMode = viewModel.settings.value.themeMode
        val nextMode = when (currentMode) {
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.AMOLED
            ThemeMode.AMOLED -> ThemeMode.SYSTEM
        }
        viewModel.setThemeMode(nextMode)
        val modeLabel = when (nextMode) {
            ThemeMode.SYSTEM -> "System Default"
            ThemeMode.LIGHT -> "Light Theme"
            ThemeMode.DARK -> "Dark Theme"
            ThemeMode.AMOLED -> "Pure Black (AMOLED)"
        }
        viewModel.showStatus("Theme: $modeLabel")
    }

    val isExpandedTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    CompositionLocalProvider(LocalGesturesEnabled provides settings.gesturesEnabled) {
    Box(modifier = Modifier.fillMaxSize()) {

        if (isExpandedTablet) {
            // Canonical Tablet / Foldable Layout with persistent NavigationRail
            Row(modifier = Modifier.fillMaxSize()) {
                val railDestinations = remember {
                    DrawerSection.entries.flatMap { section ->
                        OpenFileDestination.entries.filter { it.section == section }
                    }
                }
                NavigationRail(
                    modifier = Modifier
                        .width(88.dp)
                        .fillMaxHeight()
                        .testTag("adaptive_navigation_rail")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                    railDestinations.forEach { dest ->
                        val selected = currentDest == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.navigateToDestination(dest) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.title
                                )
                            },
                            label = {
                                Text(
                                    text = dest.title,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    MainScaffoldContent(
                        isExpandedTablet = true,
                        currentDest = currentDest,
                        customTitleOverride = when {
                            browserState.inspectArchiveFile != null ->
                                "Archive: ${browserState.inspectArchiveFile!!.displayName}"
                            currentDest == OpenFileDestination.INTERNAL_STORAGE && browserState.activeRemoteProfile != null ->
                                browserState.activeRemoteProfile!!.displayName
                            currentDest == OpenFileDestination.INTERNAL_STORAGE && browserState.currentDirectory != null -> {
                                val curPath = browserState.currentDirectory!!.uriOrPath.replace('\\', '/').trimEnd('/')
                                val matchingVol = viewModel.storageVolumes.value.firstOrNull { vol ->
                                    val volRoot = vol.rootReference.uriOrPath.replace('\\', '/').trimEnd('/')
                                    vol.isRemovable && (curPath == volRoot || curPath.startsWith("$volRoot/"))
                                }
                                matchingVol?.title ?: if (curPath.startsWith("/storage/") && !curPath.contains("emulated")) {
                                    val seg = curPath.removePrefix("/storage/").substringBefore('/')
                                    "SD Card ($seg)"
                                } else null
                            }
                            else -> null
                        },
                        currentThemeMode = settings.themeMode,
                        activeTransferCount = activeTransferCount,
                        activeRunningJob = activeRunningJob,
                        undoActionDescription = undoAction?.description,
                        snackbarHostState = snackbarHostState,
                        onOpenDrawer = {},
                        onNavigateUp = {
                            if (!viewModel.navigateUpInBrowser()) {
                                viewModel.navigateToDestination(OpenFileDestination.HOME)
                            }
                        },
                        onCycleThemeMode = onCycleThemeMode,
                        onOpenTransferQueue = { showTransferQueueSheet = true },
                        onRefresh = { viewModel.refreshCurrentDirectory() },
                        onTriggerUndo = { undoAction?.let { viewModel.performUndo(it) } },
                        onDismissUndo = { viewModel.transferEngine.dismissUndoBanner() },
                        batchPasswordProgress = batchPasswordProgressState,
                        onCancelBatchPassword = { viewModel.cancelBatchPasswordOperation() },
                        onDismissBatchPasswordProgress = { viewModel.dismissBatchPasswordProgress() },
                        onOpenBatchPasswordDetails = { showBatchPasswordDetailsDialog = true },
                        audioExtractionProgress = audioExtractionProgressState,
                        onCancelAudioExtraction = { viewModel.cancelAudioExtraction() },
                        onExpandAudioExtraction = { viewModel.expandAudioExtractionProgress() },
                        onDismissAudioExtraction = { viewModel.dismissAudioExtractionProgress() },
                        mediaPlaybackController = viewModel.mediaPlaybackController,
                        musicPlayerSettings = settings.musicPlayerSettings,
                    animationSpeed = settings.animationSpeed,
                        onExpandMedia = {
                            val cur = viewModel.mediaCurrentFile.value
                            if (cur != null) {
                                viewModel.openMediaPreview(cur)
                            }
                        }
                    ) {
                        DestinationRouter(
                            currentDest = currentDest,
                            viewModel = viewModel,
                            browserState = browserState,
                            settings = settings,
                            onRequestSafAccess = { safTreeLauncher.launch(null) },
                            onRequestSafForPath = { path ->
                                safTreeLauncher.launch(viewModel.buildSafInitialUriForLocalPath(path))
                            }
                        )
                    }
                }
            }
        } else {
            // Compact Phone Layout with ModalNavigationDrawer
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("navigation_drawer_sheet")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOpen,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "OpenFile",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Capability-Aware File Manager",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )

                        DrawerSection.entries.forEach { section ->
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                            )
                            OpenFileDestination.entries
                                .filter { it.section == section }
                                .forEach { dest ->
                                    val selected = currentDest == dest
                                    NavigationDrawerItem(
                                        label = { Text(dest.title) },
                                        selected = selected,
                                        onClick = {
                                            coroutineScope.launch { drawerState.close() }
                                            viewModel.navigateToDestination(dest)
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.title
                                            )
                                        },
                                        modifier = Modifier
                                            .padding(NavigationDrawerItemDefaults.ItemPadding)
                                            .testTag(dest.testTag)
                                    )
                                }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        }
                    }
                }
            ) {
                MainScaffoldContent(
                    isExpandedTablet = false,
                    currentDest = currentDest,
                    customTitleOverride = when {
                        browserState.inspectArchiveFile != null ->
                            "Archive: ${browserState.inspectArchiveFile!!.displayName}"
                        currentDest == OpenFileDestination.INTERNAL_STORAGE && browserState.activeRemoteProfile != null ->
                            browserState.activeRemoteProfile!!.displayName
                        currentDest == OpenFileDestination.INTERNAL_STORAGE && browserState.currentDirectory != null -> {
                            val curPath = browserState.currentDirectory!!.uriOrPath.replace('\\', '/').trimEnd('/')
                            val matchingVol = viewModel.storageVolumes.value.firstOrNull { vol ->
                                val volRoot = vol.rootReference.uriOrPath.replace('\\', '/').trimEnd('/')
                                vol.isRemovable && (curPath == volRoot || curPath.startsWith("$volRoot/"))
                            }
                            matchingVol?.title ?: if (curPath.startsWith("/storage/") && !curPath.contains("emulated")) {
                                val seg = curPath.removePrefix("/storage/").substringBefore('/')
                                "SD Card ($seg)"
                            } else null
                        }
                        else -> null
                    },
                    currentThemeMode = settings.themeMode,
                    activeTransferCount = activeTransferCount,
                    activeRunningJob = activeRunningJob,
                    undoActionDescription = undoAction?.description,
                    snackbarHostState = snackbarHostState,
                    onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
                    onNavigateUp = {
                        if (!viewModel.navigateUpInBrowser()) {
                            viewModel.navigateToDestination(OpenFileDestination.HOME)
                        }
                    },
                    onCycleThemeMode = onCycleThemeMode,
                    onOpenTransferQueue = { showTransferQueueSheet = true },
                    onRefresh = { viewModel.refreshCurrentDirectory() },
                    onTriggerUndo = { undoAction?.let { viewModel.performUndo(it) } },
                    onDismissUndo = { viewModel.transferEngine.dismissUndoBanner() },
                    batchPasswordProgress = batchPasswordProgressState,
                    onCancelBatchPassword = { viewModel.cancelBatchPasswordOperation() },
                    onDismissBatchPasswordProgress = { viewModel.dismissBatchPasswordProgress() },
                    onOpenBatchPasswordDetails = { showBatchPasswordDetailsDialog = true },
                    audioExtractionProgress = audioExtractionProgressState,
                    onCancelAudioExtraction = { viewModel.cancelAudioExtraction() },
                    onExpandAudioExtraction = { viewModel.expandAudioExtractionProgress() },
                    onDismissAudioExtraction = { viewModel.dismissAudioExtractionProgress() },
                    mediaPlaybackController = viewModel.mediaPlaybackController,
                    musicPlayerSettings = settings.musicPlayerSettings,
                    onExpandMedia = {
                        val cur = viewModel.mediaCurrentFile.value
                        if (cur != null) {
                            viewModel.openMediaPreview(cur)
                        }
                    }
                ) {
                    DestinationRouter(
                        currentDest = currentDest,
                        viewModel = viewModel,
                        browserState = browserState,
                        settings = settings,
                        onRequestSafAccess = { safTreeLauncher.launch(null) },
                        onRequestSafForPath = { path ->
                            safTreeLauncher.launch(viewModel.buildSafInitialUriForLocalPath(path))
                        }
                    )
                }
            }
        }
    }

    // Conflict Resolution Dialog
    if (conflictPrompt != null) {
        ConflictResolutionDialog(
            prompt = conflictPrompt!!,
            onResolve = { resolution, applyToAll ->
                conflictPrompt?.responseDeferred?.complete(resolution to applyToAll)
            }
        )
    }

    // Full-Window File Preview (smooth slide + fade + scale transition scaled by Animation Speed)
    var lastRenderedPreviewState by remember { mutableStateOf<com.example.ui.FilePreviewState?>(null) }
    if (previewState != null) {
        lastRenderedPreviewState = previewState
    }
    val previewEnterMs = PlayerUiTuning.scaledDurationMs(320, settings.animationSpeed)
    val previewExitMs = PlayerUiTuning.scaledDurationMs(260, settings.animationSpeed)
    AnimatedVisibility(
        visible = previewState != null,
        enter = slideInVertically(
            animationSpec = tween(durationMillis = previewEnterMs, easing = FastOutSlowInEasing),
            initialOffsetY = { fullHeight -> (fullHeight * 0.28f).toInt() }
        ) + fadeIn(
            animationSpec = tween(durationMillis = previewEnterMs, easing = FastOutSlowInEasing)
        ) + scaleIn(
            initialScale = 0.94f,
            animationSpec = tween(durationMillis = previewEnterMs, easing = FastOutSlowInEasing)
        ),
        exit = slideOutVertically(
            animationSpec = tween(durationMillis = previewExitMs, easing = FastOutSlowInEasing),
            targetOffsetY = { fullHeight -> (fullHeight * 0.35f).toInt() }
        ) + fadeOut(
            animationSpec = tween(durationMillis = previewExitMs, easing = FastOutSlowInEasing)
        ) + scaleOut(
            targetScale = 0.94f,
            animationSpec = tween(durationMillis = previewExitMs, easing = FastOutSlowInEasing)
        )
    ) {
        val activeState = previewState ?: lastRenderedPreviewState
        if (activeState != null) {
            val currentBookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
            val currentReadingItems by viewModel.readingItems.collectAsStateWithLifecycle()
            val activePreviewFile = activeState.currentFile
            val isPreviewBookmarked = remember(currentBookmarks, activePreviewFile.uriOrPath) {
                currentBookmarks.any { it.uriOrPath == activePreviewFile.uriOrPath }
            }
            val isPreviewInReading = remember(currentReadingItems, activePreviewFile.uriOrPath) {
                currentReadingItems.any { it.uriOrPath == activePreviewFile.uriOrPath }
            }
            val isBookmarkedPredicate: (FileReference) -> Boolean = remember(currentBookmarks) {
                val paths = currentBookmarks.map { it.uriOrPath }.toSet()
                return@remember { ref -> ref.uriOrPath in paths }
            }
            FilePreviewScreen(
                state = activeState,
                musicSettings = settings.musicPlayerSettings,
                translucentQueueSheets = settings.translucentQueueSheets,
                followGlobalThemeInPlayers = settings.followGlobalThemeInPlayers,
                playerSheetTransparency = settings.playerSheetTransparency,
                onPlayerSheetTransparencyChange = { viewModel.setPlayerSheetTransparency(it) },
                animationSpeed = settings.animationSpeed,
                keepSystemStatusBarUntouched = settings.keepSystemStatusBarUntouched,
                autoEnableEmbeddedSubtitles = settings.autoEnableEmbeddedSubtitles,
                persistSubtitleState = settings.persistSubtitleState,
                lastSubtitleEnabled = settings.lastSubtitleEnabled,
                preferredSubtitleLanguage = settings.preferredSubtitleLanguage,
                onSubtitlePreferenceChanged = { enabled, lang -> viewModel.recordSubtitlePreference(enabled, lang) },
                onDismiss = { viewModel.closePreviewDialog() },
                onOpenExternal = { viewModel.openWithExternalApp(it, forceChooser = true) },
                onOpenAs = { viewModel.requestOpenAs(it) },
                imageSwipeDownAction = settings.imageSwipeDownAction,
                imageBarSwipeUpAction = settings.imageBarSwipeUpAction,
                audioResumeEnabled = settings.audioResumeEnabled,
                onSaveTextContent = { item, newText -> viewModel.saveEditedTextFile(item, newText) },
                onLoadArchiveImage = { entry ->
                    activeState.archiveContext?.let { ctx ->
                        viewModel.getOrExtractArchiveEntry(ctx.archiveRef, entry)
                    }
                },
                onPreviousMedia = { viewModel.previewPreviousMedia() },
                onNextMedia = { viewModel.previewNextMedia() },
                onSelectMedia = { viewModel.previewMediaAt(it) },
                isFavorite = isPreviewBookmarked,
                isBookmarkedPredicate = isBookmarkedPredicate,
                onToggleFavorite = { item -> viewModel.toggleBookmark(item) },
                isReadingItem = isPreviewInReading,
                onToggleReading = { item -> viewModel.toggleReadingItem(item) },
                onReadingProgressChanged = { item, cur, total -> viewModel.updateReadingProgress(item.uriOrPath, cur, total) },
                onMusicPlayerSettingsChange = { transform -> viewModel.updateMusicPlayerSettings(transform) },
                onNavigateToSettings = {
                    viewModel.closePreviewDialog()
                    viewModel.navigateToDestination(OpenFileDestination.SETTINGS)
                },
                pdfPageWiseZoom = settings.pdfPageWiseZoom,
                onTogglePdfPageWiseZoom = { viewModel.setPdfPageWiseZoom(it) },
                dictionaryEngine = viewModel.dictionaryEngine,
                onPasswordProtect = { viewModel.openPasswordManagementDialog(it) },
                onOpenProperties = { viewModel.openPropertiesSheet(it) },
                onShareFile = { viewModel.shareFileItem(it) },
                onDeleteFile = { item, toTrash -> viewModel.deleteItems(listOf(item), toTrash) },
                onRenameFile = { item, newName -> viewModel.renameItem(item, newName) },
                onClipboardTransfer = { item, move ->
                    viewModel.transferEngine.copyToClipboard(
                        listOf(item),
                        if (move) com.example.core.filesystem.ClipboardMode.CUT
                        else com.example.core.filesystem.ClipboardMode.COPY
                    )
                    viewModel.showStatus(
                        if (move) "Ready to move - open the destination folder and paste"
                        else "Copied - open the destination folder and paste"
                    )
                },
                onOpenContainingFolder = { viewModel.openContainingFolder(it) },
                onImageEdited = { savedFile, overwrote -> viewModel.onEditedImageSaved(savedFile, overwrote) }
            )
        }
    }

    // Multi-Photo Studio Sheet (Convert to PDF, Collage, Stitch, Contact Sheet, Convert, Rotate, Filter, Watermark)
    multiPhotoToolsTargets?.let { photoTargets ->
        MultiPhotoToolsBottomSheet(
            selectedPhotos = photoTargets,
            outputDirectory = viewModel.resolveActiveLocalOutputDir(),
            onLaunchCollage = { photos -> viewModel.openPhotoCollageStudio(photos) },
            onOperationSuccess = { files, summary, openFirst ->
                viewModel.onMultiPhotoOutputSaved(files, summary, openFirst)
            },
            onDismiss = { viewModel.dismissMultiPhotoTools() }
        )
    }

    // Context-aware Audio Tools Bottom Sheet (#38)
    multiAudioToolsTargets?.let { audioTargets ->
        com.example.ui.components.AudioToolsBottomSheet(
            selectedAudio = audioTargets,
            outputDirectory = viewModel.resolveActiveLocalOutputDir(),
            onPlaySelected = { viewModel.playSelectedAudioInOrder(it) },
            onAddToQueue = { viewModel.enqueueSelectedAudio(it) },
            onOpenSummary = { viewModel.openSelectionSummary(it) },
            onOpenExternal = { items -> items.firstOrNull()?.let { viewModel.openWithExternalApp(it, forceChooser = true) } },
            onPlaylistSaved = { file -> viewModel.onPlaylistSaved(file) },
            onTagsUpdated = { summary -> viewModel.onAudioTagsUpdated(summary) },
            onDismiss = { viewModel.dismissMultiAudioTools() }
        )
    }

    // Context-aware Video Tools Bottom Sheet (#38, #51)
    multiVideoToolsTargets?.let { videoTargets ->
        com.example.ui.components.VideoToolsBottomSheet(
            selectedVideos = videoTargets,
            outputDirectory = viewModel.resolveActiveLocalOutputDir(),
            lastExportDirPath = settings.lastAudioExportDir,
            onPlayInSequence = { viewModel.playSelectedVideosInOrder(it) },
            onAddToQueue = { viewModel.enqueueSelectedVideos(it) },
            onStartAudioExtraction = { videos, outputDir, conflict ->
                viewModel.startBatchAudioExtraction(videos, outputDir, conflict)
            },
            onAudioExtracted = { files, summary -> viewModel.onAudioExtracted(files, summary) },
            onOpenSummary = { viewModel.openSelectionSummary(it) },
            onHideWithNoMedia = { viewModel.hideContainingFoldersWithNoMedia(it) },
            onOpenExternal = { items -> items.firstOrNull()?.let { viewModel.openWithExternalApp(it, forceChooser = true) } },
            onPlaylistSaved = { file -> viewModel.onPlaylistSaved(file) },
            onDismiss = { viewModel.dismissMultiVideoTools() }
        )
    }

    audioExtractionProgressState?.let { snap ->
        if (!snap.isMinimized) {
            com.example.ui.components.AudioExtractionProgressDialog(
                snapshot = snap,
                onCancel = { viewModel.cancelAudioExtraction() },
                onMinimize = { viewModel.minimizeAudioExtractionProgress() },
                onDismiss = { viewModel.dismissAudioExtractionProgress() }
            )
        }
    }

    // Aggregated Multi-Select Properties & Media Summary Sheet (#38, #39)
    selectionSummaryTargets?.let { summaryTargets ->
        com.example.ui.components.SelectionSummaryBottomSheet(
            selectedItems = summaryTargets,
            onInspectItem = { item -> viewModel.openPropertiesSheet(item) },
            onDismiss = { viewModel.dismissSelectionSummary() }
        )
    }

    // Full-Screen 20-Layout Photo Collage Studio (launched from multi-photo selection)
    collageStudioPhotos?.let { selectedForCollage ->
        val initialSources = remember(selectedForCollage) { selectedForCollage.toCollagePhotoSources() }
        val siblingPool = remember(browserState.items) {
            browserState.items.filter { com.example.ui.components.isPhotoFileReference(it) }
        }
        PhotoCollageStudioScreen(
            initialPhotos = initialSources,
            suggestedSiblingPhotos = siblingPool,
            outputDirectory = viewModel.resolveActiveLocalOutputDir(),
            onSaved = { savedFile ->
                viewModel.onMultiPhotoOutputSaved(
                    createdFiles = listOf(savedFile),
                    summary = "Saved collage: ${savedFile.name}",
                    openFirstImmediately = true
                )
            },
            onDismiss = { viewModel.dismissPhotoCollageStudio() }
        )
    }

    // Password Protection Management Dialog (Add / Change / Remove password on any file, folder, or PDF)
    passwordDialogState?.let { pwdState ->
        PasswordManagementDialog(
            target = pwdState.target,
            isAlreadyProtected = pwdState.isAlreadyProtected,
            isPdfFile = pwdState.isPdfFile,
            isBusy = pwdState.isBusy,
            errorMessage = pwdState.errorMessage,
            progressFraction = pwdState.progressFraction,
            progressDetail = pwdState.progressDetail,
            onAddPassword = { newPwd, deleteOrig ->
                viewModel.addPasswordToTarget(newPwd, deleteOrig)
            },
            onChangePassword = { curPwd, newPwd ->
                viewModel.changePasswordOnTarget(curPwd, newPwd)
            },
            onRemovePassword = { curPwd ->
                viewModel.removePasswordFromTarget(curPwd)
            },
            onDismiss = { viewModel.dismissPasswordManagementDialog() }
        )
    }

    // Batch Password Protection Dialog (Multi-Select Lock / Unlock)
    batchPasswordDialogState?.let { batchState ->
        BatchPasswordProtectionDialog(
            classification = batchState.classification,
            unsupportedCount = batchState.unsupportedCount,
            onConfirm = { mode, password, deleteSource ->
                viewModel.startBatchPasswordOperation(
                    mode = mode,
                    password = password,
                    deleteSourceAfterSuccess = deleteSource
                )
            },
            onConfirmSingleContainer = { password, containerName, deleteSource ->
                viewModel.startBatchSingleOflockContainer(
                    password = password,
                    containerBaseName = containerName,
                    deleteSourceAfterSuccess = deleteSource
                )
            },
            onDismiss = { viewModel.dismissBatchPasswordDialog() }
        )
    }

    activeLockedManifestSession?.let { manifestSession ->
        com.example.ui.components.LockedContainerBrowserSheet(
            session = manifestSession,
            isBusy = manifestExtractionBusy,
            progressText = manifestExtractionProgressText,
            onPreviewEntry = { entry -> viewModel.openManifestEntry(entry) },
            onExtractSelected = { entries, conflict, destDir ->
                viewModel.extractManifestEntriesToContainerFolder(entries, conflict, destDir)
            },
            onExtractAll = { conflict, destDir ->
                viewModel.extractManifestEntriesToContainerFolder(manifestSession.entries, conflict, destDir)
            },
            onManagePassword = { viewModel.openPasswordDialogForActiveManifest() },
            onCloseAndLock = { viewModel.closeLockedManifestSession() }
        )
    }

    // Batch Password Progress Details Dialog (Per-file summary, errors & skips)
    if (showBatchPasswordDetailsDialog && batchPasswordProgressState != null) {
        BatchPasswordProgressDetailsDialog(
            snapshot = batchPasswordProgressState!!,
            onCancel = { viewModel.cancelBatchPasswordOperation() },
            onDismiss = { showBatchPasswordDetailsDialog = false },
            onClearBanner = { viewModel.dismissBatchPasswordProgress() }
        )
    }

    // Unlock Dialog for `.oflock` Protected Files/Folders and Password-Protected ZIP Archives
    unlockDialogState?.let { uState ->
        val unlockPromptContext = androidx.compose.ui.platform.LocalContext.current
        UnlockProtectedFileDialog(
            file = uState.target,
            isFolderContainer = uState.isFolderContainer,
            isArchive = uState.isArchive,
            isBusy = uState.isBusy,
            errorMessage = uState.errorMessage,
            onUnlockAndOpen = { pwd -> viewModel.unlockAndOpenProtectedTarget(pwd) },
            onUnlockAndOpenWithRemember = { pwd, rememberBio ->
                viewModel.unlockAndOpenProtectedTarget(pwd, rememberForBiometric = rememberBio)
            },
            canUseBiometricUnlock = uState.canUseBiometricUnlock,
            hasSavedBiometricPassword = uState.hasSavedBiometricPassword,
            onUnlockWithBiometric = if (uState.canUseBiometricUnlock && uState.hasSavedBiometricPassword) {
                { viewModel.unlockProtectedTargetWithBiometric(unlockPromptContext) }
            } else null,
            onRemovePasswordPermanently = if (!uState.isArchive && uState.target.providerType == ProviderType.LOCAL) {
                { pwd -> viewModel.decryptProtectedTargetPermanently(pwd) }
            } else null,
            onManagePassword = if (!uState.isArchive && uState.target.providerType == ProviderType.LOCAL) {
                { viewModel.switchUnlockToManagePassword() }
            } else null,
            onDismiss = { viewModel.dismissUnlockDialog() }
        )
    }

    // Customize Folder Bottom Sheet (Color, Icon, Cover Photos)
    val folderToCustomize by viewModel.folderToCustomize.collectAsStateWithLifecycle()
    if (folderToCustomize != null) {
        val targetFolder = folderToCustomize!!
        val folderKey = FolderCustomizationCodec.normalizeKey(targetFolder.uriOrPath)
        CustomizeFolderBottomSheet(
            folder = targetFolder,
            collageStyle = settings.folderCollageStyle,
            currentCustomization = settings.folderCustomizations[folderKey],
            onDismiss = { viewModel.dismissCustomizeFolderSheet() },
            onSave = { updated ->
                viewModel.saveFolderCustomization(targetFolder.uriOrPath, updated)
            }
        )
    }

    // File Properties & Checksums Sheet
    if (propertiesFile != null) {
        val propertiesChecksums by viewModel.propertiesChecksums.collectAsStateWithLifecycle()
        val propertiesChecksumLoading by viewModel.propertiesChecksumLoading.collectAsStateWithLifecycle()
        val propertiesApkInfo by viewModel.propertiesApkInfo.collectAsStateWithLifecycle()
        val isDarkPreviewActive = previewState?.let { ps ->
            val f = ps.currentFile
            val ext = f.extension.lowercase()
            val mime = f.mimeType.lowercase()
            ext in FileCategory.IMAGES.extensions ||
                mime.startsWith("image/") ||
                ps.archiveContext != null ||
                ((com.example.core.media.isAudioFileReference(f) ||
                    com.example.core.media.isVideoFileReference(f)) &&
                    !settings.followGlobalThemeInPlayers) ||
                ext in setOf("cbz", "cbr")
        } == true
        val propertiesSheetContent: @Composable () -> Unit = {
            FilePropertiesModalSheet(
                file = propertiesFile!!,
                checksums = propertiesChecksums,
                isComputingChecksums = propertiesChecksumLoading,
                onComputeFullChecksums = { viewModel.computeFullPropertiesChecksums() },
                apkInfo = propertiesApkInfo,
                onDismiss = { viewModel.closePropertiesSheet() },
                onInstallApk = { apkFile ->
                    val propRef = propertiesFile
                    if (apkFile.exists() && apkFile.isFile) {
                        viewModel.installApkFile(apkFile, fallbackItem = propRef)
                    } else if (propRef != null) {
                        viewModel.installApkItem(propRef)
                    } else {
                        viewModel.showStatus("Install failed: APK file not found")
                    }
                },
                onOpenExternal = { viewModel.openWithExternalApp(it, forceChooser = true) }
            )
        }
        if (isDarkPreviewActive) {
            OpenFileDarkroomTheme(forceSystemBarsDark = false) {
                propertiesSheetContent()
            }
        } else {
            propertiesSheetContent()
        }
    }

    // Modern Material 3 "Open With..." Bottom Sheet
    val openWithFile by viewModel.openWithFile.collectAsStateWithLifecycle()
    if (openWithFile != null) {
        OpenWithBottomSheet(
            file = openWithFile!!,
            currentAction = settings.fileOpenAction,
            onOpenBuiltIn = { item ->
                val archiveExts = FileCategory.ARCHIVES.extensions + setOf("zip", "jar", "7z", "tar", "gz", "xz", "tgz", "txz")
                if (item.extension.lowercase() in archiveExts) {
                    viewModel.inspectArchive(item)
                } else if (viewModel.isApkFile(item)) {
                    viewModel.installApkItem(item, openPropertiesOnFailure = true)
                } else {
                    viewModel.openBuiltInPreview(item)
                }
            },
            onOpenExternal = { item ->
                viewModel.openWithExternalApp(item, forceChooser = true)
            },
            onSetDefaultAction = { action ->
                viewModel.setFileOpenAction(action)
            },
            onDismiss = { viewModel.dismissOpenWith() }
        )
    }

    // "Open as" Category Picker Dialog (#50)
    val openAsFile by viewModel.openAsFile.collectAsStateWithLifecycle()
    if (openAsFile != null) {
        com.example.ui.components.OpenAsCategoryDialog(
            file = openAsFile!!,
            onSelectCategory = { category ->
                viewModel.openAsCategory(openAsFile!!, category)
            },
            onDismiss = { viewModel.dismissOpenAs() }
        )
    }
    val openAsFallback by viewModel.openAsFallbackPrompt.collectAsStateWithLifecycle()
    if (openAsFallback != null) {
        val (fallbackItem, failedCategory) = openAsFallback!!
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.dismissOpenAsFallbackPrompt() },
            title = { Text("No ${failedCategory.label} app found") },
            text = {
                Text("No installed app handles '${failedCategory.label}' files for ${fallbackItem.displayName}. Open using the system chooser (Other / Binary) instead?")
            },
            confirmButton = {
                TextButton(onClick = { viewModel.openAsCategory(fallbackItem, com.example.core.model.OpenAsCategory.OTHER) }) {
                    Text("Open as Other / Binary")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissOpenAsFallbackPrompt() }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Unified Transfer Queue Sheet
    if (showTransferQueueSheet) {
        TransferQueueBottomSheet(
            jobs = transferJobs,
            onPause = { viewModel.transferEngine.pauseJob(it) },
            onResume = { viewModel.transferEngine.resumeJob(it) },
            onCancel = { viewModel.transferEngine.cancelJob(it) },
            onClearFinished = {
                coroutineScope.launch { viewModel.dao.clearFinishedTransferJobs() }
            },
            onDismiss = { showTransferQueueSheet = false }
        )
    }

    // Native In-App GitHub Releases Auto-Update Modal Dialog
    if (showAppUpdateDialog) {
        val rel = appUpdateState.latestRelease
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                if (!appUpdateState.isDownloading) {
                    viewModel.dismissAppUpdateDialog()
                }
            },
            title = {
                Text(
                    text = if (rel != null) "Update Available: ${rel.tagName}" else "App Updates",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (rel != null) {
                        Text(
                            text = "${rel.releaseTitle} • Installed: v${appUpdateState.currentVersionName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Asset: ${rel.apkAssetName} (${com.example.core.model.formatByteSize(rel.apkSizeBytes)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        Text(
                            text = rel.changelog,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            text = appUpdateState.statusMessage ?: "You are running OpenFile v${appUpdateState.currentVersionName}.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (appUpdateState.isDownloading) {
                        Spacer(modifier = Modifier.height(4.dp))
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { appUpdateState.downloadProgressFraction },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading: ${(appUpdateState.downloadProgressFraction * 100).toInt()}% (${com.example.core.model.formatByteSize(appUpdateState.downloadedBytes)} / ${com.example.core.model.formatByteSize(appUpdateState.totalBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (appUpdateState.errorMessage != null) {
                        Text(
                            text = appUpdateState.errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                if (rel != null && appUpdateState.updateAvailable) {
                    androidx.compose.material3.Button(
                        onClick = { viewModel.downloadAndInstallAppUpdate() },
                        enabled = !appUpdateState.isDownloading,
                        modifier = Modifier.testTag("update_dialog_install_button")
                    ) {
                        Text(
                            when {
                                appUpdateState.isDownloading -> "Downloading..."
                                appUpdateState.downloadedApkFile != null -> "Install Now"
                                else -> "Download & Install"
                            }
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissAppUpdateDialog() },
                    enabled = !appUpdateState.isDownloading
                ) {
                    Text("Close")
                }
            }
        )
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScaffoldContent(
    isExpandedTablet: Boolean,
    currentDest: OpenFileDestination,
    customTitleOverride: String? = null,
    currentThemeMode: ThemeMode,
    activeTransferCount: Int,
    activeRunningJob: com.example.core.database.TransferJobEntity? = null,
    undoActionDescription: String?,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onNavigateUp: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onOpenTransferQueue: () -> Unit,
    onRefresh: () -> Unit,
    onTriggerUndo: () -> Unit,
    onDismissUndo: () -> Unit,
    batchPasswordProgress: BatchCryptoProgressSnapshot? = null,
    onCancelBatchPassword: () -> Unit = {},
    onDismissBatchPasswordProgress: () -> Unit = {},
    onOpenBatchPasswordDetails: () -> Unit = {},
    audioExtractionProgress: com.example.core.media.AudioExtractionProgressSnapshot? = null,
    onCancelAudioExtraction: () -> Unit = {},
    onExpandAudioExtraction: () -> Unit = {},
    onDismissAudioExtraction: () -> Unit = {},
    mediaPlaybackController: com.example.core.media.MediaPlaybackController,
    musicPlayerSettings: com.example.core.datastore.MusicPlayerCustomSettings = com.example.core.datastore.MusicPlayerCustomSettings(),
    animationSpeed: Float = 1.0f,
    onExpandMedia: () -> Unit,
    content: @Composable () -> Unit
) {
    val supportsDirectoryRefresh = when (currentDest) {
        OpenFileDestination.INTERNAL_STORAGE,
        OpenFileDestination.DOWNLOADS,
        OpenFileDestination.IMAGES,
        OpenFileDestination.VIDEOS,
        OpenFileDestination.AUDIO,
        OpenFileDestination.DOCUMENTS,
        OpenFileDestination.ARCHIVES,
        OpenFileDestination.RECENT_FILES,
        OpenFileDestination.LARGE_FILES -> true
        else -> false
    }

    // Media Playback State - collect inside MainScaffoldContent for bottomBar access
    val mediaIsPlaying by mediaPlaybackController.isPlayingState.collectAsStateWithLifecycle()
    val mediaCurrentFile by mediaPlaybackController.currentFileState.collectAsStateWithLifecycle()
    
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    navigationIcon = {
                        Row {
                            if (!isExpandedTablet) {
                                IconButton(
                                    onClick = onOpenDrawer,
                                    modifier = Modifier.testTag("top_bar_drawer_button")
                                ) {
                                    Icon(Icons.Filled.Menu, contentDescription = "Open navigation menu")
                                }
                            }
                            if (currentDest != OpenFileDestination.HOME) {
                                IconButton(
                                    onClick = onNavigateUp,
                                    modifier = Modifier.testTag("top_bar_back_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back")
                                }
                            }
                        }
                    },
                    title = {
                        Text(
                            text = customTitleOverride ?: if (currentDest == OpenFileDestination.HOME) "OpenFile" else currentDest.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        // Quick Theme Mode Cycle Button (SYSTEM -> LIGHT -> DARK -> AMOLED) with Material 3 Tonal Container
                        if (currentDest == OpenFileDestination.HOME) {
                            IconButton(
                                onClick = onCycleThemeMode,
                                modifier = Modifier.testTag("top_bar_theme_button")
                            ) {
                                val themeIcon = when (currentThemeMode) {
                                    ThemeMode.LIGHT -> Icons.Filled.LightMode
                                    ThemeMode.DARK -> Icons.Filled.DarkMode
                                    ThemeMode.AMOLED -> Icons.Filled.Contrast
                                    ThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = themeIcon,
                                            contentDescription = "Theme: ${currentThemeMode.name}",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        // Transfer Queue Button with Badge
                        IconButton(
                            onClick = onOpenTransferQueue,
                            modifier = Modifier.testTag("top_bar_transfer_queue_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (activeTransferCount > 0) {
                                        Badge { Text(activeTransferCount.toString()) }
                                    }
                                }
                            ) {
                                TransferQueueToolbarIcon()
                            }
                        }
                        // Directory refresh is only meaningful on file-browser destinations.
                        if (supportsDirectoryRefresh) {
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier.testTag("top_bar_refresh_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Refresh directory")
                            }
                        }
                    }
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            ) {
                if (batchPasswordProgress != null) {
                    BatchPasswordProgressBanner(
                        snapshot = batchPasswordProgress,
                        onCancel = onCancelBatchPassword,
                        onDismiss = onDismissBatchPasswordProgress,
                        onOpenDetails = onOpenBatchPasswordDetails
                    )
                }
                if (audioExtractionProgress != null && audioExtractionProgress.isMinimized) {
                    com.example.ui.components.AudioExtractionProgressBanner(
                        snapshot = audioExtractionProgress,
                        onExpand = onExpandAudioExtraction,
                        onCancel = onCancelAudioExtraction,
                        onDismiss = onDismissAudioExtraction
                    )
                }
                if (activeRunningJob != null) {
                    val frac = if (activeRunningJob.totalBytes > 0L) {
                        (activeRunningJob.transferredBytes.toFloat() / activeRunningJob.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val percentText = if (activeRunningJob.totalBytes > 0L) " (${(frac * 100).toInt()}%)" else ""
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenTransferQueue)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = activeRunningJob.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${com.example.core.model.formatByteSize(activeRunningJob.transferredBytes)}" +
                                        (if (activeRunningJob.totalBytes > 0L) " / ${com.example.core.model.formatByteSize(activeRunningJob.totalBytes)}" else "") +
                                        percentText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            if (activeRunningJob.totalBytes <= 0L) {
                                androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            } else {
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                if (undoActionDescription != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = undoActionDescription,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                TextButton(onClick = onTriggerUndo) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = MaterialTheme.colorScheme.inversePrimary)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("UNDO", color = MaterialTheme.colorScheme.inversePrimary, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = onDismissUndo) {
                                    Text("Dismiss", color = MaterialTheme.colorScheme.inverseOnSurface)
                                }
                            }
                        }
                    }
                }
                // Mini Player for media playback
                if (mediaIsPlaying || mediaCurrentFile != null) {
                    MiniPlayer(
                        controller = mediaPlaybackController,
                        onExpand = onExpandMedia,
                        onDismiss = {
                            mediaPlaybackController.stop()
                        },
                        musicSettings = musicPlayerSettings,
                        animationSpeed = animationSpeed
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            content()
        }
    }
}

@Composable
private fun DestinationRouter(
    currentDest: OpenFileDestination,
    viewModel: OpenFileViewModel,
    browserState: BrowserUiState,
    settings: com.example.core.datastore.AppSettingsState,
    onRequestSafAccess: () -> Unit,
    onRequestSafForPath: (String?) -> Unit
) {
    val hasAllFilesAccess by viewModel.hasAllFilesAccess.collectAsStateWithLifecycle()
    when (currentDest) {
        OpenFileDestination.HOME -> {
            val volumes by viewModel.storageVolumes.collectAsStateWithLifecycle()
            val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
            val readingItems by viewModel.readingItems.collectAsStateWithLifecycle()
            val recentFiles by viewModel.recentFiles.collectAsStateWithLifecycle()
            val networkProfiles by viewModel.networkProfiles.collectAsStateWithLifecycle()
            val ftpState by viewModel.ftpServerState.collectAsStateWithLifecycle()
            val categoryCounts by viewModel.categoryCounts.collectAsStateWithLifecycle()
            val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
            val homeBrowserState by viewModel.browserState.collectAsStateWithLifecycle()
            HomeScreen(
                volumes = volumes,
                bookmarks = bookmarks,
                recentFiles = recentFiles,
                ftpState = ftpState,
                categoryCounts = categoryCounts,
                remoteProfilesCount = networkProfiles.size,
                remoteProfiles = networkProfiles,
                activeRemoteProfileId = homeBrowserState.activeRemoteProfile?.id,
                onRemoteProfileClick = {
                    viewModel.showStatus("Connecting to ${it.displayName}...")
                    viewModel.openRemoteNetworkDirectory(it)
                },
                hasAllFilesAccess = hasAllFilesAccess,
                onRequestAllFilesAccess = { viewModel.requestAllFilesAccessInSettings() },
                onVolumeClick = { vol ->
                    viewModel.openVolumeInBrowser(vol.rootReference)
                },
                onRequestSafAccess = onRequestSafAccess,
                onNavigateDestination = { viewModel.navigateToDestination(it) },
                onBookmarkClick = { bm -> viewModel.openBookmark(bm) },
                onRecentFileClick = { recent -> viewModel.openRecentFile(recent) },
                onOpenAccessFromPc = { viewModel.openNetworkTab(0) },
                onOpenRemoteConnections = { viewModel.openNetworkTab(1) },
                appUpdateState = appUpdateState,
                onOpenUpdateDialog = { viewModel.openAppUpdateDialog() },
                showHiddenFiles = settings.showHiddenFiles,
                homeCategoryOrder = settings.homeCategoryOrder,
                hiddenHomeCategories = settings.hiddenHomeCategories,
                onSaveHomeCategoryLayout = { order, hidden -> viewModel.setHomeCategoryLayout(order, hidden) },
                onResetHomeCategoryLayout = { viewModel.resetHomeCategoryLayout() },
                onClearRecentFiles = { viewModel.clearRecentFiles() },
                onSaveScrollPosition = { key, idx, offset -> viewModel.saveScrollPosition(key, idx, offset) },
                onGetScrollPosition = { key -> viewModel.getScrollPosition(key) },
                readingCount = readingItems.size
            )
        }

        OpenFileDestination.INTERNAL_STORAGE,
        OpenFileDestination.DOWNLOADS,
        OpenFileDestination.IMAGES,
        OpenFileDestination.VIDEOS,
        OpenFileDestination.AUDIO,
        OpenFileDestination.DOCUMENTS,
        OpenFileDestination.ARCHIVES,
        OpenFileDestination.RECENT_FILES,
        OpenFileDestination.LARGE_FILES -> {
            val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
            val readingItems by viewModel.readingItems.collectAsStateWithLifecycle()
            val readingPaths = remember(readingItems) { readingItems.map { it.uriOrPath }.toHashSet() }
            val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
            val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
            val shizukuState by viewModel.shizukuState.collectAsStateWithLifecycle()
            FileBrowserScreen(
                browserState = browserState,
                settings = settings,
                bookmarks = bookmarks,
                clipboard = clipboard,
                hasAllFilesAccess = hasAllFilesAccess,
                onRequestAllFilesAccess = { viewModel.requestAllFilesAccessInSettings() },
                onToggleShowHidden = { viewModel.setShowHiddenFiles(!settings.showHiddenFiles) },
                onRequestSafForPath = onRequestSafForPath,
                shizukuState = shizukuState,
                onRequestShizukuAccess = { viewModel.requestShizukuPermissionOrOpen() },
                onOpenSystemFiles = { viewModel.openInSystemFilesApp() },
                onCrumbClick = { viewModel.openDirectory(it) },
                onFileClick = { viewModel.onFileItemClicked(it) },
                onFileLongClick = { viewModel.toggleSelection(it) },
                onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                onToggleViewMode = { viewModel.setViewMode(it) },
                onChangeSort = { field, order -> viewModel.setSorting(field, order) },
                onCreateFolder = { viewModel.createNewFolder(it) },
                onCreateTextFile = { name, txt -> viewModel.createNewTextFile(name, txt) },
                onRenameItem = { item, newName -> viewModel.renameItem(item, newName) },
                onCopyItems = { items, mode ->
                    viewModel.transferEngine.copyToClipboard(items, mode)
                    viewModel.clearSelection()
                    viewModel.showStatus("${formatPlural(items.size, "item")} added to clipboard")
                },
                onPasteHere = { viewModel.pasteClipboardHere() },
                onClearClipboard = { viewModel.transferEngine.clearClipboard() },
                onDeleteItems = { items, useTrash -> viewModel.deleteItems(items, useTrash) },
                onToggleBookmark = { viewModel.toggleBookmark(it) },
                readingPaths = readingPaths,
                onToggleReading = { viewModel.toggleReadingItem(it) },
                onShareItem = { viewModel.shareFileItem(it) },
                onShareItems = { viewModel.shareFileItems(it) },
                onOpenProperties = { viewModel.openPropertiesSheet(it) },
                onSelectAll = { viewModel.selectAllItems() },
                onClearSelection = { viewModel.clearSelection() },
                onCompressSelected = { name, fmt -> viewModel.createArchiveFromSelection(name, fmt) },
                onCompressSelectedWithPassword = { name, fmt, pwd -> viewModel.createArchiveFromSelection(name, fmt, pwd) },
                onCompressSelectedWithOptions = { name, fmt, pwd, destDir, conflict ->
                    viewModel.createArchiveFromSelection(name, fmt, pwd, destDir, conflict)
                },
                onExtractArchives = { archives, target -> viewModel.extractArchiveSelection(archives, target) },
                onBatchRenameSelected = { base, start, pad, keepExt, newExt, replaceOriginal ->
                    viewModel.batchRenameSelected(base, start, pad, keepExt, newExt, replaceOriginal)
                },
                onPasswordProtect = { viewModel.openPasswordManagementDialog(it) },
                onBatchPasswordProtect = { viewModel.openBatchPasswordDialog(it) },
                onToggleNoMedia = { viewModel.toggleFolderMediaVisibility(it) },
                onCustomizeFolder = { viewModel.openCustomizeFolderSheet(it) },
                onExtractArchive = { archiveRef, entries -> viewModel.extractArchiveToFolder(archiveRef, entries) },
                onCloseArchiveInspector = { viewModel.navigateUpInBrowser() },
                onDownloadRemoteItem = { viewModel.downloadRemoteItemToDownloads(it) },
                onOpenWithExternal = { viewModel.requestOpenWith(it) },
                onOpenAs = { viewModel.requestOpenAs(it) },
                onOpenSelectionSummary = { items -> viewModel.openSelectionSummary(items) },
                onQuickPreview = { viewModel.openBuiltInPreview(it) },
                onOpenParentFolder = { viewModel.openContainingFolder(it) },
                onOpenLocalRoot = { viewModel.navigateToDestination(OpenFileDestination.INTERNAL_STORAGE) },
                onPreviewArchiveEntry = { ref, entry -> viewModel.previewArchiveEntry(ref, entry) },
                onOpenArchiveSubFolder = { viewModel.openArchiveSubFolder(it) },
                onViewArchive = { viewModel.inspectArchive(it) },
                onClearRecentFiles = { viewModel.clearRecentFiles() },
                onRecentFilterChange = { viewModel.setRecentFilesFilter(it) },
                onRefreshRecentFiles = { viewModel.refreshRecentFiles() },
                onPullToRefresh = { viewModel.pullToRefreshCurrentDirectory() },
                onToggleCategoryFolderView = { viewModel.setCategoryFolderViewMode(it) },
                onNavigateUpCategoryFolder = { viewModel.closeCategoryFolder() },
                onSaveScrollPosition = { key, idx, offset -> viewModel.saveScrollPosition(key, idx, offset) },
                onGetScrollPosition = { key -> viewModel.getScrollPosition(key) },
                onToggleRecursiveSearch = { viewModel.setIncludeSubfoldersInSearch(it) },
                searchHistory = searchHistory,
                onSearchSubmit = { viewModel.submitSearchQuery(it) },
                onRemoveSearchHistoryItem = { viewModel.removeSearchHistoryItem(it) },
                onClearSearchHistory = { viewModel.clearSearchHistory() },
                onOpenMultiPhotoTools = { photos -> viewModel.openMultiPhotoTools(photos) },
                onOpenMultiAudioTools = { tracks -> viewModel.openMultiAudioTools(tracks) },
                onOpenMultiVideoTools = { videos -> viewModel.openMultiVideoTools(videos) },
                onGridCellSizeChange = { sizeDp -> viewModel.setGridCellSizeDp(sizeDp) }
            )
        }

        OpenFileDestination.STORAGE_ANALYSIS -> {
            val analysisReport by viewModel.analysisReport.collectAsStateWithLifecycle()
            val isAnalyzing by viewModel.isAnalyzingStorage.collectAsStateWithLifecycle()
            val analysisProgress by viewModel.analysisProgressText.collectAsStateWithLifecycle()
            val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
            val readingItems by viewModel.readingItems.collectAsStateWithLifecycle()
            val readingPaths = remember(readingItems) { readingItems.map { it.uriOrPath }.toHashSet() }
            val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
            val analysisVolumes by viewModel.storageVolumes.collectAsStateWithLifecycle()
            val analysisTarget by viewModel.analysisTargetRoot.collectAsStateWithLifecycle()
            StorageAnalysisScreen(
                report = analysisReport,
                volumes = analysisVolumes,
                activeRootPath = analysisTarget?.absolutePath,
                isScanning = isAnalyzing,
                progressText = analysisProgress,
                settings = settings,
                bookmarks = bookmarks,
                clipboard = clipboard,
                onRefreshScan = { customDir ->
                    // null = rescan whichever storage is currently selected
                    if (customDir != null) viewModel.runStorageAnalysis(customDir) else viewModel.runStorageAnalysis()
                },
                onCancelScan = { viewModel.cancelStorageAnalysis() },
                onOpenFileOrDirectory = { ref ->
                    if (ref.isDirectory) {
                        viewModel.navigateToDestination(OpenFileDestination.INTERNAL_STORAGE)
                        viewModel.openDirectory(ref)
                    } else {
                        viewModel.onFileItemClicked(ref)
                    }
                },
                onDeleteDuplicateFile = { dupRef ->
                    val isSecondary = dupRef.uriOrPath.startsWith("/storage/") && !dupRef.uriOrPath.startsWith("/storage/emulated")
                    viewModel.deleteItems(listOf(dupRef), moveToTrash = settings.moveToTrashByDefault && !isSecondary)
                },
                onRenameItem = { item, newName -> viewModel.renameItem(item, newName) },
                onCopyItems = { items, mode ->
                    viewModel.transferEngine.copyToClipboard(items, mode)
                    viewModel.showStatus("${formatPlural(items.size, "item")} added to clipboard — choose destination folder to paste")
                },
                onClearClipboard = { viewModel.transferEngine.clearClipboard() },
                onNavigateToStorageForPaste = {
                    viewModel.navigateToDestination(OpenFileDestination.INTERNAL_STORAGE)
                },
                onDeleteItems = { items, useTrash -> viewModel.deleteItems(items, useTrash) },
                onToggleBookmark = { viewModel.toggleBookmark(it) },
                onShareItem = { viewModel.shareFileItem(it) },
                onShareItems = { viewModel.shareFileItems(it) },
                onOpenProperties = { viewModel.openPropertiesSheet(it) },
                onOpenParentFolder = { viewModel.openContainingFolder(it) },
                onOpenWithExternal = { viewModel.requestOpenWith(it) },
                onOpenAs = { viewModel.requestOpenAs(it) },
                onOpenSelectionSummary = { items -> viewModel.openSelectionSummary(items) },
                onQuickPreview = { viewModel.openBuiltInPreview(it) },
                onCompressItems = { items, name, fmt ->
                    viewModel.createArchiveFromItems(items, name, fmt)
                },
                onOpenMultiPhotoTools = { photos -> viewModel.openMultiPhotoTools(photos) }
            )
        }

        OpenFileDestination.APPLICATIONS -> {
            val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
            val includeSystemApps by viewModel.includeSystemApps.collectAsStateWithLifecycle()
            val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
            val appApkExportProgress by viewModel.appApkExportProgress.collectAsStateWithLifecycle()
            ApplicationsScreen(
                apps = installedApps,
                includeSystemApps = includeSystemApps,
                isLoading = isLoadingApps,
                onToggleSystemApps = { viewModel.loadApplications(it) },
                onLaunchApp = { pkg ->
                    viewModel.appManager.launchApp(pkg)
                        .onFailure { viewModel.showStatus(it.message ?: "Unable to launch app") }
                },
                onOpenAppInfo = { pkg ->
                    viewModel.appManager.openSystemAppInfo(pkg)
                },
                onShareApk = { apkFile ->
                    viewModel.appManager.shareApkOrFile(apkFile)
                        .onFailure { viewModel.showStatus("Cannot share APK: ${it.message}") }
                },
                onExportApks = { appsToExport, folder, conflict -> viewModel.exportAppApks(appsToExport, folder, conflict) },
                lastBackupDirPath = settings.lastApkBackupDir,
                exportProgress = appApkExportProgress,
                onCancelExport = { viewModel.cancelAppApkExport() },
                pullToRefreshEnabled = settings.pullToRefreshEnabled
            )
        }

        OpenFileDestination.READING -> {
            val readingItems by viewModel.readingItems.collectAsStateWithLifecycle()
            ReadingListScreen(
                items = readingItems,
                onOpenItem = { viewModel.openReadingItem(it) },
                onAddDocumentUri = { viewModel.addReadingItemFromUri(it) },
                onBrowseStorage = { viewModel.navigateToDestination(OpenFileDestination.INTERNAL_STORAGE) },
                onToggleCompleted = { viewModel.toggleReadingCompleted(it) },
                onRemoveItem = { viewModel.removeReadingItem(it) }
            )
        }

        OpenFileDestination.BOOKMARKS -> {
            val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
            val volumes by viewModel.storageVolumes.collectAsStateWithLifecycle()
            BookmarksScreen(
                bookmarks = bookmarks,
                onOpenBookmark = { bm -> viewModel.openBookmark(bm) },
                onRenameBookmark = { bm, title -> viewModel.renameBookmark(bm, title) },
                onDeleteBookmark = { bm -> viewModel.deleteBookmark(bm) },
                onAddFavoriteDirectory = { path, title -> viewModel.addFavoriteDirectory(path, title) },
                onNavigateToStorage = { viewModel.navigateToDestination(OpenFileDestination.INTERNAL_STORAGE) },
                availableVolumes = volumes,
                onCopyBookmarks = { items, mode -> viewModel.copyBookmarksToClipboard(items, mode) },
                onShareBookmarks = { items -> viewModel.shareBookmarks(items) },
                onOpenBookmarkProperties = { bm -> viewModel.openBookmarkProperties(bm) },
                onOpenBookmarkParentFolder = { bm -> viewModel.openBookmarkParentFolder(bm) },
                onDeleteBookmarksFromDisk = { items, useTrash -> viewModel.deleteBookmarksFromStorage(items, useTrash) },
                onRenameBookmarkOnDisk = { bm, newName -> viewModel.renameBookmarkOnStorage(bm, newName) },
                onOpenWithBookmark = { bm ->
                    viewModel.requestOpenWith(
                        FileReference(
                            providerType = runCatching { ProviderType.valueOf(bm.providerType) }.getOrDefault(ProviderType.LOCAL),
                            uriOrPath = bm.uriOrPath,
                            displayName = bm.title,
                            parentUriOrPath = File(bm.uriOrPath).parent,
                            isDirectory = bm.isDirectory,
                            sizeBytes = if (!bm.isDirectory) File(bm.uriOrPath).length() else 0L,
                            lastModifiedEpochMs = File(bm.uriOrPath).lastModified(),
                            mimeType = bm.mimeType
                        )
                    )
                },
                onOpenAsBookmark = { bm ->
                    viewModel.requestOpenAs(
                        FileReference(
                            providerType = runCatching { ProviderType.valueOf(bm.providerType) }.getOrDefault(ProviderType.LOCAL),
                            uriOrPath = bm.uriOrPath,
                            displayName = bm.title,
                            parentUriOrPath = File(bm.uriOrPath).parent,
                            isDirectory = bm.isDirectory,
                            sizeBytes = if (!bm.isDirectory) File(bm.uriOrPath).length() else 0L,
                            lastModifiedEpochMs = File(bm.uriOrPath).lastModified(),
                            mimeType = bm.mimeType
                        )
                    )
                },
                onOpenBookmarkSummary = { items ->
                    viewModel.openSelectionSummary(
                        items.map { bm ->
                            FileReference(
                                providerType = runCatching { ProviderType.valueOf(bm.providerType) }.getOrDefault(ProviderType.LOCAL),
                                uriOrPath = bm.uriOrPath,
                                displayName = bm.title,
                                parentUriOrPath = File(bm.uriOrPath).parent,
                                isDirectory = bm.isDirectory,
                                sizeBytes = if (!bm.isDirectory) File(bm.uriOrPath).length() else 0L,
                                lastModifiedEpochMs = File(bm.uriOrPath).lastModified(),
                                mimeType = bm.mimeType
                            )
                        }
                    )
                },
                showThumbnails = settings.showThumbnails,
                showPdfThumbnails = settings.pdfThumbnailsEnabled,
                preserveThumbnailsInSelection = settings.preserveThumbnailsInSelection,
                selectionBarSwipeUpAction = settings.selectionBarSwipeUpAction,
                confirmBeforeDelete = settings.confirmBeforeDelete,
                moveToTrashByDefault = settings.moveToTrashByDefault
            )
        }

        OpenFileDestination.TRASH -> {
            val trashItems by viewModel.trashItems.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            TrashScreen(
                trashItems = trashItems,
                onRestoreItem = { item ->
                    scope.launch {
                        viewModel.transferEngine.restoreTrashItemsById(listOf(item.id))
                            .onSuccess { viewModel.showStatus(it) }
                            .onFailure { viewModel.showStatus("Restore failed: ${it.message}") }
                    }
                },
                onDeletePermanently = { item ->
                    scope.launch {
                        viewModel.transferEngine.permanentlyDeleteTrashItem(item)
                            .onSuccess { viewModel.showStatus("Permanently deleted '${item.displayName}'") }
                            .onFailure { viewModel.showStatus(it.message ?: "Failed to delete '${item.displayName}'") }
                    }
                },
                onEmptyTrash = {
                    scope.launch {
                        viewModel.transferEngine.emptyTrash()
                            .onSuccess { viewModel.showStatus("Emptied Trash") }
                            .onFailure { viewModel.showStatus(it.message ?: "Failed to empty Trash") }
                    }
                }
            )
        }

        OpenFileDestination.NETWORK -> {
            val ftpState by viewModel.ftpServerState.collectAsStateWithLifecycle()
            val networkProfiles by viewModel.networkProfiles.collectAsStateWithLifecycle()
            val discoveredHosts by viewModel.discoveredLanHosts.collectAsStateWithLifecycle()
            val isScanningLan by viewModel.isScanningLan.collectAsStateWithLifecycle()
            val sshHostKeyPrompt by viewModel.sshHostKeyPrompt.collectAsStateWithLifecycle()
            val selectedNetworkTab by viewModel.selectedNetworkTab.collectAsStateWithLifecycle()
            NetworkScreen(
                ftpState = ftpState,
                settings = settings,
                profiles = networkProfiles,
                discoveredHosts = discoveredHosts,
                isScanningLan = isScanningLan,
                sshHostKeyPrompt = sshHostKeyPrompt,
                onStartFtpServer = { pass -> viewModel.startLocalFtpServer(pass) },
                onStopFtpServer = { viewModel.stopLocalFtpServer() },
                onUpdateFtpConfig = { port, pStart, pEnd, user, anon, write, tls, timeout, root ->
                    viewModel.saveFtpServerConfig(
                        port = port,
                        passiveStart = pStart,
                        passiveEnd = pEnd,
                        username = user,
                        anonymousAllowed = anon,
                        allowWrite = write,
                        useTls = tls,
                        idleTimeoutMinutes = timeout,
                        rootPath = root,
                        showConfirmation = false
                    )
                },
                onSaveFtpConfig = { port, pStart, pEnd, user, pass, anon, write, tls, timeout, root ->
                    viewModel.saveFtpServerConfig(
                        port = port,
                        passiveStart = pStart,
                        passiveEnd = pEnd,
                        username = user,
                        passwordPlain = pass,
                        anonymousAllowed = anon,
                        allowWrite = write,
                        useTls = tls,
                        idleTimeoutMinutes = timeout,
                        rootPath = root,
                        showConfirmation = true
                    )
                    if (ftpState.isRunning) {
                        viewModel.startLocalFtpServer(pass)
                    }
                },
                onSaveProfile = { name, proto, host, port, user, secret, path, share, anon, pasv ->
                    viewModel.saveNetworkProfile(name, proto, host, port, user, secret, path, share, anon, pasv)
                },
                onConnectDiscoveredHost = { name, proto, host, port, user, secret, path, share, anon, pasv ->
                    viewModel.saveNetworkProfile(
                        displayName = name,
                        protocol = proto,
                        host = host,
                        port = port,
                        username = user,
                        passwordOrPrivateKey = secret,
                        remoteInitialPath = path,
                        shareName = share,
                        isAnonymous = anon,
                        usePassiveMode = pasv,
                        connectImmediately = true
                    )
                },
                onDeleteProfile = { viewModel.deleteNetworkProfile(it) },
                onConnectProfile = { viewModel.openRemoteNetworkDirectory(it) },
                onScanLan = { viewModel.scanLanForServers() },
                onTrustSshHostKey = { viewModel.trustAndPinSshHostKey(it) },
                onDismissSshPrompt = { viewModel.dismissSshHostKeyPrompt() },
                initialTab = selectedNetworkTab,
                savedFtpPassword = produceState(initialValue = "", key1 = settings.ftpSecretAlias) {
                    value = withContext(Dispatchers.IO) { viewModel.getSavedFtpPassword() }
                }.value
            )
        }

        OpenFileDestination.SETTINGS -> {
            val networkProfiles by viewModel.networkProfiles.collectAsStateWithLifecycle()
            val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
            val dictionaryStatus by viewModel.dictionaryEngine.status.collectAsStateWithLifecycle()
            val vaultCount by produceState(
                initialValue = 0,
                networkProfiles,
                settings
            ) {
                value = withContext(Dispatchers.IO) {
                    viewModel.credentialVault.countStoredSecrets()
                }
            }
            SettingsScreen(
                settings = settings,
                storedVaultSecretsCount = vaultCount,
                onThemeModeChange = { mode ->
                    viewModel.setThemeMode(mode)
                    val modeLabel = when (mode) {
                        ThemeMode.SYSTEM -> "System Default"
                        ThemeMode.LIGHT -> "Light Theme"
                        ThemeMode.DARK -> "Dark Theme"
                        ThemeMode.AMOLED -> "Pure Black (AMOLED)"
                    }
                    viewModel.showStatus("Color Mode: $modeLabel")
                },
                onThemePresetChange = { preset ->
                    viewModel.setAppThemePreset(preset)
                    viewModel.showStatus("App Theme: ${preset.label}")
                },
                onAppIconChange = { icon ->
                    viewModel.setAppIcon(icon)
                },
                onDynamicColorChange = { viewModel.setDynamicColor(it) },
                onViewModeChange = { viewModel.setViewMode(it) },
                onShowThumbnailsChange = { viewModel.setShowThumbnails(it) },
                onPreserveThumbnailsInSelectionChange = { viewModel.setPreserveThumbnailsInSelection(it) },
                onResetGridCellSize = { viewModel.resetGridCellSizeDp() },
                onPdfThumbnailsEnabledChange = { viewModel.setPdfThumbnailsEnabled(it) },
                onAutoEnableEmbeddedSubtitlesChange = { viewModel.setAutoEnableEmbeddedSubtitles(it) },
                onPersistSubtitleStateChange = { viewModel.setPersistSubtitleState(it) },
                onRichVideoCardsChange = { viewModel.setRichVideoCards(it) },
                onAudioResumeEnabledChange = { viewModel.setAudioResumeEnabled(it) },
                onGesturesEnabledChange = { viewModel.setGesturesEnabled(it) },
                onPullToRefreshEnabledChange = { viewModel.setPullToRefreshEnabled(it) },
                onImageSwipeDownActionChange = { viewModel.setImageSwipeDownAction(it) },
                onImageBarSwipeUpActionChange = { viewModel.setImageBarSwipeUpAction(it) },
                onSelectionBarSwipeUpActionChange = { viewModel.setSelectionBarSwipeUpAction(it) },
                onBiometricUnlockEnabledChange = { viewModel.setBiometricUnlockEnabled(it) },
                onRevokeBiometricUnlocks = { viewModel.revokeAllBiometricUnlocks() },
                onFolderCollagePreviewsChange = { viewModel.setFolderCollagePreviews(it) },
                onFolderCollageStyleChange = { viewModel.setFolderCollageStyle(it) },
                onAnimatedVideoThumbnailsChange = { viewModel.setAnimatedVideoThumbnails(it) },
                onTranslucentQueueSheetsChange = { viewModel.setTranslucentQueueSheets(it) },
                onFollowGlobalThemeInPlayersChange = { viewModel.setFollowGlobalThemeInPlayers(it) },
                onPlayerSheetTransparencyChange = { viewModel.setPlayerSheetTransparency(it) },
                onAnimationSpeedChange = { viewModel.setAnimationSpeed(it) },
                onKeepSystemStatusBarUntouchedChange = { viewModel.setKeepSystemStatusBarUntouched(it) },
                onShowHiddenChange = { viewModel.setShowHiddenFiles(it) },
                onAutoClearCacheChange = { viewModel.setAutoClearCacheOnExit(it) },
                onClearCache = { viewModel.clearAppCache() },
                onConfirmDeleteChange = { viewModel.setConfirmBeforeDelete(it) },
                onMoveToTrashChange = { viewModel.setMoveToTrashByDefault(it) },
                onVerifyChecksumChange = { viewModel.setVerifyChecksumAfterTransfer(it) },
                onClearPrivacyData = { purgeVault -> viewModel.clearAllPrivacyHistoryAndCredentials(purgeVault) },
                onMountSafFolder = onRequestSafAccess,
                appUpdateState = appUpdateState,
                onAutoCheckUpdatesChange = { viewModel.setAutoCheckUpdates(it) },
                onCheckForUpdatesNow = { viewModel.checkForAppUpdates(manualUserTrigger = true) },
                onDownloadAndInstallUpdate = { viewModel.downloadAndInstallAppUpdate() },
                onOpenReleasesInBrowser = { viewModel.appUpdateEngine.openReleasesPageInBrowser() },
                onFileOpenActionChange = { viewModel.setFileOpenAction(it) },
                onStartupLocationModeChange = { viewModel.setStartupLocationMode(it) },
                onCustomStartupFolderPathChange = { viewModel.setCustomStartupFolderPath(it) },
                currentBrowsingPath = browserState.currentDirectory?.takeIf {
                    it.providerType == ProviderType.LOCAL && !it.uriOrPath.startsWith("content://")
                }?.uriOrPath,
                onCategoryFolderViewModeChange = { viewModel.setCategoryFolderViewMode(it) },
                onMusicPlayerSettingsChange = { transform -> viewModel.updateMusicPlayerSettings(transform) },
                dictionaryStatus = dictionaryStatus,
                onDownloadOfflineDictionary = { viewModel.downloadOfflineDictionary() },
                onDeleteOfflineDictionary = { viewModel.deleteOfflineDictionary() },
                onPdfPageWiseZoomChange = { viewModel.setPdfPageWiseZoom(it) },
                shizukuState = viewModel.shizukuState.collectAsStateWithLifecycle().value,
                onRequestShizukuAccess = { viewModel.requestShizukuPermissionOrOpen() }
            )
        }
    }
}

/**
 * Compact transfer-queue icon (horizontal transfer arrows paired with queue lines) (#33)
 * so it isn't mistaken for sorting or vertical upload/download indicators.
 */
@Composable
private fun TransferQueueToolbarIcon() {
    val tint = androidx.compose.material3.LocalContentColor.current
    androidx.compose.foundation.Canvas(
        modifier = Modifier
            .size(22.dp)
            .semantics { contentDescription = "Transfer queue" }
            .testTag("transfer_queue_icon")
    ) {
        val w = size.width
        val h = size.height
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
            width = 1.9.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
            join = androidx.compose.ui.graphics.StrokeJoin.Round
        )
        // Top queue line
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.24f),
            end = androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.24f),
            strokeWidth = stroke.width,
            cap = stroke.cap
        )
        // Middle queue line
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.48f),
            end = androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.48f),
            strokeWidth = stroke.width,
            cap = stroke.cap
        )
        // Bottom queue line
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.72f),
            end = androidx.compose.ui.geometry.Offset(w * 0.40f, h * 0.72f),
            strokeWidth = stroke.width,
            cap = stroke.cap
        )
        // Right-pointing transfer arrow
        val arrowY = h * 0.66f
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.54f, arrowY),
            end = androidx.compose.ui.geometry.Offset(w * 0.88f, arrowY),
            strokeWidth = stroke.width,
            cap = stroke.cap
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.75f, arrowY - h * 0.14f),
            end = androidx.compose.ui.geometry.Offset(w * 0.88f, arrowY),
            strokeWidth = stroke.width,
            cap = stroke.cap
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.75f, arrowY + h * 0.14f),
            end = androidx.compose.ui.geometry.Offset(w * 0.88f, arrowY),
            strokeWidth = stroke.width,
            cap = stroke.cap
        )
        // Small return arrow on top-right
        val topArrowY = h * 0.34f
        drawLine(
            color = tint.copy(alpha = 0.75f),
            start = androidx.compose.ui.geometry.Offset(w * 0.88f, topArrowY),
            end = androidx.compose.ui.geometry.Offset(w * 0.66f, topArrowY),
            strokeWidth = (1.6.dp).toPx(),
            cap = stroke.cap
        )
        drawLine(
            color = tint.copy(alpha = 0.75f),
            start = androidx.compose.ui.geometry.Offset(w * 0.76f, topArrowY - h * 0.11f),
            end = androidx.compose.ui.geometry.Offset(w * 0.66f, topArrowY),
            strokeWidth = (1.6.dp).toPx(),
            cap = stroke.cap
        )
    }
}
