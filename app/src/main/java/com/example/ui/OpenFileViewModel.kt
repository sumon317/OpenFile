package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.apps.ApkInstallSessionReceiver
import com.example.core.apps.AppApkExportProgress
import com.example.core.apps.AppManagerEngine
import com.example.core.archive.ArchiveCreationFormat
import com.example.core.archive.ArchiveEngine
import com.example.core.archive.ArchiveEntryItem
import com.example.core.database.BookmarkEntity
import com.example.core.database.NetworkProfileEntity
import com.example.core.database.OpenFileDatabase
import com.example.core.database.ReadingItemEntity
import com.example.core.database.RecentFileEntity
import com.example.core.database.SafGrantEntity
import com.example.core.database.SearchHistoryHelper
import com.example.core.database.SearchQueryEntity
import com.example.core.database.TransferJobEntity
import com.example.core.database.TrashItemEntity
import com.example.core.database.isReadingListEligible
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.FolderCollageStyle
import com.example.core.datastore.FolderCustomization
import com.example.core.datastore.FolderCustomizationCodec
import com.example.core.datastore.CategoryFolderViewMode
import com.example.core.datastore.FileOpenAction
import com.example.core.datastore.MusicPlayerCustomSettings
import com.example.core.datastore.SettingsDataStore
import com.example.core.media.FolderCollageCache
import com.example.core.filesystem.ChecksumAndDuplicateEngine
import com.example.core.filesystem.ArchiveProgressTracker
import com.example.core.filesystem.BatchRenameEngine
import com.example.core.filesystem.BatchRenameRequest
import com.example.core.filesystem.ClipboardMode
import com.example.core.filesystem.ClipboardState
import com.example.core.filesystem.ConflictPromptRequest
import com.example.core.filesystem.FileChecksums
import com.example.core.filesystem.FileSortAndFilterEngine
import com.example.core.filesystem.MediaVisibilityEngine
import com.example.core.filesystem.NaturalOrderComparator
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.filesystem.MediaStoreProvider
import com.example.core.filesystem.RecentFilesEngine
import com.example.core.filesystem.RecentFilesFilter
import com.example.core.filesystem.RecursiveFileSearchEngine
import com.example.core.filesystem.RootFileSystemProvider
import com.example.core.filesystem.SafDocumentProvider
import com.example.core.shizuku.ShizukuFileSystemProvider
import com.example.core.shizuku.ShizukuManager
import com.example.core.shizuku.ShizukuState
import com.example.core.shizuku.ShizukuStatus
import com.example.core.filesystem.TransferQueueEngine
import com.example.core.filesystem.TransferNotificationService
import com.example.core.filesystem.UndoActionRecord
import com.example.core.model.ApkArchiveInfo
import com.example.core.model.ConflictResolution
import com.example.core.model.formatPlural
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.InstalledAppInfo
import com.example.core.model.ProviderType
import com.example.core.model.SortField
import com.example.core.model.SortOrder
import com.example.core.model.StorageAnalysisReport
import com.example.core.model.StorageVolumeInfo
import com.example.core.model.ViewMode
import com.example.core.network.DiscoveredLanHost
import com.example.core.media.MediaPlaybackController
import com.example.core.media.MultiMediaSummaryEngine
import com.example.core.media.isAudioFileReference
import com.example.core.media.isPlaylistFileReference
import com.example.core.media.isVideoFileReference
import com.example.core.network.FtpServerEngine
import com.example.core.network.FtpServerForegroundService
import com.example.core.network.FtpServerRuntimeState
import com.example.core.network.LanMdnsDiscovery
import com.example.core.dictionary.DictionaryEngine
import com.example.core.network.RemoteNetworkClients
import com.example.core.network.SshHostKeyVerificationRequiredException
import com.example.core.network.isAuthenticationFailureMessage
import com.example.core.security.BatchCryptoItemIssue
import com.example.core.security.BatchCryptoMode
import com.example.core.security.BatchCryptoProgressSnapshot
import com.example.core.security.BatchSelectionClassification
import com.example.core.security.BiometricUnlockVault
import com.example.core.security.FilePasswordEngine
import com.example.core.security.LockedContainerDataSource
import com.example.core.security.LockedStreamSessionRegistry
import com.example.core.security.KeystoreCredentialVault
import com.example.core.security.WrongPasswordException
import com.example.core.storage.StorageAnalyzerEngine
import com.example.core.update.AppUpdateEngine
import com.example.core.update.AppUpdateUiState
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class BrowserUiState(
    val currentDirectory: FileReference? = null,
    val breadcrumbs: List<FileReference> = emptyList(),
    val items: List<FileReference> = emptyList(),
    val selectedUris: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val includeSubfoldersInSearch: Boolean = true,
    val recursiveSearchResults: List<FileReference>? = null,
    val isSearchingRecursively: Boolean = false,
    val activeCategoryFilter: FileCategory? = null,
    val recentFilesFilter: RecentFilesFilter = RecentFilesFilter.ALL,
    val categoryFolderViewMode: CategoryFolderViewMode = CategoryFolderViewMode.ALL_FILES,
    val activeCategoryFolder: FileReference? = null,
    val inspectArchiveFile: FileReference? = null,
    val archiveEntries: List<ArchiveEntryItem> = emptyList(),
    val archiveSubPath: String = "",
    val activeRemoteProfile: NetworkProfileEntity? = null,
    val currentSortField: SortField = SortField.NAME,
    val currentSortOrder: SortOrder = SortOrder.ASCENDING
) {
    val isMultiSelectActive: Boolean get() = selectedUris.isNotEmpty()
}

data class SshHostKeyPrompt(
    val profile: NetworkProfileEntity,
    val keyType: String,
    val sha256Fingerprint: String,
    val isMismatchWarning: Boolean
)

data class ArchiveImagePreviewContext(
    val archiveRef: FileReference,
    val imageEntries: List<ArchiveEntryItem>,
    val initialIndex: Int
)

data class FilePreviewState(
    val currentFile: FileReference,
    val siblingImages: List<FileReference> = emptyList(),
    val initialImageIndex: Int = 0,
    val archiveContext: ArchiveImagePreviewContext? = null,
    val siblingMedia: List<FileReference> = emptyList(),
    val initialMediaIndex: Int = 0
)

data class PasswordDialogState(
    val target: FileReference,
    val isAlreadyProtected: Boolean,
    val isPdfFile: Boolean,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val progressFraction: Float? = null,
    val progressDetail: String? = null
)

data class BatchPasswordDialogState(
    val items: List<FileReference>,
    val localFiles: List<File>,
    val classification: BatchSelectionClassification,
    val unsupportedCount: Int = 0
)

data class UnlockDialogState(
    val target: FileReference,
    val isFolderContainer: Boolean,
    val isArchive: Boolean,
    val isMultiEntryContainer: Boolean = false,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val canUseBiometricUnlock: Boolean = false,
    val hasSavedBiometricPassword: Boolean = false
)

class OpenFileViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    val database = OpenFileDatabase.getInstance(context)
    val dao = database.dao()
    val settingsStore = SettingsDataStore(context)
    val credentialVault = KeystoreCredentialVault(context)

    val localProvider = LocalFileSystemProvider(context)
    val safProvider = SafDocumentProvider(context)
    val rootProvider = RootFileSystemProvider(context)
    val shizukuManager = ShizukuManager(context)
    val shizukuProvider = ShizukuFileSystemProvider(context, shizukuManager)
    val shizukuState: StateFlow<ShizukuState> = shizukuManager.state
    val mediaStoreProvider = MediaStoreProvider(context, localProvider)
    val transferEngine = TransferQueueEngine(context, dao, localProvider, safProvider, viewModelScope, credentialVault, shizukuProvider, rootProvider)
    val storageAnalyzer = StorageAnalyzerEngine(localProvider, safProvider, shizukuProvider, rootProvider)
    val appManager = AppManagerEngine(context, localProvider)
    val appUpdateEngine = AppUpdateEngine(context)
    val mediaPlaybackController = MediaPlaybackController(context, viewModelScope)
    val dictionaryEngine = DictionaryEngine(context)

    // In-App GitHub Releases Auto-Update State
    private val _appUpdateState = MutableStateFlow(
        run {
            val (vName, vCode) = appUpdateEngine.getCurrentVersionInfo()
            AppUpdateUiState(currentVersionName = vName, currentVersionCode = vCode)
        }
    )
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()

    private val _showAppUpdateDialog = MutableStateFlow(false)
    val showAppUpdateDialog: StateFlow<Boolean> = _showAppUpdateDialog.asStateFlow()
    private var updateDownloadJob: Job? = null

    // Navigation state
    private val _currentDestination = MutableStateFlow(OpenFileDestination.HOME)
    val currentDestination: StateFlow<OpenFileDestination> = _currentDestination.asStateFlow()

    // Global feedback message (Toast / Snackbar)
    private val _statusMessage = MutableStateFlow<Pair<Long, String>?>(null)
    val statusMessage: StateFlow<Pair<Long, String>?> = _statusMessage.asStateFlow()

    // Persistent scroll positions per directory / category / screen key
    private val scrollPositions = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>()
    private val lastKnownReadingProgress = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Int>>()

    fun saveScrollPosition(key: String, index: Int, offset: Int) {
        if (index >= 0) {
            scrollPositions[key] = index to offset
        }
    }

    fun getScrollPosition(key: String): Pair<Int, Int> {
        return scrollPositions[key] ?: (0 to 0)
    }

    // Reactive streams from Room & DataStore (pre-warmed with cached theme to eliminate startup flash)
    private val _settings = MutableStateFlow(
        AppSettingsState(
            themeMode = settingsStore.getInitialThemeMode(),
            appThemePreset = settingsStore.getInitialAppThemePreset(),
            useDynamicColor = settingsStore.getInitialDynamicColor()
        )
    )
    val settings: StateFlow<AppSettingsState> = _settings.asStateFlow()

    val bookmarks: StateFlow<List<BookmarkEntity>> = dao.observeBookmarks().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val readingItems: StateFlow<List<ReadingItemEntity>> = dao.observeReadingItems().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val recentFiles: StateFlow<List<RecentFileEntity>> = dao.observeRecentFiles().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val networkProfiles: StateFlow<List<NetworkProfileEntity>> = dao.observeNetworkProfiles().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val trashItems: StateFlow<List<TrashItemEntity>> = dao.observeTrashItems().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val transferJobs: StateFlow<List<TransferJobEntity>> = dao.observeTransferJobs().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val searchHistory: StateFlow<List<SearchQueryEntity>> = dao.observeSearchHistory().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val safGrants: StateFlow<List<SafGrantEntity>> = dao.observeSafGrants().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _hasAllFilesAccess = MutableStateFlow(localProvider.hasAllFilesAccess())
    val hasAllFilesAccess: StateFlow<Boolean> = _hasAllFilesAccess.asStateFlow()

    private val _volumeRefreshTrigger = MutableStateFlow(0L)
    fun refreshStorageVolumes(force: Boolean = false) {
        runCatching {
            val now = System.currentTimeMillis()
            val prevAccess = _hasAllFilesAccess.value
            val currentAccess = localProvider.hasAllFilesAccess()
            val accessChanged = prevAccess != currentAccess
            if (!force && !accessChanged && now - _volumeRefreshTrigger.value < 5_000L) {
                return
            }
            _hasAllFilesAccess.value = currentAccess
            if (accessChanged || force) {
                localProvider.invalidateRootCache()
            }
            _volumeRefreshTrigger.value = now

            val currentDirPath = _browserState.value.currentDirectory?.uriOrPath
            val wasInFallbackSandbox = currentDirPath != null && currentDirPath.contains("/files/InternalStorage")
            if ((!prevAccess && currentAccess) || (currentAccess && wasInFallbackSandbox)) {
                refreshCategoryCountsAndPrewarm(force = true)
                if (wasInFallbackSandbox || _currentDestination.value == OpenFileDestination.INTERNAL_STORAGE) {
                    openPrimaryStorageRoot()
                } else {
                    refreshCurrentDirectory()
                }
            }
        }
    }

    fun requestAllFilesAccessInSettings() {
        val pkgUri = Uri.parse("package:${context.packageName}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val specificIntent = Intent(
                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                pkgUri
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val fallbackIntent = Intent(
                android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(specificIntent)
            }.recoverCatching {
                context.startActivity(fallbackIntent)
            }.onFailure { err ->
                showStatus("Unable to open All Files Access settings: ${err.message}")
            }
        } else {
            val appDetailsIntent = Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                pkgUri
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(appDetailsIntent)
            }.onFailure { err ->
                showStatus("Unable to open Storage permission settings: ${err.message}")
            }
        }
    }

    val storageVolumes: StateFlow<List<StorageVolumeInfo>> = combine(safGrants, shizukuState, _volumeRefreshTrigger) { grants, shizuku, _ ->
        withContext(Dispatchers.IO) {
            val base = localProvider.getStorageVolumes(
                safProvider = safProvider,
                persistedGrantUris = grants.map { it.treeUriString to it.displayName }
            )
            val hasRootShell = rootProvider.isRootAvailable()
            val hasShizukuRoot = shizuku.isReady && shizuku.uid == 0
            if (hasRootShell || hasShizukuRoot) {
                val rootStat = runCatching { android.os.StatFs("/") }.getOrNull()
                val total = rootStat?.totalBytes ?: 0L
                val free = rootStat?.availableBytes ?: 0L
                val rootRef = if (hasShizukuRoot) {
                    shizukuProvider.toShizukuReference("/", isDirectory = true).copy(displayName = "Root (/)")
                } else {
                    rootProvider.toRootReference("/", isDirectory = true)
                }
                base + StorageVolumeInfo(
                    id = "root_fs",
                    title = "Root Storage (/)",
                    subtitle = if (hasShizukuRoot) "System & /data via Shizuku Root" else "System & /data via su",
                    rootReference = rootRef,
                    totalBytes = total,
                    usedBytes = (total - free).coerceAtLeast(0L),
                    availableBytes = free,
                    isRemovable = false
                )
            } else {
                base
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    // Clipboard, Conflict Prompt, Undo Action, and FTP Server runtime state
    val clipboard: StateFlow<ClipboardState> = transferEngine.clipboard
    val conflictPrompt: StateFlow<ConflictPromptRequest?> = transferEngine.conflictPrompt
    val latestUndoAction: StateFlow<UndoActionRecord?> = transferEngine.latestUndoAction
    val ftpServerState: StateFlow<FtpServerRuntimeState> = FtpServerEngine.state

    // Browser UI state
    private val _browserState = MutableStateFlow(BrowserUiState())
    val browserState: StateFlow<BrowserUiState> = _browserState.asStateFlow()
    private var browseDirectoryJob: Job? = null
    private var propertiesJob: Job? = null

    private data class PropertyComputeResult(
        val detailedRef: FileReference,
        val dirSize: Long,
        val apk: ApkArchiveInfo?,
        val hashes: FileChecksums?
    )
    private var searchDebounceJob: Job? = null
    private var recursiveSearchJob: Job? = null

    // Preview & Properties modals / windows
    private val _previewState = MutableStateFlow<FilePreviewState?>(null)
    val previewState: StateFlow<FilePreviewState?> = _previewState.asStateFlow()

    private val _previewFile = MutableStateFlow<FileReference?>(null)
    val previewFile: StateFlow<FileReference?> = _previewFile.asStateFlow()

    // Open With Sheet State
    private val _openWithFile = MutableStateFlow<FileReference?>(null)
    val openWithFile: StateFlow<FileReference?> = _openWithFile.asStateFlow()

    // Media Playback Controller State
    val mediaIsPlaying = mediaPlaybackController.isPlayingState
    val mediaCurrentPosition = mediaPlaybackController.currentPositionState
    val mediaDuration = mediaPlaybackController.durationState
    val mediaCurrentFile = mediaPlaybackController.currentFileState
    val mediaRepeatMode = mediaPlaybackController.repeatModeState
    val mediaShuffleMode = mediaPlaybackController.shuffleModeState
    val mediaPlaybackSpeed = mediaPlaybackController.playbackSpeedState
    val mediaPlaybackError = mediaPlaybackController.playbackErrorState

    private val _openAsFile = MutableStateFlow<FileReference?>(null)
    val openAsFile: StateFlow<FileReference?> = _openAsFile.asStateFlow()

    private val _openAsFallbackPrompt = MutableStateFlow<Pair<FileReference, com.example.core.model.OpenAsCategory>?>(null)
    val openAsFallbackPrompt: StateFlow<Pair<FileReference, com.example.core.model.OpenAsCategory>?> = _openAsFallbackPrompt.asStateFlow()

    fun requestOpenWith(item: FileReference) {
        _openWithFile.value = item
    }

    fun dismissOpenWith() {
        _openWithFile.value = null
    }

    fun requestOpenAs(item: FileReference) {
        _openAsFile.value = item
    }

    fun dismissOpenAs() {
        _openAsFile.value = null
    }

    fun dismissOpenAsFallbackPrompt() {
        _openAsFallbackPrompt.value = null
    }

    fun openAsCategory(item: FileReference, category: com.example.core.model.OpenAsCategory) {
        _openAsFile.value = null
        _openAsFallbackPrompt.value = null
        openWithExternalApp(
            item = item,
            forceChooser = true,
            fallbackToBuiltInPreview = false,
            candidateMimeTypesOverride = category.candidateMimes,
            allowWildcardAnyFallback = category.allowWildcardFallback,
            preferredMimeOverride = category.primaryMime,
            onNoHandlerFound = {
                if (category != com.example.core.model.OpenAsCategory.OTHER) {
                    _openAsFallbackPrompt.value = item to category
                } else {
                    showStatus("No app installed to open ${item.displayName}")
                }
            }
        )
    }

    fun setFileOpenAction(action: FileOpenAction) {
        _settings.value = _settings.value.copy(fileOpenAction = action)
        viewModelScope.launch {
            settingsStore.setFileOpenAction(action)
        }
    }

    fun setStartupLocationMode(mode: com.example.core.datastore.StartupLocationMode) {
        _settings.value = _settings.value.copy(startupLocationMode = mode)
        viewModelScope.launch { settingsStore.setStartupLocationMode(mode) }
    }

    fun setCustomStartupFolderPath(path: String) {
        val trimmed = path.trim()
        _settings.value = _settings.value.copy(customStartupFolderPath = trimmed)
        viewModelScope.launch { settingsStore.setCustomStartupFolderPath(trimmed) }
    }

    private fun recordLastOpenedFolder(path: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty() || _settings.value.lastOpenedFolderPath == trimmed) return
        _settings.value = _settings.value.copy(lastOpenedFolderPath = trimmed)
        viewModelScope.launch { settingsStore.setLastOpenedFolderPath(trimmed) }
    }

    fun setPdfPageWiseZoom(enabled: Boolean) {
        _settings.value = _settings.value.copy(pdfPageWiseZoom = enabled)
        viewModelScope.launch {
            settingsStore.setPdfPageWiseZoom(enabled)
        }
    }

    fun downloadOfflineDictionary() {
        viewModelScope.launch {
            dictionaryEngine.downloadOfflineDictionary()
                .onSuccess { status ->
                    showStatus("Offline dictionary ready (${status.wordCount} words)")
                }
                .onFailure { err ->
                    showStatus("Dictionary download failed: ${err.message ?: "Network error"}")
                }
        }
    }

    fun deleteOfflineDictionary() {
        viewModelScope.launch {
            dictionaryEngine.deleteOfflineDictionary()
            showStatus("Offline English dictionary removed")
        }
    }

    // Password protection & unlock dialogs
    private val _passwordDialogState = MutableStateFlow<PasswordDialogState?>(null)
    val passwordDialogState: StateFlow<PasswordDialogState?> = _passwordDialogState.asStateFlow()

    private val _unlockDialogState = MutableStateFlow<UnlockDialogState?>(null)
    val unlockDialogState: StateFlow<UnlockDialogState?> = _unlockDialogState.asStateFlow()

    private val _batchPasswordDialogState = MutableStateFlow<BatchPasswordDialogState?>(null)
    val batchPasswordDialogState: StateFlow<BatchPasswordDialogState?> = _batchPasswordDialogState.asStateFlow()

    private val _batchPasswordProgressState = MutableStateFlow<BatchCryptoProgressSnapshot?>(null)
    val batchPasswordProgressState: StateFlow<BatchCryptoProgressSnapshot?> = _batchPasswordProgressState.asStateFlow()

    private var activeBatchPasswordJob: Job? = null

    private val activeManifestTempDirs = java.util.concurrent.ConcurrentHashMap<String, MutableSet<File>>()
    private val previewTempUnlockDirByUri = java.util.concurrent.ConcurrentHashMap<String, File>()

    private fun deleteTempUnlockDirIfUnused(dir: File?) {
        if (dir == null) return
        val dirPath = dir.absolutePath
        val stillInPreview = _previewState.value?.currentFile?.metadata?.get("tempUnlockDir") == dirPath
        val stillInMedia = mediaCurrentFile.value?.metadata?.get("tempUnlockDir") == dirPath
        if (!stillInPreview && !stillInMedia) {
            com.example.core.storage.AppCacheManager.unregisterActiveDir(dir)
            runCatching { dir.deleteRecursively() }
        }
    }

    private val _activeLockedManifestSession = MutableStateFlow<com.example.core.security.LockedContainerManifestSession?>(null)
    val activeLockedManifestSession: StateFlow<com.example.core.security.LockedContainerManifestSession?> = _activeLockedManifestSession.asStateFlow()

    private val _manifestExtractionBusy = MutableStateFlow(false)
    val manifestExtractionBusy: StateFlow<Boolean> = _manifestExtractionBusy.asStateFlow()

    private val _manifestExtractionProgressText = MutableStateFlow<String?>(null)
    val manifestExtractionProgressText: StateFlow<String?> = _manifestExtractionProgressText.asStateFlow()

    private val _audioExtractionProgressState = MutableStateFlow<com.example.core.media.AudioExtractionProgressSnapshot?>(null)
    val audioExtractionProgressState: StateFlow<com.example.core.media.AudioExtractionProgressSnapshot?> = _audioExtractionProgressState.asStateFlow()

    private var activeAudioExtractionJob: Job? = null

    private val archivePasswords = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun openPasswordManagementDialog(item: FileReference) {
        val localFile = resolveLocalWritableFile(item)
        if (localFile == null || !localFile.exists()) {
            showStatus("Password protection is available for local files and folders.")
            return
        }
        viewModelScope.launch {
            val (isLockedContainer, isPdf, isPdfProtected) = withContext(Dispatchers.IO) {
                val locked = FilePasswordEngine.isLockedContainer(localFile)
                val pdf = !locked && localFile.isFile && (
                    item.extension.equals("pdf", ignoreCase = true) ||
                        item.mimeType.equals("application/pdf", ignoreCase = true) ||
                        item.mimeType.equals("application/x-pdf", ignoreCase = true)
                    )
                val pdfEnc = if (pdf) FilePasswordEngine.isPdfEncrypted(context, localFile) else false
                Triple(locked, pdf, pdfEnc)
            }
            _passwordDialogState.value = PasswordDialogState(
                target = item.copy(
                    providerType = ProviderType.LOCAL,
                    uriOrPath = localFile.absolutePath,
                    isDirectory = localFile.isDirectory
                ),
                isAlreadyProtected = isLockedContainer || isPdfProtected,
                isPdfFile = isPdf
            )
        }
    }

    fun dismissPasswordManagementDialog() {
        _passwordDialogState.value = null
    }

    fun addPasswordToTarget(newPassword: String, deleteOriginal: Boolean) {
        val current = _passwordDialogState.value ?: return
        val targetFile = File(current.target.uriOrPath)
        val startedAtMs = System.currentTimeMillis()
        var lastEmitMs = 0L
        _passwordDialogState.value = current.copy(
            isBusy = true,
            errorMessage = null,
            progressFraction = 0f,
            progressDetail = "Preparing..."
        )
        viewModelScope.launch {
            val result = FilePasswordEngine.protectFileOrFolder(
                context = context,
                target = targetFile,
                password = newPassword,
                deleteOriginal = deleteOriginal,
                onBytesProcessed = { done, total ->
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 100L || (total > 0L && done >= total)) {
                        lastEmitMs = now
                        val frac = if (total > 0L) (done.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f) else null
                        val pct = frac?.let { (it * 100f).toInt().coerceIn(0, 100) }
                        val eta = FilePasswordEngine.estimateEtaSeconds(done, total, now - startedAtMs)
                        val detail = if (pct != null) {
                            "$pct% • ETA ${FilePasswordEngine.formatEtaDuration(eta)}"
                        } else {
                            "Encrypting..."
                        }
                        val latest = _passwordDialogState.value
                        if (latest != null && latest.isBusy) {
                            _passwordDialogState.value = latest.copy(
                                progressFraction = frac,
                                progressDetail = detail
                            )
                        }
                    }
                }
            )
            result.fold(
                onSuccess = { lockedOut ->
                    _passwordDialogState.value = null
                    // If currently previewing this file, close preview so locked PDF/file reloads securely
                    if (_previewState.value?.currentFile?.uriOrPath == current.target.uriOrPath ||
                        _previewState.value?.currentFile?.metadata?.get("localBackingPath") == targetFile.absolutePath
                    ) {
                        closePreviewDialog()
                    }
                    categoryCache.clear()
                    mediaStoreProvider.invalidateSupplementalCache()
                    refreshCurrentDirectory()
                    showStatus("Password added to '${lockedOut.name}'")
                },
                onFailure = { err ->
                    _passwordDialogState.value = current.copy(
                        isBusy = false,
                        errorMessage = err.message ?: "Failed to add password"
                    )
                }
            )
        }
    }

    fun changePasswordOnTarget(currentPassword: String, newPassword: String) {
        val current = _passwordDialogState.value ?: return
        val targetFile = File(current.target.uriOrPath)
        _passwordDialogState.value = current.copy(isBusy = true, errorMessage = null)
        viewModelScope.launch {
            val oldBindingKey = withContext(Dispatchers.IO) {
                BiometricUnlockVault.bindingKeyFor(targetFile)
            }
            val result = FilePasswordEngine.changePassword(
                context = context,
                target = targetFile,
                currentPassword = currentPassword,
                newPassword = newPassword
            )
            result.fold(
                onSuccess = { updated ->
                    withContext(Dispatchers.IO) {
                        BiometricUnlockVault.removeBindingKey(context, oldBindingKey)
                    }
                    _passwordDialogState.value = null
                    if (_previewState.value?.currentFile?.uriOrPath == current.target.uriOrPath ||
                        _previewState.value?.currentFile?.metadata?.get("localBackingPath") == targetFile.absolutePath
                    ) {
                        closePreviewDialog()
                    }
                    refreshCurrentDirectory()
                    showStatus("Password updated for '${updated.name}'")
                },
                onFailure = { err ->
                    val msg = if (err is WrongPasswordException) {
                        "Incorrect current password"
                    } else {
                        err.message ?: "Failed to change password"
                    }
                    _passwordDialogState.value = current.copy(isBusy = false, errorMessage = msg)
                }
            )
        }
    }

    fun removePasswordFromTarget(currentPassword: String) {
        val current = _passwordDialogState.value ?: return
        val targetFile = File(current.target.uriOrPath)
        val startedAtMs = System.currentTimeMillis()
        var lastEmitMs = 0L
        _passwordDialogState.value = current.copy(
            isBusy = true,
            errorMessage = null,
            progressFraction = 0f,
            progressDetail = "Decrypting..."
        )
        viewModelScope.launch {
            val oldBindingKey = withContext(Dispatchers.IO) {
                BiometricUnlockVault.bindingKeyFor(targetFile)
            }
            val result = FilePasswordEngine.removePassword(
                context = context,
                target = targetFile,
                currentPassword = currentPassword,
                deleteLockedContainer = true,
                onBytesProcessed = { done, total ->
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 100L || (total > 0L && done >= total)) {
                        lastEmitMs = now
                        val frac = if (total > 0L) (done.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f) else null
                        val pct = frac?.let { (it * 100f).toInt().coerceIn(0, 100) }
                        val eta = FilePasswordEngine.estimateEtaSeconds(done, total, now - startedAtMs)
                        val detail = if (pct != null) {
                            "$pct% • ETA ${FilePasswordEngine.formatEtaDuration(eta)}"
                        } else {
                            "Decrypting..."
                        }
                        val latest = _passwordDialogState.value
                        if (latest != null && latest.isBusy) {
                            _passwordDialogState.value = latest.copy(
                                progressFraction = frac,
                                progressDetail = detail
                            )
                        }
                    }
                }
            )
            result.fold(
                onSuccess = { restored ->
                    withContext(Dispatchers.IO) {
                        BiometricUnlockVault.removeBindingKey(context, oldBindingKey)
                    }
                    _passwordDialogState.value = null
                    if (_previewState.value?.currentFile?.uriOrPath == current.target.uriOrPath ||
                        _previewState.value?.currentFile?.metadata?.get("localBackingPath") == targetFile.absolutePath
                    ) {
                        closePreviewDialog()
                    }
                    categoryCache.clear()
                    mediaStoreProvider.invalidateSupplementalCache()
                    refreshCurrentDirectory()
                    showStatus("Password removed: '${restored.name}'")
                },
                onFailure = { err ->
                    val msg = if (err is WrongPasswordException) {
                        "Incorrect password"
                    } else {
                        err.message ?: "Failed to remove password"
                    }
                    _passwordDialogState.value = current.copy(isBusy = false, errorMessage = msg)
                }
            )
        }
    }

    fun openBatchPasswordDialog(items: List<FileReference>) {
        if (items.isEmpty()) return
        if (activeBatchPasswordJob?.isActive == true) {
            showStatus("A password operation is already in progress.")
            return
        }
        if (items.size == 1) {
            openPasswordManagementDialog(items.first())
            return
        }
        viewModelScope.launch {
            val (localFiles, unsupportedCount, classification) = withContext(Dispatchers.IO) {
                val resolved = mutableListOf<File>()
                var unsupported = 0
                for (item in items) {
                    val file = resolveLocalWritableFile(item)
                    if (file != null && file.exists()) {
                        resolved.add(file)
                    } else {
                        unsupported++
                    }
                }
                Triple(resolved, unsupported, FilePasswordEngine.classifyBatchTargets(resolved))
            }
            if (localFiles.isEmpty()) {
                showStatus("Password protection is available for local files and folders.")
                return@launch
            }
            _batchPasswordDialogState.value = BatchPasswordDialogState(
                items = items,
                localFiles = localFiles,
                classification = classification,
                unsupportedCount = unsupportedCount
            )
        }
    }

    fun dismissBatchPasswordDialog() {
        _batchPasswordDialogState.value = null
    }

    fun startBatchPasswordOperation(
        mode: BatchCryptoMode,
        password: String,
        deleteSourceAfterSuccess: Boolean
    ) {
        val dialogState = _batchPasswordDialogState.value ?: return
        if (password.isEmpty()) return
        if (activeBatchPasswordJob?.isActive == true) {
            showStatus("A password operation is already in progress.")
            return
        }
        _batchPasswordDialogState.value = null
        clearSelection()

        activeBatchPasswordJob = viewModelScope.launch(Dispatchers.IO) {
            val eligibleFiles = mutableListOf<File>()
            val issues = mutableListOf<BatchCryptoItemIssue>()

            for (file in dialogState.localFiles) {
                if (!file.exists()) {
                    issues.add(BatchCryptoItemIssue(file.name, "File no longer exists", isSkipped = true))
                    continue
                }
                val isLocked = !file.isDirectory && FilePasswordEngine.isLockedContainer(file)
                val isEncryptedPdf = !isLocked && file.isFile &&
                    file.extension.equals("pdf", ignoreCase = true) &&
                    FilePasswordEngine.isPdfEncrypted(context, file)
                val isProtected = isLocked || isEncryptedPdf

                when (mode) {
                    BatchCryptoMode.LOCK -> {
                        if (isProtected) {
                            issues.add(
                                BatchCryptoItemIssue(
                                    fileName = file.name,
                                    reason = "Already password-protected",
                                    isSkipped = true
                                )
                            )
                        } else {
                            eligibleFiles.add(file)
                        }
                    }
                    BatchCryptoMode.UNLOCK -> {
                        if (isProtected) {
                            eligibleFiles.add(file)
                        } else {
                            issues.add(
                                BatchCryptoItemIssue(
                                    fileName = file.name,
                                    reason = "Not password-protected",
                                    isSkipped = true
                                )
                            )
                        }
                    }
                }
            }

            if (eligibleFiles.isEmpty()) {
                val msg = if (mode == BatchCryptoMode.LOCK) {
                    "All selected items are already password-protected."
                } else {
                    "None of the selected items are password-protected."
                }
                withContext(Dispatchers.Main) {
                    showStatus(msg)
                }
                return@launch
            }

            val itemByteWeights = eligibleFiles.map { file ->
                FilePasswordEngine.computeRecursiveByteSize(file).coerceAtLeast(1L)
            }
            val totalBytes = itemByteWeights.sum().coerceAtLeast(1L)
            val totalItems = eligibleFiles.size
            val skippedCount = issues.count { it.isSkipped }
            val startedAtMs = System.currentTimeMillis()
            var lastUiEmitMs = 0L

            var completedItems = 0
            var succeededItems = 0
            var failedItems = 0
            var completedBytesBeforeCurrent = 0L

            fun emitProgress(
                currentFileName: String,
                currentIndex: Int,
                processedBytes: Long,
                isRunning: Boolean = true,
                isCancelled: Boolean = false
            ) {
                val now = System.currentTimeMillis()
                val elapsedMs = (now - startedAtMs).coerceAtLeast(1L)
                val bytesPerSec = if (elapsedMs >= 200L && processedBytes > 0L) {
                    ((processedBytes.toDouble() * 1000.0) / elapsedMs.toDouble()).toLong().coerceAtLeast(0L)
                } else {
                    0L
                }
                val eta = if (!isRunning) {
                    0L
                } else {
                    FilePasswordEngine.estimateEtaSeconds(processedBytes, totalBytes, elapsedMs)
                }
                _batchPasswordProgressState.value = BatchCryptoProgressSnapshot(
                    mode = mode,
                    currentFileName = currentFileName,
                    currentIndex = currentIndex,
                    totalItems = totalItems,
                    completedItems = completedItems,
                    succeededItems = succeededItems,
                    failedItems = failedItems,
                    skippedItems = skippedCount,
                    processedBytes = processedBytes.coerceIn(0L, totalBytes),
                    totalBytes = totalBytes,
                    bytesPerSecond = bytesPerSec,
                    etaSeconds = eta,
                    isRunning = isRunning,
                    isCancelled = isCancelled,
                    issues = issues.toList()
                )
            }

            emitProgress(
                currentFileName = eligibleFiles.first().name,
                currentIndex = 1,
                processedBytes = 0L,
                isRunning = true
            )

            try {
                for ((idx, file) in eligibleFiles.withIndex()) {
                    coroutineContext.ensureActive()
                    val itemWeight = itemByteWeights[idx]
                    emitProgress(
                        currentFileName = file.name,
                        currentIndex = idx + 1,
                        processedBytes = completedBytesBeforeCurrent,
                        isRunning = true
                    )

                    val onItemProgress: (Long, Long) -> Unit = { fileDone, fileTotal ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiEmitMs >= 100L || (fileTotal > 0L && fileDone >= fileTotal)) {
                            lastUiEmitMs = now
                            val scaledItemBytes = if (fileTotal > 0L) {
                                ((itemWeight.toDouble() * fileDone.toDouble()) / fileTotal.toDouble())
                                    .toLong()
                                    .coerceIn(0L, itemWeight)
                            } else {
                                0L
                            }
                            emitProgress(
                                currentFileName = file.name,
                                currentIndex = idx + 1,
                                processedBytes = completedBytesBeforeCurrent + scaledItemBytes,
                                isRunning = true
                            )
                        }
                    }

                    val oldBindingKey = if (mode == BatchCryptoMode.UNLOCK) {
                        BiometricUnlockVault.bindingKeyFor(file)
                    } else null
                    val result = when (mode) {
                        BatchCryptoMode.LOCK -> FilePasswordEngine.protectFileOrFolder(
                            context = context,
                            target = file,
                            password = password,
                            deleteOriginal = deleteSourceAfterSuccess,
                            onBytesProcessed = onItemProgress
                        )
                        BatchCryptoMode.UNLOCK -> FilePasswordEngine.removePassword(
                            context = context,
                            target = file,
                            currentPassword = password,
                            deleteLockedContainer = deleteSourceAfterSuccess,
                            onBytesProcessed = onItemProgress
                        )
                    }

                    result.fold(
                        onSuccess = {
                            if (oldBindingKey != null) {
                                BiometricUnlockVault.removeBindingKey(context, oldBindingKey)
                            }
                            succeededItems++
                            val activePreview = _previewState.value?.currentFile
                            if (activePreview != null && (
                                activePreview.uriOrPath == file.absolutePath ||
                                    activePreview.metadata["localBackingPath"] == file.absolutePath
                                )
                            ) {
                                withContext(Dispatchers.Main) { closePreviewDialog() }
                            }
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            failedItems++
                            val reason = when (err) {
                                is WrongPasswordException -> "Incorrect password"
                                else -> err.message?.take(120) ?: "Operation failed"
                            }
                            issues.add(
                                BatchCryptoItemIssue(
                                    fileName = file.name,
                                    reason = reason,
                                    isSkipped = false
                                )
                            )
                        }
                    )

                    completedBytesBeforeCurrent += itemWeight
                    completedItems++
                }

                emitProgress(
                    currentFileName = eligibleFiles.last().name,
                    currentIndex = totalItems,
                    processedBytes = totalBytes,
                    isRunning = false,
                    isCancelled = false
                )

                withContext(Dispatchers.Main) {
                    categoryCache.clear()
                    mediaStoreProvider.invalidateSupplementalCache()
                    refreshCurrentDirectory()
                    val verb = if (mode == BatchCryptoMode.LOCK) "Locked" else "Unlocked"
                    val summary = buildString {
                        append("$verb $succeededItems of $totalItems")
                        append(if (totalItems == 1) " item" else " items")
                        if (failedItems > 0) append(" ($failedItems failed)")
                        if (skippedCount > 0) append(" • $skippedCount skipped")
                    }
                    showStatus(summary)
                }
            } catch (_: CancellationException) {
                emitProgress(
                    currentFileName = eligibleFiles.getOrNull(completedItems)?.name ?: eligibleFiles.last().name,
                    currentIndex = (completedItems + 1).coerceAtMost(totalItems),
                    processedBytes = completedBytesBeforeCurrent,
                    isRunning = false,
                    isCancelled = true
                )
                withContext(Dispatchers.Main) {
                    categoryCache.clear()
                    mediaStoreProvider.invalidateSupplementalCache()
                    refreshCurrentDirectory()
                    val verb = if (mode == BatchCryptoMode.LOCK) "locking" else "unlocking"
                    showStatus("Canceled $verb after $succeededItems of $totalItems items")
                }
            }
        }
    }

    fun cancelBatchPasswordOperation() {
        activeBatchPasswordJob?.cancel()
    }

    fun dismissBatchPasswordProgress() {
        val current = _batchPasswordProgressState.value ?: return
        if (!current.isRunning) {
            _batchPasswordProgressState.value = null
        }
    }

    fun promptUnlockProtectedFile(item: FileReference, isArchive: Boolean = false) {
        viewModelScope.launch {
            val localFile = withContext(Dispatchers.IO) {
                resolveOrCacheProtectedLocalFile(item)
            }
            if (localFile == null || !localFile.exists()) {
                showStatus("Unable to read protected file '${item.displayName}'")
                return@launch
            }
            val containerHeader = if (isArchive) {
                null
            } else {
                withContext(Dispatchers.IO) {
                    FilePasswordEngine.inspectLockedContainer(localFile)
                }
            }
            val isFolderContainer = containerHeader?.isDirectory == true
            val isMultiEntryContainer = containerHeader?.isMultiEntry == true
            val canBio = !isArchive &&
                settings.value.biometricUnlockEnabled &&
                BiometricUnlockVault.isBiometricAvailable(context)
            val hasSavedBio = if (canBio) {
                withContext(Dispatchers.IO) {
                    BiometricUnlockVault.hasSavedPassword(context, localFile)
                }
            } else {
                false
            }
            val resolvedRef = item.copy(
                metadata = item.metadata + ("localBackingPath" to localFile.absolutePath)
            )
            _unlockDialogState.value = UnlockDialogState(
                target = resolvedRef,
                isFolderContainer = isFolderContainer,
                isArchive = isArchive,
                isMultiEntryContainer = isMultiEntryContainer,
                canUseBiometricUnlock = canBio,
                hasSavedBiometricPassword = hasSavedBio
            )
        }
    }

    fun dismissUnlockDialog() {
        _unlockDialogState.value = null
    }

    fun switchUnlockToManagePassword() {
        val target = _unlockDialogState.value?.target ?: return
        _unlockDialogState.value = null
        openPasswordManagementDialog(target)
    }

    fun unlockAndOpenProtectedTarget(password: String, rememberForBiometric: Boolean = false) {
        val current = _unlockDialogState.value ?: return
        val localPath = current.target.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: current.target.uriOrPath
        val targetFile = File(localPath)
        _unlockDialogState.value = current.copy(isBusy = true, errorMessage = null)

        viewModelScope.launch {
            if (current.isArchive) {
                val verifyResult = withContext(Dispatchers.IO) {
                    runCatching {
                        val entries = ArchiveEngine.listArchiveEntries(targetFile, password).getOrThrow()
                        val firstFile = entries.firstOrNull { !it.isDirectory }
                        if (firstFile != null) {
                            // Verify password actually decrypts an entry and immediately wipe the temp plaintext file
                            val verifiedTemp = ArchiveEngine.extractSingleEntryToCache(
                                archiveFile = targetFile,
                                entryPath = firstFile.entryPath,
                                cacheDir = context.cacheDir,
                                password = password
                            ).getOrThrow()
                            runCatching { verifiedTemp.delete() }
                        }
                        entries
                    }
                }
                verifyResult.fold(
                    onSuccess = { entries ->
                        archivePasswords[targetFile.absolutePath] = password
                        _unlockDialogState.value = null
                        _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                        _browserState.value = _browserState.value.copy(
                            inspectArchiveFile = current.target.copy(uriOrPath = targetFile.absolutePath),
                            archiveEntries = entries,
                            archiveSubPath = "",
                            isLoading = false
                        )
                    },
                    onFailure = { err ->
                        _unlockDialogState.value = current.copy(
                            isBusy = false,
                            errorMessage = err.message?.takeIf { it.isNotBlank() } ?: "Incorrect archive password"
                        )
                    }
                )
            } else if (current.isMultiEntryContainer) {
                // #46: Unlock multi-entry .oflock v2 manifest strictly in RAM without extracting to cache.
                val manifestRes = FilePasswordEngine.openMultiEntryManifest(targetFile, password)
                manifestRes.fold(
                    onSuccess = { session ->
                        if (rememberForBiometric && settings.value.biometricUnlockEnabled) {
                            withContext(Dispatchers.IO) {
                                BiometricUnlockVault.savePassword(context, targetFile, password)
                            }
                        }
                        com.example.core.security.LockedManifestSessionRegistry.register(session)
                        _activeLockedManifestSession.value = session
                        _unlockDialogState.value = null
                        showStatus("Opened ${session.containerName} in memory")
                    },
                    onFailure = { err ->
                        _unlockDialogState.value = current.copy(
                            isBusy = false,
                            errorMessage = err.message?.takeIf { it.isNotBlank() } ?: "Incorrect password"
                        )
                    }
                )
            } else {
                // Fast path (#22): zero-extraction streaming decryption for single-file audio/video containers
                if (!current.isFolderContainer) {
                    val streamAttempt = FilePasswordEngine.openStreamingSession(
                        lockedFile = targetFile,
                        password = password
                    )
                    val streamErr = streamAttempt.exceptionOrNull()
                    if (streamErr is WrongPasswordException) {
                        _unlockDialogState.value = current.copy(
                            isBusy = false,
                            errorMessage = "Incorrect password"
                        )
                        return@launch
                    }
                    val streamSession = streamAttempt.getOrNull()
                    if (streamSession != null) {
                        if (rememberForBiometric && settings.value.biometricUnlockEnabled) {
                            withContext(Dispatchers.IO) {
                                BiometricUnlockVault.savePassword(context, targetFile, password)
                            }
                        }
                        val ext = streamSession.originalName.substringAfterLast('.', "").lowercase()
                        val isStreamableMedia = ext in FileCategory.VIDEOS.extensions ||
                            ext in FileCategory.AUDIO.extensions
                        if (isStreamableMedia) {
                            LockedStreamSessionRegistry.register(streamSession)
                            val streamUri = LockedContainerDataSource.buildUri(streamSession).toString()
                            val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                                ?: if (ext in FileCategory.VIDEOS.extensions) "video/*" else "audio/*"
                            val streamRef = FileReference(
                                uriOrPath = streamUri,
                                displayName = streamSession.originalName,
                                parentUriOrPath = targetFile.parent,
                                sizeBytes = streamSession.plaintextSize,
                                mimeType = mime,
                                isDirectory = false,
                                lastModifiedEpochMs = targetFile.lastModified(),
                                providerType = ProviderType.LOCAL,
                                metadata = mapOf(
                                    "oflockStreamSessionId" to streamSession.sessionId,
                                    "oflockSourcePath" to targetFile.absolutePath
                                )
                            )
                            _unlockDialogState.value = null
                            openMediaPreview(streamRef)
                            showStatus("Streaming '${streamSession.originalName}' directly from encrypted container")
                            return@launch
                        }
                    }
                }

                // Fallback for locked folders, documents, images, and non-seekable containers
                val unlockResult = FilePasswordEngine.unlockContainerToTemp(
                    lockedFile = targetFile,
                    password = password,
                    cacheRoot = context.cacheDir
                )
                unlockResult.fold(
                    onSuccess = { unlocked ->
                        if (rememberForBiometric && settings.value.biometricUnlockEnabled) {
                            withContext(Dispatchers.IO) {
                                BiometricUnlockVault.savePassword(context, targetFile, password)
                            }
                        }
                        _unlockDialogState.value = null
                        if (unlocked.isDirectory) {
                            _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                            openDirectory(localProvider.toFileReference(unlocked.unlockedFile))
                            showStatus("Unlocked folder '${unlocked.originalName}' for browsing")
                        } else {
                            unlocked.unlockedFile.parentFile?.let { dir ->
                                com.example.core.storage.AppCacheManager.registerActiveDir(dir)
                                previewTempUnlockDirByUri[unlocked.unlockedFile.absolutePath] = dir
                            }
                            val unlockedRef = localProvider.toFileReference(unlocked.unlockedFile).let {
                                val dirPath = unlocked.unlockedFile.parentFile?.absolutePath
                                if (dirPath != null) it.copy(metadata = it.metadata + ("tempUnlockDir" to dirPath)) else it
                            }
                            openIncomingExternalFile(unlockedRef)
                        }
                    },
                    onFailure = { err ->
                        val msg = if (err is WrongPasswordException) {
                            "Incorrect password"
                        } else {
                            err.message ?: "Failed to unlock file"
                        }
                        _unlockDialogState.value = current.copy(isBusy = false, errorMessage = msg)
                    }
                )
            }
        }
    }

    fun unlockProtectedTargetWithBiometric(activityContext: android.content.Context) {
        val current = _unlockDialogState.value ?: return
        if (current.isArchive || current.isBusy) return
        val localPath = current.target.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: current.target.uriOrPath
        val targetFile = File(localPath)
        BiometricUnlockVault.authenticate(
            context = activityContext,
            title = "Unlock ${current.target.displayName}",
            subtitle = "Confirm your identity to unlock this .oflock container",
            onSuccess = {
                viewModelScope.launch {
                    val savedPwd = withContext(Dispatchers.IO) {
                        BiometricUnlockVault.loadPassword(context, targetFile)
                    }
                    if (savedPwd.isNullOrEmpty()) {
                        _unlockDialogState.value = current.copy(
                            hasSavedBiometricPassword = false,
                            errorMessage = "Saved biometric key unavailable. Enter your password manually."
                        )
                    } else {
                        unlockAndOpenProtectedTarget(savedPwd, rememberForBiometric = false)
                    }
                }
            },
            onError = { errMsg ->
                if (errMsg.isNotBlank()) {
                    _unlockDialogState.value = _unlockDialogState.value?.copy(errorMessage = errMsg)
                }
            }
        )
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(biometricUnlockEnabled = enabled)
        viewModelScope.launch {
            settingsStore.setBiometricUnlockEnabled(enabled)
            if (!enabled) {
                val cleared = withContext(Dispatchers.IO) { BiometricUnlockVault.revokeAll(context) }
                if (cleared > 0) {
                    showStatus("Biometric unlock disabled and $cleared saved binding(s) revoked")
                }
            }
        }
    }

    fun revokeAllBiometricUnlocks() {
        viewModelScope.launch {
            val cleared = withContext(Dispatchers.IO) { BiometricUnlockVault.revokeAll(context) }
            showStatus(
                if (cleared > 0) "Revoked $cleared saved biometric unlock binding(s)"
                else "No saved biometric unlock bindings found"
            )
        }
    }

    fun decryptProtectedTargetPermanently(password: String) {
        val current = _unlockDialogState.value ?: return
        if (current.isArchive) return
        val localFile = resolveLocalWritableFile(current.target)
        if (localFile == null || !localFile.exists()) {
            _unlockDialogState.value = current.copy(errorMessage = "Only local files can be decrypted permanently in-place.")
            return
        }
        _unlockDialogState.value = current.copy(isBusy = true, errorMessage = null)
        viewModelScope.launch {
            val oldBindingKey = withContext(Dispatchers.IO) {
                BiometricUnlockVault.bindingKeyFor(localFile)
            }
            FilePasswordEngine.removePassword(
                context = context,
                target = localFile,
                currentPassword = password,
                deleteLockedContainer = true
            ).fold(
                onSuccess = { restored ->
                    withContext(Dispatchers.IO) {
                        BiometricUnlockVault.removeBindingKey(context, oldBindingKey)
                    }
                    _unlockDialogState.value = null
                    categoryCache.clear()
                    mediaStoreProvider.invalidateSupplementalCache()
                    refreshCurrentDirectory()
                    showStatus("Decrypted '${restored.name}' permanently")
                },
                onFailure = { err ->
                    val msg = if (err is WrongPasswordException) {
                        "Incorrect password"
                    } else {
                        err.message ?: "Decryption failed"
                    }
                    _unlockDialogState.value = current.copy(isBusy = false, errorMessage = msg)
                }
            )
        }
    }

    private fun resolveLocalWritableFile(item: FileReference): File? {
        if (item.providerType == ProviderType.LOCAL) {
            return File(item.uriOrPath)
        }
        if (item.providerType == ProviderType.MEDIA_STORE && item.uriOrPath.startsWith("/")) {
            return File(item.uriOrPath)
        }
        return null
    }

    private fun resolveOrCacheProtectedLocalFile(item: FileReference): File? {
        val backing = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (backing != null && backing.exists() && backing.isFile) return backing
        if (item.providerType == ProviderType.LOCAL || item.uriOrPath.startsWith("/")) {
            val direct = File(item.uriOrPath)
            if (direct.exists()) return direct
        }
        if (item.uriOrPath.startsWith("content://", ignoreCase = true)) {
            return runCatching {
                val uri = Uri.parse(item.uriOrPath)
                val cacheDir = File(context.cacheDir, "protected_cache").apply { mkdirs() }
                com.example.core.storage.AppCacheManager.pruneSubdir(
                    subdir = cacheDir,
                    maxBytes = 256L * 1024L * 1024L,
                    maxFiles = 20
                )
                val safeName = item.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "locked.oflock" }
                val outFile = File(cacheDir, "${System.currentTimeMillis()}_$safeName")
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: context.contentResolver.openFileDescriptor(uri, "r")?.let {
                        android.os.ParcelFileDescriptor.AutoCloseInputStream(it)
                    }
                inputStream?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                if (outFile.exists() && outFile.length() > 0L) outFile else null
            }.getOrNull()
        }
        return null
    }

    private val _extractedArchiveImageCache = java.util.concurrent.ConcurrentHashMap<String, File>()

    suspend fun getOrExtractArchiveEntry(
        archiveRef: FileReference,
        entry: ArchiveEntryItem
    ): File? = withContext(Dispatchers.IO) {
        val key = "${archiveRef.uriOrPath}::${entry.entryPath}"
        val existing = _extractedArchiveImageCache[key]
        if (existing != null && existing.exists() && existing.length() > 0L) {
            return@withContext existing
        }
        val archiveFile = File(archiveRef.uriOrPath)
        if (!archiveFile.exists()) return@withContext null

        ArchiveEngine.extractSingleEntryToCache(
            archiveFile = archiveFile,
            entryPath = entry.entryPath,
            cacheDir = context.cacheDir,
            password = archivePasswords[archiveFile.absolutePath]
        ).getOrNull()?.also {
            _extractedArchiveImageCache[key] = it
        }
    }

    private val _propertiesFile = MutableStateFlow<FileReference?>(null)
    val propertiesFile: StateFlow<FileReference?> = _propertiesFile.asStateFlow()

    private val _propertiesChecksums = MutableStateFlow<FileChecksums?>(null)
    val propertiesChecksums: StateFlow<FileChecksums?> = _propertiesChecksums.asStateFlow()
    private val _propertiesChecksumLoading = MutableStateFlow(false)
    val propertiesChecksumLoading: StateFlow<Boolean> = _propertiesChecksumLoading.asStateFlow()

    private val _propertiesApkInfo = MutableStateFlow<ApkArchiveInfo?>(null)
    val propertiesApkInfo: StateFlow<ApkArchiveInfo?> = _propertiesApkInfo.asStateFlow()

    // Multi-Photo Studio Tools & 20-Layout Collage Studio overlays
    private val _multiPhotoToolsTargets = MutableStateFlow<List<FileReference>?>(null)
    val multiPhotoToolsTargets: StateFlow<List<FileReference>?> = _multiPhotoToolsTargets.asStateFlow()

    private val _collageStudioPhotos = MutableStateFlow<List<FileReference>?>(null)
    val collageStudioPhotos: StateFlow<List<FileReference>?> = _collageStudioPhotos.asStateFlow()

    private val _multiAudioToolsTargets = MutableStateFlow<List<FileReference>?>(null)
    val multiAudioToolsTargets: StateFlow<List<FileReference>?> = _multiAudioToolsTargets.asStateFlow()

    private val _multiVideoToolsTargets = MutableStateFlow<List<FileReference>?>(null)
    val multiVideoToolsTargets: StateFlow<List<FileReference>?> = _multiVideoToolsTargets.asStateFlow()

    private val _selectionSummaryTargets = MutableStateFlow<List<FileReference>?>(null)
    val selectionSummaryTargets: StateFlow<List<FileReference>?> = _selectionSummaryTargets.asStateFlow()

    private val _pendingVideoQueue = MutableStateFlow<List<FileReference>>(emptyList())
    val pendingVideoQueue: StateFlow<List<FileReference>> = _pendingVideoQueue.asStateFlow()

    @Volatile
    private var pendingBrowserApkInstall: FileReference? = null

    // Storage Analyzer state
    private val _analysisReport = MutableStateFlow<StorageAnalysisReport?>(null)
    /** The storage root (internal, SD card, USB OTG...) the analyzer is currently targeting. */
    private val _analysisTargetRoot = MutableStateFlow<File?>(null)
    val analysisTargetRoot: StateFlow<File?> = _analysisTargetRoot.asStateFlow()
    val analysisReport: StateFlow<StorageAnalysisReport?> = _analysisReport.asStateFlow()

    private val _isAnalyzingStorage = MutableStateFlow(false)
    val isAnalyzingStorage: StateFlow<Boolean> = _isAnalyzingStorage.asStateFlow()

    private val _analysisProgressText = MutableStateFlow("")
    val analysisProgressText: StateFlow<String> = _analysisProgressText.asStateFlow()
    private var analysisJob: Job? = null

    // Installed Applications state
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _includeSystemApps = MutableStateFlow(false)
    val includeSystemApps: StateFlow<Boolean> = _includeSystemApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    // Network LAN Discovery & SSH Host Key Verification prompt
    private val _discoveredLanHosts = MutableStateFlow<List<DiscoveredLanHost>>(emptyList())
    val discoveredLanHosts: StateFlow<List<DiscoveredLanHost>> = _discoveredLanHosts.asStateFlow()

    private val _isScanningLan = MutableStateFlow(false)
    val isScanningLan: StateFlow<Boolean> = _isScanningLan.asStateFlow()

    private val _sshHostKeyPrompt = MutableStateFlow<SshHostKeyPrompt?>(null)
    val sshHostKeyPrompt: StateFlow<SshHostKeyPrompt?> = _sshHostKeyPrompt.asStateFlow()

    // File Manager + Home Category Counts & Instant Pre-warmed Category Cache
    private val _categoryCounts = MutableStateFlow<Map<FileCategory, Int>>(emptyMap())
    val categoryCounts: StateFlow<Map<FileCategory, Int>> = _categoryCounts.asStateFlow()
    private val categoryCache = java.util.concurrent.ConcurrentHashMap<FileCategory, List<FileReference>>()
    private val categoryCacheAt = java.util.concurrent.ConcurrentHashMap<FileCategory, Long>()

    // Active tab inside NetworkScreen (0 = Access from PC / Wi-Fi FTP Server, 1 = Remote Connections)
    private val _selectedNetworkTab = MutableStateFlow(0)
    val selectedNetworkTab: StateFlow<Int> = _selectedNetworkTab.asStateFlow()

    init {
        viewModelScope.launch {
            dictionaryEngine.refreshStatusAsync()
        }
        var startupLocationApplied = false
        viewModelScope.launch {
            settingsStore.settingsFlow
                .catch { /* Fallback on IO read error */ }
                .collect { persisted ->
                    val realActiveIcon = com.example.core.apps.AppIconManager.getActiveIcon(getApplication())
                    com.example.core.media.AudioResumeStore.resumeEnabled = persisted.audioResumeEnabled
                    _settings.value = persisted.copy(appIcon = realActiveIcon)
                    if (!startupLocationApplied) {
                        startupLocationApplied = true
                        if (_currentDestination.value == OpenFileDestination.HOME &&
                            persisted.startupLocationMode != com.example.core.datastore.StartupLocationMode.HOME
                        ) {
                            val targetPath = withContext(Dispatchers.IO) {
                                com.example.core.datastore.StartupLocationResolver.resolveStartupDirectory(
                                    mode = persisted.startupLocationMode,
                                    lastOpenedPath = persisted.lastOpenedFolderPath,
                                    customPath = persisted.customStartupFolderPath,
                                    isReadableDir = { candidate ->
                                        runCatching {
                                            val f = File(candidate)
                                            f.exists() && f.isDirectory && f.canRead()
                                        }.getOrDefault(false)
                                    }
                                )
                            }
                            if (targetPath != null && _currentDestination.value == OpenFileDestination.HOME) {
                                _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                                openDirectory(localProvider.toFileReference(File(targetPath)))
                            }
                        }
                    }
                }
        }
        viewModelScope.launch {
            mediaPlaybackController.currentFileState.collect { activeAudio ->
                val state = _previewState.value ?: return@collect
                if (activeAudio == null) return@collect
                val cur = state.currentFile
                val isPreviewAudio = isAudioFileReference(cur)
                if (isPreviewAudio && !cur.matchesMedia(activeAudio)) {
                    val activeQueue = com.example.core.media.MediaPlaybackStateHolder.playlist.value
                        .takeIf { it.isNotEmpty() } ?: state.siblingMedia
                    val nextIdx = activeQueue.indexOfFirst { it.matchesMedia(activeAudio) }.coerceAtLeast(0)
                    _previewState.value = state.copy(
                        currentFile = activeAudio,
                        siblingMedia = activeQueue,
                        initialMediaIndex = nextIdx
                    )
                    _previewFile.value = activeAudio
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            // Crash recovery: mark any stale RUNNING transfer jobs from a previous process death as INTERRUPTED
            runCatching {
                dao.markRunningJobsAsInterrupted()
            }
        }
        // Defer MediaStore category prewarm so it does not compete with the first frame
        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(1200L)
            runCatching {
                refreshCategoryCountsAndPrewarm()
            }
        }
        // Observe PackageInstaller session broadcasts so cancellation/failure surfaces to user
        viewModelScope.launch {
            ApkInstallSessionReceiver.statusMessages.collect { msg ->
                showStatus(msg)
            }
        }
        // Clean up any old downloaded update APKs and stale unlocked temporary files
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                FilePasswordEngine.ensurePdfBoxInitialized(context)
                FilePasswordEngine.cleanupTempUnlockedFiles(context.cacheDir)
                appUpdateEngine.cleanDownloadedUpdateApks()
            }
        }
        // Automatically check GitHub Releases for app updates in the background on real devices
        if (!Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            viewModelScope.launch(Dispatchers.IO) {
                kotlinx.coroutines.delay(2500L)
                if (_settings.value.autoCheckUpdates) {
                    runCatching {
                        checkForAppUpdates(manualUserTrigger = false)
                    }
                }
            }
        }
        // Observe media playback controller to keep preview dialog in sync on autoplay or background track advances
        viewModelScope.launch {
            mediaPlaybackController.currentFileState.collect { playingFile ->
                runCatching {
                    if (playingFile != null) {
                        val currentPreview = _previewState.value
                        if (currentPreview != null && isAudioFileReference(currentPreview.currentFile)) {
                            if (!currentPreview.currentFile.matchesMedia(playingFile)) {
                                val list = currentPreview.siblingMedia
                                val idx = list.indexOfFirst { it.matchesMedia(playingFile) }
                                _previewState.value = currentPreview.copy(
                                    currentFile = playingFile,
                                    initialMediaIndex = if (idx >= 0) idx else currentPreview.initialMediaIndex
                                )
                                _previewFile.value = playingFile
                            }
                        }
                    }
                }
            }
        }
    }

    @Volatile
    private var lastCategoryPrewarmEpochMs: Long = 0L

    fun refreshCategoryCountsAndPrewarm(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastCategoryPrewarmEpochMs < 45_000L && _categoryCounts.value.isNotEmpty()) {
            return
        }
        lastCategoryPrewarmEpochMs = now
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val showHidden = _settings.value.showHiddenFiles
                val thresholdBytes = _settings.value.largeFileThresholdMb * 1024L * 1024L
                _categoryCounts.value = runCatching {
                    mediaStoreProvider.queryCategoryCounts(thresholdBytes)
                }.getOrDefault(emptyMap())
                // Pre-warm common categories in the background with cooperative yields so UI scrolling stays silky smooth
                listOf(
                    FileCategory.IMAGES,
                    FileCategory.RECENT_FILES,
                    FileCategory.VIDEOS,
                    FileCategory.AUDIO,
                    FileCategory.DOCUMENTS,
                    FileCategory.ARCHIVES,
                    FileCategory.APPLICATIONS,
                    FileCategory.LARGE_FILES
                ).forEach { cat ->
                    kotlinx.coroutines.yield()
                    runCatching {
                        val rawItems = mediaStoreProvider.queryByCategory(cat, thresholdBytes)
                        val items = if (cat == FileCategory.RECENT_FILES) {
                            val stalePaths = mutableListOf<String>()
                            val openedPairs = recentFiles.value.mapNotNull { rec ->
                                if (rec.providerType == ProviderType.SAF.name) {
                                    resolveRecentSafReference(rec)?.let { it to rec.lastAccessedAt }
                                } else {
                                    val f = File(rec.uriOrPath)
                                    if (f.exists() && f.canRead() && !f.isDirectory) {
                                        localProvider.toFileReference(f) to rec.lastAccessedAt
                                    } else {
                                        stalePaths.add(rec.uriOrPath)
                                        null
                                    }
                                }
                            }
                            stalePaths.forEach { p -> runCatching { dao.removeRecentFile(p) } }
                            RecentFilesEngine.mergeDeviceAndOpened(
                                deviceFiles = rawItems,
                                openedFiles = openedPairs,
                                nowEpochMs = System.currentTimeMillis(),
                                showHidden = true
                            )
                        } else {
                            rawItems
                        }
                        categoryCache[cat] = items
                        categoryCacheAt[cat] = System.currentTimeMillis()
                        if (cat != FileCategory.APPLICATIONS) {
                            val count = if (showHidden) items.size else items.count { !it.isHidden && !isPathInsideHiddenFolder(it.uriOrPath) }
                            _categoryCounts.value = _categoryCounts.value + (cat to count)
                        }
                    }
                }
            }
        }
    }

    fun openNetworkTab(tabIndex: Int) {
        _selectedNetworkTab.value = tabIndex
        _currentDestination.value = OpenFileDestination.NETWORK
    }

    fun showStatus(message: String) {
        _statusMessage.value = System.nanoTime() to message
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    // ---------------------------------------------------------------------------------------------
    // Navigation & Directory Browsing
    // ---------------------------------------------------------------------------------------------

    fun navigateToDestination(destination: OpenFileDestination) {
        clearSelection()
        _currentDestination.value = destination
        when (destination) {
            OpenFileDestination.HOME -> refreshCategoryCountsAndPrewarm()
            OpenFileDestination.INTERNAL_STORAGE -> openPrimaryStorageRoot()
            OpenFileDestination.DOWNLOADS -> openCategoryOrSpecialFolder(FileCategory.DOWNLOADS)
            OpenFileDestination.IMAGES -> openCategoryOrSpecialFolder(FileCategory.IMAGES)
            OpenFileDestination.VIDEOS -> openCategoryOrSpecialFolder(FileCategory.VIDEOS)
            OpenFileDestination.AUDIO -> openCategoryOrSpecialFolder(FileCategory.AUDIO)
            OpenFileDestination.DOCUMENTS -> openCategoryOrSpecialFolder(FileCategory.DOCUMENTS)
            OpenFileDestination.ARCHIVES -> openCategoryOrSpecialFolder(FileCategory.ARCHIVES)
            OpenFileDestination.LARGE_FILES -> openCategoryOrSpecialFolder(FileCategory.LARGE_FILES)
            OpenFileDestination.RECENT_FILES -> openCategoryOrSpecialFolder(FileCategory.RECENT_FILES)
            OpenFileDestination.APPLICATIONS -> loadApplications(_includeSystemApps.value)
            OpenFileDestination.STORAGE_ANALYSIS -> {
                refreshStorageVolumes(force = true)
                if (_analysisReport.value == null && !_isAnalyzingStorage.value) {
                    runStorageAnalysis()
                }
            }
            else -> {}
        }
    }

    fun openVolumeInBrowser(rootReference: FileReference) {
        clearSelection()
        _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
        openDirectory(rootReference)
    }

    fun openPrimaryStorageRoot() {
        runCatching {
            val rootDir = localProvider.getPrimaryRootDirectory()
            val ref = localProvider.toFileReference(rootDir)
            openDirectory(ref)
        }.onFailure { err ->
            showStatus("Unable to open storage root: ${err.message}")
        }
    }

    fun openDirectory(directory: FileReference) {
        if (directory.providerType in setOf(ProviderType.FTP, ProviderType.FTPS, ProviderType.SFTP, ProviderType.SMB)) {
            val activeProf = _browserState.value.activeRemoteProfile
            if (activeProf != null) {
                openRemoteNetworkDirectory(activeProf, directory.uriOrPath)
                return
            }
        }
        val allowSystemRootBrowse = directory.providerType == ProviderType.ROOT ||
            (directory.providerType == ProviderType.SHIZUKU && shizukuState.value.uid == 0)
        if (!allowSystemRootBrowse && (directory.providerType == ProviderType.LOCAL || directory.providerType == ProviderType.SHIZUKU)) {
            val norm = directory.uriOrPath.replace('\\', '/').trimEnd('/')
            if (isRestrictedSystemPath(norm)) {
                _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                openPrimaryStorageRoot()
                return
            }
        }

        browseDirectoryJob?.cancel()
        recursiveSearchJob?.cancel()
        val isRemoteOrEmpty = directory.providerType.isRemote || _browserState.value.items.isEmpty()
        val currentSettings = settings.value
        val immediateCrumbs = runCatching { buildBreadcrumbs(directory) }.getOrDefault(listOf(directory))
        _browserState.value = _browserState.value.copy(
            currentDirectory = directory,
            breadcrumbs = immediateCrumbs,
            selectedUris = emptySet(),
            searchQuery = "",
            recursiveSearchResults = null,
            isSearchingRecursively = false,
            isLoading = isRemoteOrEmpty,
            errorMessage = null,
            activeCategoryFilter = null,
            inspectArchiveFile = null,
            archiveEntries = emptyList(),
            activeRemoteProfile = null,
            currentSortField = currentSettings.defaultSortField,
            currentSortOrder = currentSettings.defaultSortOrder
        )
        browseDirectoryJob = viewModelScope.launch {
            try {
                // Run breadcrumbs + listing + sort + childCount all on IO/Default — one single pass
                val (effectiveDir, crumbs, sortedItems) = withContext(Dispatchers.IO) {
                    val crumbs = buildBreadcrumbs(directory)
                    val primaryRootPath = localProvider.getPrimaryRootDirectory().absolutePath
                    val isRestrictedLocal = (directory.providerType == ProviderType.LOCAL || directory.providerType == ProviderType.SHIZUKU) &&
                        localProvider.isRestrictedAndroidDirectory(File(directory.uriOrPath))
                    val shizukuReady = isRestrictedLocal && shizukuManager.refreshStatus().isReady
                    val grantedSafRef = if (isRestrictedLocal && !shizukuReady) {
                        safProvider.findGrantedSafReferenceForLocalPath(directory.uriOrPath, primaryRootPath)
                    } else null
                    val useRootProvider = directory.providerType == ProviderType.ROOT ||
                        (isRestrictedLocal && !shizukuReady && grantedSafRef == null && rootProvider.isRootAvailable())
                    val resolvedDir = when {
                        shizukuReady && directory.providerType == ProviderType.LOCAL ->
                            shizukuProvider.toShizukuReference(directory.uriOrPath, isDirectory = true)
                        grantedSafRef != null -> grantedSafRef
                        useRootProvider && directory.providerType != ProviderType.ROOT ->
                            rootProvider.toRootReference(directory.uriOrPath, isDirectory = true)
                        else -> directory
                    }

                    val listResult = when {
                        directory.providerType == ProviderType.SAF ->
                            safProvider.listChildren(directory, currentSettings.showHiddenFiles)
                        directory.providerType == ProviderType.SHIZUKU || shizukuReady ->
                            shizukuProvider.listChildren(resolvedDir, currentSettings.showHiddenFiles)
                        grantedSafRef != null ->
                            safProvider.listChildren(grantedSafRef, currentSettings.showHiddenFiles)
                        useRootProvider ->
                            rootProvider.listChildren(resolvedDir, currentSettings.showHiddenFiles)
                        else -> {
                            val rawRes = localProvider.listChildren(directory, currentSettings.showHiddenFiles)
                            if (isRestrictedLocal && localProvider.isTopRestrictedContainer(File(directory.uriOrPath))) {
                                val childSafGrants = safProvider.findChildSafGrantsForParentLocalPath(directory.uriOrPath, primaryRootPath)
                                rawRes.map { items ->
                                    items.map { item ->
                                        if (item.displayName in childSafGrants || "*" in childSafGrants) {
                                            item.copy(
                                                metadata = (item.metadata - "restrictedAppFolder") + ("safMounted" to "true")
                                            )
                                        } else item
                                    }
                                }
                            } else {
                                rawRes
                            }
                        }
                    }
                    val sorted = listResult.getOrNull()?.let { rawItems ->
                        val sortedList = runCatching {
                            FileSortAndFilterEngine.sortFiles(
                                files = rawItems,
                                field = currentSettings.defaultSortField,
                                order = currentSettings.defaultSortOrder
                            )
                        }.getOrDefault(rawItems)
                        val folderCount = sortedList.count { it.isDirectory }
                        if (directory.providerType == ProviderType.LOCAL && grantedSafRef == null && folderCount in 1..40) {
                            sortedList.map { item ->
                                if (item.isDirectory && item.metadata["childCount"] == null && item.metadata["restrictedAppFolder"] == null) {
                                    val count = runCatching {
                                        val list = File(item.uriOrPath).list()
                                        if (currentSettings.showHiddenFiles) list?.size else list?.count { !it.startsWith(".") }
                                    }.getOrNull()
                                    if (count != null) {
                                        item.copy(metadata = item.metadata + ("childCount" to count.toString()))
                                    } else item
                                } else item
                            }
                        } else {
                            sortedList
                        }
                    }
                    Triple(resolvedDir, crumbs, sorted to listResult.exceptionOrNull())
                }
                val (itemsForInitialRender, listError) = sortedItems

                if (listError != null || itemsForInitialRender == null) {
                    _browserState.value = _browserState.value.copy(
                        currentDirectory = effectiveDir,
                        breadcrumbs = crumbs,
                        isLoading = false,
                        errorMessage = listError?.message ?: "Unable to read directory"
                    )
                    return@launch
                }

                _browserState.value = _browserState.value.copy(
                    currentDirectory = effectiveDir,
                    breadcrumbs = crumbs,
                    items = itemsForInitialRender,
                    isLoading = false,
                    errorMessage = null
                )
                if (directory.providerType == ProviderType.LOCAL && !directory.uriOrPath.startsWith("content://")) {
                    recordLastOpenedFolder(directory.uriOrPath)
                }

                // For huge directories (>40 folders), enrich child counts in the background
                val folderCount = itemsForInitialRender.count { it.isDirectory }
                if (directory.providerType == ProviderType.LOCAL && folderCount > 40) {
                    val enriched = withContext(Dispatchers.IO) {
                        runCatching {
                            itemsForInitialRender.map { item ->
                                if (item.isDirectory && item.metadata["childCount"] == null) {
                                    val count = runCatching {
                                        val list = File(item.uriOrPath).list()
                                        if (currentSettings.showHiddenFiles) list?.size else list?.count { !it.startsWith(".") }
                                    }.getOrNull()
                                    if (count != null) {
                                        item.copy(metadata = item.metadata + ("childCount" to count.toString()))
                                    } else {
                                        item
                                    }
                                } else {
                                    item
                                }
                            }
                        }.getOrDefault(itemsForInitialRender)
                    }
                    if (_browserState.value.currentDirectory?.uriOrPath == directory.uriOrPath) {
                        _browserState.value = _browserState.value.copy(items = enriched)
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _browserState.value = _browserState.value.copy(
                    currentDirectory = directory,
                    breadcrumbs = immediateCrumbs,
                    isLoading = false,
                    errorMessage = err.message ?: "Unable to read directory"
                )
            }
        }
    }

    fun pullToRefreshCurrentDirectory() {
        val state = _browserState.value
        if (state.isRefreshing) return
        val savedSearchQuery = state.searchQuery
        val hadRecursiveSearch = state.includeSubfoldersInSearch && savedSearchQuery.trim().length >= 2
        _browserState.value = state.copy(isRefreshing = true)
        viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            try {
                state.activeCategoryFilter?.let { cat ->
                    categoryCache.remove(cat)
                    categoryCacheAt.remove(cat)
                }
                mediaStoreProvider.invalidateSupplementalCache()
                refreshCurrentDirectory()
                browseDirectoryJob?.join()
                if (savedSearchQuery.isNotEmpty()) {
                    if (hadRecursiveSearch) {
                        updateSearchQuery(savedSearchQuery)
                    } else {
                        _browserState.value = _browserState.value.copy(searchQuery = savedSearchQuery)
                    }
                }
                val remaining = 380L - (System.currentTimeMillis() - startedAt)
                if (remaining > 0L) kotlinx.coroutines.delay(remaining)
            } finally {
                _browserState.value = _browserState.value.copy(isRefreshing = false)
            }
        }
    }

    fun refreshCurrentDirectory() {
        val state = _browserState.value
        RecursiveFileSearchEngine.invalidateCache(state.currentDirectory?.uriOrPath)
        when {
            state.activeRemoteProfile != null -> {
                val path = state.currentDirectory?.uriOrPath ?: state.activeRemoteProfile.remoteInitialPath
                openRemoteNetworkDirectory(state.activeRemoteProfile, path)
            }
            state.activeCategoryFilter != null -> {
                openCategoryOrSpecialFolder(
                    state.activeCategoryFilter,
                    state.currentSortField,
                    state.currentSortOrder,
                    preserveCategoryFolder = state.activeCategoryFolder
                )
            }
            state.currentDirectory != null -> {
                openDirectory(state.currentDirectory)
            }
        }
    }

    fun isRestrictedSystemPath(path: String?): Boolean {
        if (path.isNullOrBlank()) return true
        val norm = path.replace('\\', '/').trimEnd('/')
        val withoutDrive = if (norm.length >= 2 && norm[1] == ':') norm.substring(2) else norm
        return withoutDrive.isEmpty() ||
            withoutDrive == "/" ||
            withoutDrive == "/storage" ||
            withoutDrive == "/storage/emulated" ||
            withoutDrive == "/storage/self" ||
            withoutDrive == "/mnt" ||
            withoutDrive == "/mnt/media_rw"
    }

    fun findVolumeRoot(path: String): String {
        val norm = path.replace('\\', '/').trimEnd('/')
        val primaryRoot = localProvider.getPrimaryRootDirectory().absolutePath.replace('\\', '/').trimEnd('/')
        if (isRestrictedSystemPath(norm)) {
            return primaryRoot
        }

        val drivePrefix = if (norm.length >= 2 && norm[1] == ':') norm.substring(0, 2) else ""
        val withoutDrive = if (norm.length >= 2 && norm[1] == ':') norm.substring(2) else norm

        val workspacePath = localProvider.getAppWorkspaceDirectory().absolutePath.replace('\\', '/').trimEnd('/')
        if (norm == workspacePath || norm.startsWith("$workspacePath/")) {
            return workspacePath
        }

        if (norm == primaryRoot || norm.startsWith("$primaryRoot/")) {
            return primaryRoot
        }

        // Check active / discovered volumes in storageVolumes StateFlow
        for (vol in storageVolumes.value) {
            val volRoot = vol.rootReference.uriOrPath.replace('\\', '/').trimEnd('/')
            if (volRoot.isNotEmpty() && (norm == volRoot || norm.startsWith("$volRoot/"))) {
                return volRoot
            }
        }

        // Check discovered physical removable storage roots (SD card, USB OTG)
        val removableDirs = runCatching { localProvider.discoverRemovableStorageDirectories() }.getOrDefault(emptyList())
        for ((_, file) in removableDirs) {
            val remRoot = file.absolutePath.replace('\\', '/').trimEnd('/')
            if (remRoot.isNotEmpty() && (norm == remRoot || norm.startsWith("$remRoot/"))) {
                return remRoot
            }
        }

        // Pattern check for Android mount locations: /storage/<uuid>
        if (withoutDrive.startsWith("/storage/")) {
            val sub = withoutDrive.removePrefix("/storage/")
            return if (sub.startsWith("emulated/")) {
                val userId = sub.removePrefix("emulated/").substringBefore('/')
                "$drivePrefix/storage/emulated/$userId"
            } else if (sub.startsWith("self/")) {
                primaryRoot
            } else {
                val volumeId = sub.substringBefore('/')
                "$drivePrefix/storage/$volumeId"
            }
        }
        if (withoutDrive.startsWith("/mnt/media_rw/")) {
            val volumeId = withoutDrive.removePrefix("/mnt/media_rw/").substringBefore('/')
            return "$drivePrefix/mnt/media_rw/$volumeId"
        }

        // For host test environments or app private data directories
        val app = getApplication<android.app.Application>()
        val appDataRoot = runCatching { app.filesDir.parentFile?.absolutePath?.replace('\\', '/')?.trimEnd('/') }.getOrNull()
        if (appDataRoot != null && (norm == appDataRoot || norm.startsWith("$appDataRoot/"))) {
            return appDataRoot
        }

        return primaryRoot
    }

    fun isVolumeRoot(path: String): Boolean {
        val norm = path.replace('\\', '/').trimEnd('/')
        if (isRestrictedSystemPath(norm)) return true
        val volRoot = findVolumeRoot(norm)
        val volRootNorm = volRoot.replace('\\', '/').trimEnd('/')
        val normWithoutDrive = if (norm.length >= 2 && norm[1] == ':') norm.substring(2) else norm
        val volWithoutDrive = if (volRootNorm.length >= 2 && volRootNorm[1] == ':') volRootNorm.substring(2) else volRootNorm
        return norm == volRootNorm || normWithoutDrive == volWithoutDrive
    }

    fun navigateUpInBrowser(): Boolean {
        val state = _browserState.value
        if (state.searchQuery.isNotEmpty()) {
            recursiveSearchJob?.cancel()
            _browserState.value = state.copy(
                searchQuery = "",
                recursiveSearchResults = null,
                isSearchingRecursively = false
            )
            return true
        }
        if (state.isMultiSelectActive) {
            clearSelection()
            return true
        }
        if (state.inspectArchiveFile != null) {
            if (state.archiveSubPath.isNotEmpty()) {
                val parentSub = if (state.archiveSubPath.contains('/')) {
                    state.archiveSubPath.substringBeforeLast('/')
                } else {
                    ""
                }
                _browserState.value = state.copy(archiveSubPath = parentSub)
                return true
            }
            _browserState.value = state.copy(inspectArchiveFile = null, archiveEntries = emptyList(), archiveSubPath = "")
            return true
        }
        if (state.activeCategoryFilter != null && state.activeCategoryFolder != null) {
            closeCategoryFolder()
            return true
        }
        val current = state.currentDirectory ?: return false
        val parentPath = current.parentUriOrPath

        if (state.activeRemoteProfile != null) {
            if (current.uriOrPath == "/" || current.uriOrPath == state.activeRemoteProfile.remoteInitialPath || parentPath == null) return false
            openRemoteNetworkDirectory(state.activeRemoteProfile, parentPath)
            return true
        }

        if (parentPath == null) return false

        if (current.providerType == ProviderType.ROOT ||
            (current.providerType == ProviderType.SHIZUKU && shizukuState.value.uid == 0 && !current.uriOrPath.startsWith("/storage/emulated/0"))
        ) {
            val norm = RootFileSystemProvider.normalizeRootPath(current.uriOrPath)
            if (norm == "/") return false
            val parentDirPath = if (norm.lastIndexOf('/') <= 0) "/" else norm.substringBeforeLast('/')
            val parentRef = if (current.providerType == ProviderType.ROOT) {
                rootProvider.toRootReference(parentDirPath, isDirectory = true)
            } else {
                shizukuProvider.toShizukuReference(parentDirPath, isDirectory = true).let {
                    if (parentDirPath == "/") it.copy(displayName = "Root (/)") else it
                }
            }
            openDirectory(parentRef)
            return true
        }
        if (current.providerType == ProviderType.LOCAL || current.providerType == ProviderType.SHIZUKU) {
            val currentNorm = current.uriOrPath.replace('\\', '/').trimEnd('/')
            val currentWithoutDrive = if (currentNorm.length >= 2 && currentNorm[1] == ':') currentNorm.substring(2) else currentNorm
            val volumeRoot = findVolumeRoot(current.uriOrPath)
            val volumeRootNorm = volumeRoot.replace('\\', '/').trimEnd('/')
            val volumeRootWithoutDrive = if (volumeRootNorm.length >= 2 && volumeRootNorm[1] == ':') volumeRootNorm.substring(2) else volumeRootNorm

            // If already at the volume root, cannot navigate up within local volume - let back handler return to Home
            if (isVolumeRoot(currentNorm) || currentWithoutDrive == volumeRootWithoutDrive) {
                return false
            }

            val parentCrumbs = state.breadcrumbs.dropLast(1)
            if (parentCrumbs.isNotEmpty()) {
                val target = parentCrumbs.last()
                val targetNorm = target.uriOrPath.replace('\\', '/').trimEnd('/')
                if (!isRestrictedSystemPath(targetNorm)) {
                    openDirectory(target)
                    return true
                }
            }

            val parentFile = File(parentPath)
            val parentNorm = parentFile.absolutePath.replace('\\', '/').trimEnd('/')
            val parentWithoutDrive = if (parentNorm.length >= 2 && parentNorm[1] == ':') parentNorm.substring(2) else parentNorm
            if (isRestrictedSystemPath(parentWithoutDrive) || parentWithoutDrive.length < volumeRootWithoutDrive.length) {
                return false
            }
            if (parentFile.exists() && parentFile.canRead()) {
                openDirectory(localProvider.toFileReference(parentFile))
                return true
            }
            return false
        } else if (current.providerType == ProviderType.SAF) {
            val parentCrumbs = state.breadcrumbs.dropLast(1)
            if (parentCrumbs.isNotEmpty()) {
                openDirectory(parentCrumbs.last())
                return true
            }
        }
        return false
    }

    private fun buildBreadcrumbs(current: FileReference): List<FileReference> {
        if (current.providerType == ProviderType.ROOT ||
            (current.providerType == ProviderType.SHIZUKU && shizukuState.value.uid == 0 && !current.uriOrPath.startsWith("/storage/emulated/0"))
        ) {
            val norm = RootFileSystemProvider.normalizeRootPath(current.uriOrPath)
            val makeRef: (String) -> FileReference = { path ->
                if (current.providerType == ProviderType.ROOT) {
                    rootProvider.toRootReference(path, isDirectory = true)
                } else {
                    shizukuProvider.toShizukuReference(path, isDirectory = true).let {
                        if (path == "/") it.copy(displayName = "Root (/)") else it
                    }
                }
            }
            val result = mutableListOf(makeRef("/"))
            if (norm != "/") {
                var acc = ""
                for (segment in norm.trimStart('/').split('/')) {
                    if (segment.isBlank()) continue
                    acc += "/$segment"
                    result.add(makeRef(acc))
                }
            }
            return result
        }
        if (current.providerType != ProviderType.LOCAL && current.providerType != ProviderType.SHIZUKU) {
            val existing = _browserState.value.breadcrumbs
            val idx = existing.indexOfFirst { it.uriOrPath == current.uriOrPath }
            return if (idx >= 0) existing.take(idx + 1) else existing + current
        }
        val currentNorm = current.uriOrPath.replace('\\', '/').trimEnd('/')
        if (isRestrictedSystemPath(currentNorm)) {
            val primaryRoot = localProvider.getPrimaryRootDirectory()
            return listOf(
                localProvider.toFileReference(primaryRoot).copy(displayName = "Internal Storage")
            )
        }

        val baseRoot = findVolumeRoot(current.uriOrPath)
        val baseRootNorm = baseRoot.replace('\\', '/').trimEnd('/')
        val baseRootWithoutDrive = if (baseRootNorm.length >= 2 && baseRootNorm[1] == ':') baseRootNorm.substring(2) else baseRootNorm

        val hasDriveInInput = currentNorm.length >= 2 && currentNorm[1] == ':'

        val crumbs = mutableListOf<FileReference>()
        var pointer: File? = File(current.uriOrPath)
        while (pointer != null) {
            val pointerNorm = pointer.absolutePath.replace('\\', '/').trimEnd('/')
            val pointerWithoutDrive = if (pointerNorm.length >= 2 && pointerNorm[1] == ':') pointerNorm.substring(2) else pointerNorm
            if (isRestrictedSystemPath(pointerWithoutDrive)) break

            val isAtBaseRoot = pointerWithoutDrive == baseRootWithoutDrive || pointerNorm == baseRootNorm

            val rawRef = localProvider.toFileReference(pointer)
            val adjustedRef = if (!hasDriveInInput && rawRef.uriOrPath.length >= 2 && rawRef.uriOrPath[1] == ':') {
                rawRef.copy(
                    uriOrPath = pointerWithoutDrive,
                    parentUriOrPath = rawRef.parentUriOrPath?.let { p ->
                        val pNorm = p.replace('\\', '/').trimEnd('/')
                        if (pNorm.length >= 2 && pNorm[1] == ':') pNorm.substring(2) else pNorm
                    }
                )
            } else {
                rawRef
            }

            val pointerRef = if (isAtBaseRoot) {
                val matchingVol = storageVolumes.value.firstOrNull {
                    val volNorm = it.rootReference.uriOrPath.replace('\\', '/').trimEnd('/')
                    val volWithoutDrive = if (volNorm.length >= 2 && volNorm[1] == ':') volNorm.substring(2) else volNorm
                    volWithoutDrive == baseRootWithoutDrive
                }
                if (matchingVol != null) {
                    adjustedRef.copy(displayName = matchingVol.title)
                } else if (baseRootWithoutDrive.startsWith("/storage/") && !baseRootWithoutDrive.contains("emulated")) {
                    val volId = baseRootWithoutDrive.removePrefix("/storage/").substringBefore('/')
                    adjustedRef.copy(displayName = "SD Card ($volId)")
                } else if (baseRootWithoutDrive.contains("emulated")) {
                    adjustedRef.copy(displayName = "Internal Storage")
                } else {
                    adjustedRef
                }
            } else {
                adjustedRef
            }
            crumbs.add(0, pointerRef)
            if (isAtBaseRoot || pointer.parentFile == null) break
            pointer = pointer.parentFile
        }
        return if (crumbs.isNotEmpty()) crumbs else listOf(current)
    }

    fun isPathInsideHiddenFolder(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val norm = path.replace('\\', '/')
        val parent = if (norm.contains('/')) norm.substringBeforeLast('/') else return false
        return parent.split('/').any { segment -> segment.startsWith('.') && segment != "." && segment != ".." }
    }

    fun defaultSortForCategory(category: FileCategory?, currentSettings: AppSettingsState): Pair<SortField, SortOrder> {
        return when (category) {
            FileCategory.IMAGES -> SortField.DATE to SortOrder.DESCENDING
            FileCategory.AUDIO -> SortField.NAME to SortOrder.ASCENDING
            FileCategory.VIDEOS -> SortField.NAME to SortOrder.ASCENDING
            FileCategory.DOCUMENTS -> SortField.NAME to SortOrder.ASCENDING
            FileCategory.RECENT_FILES -> SortField.DATE to SortOrder.DESCENDING
            FileCategory.LARGE_FILES -> SortField.SIZE to SortOrder.DESCENDING
            else -> currentSettings.defaultSortField to currentSettings.defaultSortOrder
        }
    }

    fun openCategoryOrSpecialFolder(
        category: FileCategory,
        overrideSortField: SortField? = null,
        overrideSortOrder: SortOrder? = null,
        preserveCategoryFolder: FileReference? = null
    ) {
        if (category == FileCategory.DOWNLOADS) {
            _currentDestination.value = OpenFileDestination.DOWNLOADS
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    val root = localProvider.getPrimaryRootDirectory()
                    val dl = File(root, "Download").apply { if (!exists()) mkdirs() }
                    openDirectory(localProvider.toFileReference(dl))
                }.onFailure { err ->
                    showStatus("Unable to open Downloads: ${err.message}")
                }
            }
            return
        }
        browseDirectoryJob?.cancel()
        recursiveSearchJob?.cancel()
        val currentSettings = settings.value
        val (sortField, sortOrder) = if (overrideSortField != null && overrideSortOrder != null) {
            overrideSortField to overrideSortOrder
        } else {
            defaultSortForCategory(category, currentSettings)
        }
        val mode = if (category == FileCategory.RECENT_FILES) {
            CategoryFolderViewMode.ALL_FILES
        } else {
            currentSettings.categoryFolderViewMode
        }
        val activeRecentFilter = if (category == FileCategory.RECENT_FILES) {
            if (_browserState.value.activeCategoryFilter == FileCategory.RECENT_FILES) {
                _browserState.value.recentFilesFilter
            } else {
                RecentFilesFilter.ALL
            }
        } else {
            RecentFilesFilter.ALL
        }
        val nowMs = System.currentTimeMillis()
        val cachedAt = categoryCacheAt[category] ?: 0L
        val cached = categoryCache[category]?.takeIf { nowMs - cachedAt < 120_000L }
            ?.let { list ->
                if (currentSettings.showHiddenFiles) list else list.filter { !it.isHidden && !isPathInsideHiddenFolder(it.uriOrPath) }
            }
        val initialFolder = if (mode == CategoryFolderViewMode.BY_FOLDER) preserveCategoryFolder else null
        val initialItems = if (cached != null) {
            if (category == FileCategory.RECENT_FILES) {
                val filteredRecent = RecentFilesEngine.applyFilter(cached, activeRecentFilter, nowMs)
                if (sortField == SortField.DATE && sortOrder == SortOrder.DESCENDING) {
                    filteredRecent
                } else {
                    runCatching { FileSortAndFilterEngine.sortFiles(filteredRecent, sortField, sortOrder) }.getOrDefault(filteredRecent)
                }
            } else if (initialFolder != null) {
                val folderFiles = cached.filter { itemBelongsToFolder(it, initialFolder) }
                if (folderFiles.isNotEmpty()) {
                    runCatching { FileSortAndFilterEngine.sortFiles(folderFiles, sortField, sortOrder) }.getOrDefault(folderFiles)
                } else {
                    groupCategoryItemsByFolder(cached, category, sortField, sortOrder)
                }
            } else if (mode == CategoryFolderViewMode.BY_FOLDER) {
                groupCategoryItemsByFolder(cached, category, sortField, sortOrder)
            } else {
                runCatching { FileSortAndFilterEngine.sortFiles(cached, sortField, sortOrder) }.getOrDefault(cached)
            }
        } else {
            emptyList()
        }
        _browserState.value = _browserState.value.copy(
            currentDirectory = null,
            breadcrumbs = emptyList(),
            items = initialItems,
            isLoading = cached == null,
            selectedUris = emptySet(),
            searchQuery = "",
            recursiveSearchResults = null,
            isSearchingRecursively = false,
            activeCategoryFilter = category,
            recentFilesFilter = activeRecentFilter,
            categoryFolderViewMode = mode,
            activeCategoryFolder = initialFolder,
            inspectArchiveFile = null,
            activeRemoteProfile = null,
            errorMessage = null,
            currentSortField = sortField,
            currentSortOrder = sortOrder
        )
        browseDirectoryJob = viewModelScope.launch {
            try {
                val thresholdBytes = currentSettings.largeFileThresholdMb * 1024L * 1024L
                val indexedItems = withContext(Dispatchers.IO) {
                    runCatching { mediaStoreProvider.queryByCategory(category, thresholdBytes) }.getOrDefault(emptyList())
                }
                val combinedItems = if (category == FileCategory.RECENT_FILES) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val stalePaths = mutableListOf<String>()
                            val openedPairs = recentFiles.value.mapNotNull { rec ->
                                if (rec.providerType == ProviderType.SAF.name) {
                                    resolveRecentSafReference(rec)?.let { it to rec.lastAccessedAt }
                                } else {
                                    val f = File(rec.uriOrPath)
                                    if (f.exists() && f.canRead() && !f.isDirectory) {
                                        localProvider.toFileReference(f) to rec.lastAccessedAt
                                    } else {
                                        stalePaths.add(rec.uriOrPath)
                                        null
                                    }
                                }
                            }
                            // Prune deleted/moved local entries from Room DB so Home & Recent stay accurate
                            stalePaths.forEach { path -> runCatching { dao.removeRecentFile(path) } }
                            RecentFilesEngine.mergeDeviceAndOpened(
                                deviceFiles = indexedItems,
                                openedFiles = openedPairs,
                                nowEpochMs = System.currentTimeMillis(),
                                showHidden = true
                            )
                        }.getOrDefault(indexedItems)
                    }
                } else {
                    indexedItems
                }
                categoryCache[category] = combinedItems
                categoryCacheAt[category] = System.currentTimeMillis()
                val visibleItems = if (currentSettings.showHiddenFiles) combinedItems else combinedItems.filter { !it.isHidden && !isPathInsideHiddenFolder(it.uriOrPath) }
                if (category == FileCategory.RECENT_FILES) {
                    _categoryCounts.value = _categoryCounts.value + (FileCategory.RECENT_FILES to visibleItems.size)
                }
                var resolvedFolder = if (mode == CategoryFolderViewMode.BY_FOLDER) preserveCategoryFolder else null
                val displayItems = if (category == FileCategory.RECENT_FILES) {
                    val currentFilter = _browserState.value.recentFilesFilter
                    val filteredRecent = RecentFilesEngine.applyFilter(visibleItems, currentFilter, System.currentTimeMillis())
                    if (sortField == SortField.DATE && sortOrder == SortOrder.DESCENDING) {
                        filteredRecent
                    } else {
                        withContext(Dispatchers.Default) {
                            runCatching { FileSortAndFilterEngine.sortFiles(filteredRecent, sortField, sortOrder) }.getOrDefault(filteredRecent)
                        }
                    }
                } else if (resolvedFolder != null) {
                    val folderFiles = visibleItems.filter { itemBelongsToFolder(it, resolvedFolder!!) }
                    if (folderFiles.isNotEmpty()) {
                        withContext(Dispatchers.Default) {
                            runCatching { FileSortAndFilterEngine.sortFiles(folderFiles, sortField, sortOrder) }.getOrDefault(folderFiles)
                        }
                    } else {
                        resolvedFolder = null
                        groupCategoryItemsByFolder(visibleItems, category, sortField, sortOrder)
                    }
                } else if (mode == CategoryFolderViewMode.BY_FOLDER) {
                    groupCategoryItemsByFolder(visibleItems, category, sortField, sortOrder)
                } else {
                    withContext(Dispatchers.Default) {
                        runCatching {
                            FileSortAndFilterEngine.sortFiles(
                                visibleItems,
                                sortField,
                                sortOrder
                            )
                        }.getOrDefault(visibleItems)
                    }
                }
                _browserState.value = _browserState.value.copy(
                    currentDirectory = null,
                    breadcrumbs = emptyList(),
                    items = displayItems,
                    isLoading = false,
                    currentSortField = sortField,
                    currentSortOrder = sortOrder,
                    categoryFolderViewMode = mode,
                    activeCategoryFolder = resolvedFolder
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Throwable) {
                _browserState.value = _browserState.value.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Failed to query category"
                )
            }
        }
    }

    fun setRecentFilesFilter(filter: RecentFilesFilter) {
        val state = _browserState.value
        if (state.activeCategoryFilter != FileCategory.RECENT_FILES) return
        val rawList = categoryCache[FileCategory.RECENT_FILES]
        if (rawList == null) {
            _browserState.value = state.copy(recentFilesFilter = filter, selectedUris = emptySet())
            openCategoryOrSpecialFolder(FileCategory.RECENT_FILES, state.currentSortField, state.currentSortOrder)
            return
        }
        val showHidden = _settings.value.showHiddenFiles
        val visibleItems = if (showHidden) rawList else rawList.filter { !it.isHidden && !isPathInsideHiddenFolder(it.uriOrPath) }
        val filtered = RecentFilesEngine.applyFilter(visibleItems, filter, System.currentTimeMillis())
        val ordered = if (state.currentSortField == SortField.DATE && state.currentSortOrder == SortOrder.DESCENDING) {
            filtered
        } else {
            runCatching {
                FileSortAndFilterEngine.sortFiles(filtered, state.currentSortField, state.currentSortOrder)
            }.getOrDefault(filtered)
        }
        _browserState.value = state.copy(
            recentFilesFilter = filter,
            items = ordered,
            selectedUris = emptySet()
        )
    }

    fun refreshRecentFiles() {
        categoryCache.remove(FileCategory.RECENT_FILES)
        categoryCacheAt.remove(FileCategory.RECENT_FILES)
        mediaStoreProvider.invalidateSupplementalCache()
        val state = _browserState.value
        openCategoryOrSpecialFolder(
            category = FileCategory.RECENT_FILES,
            overrideSortField = state.currentSortField,
            overrideSortOrder = state.currentSortOrder
        )
    }

    fun setCategoryFolderViewMode(mode: CategoryFolderViewMode) {
        _settings.value = _settings.value.copy(categoryFolderViewMode = mode)
        viewModelScope.launch {
            runCatching { settingsStore.setCategoryFolderViewMode(mode) }
        }
        val state = _browserState.value
        val category = state.activeCategoryFilter
        if (category == null) {
            _browserState.value = state.copy(categoryFolderViewMode = mode)
            return
        }
        val rawList = categoryCache[category]
        if (rawList == null) {
            openCategoryOrSpecialFolder(category, state.currentSortField, state.currentSortOrder)
            return
        }
        val currentSettings = _settings.value
        val visibleItems = if (currentSettings.showHiddenFiles) rawList else rawList.filter { !it.isHidden && !isPathInsideHiddenFolder(it.uriOrPath) }

        val newItems = if (mode == CategoryFolderViewMode.BY_FOLDER) {
            groupCategoryItemsByFolder(visibleItems, category, state.currentSortField, state.currentSortOrder)
        } else {
            runCatching {
                FileSortAndFilterEngine.sortFiles(visibleItems, state.currentSortField, state.currentSortOrder)
            }.getOrDefault(visibleItems)
        }

        _browserState.value = state.copy(
            categoryFolderViewMode = mode,
            activeCategoryFolder = null,
            items = newItems,
            selectedUris = emptySet(),
            searchQuery = ""
        )
    }

    fun openCategoryFolder(folder: FileReference) {
        val state = _browserState.value
        val category = state.activeCategoryFilter ?: return
        val currentSettings = _settings.value
        val rawList = categoryCache[category] ?: emptyList()
        val visibleItems = if (currentSettings.showHiddenFiles) rawList else rawList.filter { !it.isHidden && !isPathInsideHiddenFolder(it.uriOrPath) }

        val folderFiles = visibleItems.filter { itemBelongsToFolder(it, folder) }
        val sorted = runCatching {
            FileSortAndFilterEngine.sortFiles(folderFiles, state.currentSortField, state.currentSortOrder)
        }.getOrDefault(folderFiles)

        _browserState.value = state.copy(
            activeCategoryFolder = folder,
            items = sorted,
            selectedUris = emptySet(),
            searchQuery = ""
        )
    }

    fun closeCategoryFolder() {
        val state = _browserState.value
        val category = state.activeCategoryFilter ?: return
        val rawList = categoryCache[category]
        if (rawList == null) {
            openCategoryOrSpecialFolder(category, state.currentSortField, state.currentSortOrder)
            return
        }
        val currentSettings = _settings.value
        val visibleItems = if (currentSettings.showHiddenFiles) rawList else rawList.filter { !it.isHidden && !isPathInsideHiddenFolder(it.uriOrPath) }

        val folderItems = groupCategoryItemsByFolder(
            visibleItems,
            category,
            state.currentSortField,
            state.currentSortOrder
        )

        _browserState.value = state.copy(
            activeCategoryFolder = null,
            items = folderItems,
            selectedUris = emptySet(),
            searchQuery = ""
        )
    }

    // ---------------------------------------------------------------------------------------------
    // File Click, Open, Preview, Selection & Search
    // ---------------------------------------------------------------------------------------------

    private fun isLockedFile(item: FileReference): Boolean {
        if (item.extension.equals(FilePasswordEngine.LOCKED_EXTENSION, ignoreCase = true) ||
            item.mimeType.equals(FilePasswordEngine.LOCKED_MIME_TYPE, ignoreCase = true)
        ) {
            return true
        }
        val localPath = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
            ?: if (item.providerType == ProviderType.LOCAL) item.uriOrPath else null
        return localPath != null && FilePasswordEngine.isLockedContainer(File(localPath))
    }

    private fun isArchiveItem(item: FileReference): Boolean {
        val ext = item.extension.lowercase()
        val mime = item.mimeType.lowercase()
        val archiveExts = FileCategory.ARCHIVES.extensions + setOf("zip", "jar", "7z", "tar", "gz", "xz", "tgz", "txz")
        return ext in archiveExts || mime in setOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/x-7z-compressed",
            "application/x-tar",
            "application/gzip",
            "application/x-gzip",
            "application/x-xz"
        )
    }

    private fun isBuiltInDocumentItem(item: FileReference): Boolean {
        val ext = item.extension.lowercase()
        val mime = item.mimeType.lowercase()
        val builtInDocumentExtensions = setOf(
            "docx", "doc", "pptx", "ppt", "xlsx", "xls", "odt", "ods", "odp", "odf",
            "pdf", "epub", "cbz", "cbr", "md", "markdown",
            "txt", "log", "ini", "conf", "kt", "java", "py", "js", "ts", "sh",
            "yaml", "yml", "json", "xml", "html", "htm", "csv", "tsv", "c", "cpp", "h",
            "hpp", "rs", "go", "rb", "php", "sql", "gradle", "properties", "toml"
        )
        val builtInDocumentMimes = setOf(
            "application/pdf",
            "application/x-pdf",
            "application/acrobat",
            "application/vnd.pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.text",
            "application/vnd.oasis.opendocument.spreadsheet",
            "application/vnd.oasis.opendocument.presentation",
            "application/rtf",
            "application/json",
            "application/xml",
            "application/csv",
            "application/x-cbz",
            "application/x-cbr",
            "application/epub+zip"
        )
        return ext in builtInDocumentExtensions || mime in builtInDocumentMimes || mime.startsWith("text/")
    }

    private fun isImageItem(item: FileReference): Boolean {
        val ext = item.extension.lowercase()
        return ext in FileCategory.IMAGES.extensions || item.mimeType.startsWith("image/", ignoreCase = true)
    }

    private fun isAudioItem(item: FileReference): Boolean = isAudioFileReference(item)

    private fun isVideoItem(item: FileReference): Boolean = isVideoFileReference(item)

    /**
     * Direct entry point for external VIEW/EDIT/SEND intents (e.g. Android Print-to-PDF "View",
     * Downloads, WhatsApp, Gmail, or unlocking an `.oflock` file).
     * Always opens directly inside OpenFile's built-in viewer without triggering multi-select or
     * looping back to an external app chooser.
     */
    fun openIncomingExternalFile(item: FileReference) {
        if (_browserState.value.isMultiSelectActive) {
            clearSelection()
        }
        dismissOpenWith()
        closePropertiesSheet()

        // Record in Recent Files (skip ephemeral unlocked temp files so sensitive names/paths are not persisted)
        val normUriPath = item.uriOrPath.replace('\\', '/')
        val isTempUnlocked = normUriPath.contains("/oflock_unlocked/") || normUriPath.contains("/pdf_unlocked/")
        if (!isTempUnlocked) {
            viewModelScope.launch {
                runCatching {
                    dao.upsertRecentFile(
                        RecentFileEntity(
                            uriOrPath = item.uriOrPath,
                            providerType = item.providerType.name,
                            displayName = item.displayName,
                            parentUriOrPath = item.parentUriOrPath,
                            mimeType = item.mimeType,
                            sizeBytes = item.sizeBytes,
                            lastModifiedAt = item.lastModifiedEpochMs
                        )
                    )
                }
            }
        }

        if (isLockedFile(item)) {
            promptUnlockProtectedFile(item, isArchive = false)
            return
        }
        if (isApkFile(item)) {
            // Require explicit in-app review before launching the package installer for external APKs
            openPropertiesSheet(item)
            showStatus("Review APK details before installing")
            return
        }
        if (isArchiveItem(item)) {
            inspectArchive(item)
            return
        }
        if (isAudioItem(item)) {
            val (mediaList, idx) = resolveSiblingMediaPlaylist(item, FileCategory.AUDIO, "audio/")
            mediaPlaybackController.play(item, mediaList, idx)
            openMediaPreview(item)
            return
        }
        if (canPreviewBuiltIn(item)) {
            openBuiltInPreview(item)
            return
        }
        // Fallback: open in built-in preview screen anyway so external clicks never dead-end
        openBuiltInPreview(item)
    }

    fun onFileItemClicked(item: FileReference) {
        val state = _browserState.value
        if (state.isMultiSelectActive) {
            toggleSelection(item)
            return
        }
        val activeSearch = state.searchQuery
        if (activeSearch.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { persistSearchQuery(activeSearch) }
            }
        }
        if (item.isDirectory) {
            if (state.activeCategoryFilter != null && state.categoryFolderViewMode == CategoryFolderViewMode.BY_FOLDER && state.activeCategoryFolder == null) {
                openCategoryFolder(item)
                return
            }
            if (state.activeRemoteProfile != null) {
                openRemoteNetworkDirectory(state.activeRemoteProfile, item.uriOrPath)
            } else {
                _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                openDirectory(item)
            }
            return
        }

        // Password-protected `.oflock` containers always open through OpenFile's unlock flow
        if (isLockedFile(item)) {
            promptUnlockProtectedFile(item, isArchive = false)
            return
        }

        // Record in Recent Files
        viewModelScope.launch {
            dao.upsertRecentFile(
                RecentFileEntity(
                    uriOrPath = item.uriOrPath,
                    providerType = item.providerType.name,
                    displayName = item.displayName,
                    parentUriOrPath = item.parentUriOrPath,
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    lastModifiedAt = item.lastModifiedEpochMs
                )
            )
        }

        // Respect User's File Opening Action Preference
        val currentAction = _settings.value.fileOpenAction
        if (currentAction == FileOpenAction.ASK_OPEN_WITH) {
            requestOpenWith(item)
            return
        }
        if (currentAction == FileOpenAction.ALWAYS_EXTERNAL) {
            // Fall back to OpenFile's built-in viewer if no other external viewer app is installed
            openWithExternalApp(item, forceChooser = true, fallbackToBuiltInPreview = true)
            return
        }

        // 1. Check if supported archive (ZIP, TAR, GZ, XZ, 7Z, JAR) -> open native zip viewer
        if (isArchiveItem(item)) {
            inspectArchive(item)
            return
        }

        // 2. Check if APK -> require explicit in-app review before launching package installer
        if (isApkFile(item)) {
            openPropertiesSheet(item)
            showStatus("Review APK details before installing")
            return
        }

        // 3. Built-in readers for PDF, Office docs, spreadsheets, presentations, CBZ, Markdown, text & code (by extension OR MIME type)
        if (isBuiltInDocumentItem(item)) {
            openBuiltInPreview(item)
            return
        }

        // 4. For images, open in built-in image viewer with swipe support
        if (isImageItem(item)) {
            openBuiltInPreview(item)
            return
        }

        // 5. For audio, video & M3U/M3U8 playlists, open in built-in media player / playlist queue
        if (isAudioItem(item) || isVideoItem(item) || isPlaylistFileReference(item)) {
            openBuiltInPreview(item)
            return
        }

        // 6. For Remote Network files (FTP/SFTP/SMB), show built-in preview
        if (item.providerType != ProviderType.LOCAL && item.providerType != ProviderType.MEDIA_STORE && item.providerType != ProviderType.SAF) {
            openBuiltInPreview(item)
            return
        }

        // 7. Standard File Manager behavior: launch external / system handler
        // Falls back to built-in previewer if no other external app is installed for this file type.
        openWithExternalApp(item, forceChooser = false, fallbackToBuiltInPreview = true)
    }

    fun openBuiltInPreview(item: FileReference) {
        if ((item.providerType == ProviderType.SHIZUKU || item.providerType == ProviderType.ROOT) && item.metadata["localBackingPath"].isNullOrBlank()) {
            viewModelScope.launch {
                val staged = if (item.providerType == ProviderType.ROOT) {
                    rootProvider.stageToCacheFile(item)
                } else {
                    shizukuProvider.stageToCacheFile(item)
                }
                if (staged != null) {
                    openBuiltInPreview(item.copy(metadata = item.metadata + ("localBackingPath" to staged.absolutePath)))
                } else {
                    showStatus("Unable to read '${item.displayName}'")
                }
            }
            return
        }
        if (isPlaylistFileReference(item)) {
            openM3uPlaylist(item)
            return
        }
        val isAudio = isAudioItem(item)
        val isVideo = isVideoItem(item)
        if (isImageItem(item)) {
            val currentItems = _browserState.value.items
            val images = currentItems.filter { isImageItem(it) }
            val idx = images.indexOfFirst { it.uriOrPath == item.uriOrPath }.coerceAtLeast(0)
            _previewState.value = FilePreviewState(
                currentFile = item,
                siblingImages = if (images.isNotEmpty()) images else listOf(item),
                initialImageIndex = idx
            )
        } else if (isVideo) {
            if (mediaPlaybackController.isPlaying.value) {
                mediaPlaybackController.pause()
            }
            val (mediaList, idx) = resolveSiblingMediaPlaylist(item, FileCategory.VIDEOS, "video/")
            _previewState.value = FilePreviewState(
                currentFile = item,
                siblingMedia = mediaList,
                initialMediaIndex = idx
            )
        } else if (isAudio) {
            val isRemoteUnbacked = item.providerType !in setOf(
                ProviderType.LOCAL,
                ProviderType.MEDIA_STORE,
                ProviderType.SAF
            ) && item.metadata["localBackingPath"].isNullOrBlank() && !item.uriOrPath.startsWith("content://")
            if (isRemoteUnbacked) {
                openMediaPreview(item)
                return
            }
            val (mediaList, idx) = resolveSiblingMediaPlaylist(item, FileCategory.AUDIO, "audio/")
            // Start audio playback directly in the Mini Player instead of opening full screen;
            // tapping the Mini Player expands full-screen AudioPlayerPreview via openMediaPreview().
            mediaPlaybackController.play(item, mediaList, idx)
            return
        } else {
            _previewState.value = FilePreviewState(currentFile = item)
        }
        _previewFile.value = item
    }

    private fun openM3uPlaylist(item: FileReference) {
        viewModelScope.launch {
            val resolved = MultiMediaSummaryEngine.resolveM3uPlaylist(getApplication(), item)
            val queue = resolved.playableItems
            if (queue.isEmpty()) {
                val reason = when {
                    resolved.oversized -> "Playlist too large to auto-load — opened as text"
                    resolved.unreadable -> "Could not read playlist — opened as text"
                    resolved.remoteCount > 0 && resolved.missingCount == 0 ->
                        "Remote stream playlists aren't supported in built-in queue — opened as text"
                    resolved.missingCount > 0 ->
                        "No playable local files found (${formatPlural(resolved.missingCount, "missing")}) — opened as text"
                    else -> "Playlist is empty — opened as text"
                }
                showStatus(reason)
                _previewState.value = FilePreviewState(currentFile = item)
                _previewFile.value = item
                return@launch
            }
            if (resolved.missingCount > 0 || resolved.remoteCount > 0) {
                val skipped = buildList {
                    if (resolved.missingCount > 0) add("${resolved.missingCount} missing")
                    if (resolved.remoteCount > 0) add("${resolved.remoteCount} remote skipped")
                }.joinToString(", ")
                showStatus("Loaded ${formatPlural(queue.size, "item")} from ${item.displayName} ($skipped)")
            } else {
                showStatus("Loaded ${formatPlural(queue.size, "item")} from ${item.displayName}")
            }
            val first = queue.first()
            if (resolved.isPrimaryVideo) {
                if (mediaPlaybackController.isPlaying.value) {
                    mediaPlaybackController.pause()
                }
                _previewState.value = FilePreviewState(
                    currentFile = first,
                    siblingMedia = queue,
                    initialMediaIndex = 0
                )
                _previewFile.value = first
            } else {
                val audioQueue = queue.filter { isAudioFileReference(it) }.ifEmpty { queue }
                val audioFirst = audioQueue.first()
                mediaPlaybackController.play(audioFirst, audioQueue, 0)
            }
        }
    }

    private fun resolveSiblingMediaPlaylist(
        item: FileReference,
        targetCategory: FileCategory,
        mimePrefix: String
    ): Pair<List<FileReference>, Int> {
        val currentItems = _browserState.value.items
        var mediaList = currentItems.filter {
            !isPlaylistFileReference(it) &&
                (it.extension.lowercase() in targetCategory.extensions || it.mimeType.startsWith(mimePrefix))
        }
        if (mediaList.size <= 1 || mediaList.none { it.matchesMedia(item) }) {
            val localBacking = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                ?: if (item.providerType == ProviderType.LOCAL) item.uriOrPath else null
            if (localBacking != null) {
                val parent = File(localBacking).parentFile
                val siblingFiles = parent?.listFiles()?.filter {
                    !it.isDirectory && it.extension.lowercase() in targetCategory.extensions
                }?.sortedWith { a, b -> NaturalOrderComparator.compare(a.name, b.name) }
                if (!siblingFiles.isNullOrEmpty()) {
                    mediaList = siblingFiles.map { f ->
                        FileReference(
                            providerType = ProviderType.LOCAL,
                            uriOrPath = f.absolutePath,
                            displayName = f.name,
                            parentUriOrPath = parent.absolutePath,
                            isDirectory = false,
                            sizeBytes = f.length(),
                            lastModifiedEpochMs = f.lastModified(),
                            mimeType = "$mimePrefix*"
                        )
                    }
                }
            }
        }
        if (mediaList.isEmpty()) {
            mediaList = listOf(item)
        }
        val idx = mediaList.indexOfFirst { it.matchesMedia(item) }.coerceAtLeast(0)
        return mediaList to idx
    }

    fun openMediaPreview(file: FileReference) {
        val isAudio = isAudioFileReference(file)
        val targetCategory = if (isAudio) FileCategory.AUDIO else FileCategory.VIDEOS
        val mimePrefix = if (isAudio) "audio/" else "video/"
        val activeServicePlaylist = if (isAudio) com.example.core.media.MediaPlaybackStateHolder.playlist.value else emptyList()
        var mediaList = if (activeServicePlaylist.size > 1 && activeServicePlaylist.any { it.matchesMedia(file) }) {
            activeServicePlaylist
        } else {
            resolveSiblingMediaPlaylist(file, targetCategory, mimePrefix).first
        }
        if (mediaList.isEmpty() || mediaList.none { it.matchesMedia(file) }) {
            mediaList = listOf(file)
        }
        val idx = mediaList.indexOfFirst { it.matchesMedia(file) }.coerceAtLeast(0)
        _previewState.value = FilePreviewState(
            currentFile = file,
            siblingMedia = mediaList,
            initialMediaIndex = idx
        )
        _previewFile.value = file
    }

    fun previewNextMedia() {
        val state = _previewState.value ?: return
        val list = state.siblingMedia
        if (list.size <= 1) return
        var currentIdx = list.indexOfFirst { it.matchesMedia(state.currentFile) }
        if (currentIdx < 0) {
            currentIdx = state.initialMediaIndex.coerceIn(0, list.size - 1)
        }
        if (currentIdx in 0 until list.size - 1) {
            val nextFile = list[currentIdx + 1]
            _previewState.value = state.copy(
                currentFile = nextFile,
                initialMediaIndex = currentIdx + 1
            )
            _previewFile.value = nextFile
            if (isAudioFileReference(nextFile)) {
                mediaPlaybackController.play(nextFile, list, currentIdx + 1)
            }
        }
    }

    fun previewPreviousMedia() {
        val state = _previewState.value ?: return
        val list = state.siblingMedia
        if (list.size <= 1) return
        var currentIdx = list.indexOfFirst { it.matchesMedia(state.currentFile) }
        if (currentIdx < 0) {
            currentIdx = state.initialMediaIndex.coerceIn(0, list.size - 1)
        }
        if (currentIdx > 0) {
            val prevFile = list[currentIdx - 1]
            _previewState.value = state.copy(
                currentFile = prevFile,
                initialMediaIndex = currentIdx - 1
            )
            _previewFile.value = prevFile
            if (isAudioFileReference(prevFile)) {
                mediaPlaybackController.play(prevFile, list, currentIdx - 1)
            }
        }
    }

    fun previewMediaAt(targetFile: FileReference) {
        val state = _previewState.value ?: return
        val list = state.siblingMedia
        val idx = list.indexOfFirst { it.matchesMedia(targetFile) }
        _previewState.value = state.copy(
            currentFile = targetFile,
            initialMediaIndex = if (idx >= 0) idx else 0
        )
        _previewFile.value = targetFile
        if (isAudioFileReference(targetFile)) {
            mediaPlaybackController.play(targetFile, list, if (idx >= 0) idx else 0)
        }
    }

    fun closePreviewDialog() {
        val currentPreview = _previewState.value?.currentFile ?: _previewFile.value
        val activeStreamId = currentPreview?.metadata?.get("oflockStreamSessionId")
        val stillPlayingInService = !activeStreamId.isNullOrBlank() &&
            mediaCurrentFile.value?.metadata?.get("oflockStreamSessionId") == activeStreamId
        if (!activeStreamId.isNullOrBlank() && !stillPlayingInService) {
            LockedStreamSessionRegistry.revoke(activeStreamId)
        }
        val tempUnlockDirPath = currentPreview?.metadata?.get("tempUnlockDir")
            ?: currentPreview?.uriOrPath?.let { previewTempUnlockDirByUri.remove(it)?.absolutePath }
        _previewState.value = null
        _previewFile.value = null
        if (!tempUnlockDirPath.isNullOrBlank()) {
            deleteTempUnlockDirIfUnused(File(tempUnlockDirPath))
        }
    }

    fun saveEditedTextFile(item: FileReference, newContent: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching {
                    val backingPath = item.metadata["localBackingPath"] ?: item.uriOrPath
                    File(backingPath).writeText(newContent)
                }
            }.onSuccess {
                showStatus("Saved '${item.displayName}'")
                refreshCurrentDirectory()
            }.onFailure { err ->
                showStatus("Failed to save file: ${err.message}")
            }
        }
    }

    fun onEditedImageSaved(savedFile: File, overwroteOriginal: Boolean) {
        viewModelScope.launch {
            runCatching {
                coil.Coil.imageLoader(getApplication()).memoryCache?.clear()
            }
            val mime = when (savedFile.extension.lowercase()) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val savedRef = FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = savedFile.absolutePath,
                displayName = savedFile.name,
                parentUriOrPath = savedFile.parent,
                isDirectory = false,
                sizeBytes = savedFile.length(),
                lastModifiedEpochMs = savedFile.lastModified(),
                mimeType = mime
            )
            val current = _previewState.value
            if (current != null && current.archiveContext == null) {
                if (overwroteOriginal) {
                    val updatedSiblings = current.siblingImages.map {
                        if (it.uriOrPath == savedRef.uriOrPath) savedRef else it
                    }
                    val updatedCurrent = if (current.currentFile.uriOrPath == savedRef.uriOrPath) savedRef else current.currentFile
                    _previewState.value = current.copy(
                        currentFile = updatedCurrent,
                        siblingImages = updatedSiblings
                    )
                    _previewFile.value = updatedCurrent
                } else {
                    val updatedSiblings = if (current.siblingImages.any { it.uriOrPath == savedRef.uriOrPath }) {
                        current.siblingImages.map { if (it.uriOrPath == savedRef.uriOrPath) savedRef else it }
                    } else {
                        current.siblingImages + savedRef
                    }
                    val newIdx = updatedSiblings.indexOfFirst { it.uriOrPath == savedRef.uriOrPath }.coerceAtLeast(0)
                    _previewState.value = current.copy(
                        currentFile = savedRef,
                        siblingImages = updatedSiblings,
                        initialImageIndex = newIdx
                    )
                    _previewFile.value = savedRef
                }
            } else if (!overwroteOriginal) {
                _previewState.value = FilePreviewState(
                    currentFile = savedRef,
                    siblingImages = listOf(savedRef),
                    initialImageIndex = 0
                )
                _previewFile.value = savedRef
            }
            showStatus(
                if (overwroteOriginal) "Saved edits to '${savedFile.name}'"
                else "Saved edited copy '${savedFile.name}'"
            )
            refreshCurrentDirectory()
        }
    }

    fun openMultiPhotoTools(photos: List<FileReference>) {
        if (photos.size < 2) return
        _multiPhotoToolsTargets.value = photos
    }

    fun dismissMultiPhotoTools() {
        _multiPhotoToolsTargets.value = null
    }

    fun openPhotoCollageStudio(photos: List<FileReference>) {
        if (photos.isEmpty()) return
        _multiPhotoToolsTargets.value = null
        _collageStudioPhotos.value = photos
    }

    fun dismissPhotoCollageStudio() {
        _collageStudioPhotos.value = null
    }

    fun openMultiAudioTools(tracks: List<FileReference>) {
        if (tracks.size < 2) return
        _multiAudioToolsTargets.value = tracks
    }

    fun dismissMultiAudioTools() {
        _multiAudioToolsTargets.value = null
    }

    fun openMultiVideoTools(videos: List<FileReference>) {
        if (videos.size < 2) return
        _multiVideoToolsTargets.value = videos
    }

    fun dismissMultiVideoTools() {
        _multiVideoToolsTargets.value = null
    }

    fun openSelectionSummary(items: List<FileReference>) {
        if (items.isEmpty()) return
        if (items.size == 1) {
            openPropertiesSheet(items.first())
            return
        }
        _selectionSummaryTargets.value = items
    }

    fun dismissSelectionSummary() {
        _selectionSummaryTargets.value = null
    }

    fun playSelectedAudioInOrder(tracks: List<FileReference>) {
        if (tracks.isEmpty()) return
        clearSelection()
        mediaPlaybackController.play(tracks.first(), tracks, 0)
        showStatus("Playing ${tracks.size} selected track(s)")
    }

    fun enqueueSelectedAudio(tracks: List<FileReference>) {
        if (tracks.isEmpty()) return
        clearSelection()
        val added = mediaPlaybackController.enqueueTracks(tracks)
        showStatus(
            if (added > 0) "Added $added track(s) to playback queue"
            else "Selected track(s) are already in the queue"
        )
    }

    fun playSelectedVideosInOrder(videos: List<FileReference>) {
        if (videos.isEmpty()) return
        clearSelection()
        if (mediaPlaybackController.isPlaying.value) {
            mediaPlaybackController.pause()
        }
        val combined = (videos + _pendingVideoQueue.value).distinctBy { it.uriOrPath }
        _pendingVideoQueue.value = emptyList()
        _previewState.value = FilePreviewState(
            currentFile = combined.first(),
            siblingMedia = combined,
            initialMediaIndex = 0
        )
        _previewFile.value = combined.first()
    }

    fun enqueueSelectedVideos(videos: List<FileReference>) {
        if (videos.isEmpty()) return
        clearSelection()
        val activePreview = _previewState.value
        if (activePreview != null && isVideoItem(activePreview.currentFile)) {
            val existingKeys = activePreview.siblingMedia.map { it.uriOrPath }.toHashSet()
            val added = videos.filter { it.uriOrPath !in existingKeys }
            if (added.isNotEmpty()) {
                _previewState.value = activePreview.copy(siblingMedia = activePreview.siblingMedia + added)
            }
            showStatus(
                if (added.isNotEmpty()) "Added ${added.size} video(s) to video queue"
                else "Selected video(s) are already in the queue"
            )
            return
        }
        val existingKeys = _pendingVideoQueue.value.map { it.uriOrPath }.toHashSet()
        val added = videos.filter { it.uriOrPath !in existingKeys }
        if (added.isNotEmpty()) {
            _pendingVideoQueue.value = _pendingVideoQueue.value + added
        }
        showStatus(
            if (added.isNotEmpty()) "Queued ${added.size} video(s) (${_pendingVideoQueue.value.size} total)"
            else "Selected video(s) are already queued"
        )
    }

    fun onAudioTagsUpdated(summary: String) {
        clearSelection()
        refreshCurrentDirectory()
        showStatus(summary)
    }

    fun onAudioExtracted(files: List<File>, summary: String) {
        clearSelection()
        if (files.isNotEmpty()) {
            refreshCurrentDirectory()
        }
        showStatus(summary)
    }

    fun hideContainingFoldersWithNoMedia(items: List<FileReference>) {
        val dirs = items.mapNotNull { item ->
            val local = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() } ?: item.uriOrPath
            val parent = if (item.isDirectory) File(local) else File(local).parentFile
            parent?.takeIf { it.exists() && it.isDirectory }
        }.distinctBy { it.absolutePath }
        if (dirs.isEmpty()) {
            showStatus("No local folders available for .nomedia")
            return
        }
        clearSelection()
        viewModelScope.launch {
            var created = 0
            withContext(Dispatchers.IO) {
                dirs.forEach { dir ->
                    val nomedia = File(dir, ".nomedia")
                    if (!nomedia.exists() && runCatching { nomedia.createNewFile() }.isSuccess) {
                        created++
                    }
                }
            }
            showStatus(
                if (created > 0) "Added .nomedia to ${formatPlural(created, "folder")}"
                else "Folder already hidden with .nomedia"
            )
            refreshCurrentDirectory()
        }
    }

    fun onPlaylistSaved(playlistFile: File) {
        clearSelection()
        refreshCurrentDirectory()
        showStatus("Saved playlist: ${playlistFile.name}")
    }

    fun resolveActiveLocalOutputDir(): File? {
        val cur = _browserState.value.currentDirectory ?: return null
        if (cur.providerType != ProviderType.LOCAL) return null
        return File(cur.uriOrPath).takeIf { it.exists() && it.isDirectory && it.canWrite() }
    }

    fun onMultiPhotoOutputSaved(
        createdFiles: List<File>,
        summary: String,
        openFirstImmediately: Boolean
    ) {
        viewModelScope.launch {
            _multiPhotoToolsTargets.value = null
            _collageStudioPhotos.value = null
            clearSelection()
            runCatching {
                coil.Coil.imageLoader(getApplication()).memoryCache?.clear()
            }
            showStatus(summary)
            refreshCurrentDirectory()
            if (openFirstImmediately) {
                val first = createdFiles.firstOrNull()?.takeIf { it.exists() } ?: return@launch
                val mime = when (first.extension.lowercase()) {
                    "pdf" -> "application/pdf"
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }
                val ref = FileReference(
                    providerType = ProviderType.LOCAL,
                    uriOrPath = first.absolutePath,
                    displayName = first.name,
                    parentUriOrPath = first.parent,
                    isDirectory = false,
                    sizeBytes = first.length(),
                    lastModifiedEpochMs = first.lastModified(),
                    mimeType = mime
                )
                openBuiltInPreview(ref)
            }
        }
    }

    fun isApkFile(item: FileReference): Boolean {
        return item.extension.equals("apk", ignoreCase = true) ||
            item.mimeType.equals(AppManagerEngine.APK_MIME_TYPE, ignoreCase = true)
    }

    fun installApkItem(item: FileReference, openPropertiesOnFailure: Boolean = false) {
        viewModelScope.launch {
            val result = appManager.installApkReference(item)
            handleApkInstallOutcome(
                result = result,
                pendingItem = item,
                onFailureAction = {
                    if (openPropertiesOnFailure) {
                        openPropertiesSheet(item)
                    }
                }
            )
        }
    }

    fun installApkFile(apkFile: File, fallbackItem: FileReference? = null) {
        val result = appManager.installApkFile(apkFile)
        handleApkInstallOutcome(
            result = result,
            pendingItem = fallbackItem ?: FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = apkFile.absolutePath,
                displayName = apkFile.name,
                parentUriOrPath = apkFile.parent,
                isDirectory = false,
                sizeBytes = apkFile.length(),
                mimeType = AppManagerEngine.APK_MIME_TYPE
            )
        )
    }

    private fun handleApkInstallOutcome(
        result: Result<AppManagerEngine.ApkInstallLaunchOutcome>,
        pendingItem: FileReference,
        onFailureAction: (() -> Unit)? = null
    ) {
        result.onSuccess { outcome ->
            when (outcome) {
                AppManagerEngine.ApkInstallLaunchOutcome.PermissionRequired -> {
                    pendingBrowserApkInstall = pendingItem
                    showStatus("Allow 'Install unknown apps' for OpenFile to install ${pendingItem.displayName}")
                }
                is AppManagerEngine.ApkInstallLaunchOutcome.Launched -> {
                    if (pendingBrowserApkInstall?.uriOrPath == pendingItem.uriOrPath) {
                        pendingBrowserApkInstall = null
                    }
                }
            }
        }.onFailure { err ->
            pendingBrowserApkInstall = null
            showStatus("Install failed: ${err.message}")
            onFailureAction?.invoke()
        }
    }

    fun openWithExternalApp(
        item: FileReference,
        forceChooser: Boolean = false,
        fallbackToBuiltInPreview: Boolean = false,
        candidateMimeTypesOverride: List<String>? = null,
        allowWildcardAnyFallback: Boolean = true,
        preferredMimeOverride: String? = null,
        onNoHandlerFound: (() -> Unit)? = null
    ) {
        if (isApkFile(item) && !forceChooser && candidateMimeTypesOverride == null) {
            installApkItem(item, openPropertiesOnFailure = false)
            return
        }
        viewModelScope.launch {
            val launchResult = withContext(Dispatchers.IO) {
                runCatching {
                    if (isApkFile(item) && candidateMimeTypesOverride == null) {
                        val stagedApk = appManager.stageApkFromReference(item)
                        val apkUri = AppManagerEngine.resolveApkUriForSystemInstaller(context, stagedApk)
                        Triple(apkUri, AppManagerEngine.APK_MIME_TYPE, item.displayName)
                    } else {
                        val resolvedMime = preferredMimeOverride ?: resolveMimeType(item)
                        val localBacking = item.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }?.let { File(it) }
                            ?: if (item.providerType == ProviderType.LOCAL) File(item.uriOrPath) else null
                        val uri = when {
                            localBacking != null && localBacking.exists() && localBacking.isFile -> {
                                val fileToShare = if (isPlaylistFileReference(item) && localBacking.length() <= 2L * 1024L * 1024L) {
                                    // Rewrite legacy schemeless `/storage/...` entries to `file://` URIs in a
                                    // cached copy so external players (libVLC/VLC) don't resolve them onto `fd://N/`.
                                    val rewritten = runCatching {
                                        MultiMediaSummaryEngine.normalizeM3uForExternalPlayer(
                                            localBacking.readText(Charsets.UTF_8)
                                        )
                                    }.getOrNull()
                                    if (rewritten != null) {
                                        runCatching {
                                            val safeDir = File(context.cacheDir, "shared_open").apply { mkdirs() }
                                            com.example.core.storage.AppCacheManager.pruneSubdir(
                                                subdir = safeDir,
                                                maxBytes = 128L * 1024L * 1024L,
                                                maxFiles = 30
                                            )
                                            val safeName = localBacking.name
                                                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                                .trimStart('.')
                                                .take(100)
                                                .ifBlank { "playlist.m3u" }
                                            File(safeDir, "${System.currentTimeMillis()}_$safeName").apply {
                                                writeText(rewritten, Charsets.UTF_8)
                                            }
                                        }.getOrNull() ?: localBacking
                                    } else localBacking
                                } else localBacking
                                AppManagerEngine.resolveShareableUri(context, fileToShare)
                            }
                            item.providerType == ProviderType.SHIZUKU -> {
                                val staged = shizukuProvider.stageToCacheFile(item, cacheSubDir = "shared_open")
                                    ?: throw IllegalStateException("Unable to stage '${item.displayName}' via Shizuku.")
                                AppManagerEngine.resolveShareableUri(context, staged)
                            }
                            item.providerType == ProviderType.ROOT -> {
                                val staged = rootProvider.stageToCacheFile(item, cacheSubDir = "shared_open")
                                    ?: throw IllegalStateException("Unable to stage '${item.displayName}' via root.")
                                AppManagerEngine.resolveShareableUri(context, staged)
                            }
                            item.uriOrPath.startsWith("content://", ignoreCase = true) -> {
                                // Prefer direct content URI with temporary read grant; avoid unnecessary cache copies.
                                Uri.parse(item.uriOrPath)
                            }
                            else -> Uri.parse(item.uriOrPath)
                        }
                        Triple(uri, resolvedMime, item.displayName)
                    }
                }
            }

            launchResult.onSuccess { (uri, mime, name) ->
                val directOutcome = AppManagerEngine.launchExternalOpenIntent(
                    context = context,
                    uri = uri,
                    mimeType = mime,
                    displayName = name,
                    forceChooser = forceChooser,
                    excludeSelf = true,
                    candidateMimeTypesOverride = candidateMimeTypesOverride,
                    allowWildcardAnyFallback = allowWildcardAnyFallback
                )
                val finalOutcome = if (
                    directOutcome.isFailure &&
                    directOutcome.exceptionOrNull() is SecurityException &&
                    item.uriOrPath.startsWith("content://", ignoreCase = true)
                ) {
                    // Fallback: stage restricted content URI to shared_open only when direct grant fails.
                    val stagedUri = withContext(Dispatchers.IO) {
                        runCatching {
                            val parsed = Uri.parse(item.uriOrPath)
                            val safeDir = File(context.cacheDir, "shared_open").apply { mkdirs() }
                            com.example.core.storage.AppCacheManager.pruneSubdir(
                                subdir = safeDir,
                                maxBytes = 128L * 1024L * 1024L,
                                maxFiles = 30
                            )
                            val safeName = item.displayName
                                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                .trimStart('.')
                                .take(100)
                                .ifBlank { "shared_file" }
                            val outFile = File(safeDir, "${System.currentTimeMillis()}_$safeName")
                            context.contentResolver.openInputStream(parsed)?.use { input ->
                                outFile.outputStream().use { output -> input.copyTo(output) }
                            }
                            if (outFile.exists() && outFile.length() > 0L) {
                                AppManagerEngine.resolveShareableUri(context, outFile)
                            } else null
                        }.getOrNull()
                    }
                    if (stagedUri != null) {
                        AppManagerEngine.launchExternalOpenIntent(
                            context = context,
                            uri = stagedUri,
                            mimeType = mime,
                            displayName = name,
                            forceChooser = forceChooser,
                            excludeSelf = true,
                            candidateMimeTypesOverride = candidateMimeTypesOverride,
                            allowWildcardAnyFallback = allowWildcardAnyFallback
                        )
                    } else directOutcome
                } else {
                    directOutcome
                }
                finalOutcome.onFailure {
                    if (onNoHandlerFound != null) {
                        onNoHandlerFound()
                    } else if (isApkFile(item) && candidateMimeTypesOverride == null) {
                        // Fallback directly to native system PackageInstaller if chooser failed
                        installApkItem(item, openPropertiesOnFailure = false)
                    } else if (fallbackToBuiltInPreview && canPreviewBuiltIn(item)) {
                        openBuiltInPreview(item)
                    } else if (item.extension.equals("epub", ignoreCase = true) ||
                        item.mimeType.equals("application/epub+zip", ignoreCase = true)
                    ) {
                        showStatus("No EPUB reader installed to open '${item.displayName}'")
                    } else {
                        showStatus("No app installed to open ${item.displayName}")
                    }
                }
            }.onFailure {
                if (onNoHandlerFound != null) {
                    onNoHandlerFound()
                } else if (isApkFile(item) && candidateMimeTypesOverride == null) {
                    installApkItem(item, openPropertiesOnFailure = false)
                } else if (fallbackToBuiltInPreview && canPreviewBuiltIn(item)) {
                    openBuiltInPreview(item)
                } else {
                    showStatus("Unable to open ${item.displayName} externally")
                }
            }
        }
    }

    private fun canPreviewBuiltIn(item: FileReference): Boolean {
        return isBuiltInDocumentItem(item) ||
            isImageItem(item) ||
            isAudioItem(item) ||
            isVideoItem(item) ||
            isPlaylistFileReference(item)
    }

    private fun resolveMimeType(item: FileReference): String {
        val ext = item.extension.lowercase()
        val guessed = LocalFileSystemProvider.guessMimeType(ext)
        if (guessed != "application/octet-stream") return guessed
        return if (item.mimeType.isNotBlank() && item.mimeType != "application/octet-stream" && item.mimeType != "*/*") {
            item.mimeType
        } else {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        }
    }

    fun shareFileItems(items: List<FileReference>) {
        if (items.isEmpty()) return
        val localFiles = items.filter { it.providerType == ProviderType.LOCAL && !it.isDirectory }
            .map { File(it.uriOrPath) }
            .filter { it.exists() && it.isFile }

        if (localFiles.isEmpty()) {
            showStatus("Only local files can be shared. Download remote files first.")
            return
        }

        val mimeTypes = items.map { it.mimeType }.filter { it.isNotBlank() && it != "*/*" }
        val commonMimeType = if (mimeTypes.isEmpty()) {
            "*/*"
        } else {
            val firstMajor = mimeTypes.first().substringBefore('/')
            if (mimeTypes.all { it.startsWith("$firstMajor/") }) {
                "$firstMajor/*"
            } else {
                "*/*"
            }
        }

        appManager.shareMultipleFiles(localFiles, commonMimeType)
            .onFailure { showStatus("Share failed: ${it.message}") }
    }

    fun shareFileItem(item: FileReference) {
        shareFileItems(listOf(item))
    }

    fun toggleSelection(item: FileReference) {
        val current = _browserState.value.selectedUris.toMutableSet()
        if (item.uriOrPath in current) {
            current.remove(item.uriOrPath)
        } else {
            current.add(item.uriOrPath)
        }
        _browserState.value = _browserState.value.copy(selectedUris = current)
    }

    fun selectAllItems(explicitUris: Set<String>? = null) {
        val state = _browserState.value
        val query = state.searchQuery.trim()
        val activeItems = if (query.isNotEmpty() && state.recursiveSearchResults != null) {
            state.recursiveSearchResults
        } else {
            state.items
        }
        val all = explicitUris ?: if (query.isNotEmpty() && state.recursiveSearchResults == null) {
            activeItems.filter {
                RecursiveFileSearchEngine.matchesQuery(it.displayName, it.parentUriOrPath, query)
            }.map { it.uriOrPath }.toSet()
        } else {
            activeItems.map { it.uriOrPath }.toSet()
        }
        _browserState.value = state.copy(selectedUris = all)
    }

    fun clearSelection() {
        _browserState.value = _browserState.value.copy(selectedUris = emptySet())
    }

    fun getSelectedFileReferences(): List<FileReference> {
        val state = _browserState.value
        val selected = state.selectedUris
        val pool = state.recursiveSearchResults ?: state.items
        val matched = pool.filter { it.uriOrPath in selected }
        if (matched.size == selected.size || state.recursiveSearchResults == null) return matched
        val matchedSet = matched.map { it.uriOrPath }.toHashSet()
        return matched + state.items.filter { it.uriOrPath in selected && it.uriOrPath !in matchedSet }
    }

    fun setIncludeSubfoldersInSearch(enabled: Boolean) {
        if (_browserState.value.includeSubfoldersInSearch == enabled) return
        _browserState.value = _browserState.value.copy(includeSubfoldersInSearch = enabled)
        updateSearchQuery(_browserState.value.searchQuery)
    }

    fun updateSearchQuery(query: String) {
        val currentState = _browserState.value
        val trimmed = query.trim()
        searchDebounceJob?.cancel()
        recursiveSearchJob?.cancel()

        val targetDir = currentState.currentDirectory
        val canSearchRecursively = trimmed.isNotEmpty() &&
            currentState.includeSubfoldersInSearch &&
            currentState.activeCategoryFilter == null &&
            currentState.activeRemoteProfile == null &&
            targetDir != null &&
            (targetDir.providerType == ProviderType.LOCAL || targetDir.providerType == ProviderType.SAF)

        if (!canSearchRecursively) {
            _browserState.value = currentState.copy(
                searchQuery = query,
                recursiveSearchResults = null,
                isSearchingRecursively = false
            )
        } else {
            val showHidden = settings.value.showHiddenFiles
            val tokens = RecursiveFileSearchEngine.tokenizeQuery(trimmed)
            val fullLower = trimmed.lowercase()

            // 0 ms instant direct-child matches while recursive engine warms/streams
            val instantDirectHits = currentState.items
                .asSequence()
                .filter { showHidden || !it.isHidden }
                .mapNotNull { item ->
                    val score = RecursiveFileSearchEngine.scoreMatch(
                        name = item.displayName,
                        relativeParentPath = "",
                        queryTokens = tokens,
                        fullQueryLower = fullLower,
                        isDirectChild = true,
                        isDirectory = item.isDirectory
                    )
                    if (score >= 0) item to score else null
                }
                .sortedWith(
                    Comparator { a, b ->
                        val diff = b.second.compareTo(a.second)
                        if (diff != 0) diff else NaturalOrderComparator.compare(a.first.displayName, b.first.displayName)
                    }
                )
                .map { it.first }
                .toList()

            val targetUri = targetDir!!.uriOrPath
            val directItemsSnapshot = currentState.items
            val isCacheHot = targetDir.providerType == ProviderType.LOCAL &&
                RecursiveFileSearchEngine.hasFreshCache(targetUri, showHidden)

            _browserState.value = currentState.copy(
                searchQuery = query,
                recursiveSearchResults = instantDirectHits,
                isSearchingRecursively = true
            )

            recursiveSearchJob = viewModelScope.launch(Dispatchers.IO) {
                try {
                    // Zero delay when the in-memory tree snapshot is hot; tiny debounce when walking disk
                    if (!isCacheHot) {
                        delay(70L)
                    }
                    val onPartial: (List<FileReference>) -> Unit = { partial ->
                        val latest = _browserState.value
                        if (latest.searchQuery == query &&
                            latest.currentDirectory?.uriOrPath == targetUri &&
                            latest.includeSubfoldersInSearch
                        ) {
                            _browserState.value = latest.copy(
                                recursiveSearchResults = partial
                            )
                        }
                    }

                    val finalResults = when (targetDir.providerType) {
                        ProviderType.LOCAL -> RecursiveFileSearchEngine.searchLocalDirectory(
                            context = context,
                            localProvider = localProvider,
                            rootDir = File(targetUri),
                            query = trimmed,
                            directChildren = directItemsSnapshot,
                            showHidden = showHidden,
                            onPartialResults = onPartial
                        )
                        ProviderType.SAF -> RecursiveFileSearchEngine.searchSafDirectory(
                            safProvider = safProvider,
                            rootDirectory = targetDir,
                            query = trimmed,
                            directChildren = directItemsSnapshot,
                            showHidden = showHidden,
                            onPartialResults = onPartial
                        )
                        else -> instantDirectHits
                    }

                    val latest = _browserState.value
                    if (latest.searchQuery == query &&
                        latest.currentDirectory?.uriOrPath == targetUri &&
                        latest.includeSubfoldersInSearch
                    ) {
                        _browserState.value = latest.copy(
                            recursiveSearchResults = finalResults,
                            isSearchingRecursively = false
                        )
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    val latest = _browserState.value
                    if (latest.searchQuery == query && latest.currentDirectory?.uriOrPath == targetUri) {
                        _browserState.value = latest.copy(isSearchingRecursively = false)
                    }
                }
            }
        }

        if (trimmed.length >= SearchHistoryHelper.MIN_QUERY_LENGTH) {
            searchDebounceJob = viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    delay(1_200L)
                    persistSearchQuery(trimmed)
                }
            }
        }
    }

    fun submitSearchQuery(query: String) {
        val normalized = query.trim()
        if (_browserState.value.searchQuery != normalized) {
            updateSearchQuery(normalized)
        }
        searchDebounceJob?.cancel()
        if (normalized.length >= SearchHistoryHelper.MIN_QUERY_LENGTH) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { persistSearchQuery(normalized) }
            }
        }
    }

    fun removeSearchHistoryItem(query: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { dao.deleteSearchQueryIgnoreCase(query) }
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { dao.clearSearchHistory() }
        }
    }

    private suspend fun persistSearchQuery(rawQuery: String) {
        val normalized = SearchHistoryHelper.normalizeForStorage(rawQuery) ?: return
        dao.deleteSearchQueryIgnoreCase(normalized)
        dao.insertSearchQuery(
            SearchQueryEntity(
                query = normalized,
                searchedAt = System.currentTimeMillis()
            )
        )
        dao.trimSearchHistory(SearchHistoryHelper.MAX_HISTORY_ENTRIES)
    }

    // ---------------------------------------------------------------------------------------------
    // File Operations (Create Folder/File, Rename, Copy, Cut, Paste, Delete, Properties)
    // ---------------------------------------------------------------------------------------------

    fun createNewFolder(folderName: String) {
        val cleanName = folderName.trim()
        if (cleanName.isBlank()) {
            showStatus("Folder name cannot be empty")
            return
        }
        val currentDir = _browserState.value.currentDirectory ?: return
        val remoteProfile = _browserState.value.activeRemoteProfile

        viewModelScope.launch {
            runCatching {
                if (remoteProfile != null) {
                    if (!RemoteNetworkClients.isSafeRemoteEntryName(cleanName)) {
                        showStatus("Invalid folder name")
                        return@launch
                    }
                    val secret = credentialVault.retrieveSecret(remoteProfile.secretAlias).orEmpty()
                    val newPath = "${currentDir.uriOrPath.trimEnd('/')}/$cleanName"
                    RemoteNetworkClients.createRemoteDirectory(remoteProfile, secret, newPath)
                        .onSuccess {
                            showStatus("Created remote folder '$cleanName'")
                            refreshCurrentDirectory()
                        }
                        .onFailure { showStatus("Remote mkdir failed: ${it.message}") }
                    return@launch
                }

                val provider = when {
                    currentDir.providerType == ProviderType.SAF -> safProvider
                    currentDir.providerType == ProviderType.ROOT -> rootProvider
                    currentDir.providerType == ProviderType.SHIZUKU ||
                        (localProvider.isRestrictedAndroidDirectory(File(currentDir.uriOrPath)) && shizukuManager.isReady()) -> shizukuProvider
                    else -> localProvider
                }
                provider.createDirectory(currentDir, cleanName)
                    .onSuccess {
                        showStatus("Created folder '${it.displayName}'")
                        refreshCurrentDirectory()
                    }
                    .onFailure { showStatus(it.message ?: "Failed to create folder") }
            }.onFailure { err ->
                showStatus("Create folder failed: ${err.message}")
            }
        }
    }

    fun createNewTextFile(fileName: String, content: String) {
        val cleanName = fileName.trim()
        if (cleanName.isBlank()) {
            showStatus("File name cannot be empty")
            return
        }
        val currentDir = _browserState.value.currentDirectory ?: return
        viewModelScope.launch {
            runCatching {
                val provider = when {
                    currentDir.providerType == ProviderType.SAF -> safProvider
                    currentDir.providerType == ProviderType.ROOT -> rootProvider
                    currentDir.providerType == ProviderType.SHIZUKU ||
                        (localProvider.isRestrictedAndroidDirectory(File(currentDir.uriOrPath)) && shizukuManager.isReady()) -> shizukuProvider
                    else -> localProvider
                }
                provider.createTextFile(currentDir, cleanName, content)
                    .onSuccess {
                        showStatus("Created file '${it.displayName}'")
                        refreshCurrentDirectory()
                    }
                    .onFailure { showStatus(it.message ?: "Failed to create file") }
            }.onFailure { err ->
                showStatus("Create file failed: ${err.message}")
            }
        }
    }

    fun renameItem(target: FileReference, newName: String) {
        val cleanName = newName.trim()
        if (cleanName.isBlank() || cleanName == target.displayName) {
            return
        }
        val remoteProfile = _browserState.value.activeRemoteProfile
        viewModelScope.launch {
            runCatching {
                if (remoteProfile != null) {
                    val secret = credentialVault.retrieveSecret(remoteProfile.secretAlias).orEmpty()
                    RemoteNetworkClients.renameRemoteItem(remoteProfile, secret, target, cleanName)
                        .onSuccess {
                            showStatus("Renamed to '$cleanName'")
                            clearSelection()
                            refreshCurrentDirectory()
                        }
                        .onFailure { showStatus("Remote rename failed: ${it.message}") }
                    return@launch
                }

                val provider = when {
                    target.providerType == ProviderType.SAF -> safProvider
                    target.providerType == ProviderType.ROOT -> rootProvider
                    target.providerType == ProviderType.SHIZUKU ||
                        (localProvider.isRestrictedAndroidDirectory(File(target.uriOrPath)) && shizukuManager.isReady()) -> shizukuProvider
                    else -> localProvider
                }
                provider.rename(target, cleanName)
                    .onSuccess { renamedRef ->
                        categoryCache.clear()
                        mediaStoreProvider.invalidateSupplementalCache()
                        _browserState.value = _browserState.value.copy(
                            items = _browserState.value.items.map { item ->
                                if (item.uriOrPath == target.uriOrPath) renamedRef else item
                            }
                        )
                        runCatching { updateAnalysisReportOnRename(target, renamedRef) }
                        // Keep Recent Files and Favorites in sync when an item is renamed on disk
                        runCatching {
                            val existingRecent = recentFiles.value.firstOrNull { it.uriOrPath == target.uriOrPath }
                            if (existingRecent != null) {
                                dao.removeRecentFile(target.uriOrPath)
                                dao.upsertRecentFile(
                                    existingRecent.copy(
                                        uriOrPath = renamedRef.uriOrPath,
                                        displayName = renamedRef.displayName,
                                        parentUriOrPath = renamedRef.parentUriOrPath,
                                        lastModifiedAt = renamedRef.lastModifiedEpochMs
                                    )
                                )
                            }
                            val existingBookmark = bookmarks.value.firstOrNull { it.uriOrPath == target.uriOrPath }
                            if (existingBookmark != null) {
                                dao.updateBookmark(
                                    existingBookmark.copy(
                                        title = if (existingBookmark.title == target.displayName) renamedRef.displayName else existingBookmark.title,
                                        uriOrPath = renamedRef.uriOrPath
                                    )
                                )
                            }
                        }
                        if (_propertiesFile.value?.uriOrPath == target.uriOrPath) {
                            _propertiesFile.value = renamedRef
                        }
                        if (_previewFile.value?.uriOrPath == target.uriOrPath) {
                            _previewFile.value = renamedRef
                            _previewState.value = _previewState.value?.copy(currentFile = renamedRef)
                        }
                        showStatus("Renamed to '${renamedRef.displayName}'")
                        clearSelection()
                        refreshCurrentDirectory()
                    }
                    .onFailure { showStatus(it.message ?: "Rename failed") }
            }.onFailure { err ->
                showStatus("Rename failed: ${err.message}")
            }
        }
    }

    fun openContainingFolder(item: FileReference) {
        val parentPath = item.parentUriOrPath ?: File(item.uriOrPath).parent
        if (parentPath.isNullOrBlank() || isRestrictedSystemPath(parentPath)) {
            showStatus("Cannot resolve containing folder for '${item.displayName}'")
            return
        }
        viewModelScope.launch {
            runCatching {
                val parentRef = withContext(Dispatchers.IO) {
                    val parentFile = File(parentPath)
                    if (parentFile.exists() && parentFile.isDirectory) {
                        localProvider.toFileReference(parentFile)
                    } else null
                }
                if (parentRef != null) {
                    _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                    openDirectory(parentRef)
                } else {
                    showStatus("Containing folder not found: $parentPath")
                }
            }.onFailure { err ->
                showStatus("Error resolving folder: ${err.message}")
            }
        }
    }

    fun copySelectedToClipboard(mode: ClipboardMode) {
        val selected = getSelectedFileReferences()
        if (selected.isEmpty()) return
        transferEngine.copyToClipboard(selected, mode)
        clearSelection()
        showStatus("${if (mode == ClipboardMode.CUT) "Cut" else "Copied"} ${formatPlural(selected.size, "item")} to clipboard")
    }

    fun pasteClipboardHere() {
        val destDir = _browserState.value.currentDirectory ?: return
        val verify = settings.value.verifyChecksumAfterTransfer
        transferEngine.enqueuePasteFromClipboard(
            destinationDir = destDir,
            verifyChecksum = verify,
            onComplete = { result ->
                result.onSuccess { msg ->
                    categoryCache.clear()
                    mediaStoreProvider.invalidateSupplementalCache()
                    showStatus(msg)
                    refreshCurrentDirectory()
                }.onFailure { err ->
                    showStatus("Transfer error: ${err.message}")
                    refreshCurrentDirectory()
                }
            }
        )
    }

    fun deleteItems(items: List<FileReference>, moveToTrash: Boolean) {
        if (items.isEmpty()) return
        val remoteProfile = _browserState.value.activeRemoteProfile
        viewModelScope.launch {
            runCatching {
                if (remoteProfile != null) {
                    val secret = credentialVault.retrieveSecret(remoteProfile.secretAlias).orEmpty()
                    var deleted = 0
                    for (item in items) {
                        RemoteNetworkClients.deleteRemoteItem(remoteProfile, secret, item)
                            .onSuccess { deleted++ }
                            .onFailure { showStatus("Delete failed: ${it.message}") }
                    }
                    clearSelection()
                    showStatus("Deleted $deleted of ${formatPlural(items.size, "remote item")}")
                    refreshCurrentDirectory()
                    return@launch
                }

                transferEngine.deleteItems(items, moveToTrash)
                    .onSuccess { msg ->
                        val deletedPaths = items.map { it.uriOrPath }.toHashSet()
                        categoryCache.clear()
                        mediaStoreProvider.invalidateSupplementalCache()
                        _browserState.value = _browserState.value.copy(
                            items = _browserState.value.items.filterNot { it.uriOrPath in deletedPaths }
                        )
                        runCatching { updateAnalysisReportOnDelete(items) }
                        // Remove deleted paths from Recent Files and Favorites so no ghost entries linger
                        deletedPaths.forEach { path ->
                            runCatching { dao.removeRecentFile(path) }
                            runCatching { dao.deleteBookmarkByPath(path) }
                        }
                        if (_propertiesFile.value?.uriOrPath in deletedPaths) {
                            closePropertiesSheet()
                        }
                        if (_previewFile.value?.uriOrPath in deletedPaths) {
                            closePreviewDialog()
                        }
                        clearSelection()
                        showStatus(msg)
                        refreshCurrentDirectory()
                        refreshCategoryCountsAndPrewarm(force = true)
                    }
                    .onFailure { err ->
                        showStatus(err.message ?: "Delete failed")
                    }
            }.onFailure { err ->
                showStatus("Delete error: ${err.message}")
            }
        }
    }

    fun performUndo(record: UndoActionRecord) {
        viewModelScope.launch {
            transferEngine.dismissUndoBanner()
            record.performUndo()
                .onSuccess { msg ->
                    categoryCache.clear()
                    mediaStoreProvider.invalidateSupplementalCache()
                    showStatus(msg)
                    refreshCurrentDirectory()
                    val currentReport = _analysisReport.value
                    if (currentReport != null && _currentDestination.value == OpenFileDestination.STORAGE_ANALYSIS) {
                        runStorageAnalysis(File(currentReport.rootPath))
                    }
                }
                .onFailure { err ->
                    showStatus("Undo failed: ${err.message}")
                }
        }
    }

    private fun updateAnalysisReportOnRename(oldRef: FileReference, newRef: FileReference) {
        val current = _analysisReport.value ?: return
        val updatedLargestFiles = current.largestFiles.map {
            if (it.uriOrPath == oldRef.uriOrPath) newRef.copy(sizeBytes = it.sizeBytes) else it
        }
        val updatedLargestDirs = current.largestDirectories.map { (dirRef, totalSize) ->
            if (dirRef.uriOrPath == oldRef.uriOrPath) {
                newRef.copy(sizeBytes = totalSize) to totalSize
            } else {
                dirRef to totalSize
            }
        }
        val updatedDuplicates = current.duplicateGroups.map { group ->
            group.copy(
                files = group.files.map { f ->
                    if (f.uriOrPath == oldRef.uriOrPath) newRef.copy(sizeBytes = f.sizeBytes) else f
                }
            )
        }
        _analysisReport.value = current.copy(
            largestFiles = updatedLargestFiles,
            largestDirectories = updatedLargestDirs,
            duplicateGroups = updatedDuplicates
        )
    }

    private fun updateAnalysisReportOnDelete(deletedItems: List<FileReference>) {
        val current = _analysisReport.value ?: return
        val deletedPaths = deletedItems.map { it.uriOrPath }.toHashSet()
        val freedBytes = deletedItems.sumOf { it.sizeBytes }.coerceAtLeast(0L)
        val updatedLargestFiles = current.largestFiles.filterNot { it.uriOrPath in deletedPaths }
        val updatedLargestDirs = current.largestDirectories.filterNot { (dirRef, _) ->
            dirRef.uriOrPath in deletedPaths
        }
        val updatedDuplicates = current.duplicateGroups.mapNotNull { group ->
            val remaining = group.files.filterNot { it.uriOrPath in deletedPaths }
            if (remaining.size >= 2) {
                group.copy(files = remaining)
            } else {
                null
            }
        }

        // Accurately update category usage buckets and recalculate fractions
        val categoryDeltas = mutableMapOf<String, Pair<Long, Int>>()
        for (item in deletedItems) {
            if (!item.isDirectory) {
                val cat = FileCategory.categorize(item)?.title ?: "Other"
                val prev = categoryDeltas[cat] ?: (0L to 0)
                categoryDeltas[cat] = (prev.first + item.sizeBytes) to (prev.second + 1)
            }
        }
        val updatedTotalBytes = (current.usedBytes - freedBytes).coerceAtLeast(0L)
        val updatedBuckets = current.categoryBuckets.map { bucket ->
            val delta = categoryDeltas[bucket.categoryName]
            if (delta != null) {
                val newBytes = (bucket.bytesUsed - delta.first).coerceAtLeast(0L)
                val newCount = (bucket.fileCount - delta.second).coerceAtLeast(0)
                val newFraction = if (updatedTotalBytes > 0L) newBytes.toFloat() / updatedTotalBytes.toFloat() else 0f
                bucket.copy(bytesUsed = newBytes, fileCount = newCount, fractionOfTotal = newFraction)
            } else {
                val newFraction = if (updatedTotalBytes > 0L) bucket.bytesUsed.toFloat() / updatedTotalBytes.toFloat() else 0f
                bucket.copy(fractionOfTotal = newFraction)
            }
        }

        _analysisReport.value = current.copy(
            usedBytes = updatedTotalBytes,
            freeBytes = current.freeBytes + freedBytes,
            scannedFilesCount = (current.scannedFilesCount - deletedItems.count { !it.isDirectory }).coerceAtLeast(0),
            scannedDirectoriesCount = (current.scannedDirectoriesCount - deletedItems.count { it.isDirectory }).coerceAtLeast(0),
            categoryBuckets = updatedBuckets,
            largestFiles = updatedLargestFiles,
            largestDirectories = updatedLargestDirs,
            duplicateGroups = updatedDuplicates
        )
    }

    fun openPropertiesSheet(item: FileReference) {
        propertiesJob?.cancel()
        _propertiesFile.value = item
        _propertiesChecksums.value = null
        _propertiesChecksumLoading.value = !item.isDirectory
        _propertiesApkInfo.value = null

        propertiesJob = viewModelScope.launch {
            try {
                if (item.providerType == ProviderType.LOCAL) {
                    // Phase 1: Emit file metadata & APK info immediately without blocking on checksum hashing
                    val (detailedRef, dirSize, apk) = withContext(Dispatchers.IO) {
                        val file = File(item.uriOrPath)
                        val dr = localProvider.toFileReference(
                            file = file,
                            includeChildCount = true,
                            includeCanonicalPath = true
                        )
                        val ds = if (file.isDirectory) runCatching { localProvider.calculateDirectorySize(file) }.getOrDefault(0L) else 0L
                        val a = if (!file.isDirectory && item.extension == "apk") appManager.inspectApkFile(file).getOrNull() else null
                        Triple(dr, ds, a)
                    }
                    if (detailedRef.isDirectory) {
                        _propertiesFile.value = detailedRef.copy(sizeBytes = if (dirSize > 0) dirSize else detailedRef.sizeBytes)
                        _propertiesChecksumLoading.value = false
                    } else {
                        _propertiesFile.value = detailedRef
                        _propertiesApkInfo.value = apk
                        // Phase 2: Fast, cached, parallel MD5 + SHA-256 (always finishes well under 5s)
                        val localFile = File(item.uriOrPath)
                        val hashes = if (localFile.isFile && localFile.canRead()) {
                            runCatching { ChecksumAndDuplicateEngine.computeChecksumsFast(localFile) }.getOrNull()
                        } else null
                        _propertiesChecksums.value = hashes
                        _propertiesChecksumLoading.value = false
                    }
                } else if (!item.isDirectory && isApkFile(item)) {
                    val stagedResult = withContext(Dispatchers.IO) {
                        runCatching { appManager.stageApkFromReference(item) }.getOrNull()
                    }
                    if (stagedResult != null) {
                        val apk = withContext(Dispatchers.IO) {
                            appManager.inspectApkFile(stagedResult).getOrNull()
                        }
                        _propertiesFile.value = item.copy(
                            metadata = item.metadata + ("localBackingPath" to stagedResult.absolutePath)
                        )
                        _propertiesApkInfo.value = apk
                        val hashes = runCatching { ChecksumAndDuplicateEngine.computeChecksumsFast(stagedResult) }.getOrNull()
                        _propertiesChecksums.value = hashes
                    }
                    _propertiesChecksumLoading.value = false
                } else {
                    _propertiesChecksumLoading.value = false
                }
            } finally {
                _propertiesChecksumLoading.value = false
            }
        }
    }

    fun computeFullPropertiesChecksums() {
        val item = _propertiesFile.value ?: return
        if (item.isDirectory) return
        val localPath = item.metadata["localBackingPath"]
            ?: if (item.providerType == ProviderType.LOCAL) item.uriOrPath else null
        val localFile = localPath?.let { File(it) }?.takeIf { it.isFile && it.canRead() } ?: return
        propertiesJob?.cancel()
        _propertiesChecksumLoading.value = true
        propertiesJob = viewModelScope.launch {
            try {
                val fullHashes = runCatching {
                    ChecksumAndDuplicateEngine.computeFullFileChecksums(localFile)
                }.getOrNull()
                if (fullHashes != null) {
                    _propertiesChecksums.value = fullHashes
                }
            } finally {
                _propertiesChecksumLoading.value = false
            }
        }
    }

    fun closePropertiesSheet() {
        propertiesJob?.cancel()
        propertiesJob = null
        _propertiesFile.value = null
        _propertiesChecksums.value = null
        _propertiesChecksumLoading.value = false
        _propertiesApkInfo.value = null
    }

    // ---------------------------------------------------------------------------------------------
    // Bookmarks, Recent Files & SAF Grants
    // ---------------------------------------------------------------------------------------------

    fun openBookmark(bm: BookmarkEntity) {
        when (bm.providerType) {
            ProviderType.SAF.name -> {
                viewModelScope.launch {
                    val uri = Uri.parse(bm.uriOrPath)
                    val ref = withContext(Dispatchers.IO) { safProvider.fromTreeUri(uri, bm.title) }
                    if (ref.isDirectory) {
                        _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                        openDirectory(ref)
                    } else {
                        onFileItemClicked(ref)
                    }
                }
            }
            else -> {
                viewModelScope.launch {
                    val ref = withContext(Dispatchers.IO) {
                        val file = File(bm.uriOrPath)
                        if (file.exists()) localProvider.toFileReference(file) else null
                    }
                    if (ref != null) {
                        if (ref.isDirectory) {
                            _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                            openDirectory(ref)
                        } else {
                            onFileItemClicked(ref)
                        }
                    } else {
                        showStatus("Bookmarked path '${bm.title}' no longer exists.")
                    }
                }
            }
        }
    }

    /** Opens a favorite tapped in the home-screen widget. */
    fun openBookmarkFromWidget(bookmarkId: Long) {
        viewModelScope.launch {
            val bookmark = withContext(Dispatchers.IO) {
                runCatching {
                    dao.observeBookmarks().first().firstOrNull { it.id == bookmarkId }
                }.getOrNull()
            }
            if (bookmark != null) {
                openBookmark(bookmark)
            } else {
                showStatus("Favorite no longer exists")
            }
        }
    }

    private fun resolveRecentSafReference(recent: RecentFileEntity): FileReference? {
        val uri = runCatching { Uri.parse(recent.uriOrPath) }.getOrNull() ?: return null
        if (android.provider.DocumentsContract.isTreeUri(uri)) {
            return runCatching { safProvider.fromTreeUri(uri, recent.displayName) }.getOrNull()
        }
        val canReadUri = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
        if (!canReadUri) return null
        return FileReference(
            providerType = ProviderType.SAF,
            uriOrPath = recent.uriOrPath,
            displayName = recent.displayName,
            parentUriOrPath = recent.parentUriOrPath,
            isDirectory = false,
            sizeBytes = recent.sizeBytes,
            lastModifiedEpochMs = recent.lastModifiedAt,
            mimeType = recent.mimeType
        )
    }

    fun openRecentFile(recent: RecentFileEntity) {
        viewModelScope.launch {
            val ref = withContext(Dispatchers.IO) {
                if (recent.providerType == ProviderType.SAF.name) {
                    resolveRecentSafReference(recent)
                } else {
                    val file = File(recent.uriOrPath)
                    if (file.exists() && file.canRead() && !file.isDirectory) {
                        localProvider.toFileReference(file)
                    } else null
                }
            }
            if (ref != null) {
                onFileItemClicked(ref)
            } else {
                runCatching { dao.removeRecentFile(recent.uriOrPath) }
                categoryCache.remove(FileCategory.RECENT_FILES)
                categoryCacheAt.remove(FileCategory.RECENT_FILES)
                showStatus("Recent file '${recent.displayName}' was moved or deleted.")
            }
        }
    }

    fun clearRecentFiles() {
        viewModelScope.launch {
            dao.clearRecentFiles()
            categoryCache.remove(FileCategory.RECENT_FILES)
            categoryCacheAt.remove(FileCategory.RECENT_FILES)
            if (_browserState.value.activeCategoryFilter == FileCategory.RECENT_FILES) {
                if (_browserState.value.recentFilesFilter == RecentFilesFilter.OPENED) {
                    _browserState.value = _browserState.value.copy(items = emptyList())
                } else {
                    refreshRecentFiles()
                }
            }
            showStatus("Cleared recently opened history")
        }
    }

    fun toggleBookmark(item: FileReference) {
        viewModelScope.launch {
            val existing = bookmarks.value.firstOrNull { it.uriOrPath == item.uriOrPath }
            if (existing != null) {
                dao.deleteBookmarkById(existing.id)
                showStatus("Removed '${item.displayName}' from Favorites")
            } else {
                dao.insertBookmark(
                    BookmarkEntity(
                        title = item.displayName,
                        providerType = item.providerType.name,
                        uriOrPath = item.uriOrPath,
                        isDirectory = item.isDirectory,
                        mimeType = item.mimeType
                    )
                )
                showStatus("Added '${item.displayName}' to Favorites")
            }
        }
    }

    /**
     * Toggles the `.nomedia` marker of a local folder: hides its media from Android's
     * media scanners (gallery / music / video apps) or makes it visible again.
     */
    fun toggleFolderMediaVisibility(item: FileReference) {
        if (!item.isDirectory) return
        if (item.providerType != ProviderType.LOCAL || !item.uriOrPath.startsWith("/")) {
            showStatus("Media visibility is only available for local folders.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val hidden = MediaVisibilityEngine.toggleMediaVisibility(File(item.uriOrPath))
            withContext(Dispatchers.Main) {
                when (hidden) {
                    true -> showStatus("Hidden from media scanners - created .nomedia in '${item.displayName}'")
                    false -> showStatus("Visible to media scanners again - removed .nomedia from '${item.displayName}'")
                    null -> showStatus("Could not update the .nomedia marker in '${item.displayName}'")
                }
            }
        }
    }

    /**
     * Adds an existing local or storage folder to Favorites by path.
     */
    fun addFavoriteDirectory(path: String, customTitle: String? = null) {
        viewModelScope.launch {
            val file = File(path)
            val name = customTitle?.trim()?.ifEmpty { null }
                ?: if (file.name.isNotEmpty()) file.name else path
            dao.insertBookmark(
                BookmarkEntity(
                    title = name,
                    providerType = ProviderType.LOCAL.name,
                    uriOrPath = file.absolutePath,
                    isDirectory = true,
                    mimeType = "inode/directory"
                )
            )
            showStatus("Added '$name' to Favorites")
        }
    }

    fun renameBookmark(bookmark: BookmarkEntity, newTitle: String) {
        viewModelScope.launch {
            dao.updateBookmark(bookmark.copy(title = newTitle.trim().ifEmpty { bookmark.title }))
            showStatus("Renamed favorite")
        }
    }

    fun deleteBookmark(bookmark: BookmarkEntity) {
        viewModelScope.launch {
            dao.deleteBookmarkById(bookmark.id)
            showStatus("Removed '${bookmark.title}' from Favorites")
        }
    }

    private suspend fun resolveBookmarkToFileReference(bm: BookmarkEntity): FileReference? = withContext(Dispatchers.IO) {
        when (bm.providerType) {
            ProviderType.SAF.name -> runCatching {
                safProvider.fromTreeUri(Uri.parse(bm.uriOrPath), bm.title)
            }.getOrNull()
            else -> {
                val file = File(bm.uriOrPath)
                if (file.exists()) localProvider.toFileReference(file) else null
            }
        }
    }

    fun copyBookmarksToClipboard(items: List<BookmarkEntity>, mode: ClipboardMode) {
        viewModelScope.launch {
            val refs = items.mapNotNull { resolveBookmarkToFileReference(it) }
            if (refs.isEmpty()) {
                showStatus("Selected favorite item(s) no longer exist on storage")
                return@launch
            }
            transferEngine.copyToClipboard(refs, mode)
            val verb = if (mode == ClipboardMode.CUT) "Cut" else "Copied"
            showStatus("$verb ${formatPlural(refs.size, "item")} to clipboard")
        }
    }

    fun shareBookmarks(items: List<BookmarkEntity>) {
        viewModelScope.launch {
            val refs = items.mapNotNull { resolveBookmarkToFileReference(it) }.filter { !it.isDirectory }
            if (refs.isEmpty()) {
                showStatus("No shareable files selected")
                return@launch
            }
            if (refs.size == 1) {
                shareFileItem(refs.first())
            } else {
                shareFileItems(refs)
            }
        }
    }

    fun openBookmarkProperties(bm: BookmarkEntity) {
        viewModelScope.launch {
            val ref = resolveBookmarkToFileReference(bm)
            if (ref != null) {
                openPropertiesSheet(ref)
            } else {
                showStatus("Favorite '${bm.title}' no longer exists on storage")
            }
        }
    }

    fun openBookmarkParentFolder(bm: BookmarkEntity) {
        viewModelScope.launch {
            val ref = resolveBookmarkToFileReference(bm)
            if (ref != null) {
                openContainingFolder(ref)
            } else {
                showStatus("Containing folder not found for '${bm.title}'")
            }
        }
    }

    fun deleteBookmarksFromStorage(items: List<BookmarkEntity>, moveToTrash: Boolean) {
        viewModelScope.launch {
            val refs = items.mapNotNull { resolveBookmarkToFileReference(it) }
            if (refs.isEmpty()) {
                items.forEach { runCatching { dao.deleteBookmarkById(it.id) } }
                showStatus("Removed missing favorite(s)")
                return@launch
            }
            deleteItems(refs, moveToTrash)
        }
    }

    fun renameBookmarkOnStorage(bm: BookmarkEntity, newName: String) {
        viewModelScope.launch {
            val ref = resolveBookmarkToFileReference(bm)
            if (ref != null) {
                renameItem(ref, newName)
            } else {
                showStatus("Favorite '${bm.title}' no longer exists on storage")
            }
        }
    }

    fun buildSafInitialUriForLocalPath(targetLocalPath: String? = null): Uri? {
        val path = targetLocalPath ?: _browserState.value.currentDirectory?.uriOrPath ?: return null
        val file = File(path)
        if (localProvider.isRestrictedAndroidDirectory(file)) {
            runCatching {
                if (!file.exists()) file.mkdirs()
            }
        }
        return safProvider.buildInitialSafUriForLocalPath(
            localPath = path,
            primaryRootPath = localProvider.getPrimaryRootDirectory().absolutePath
        )
    }

    fun refreshShizukuStatus() {
        val state = shizukuManager.refreshStatus()
        if (state.isReady) {
            val currentDir = _browserState.value.currentDirectory
            if (currentDir != null && localProvider.isRestrictedAndroidDirectory(File(currentDir.uriOrPath))) {
                openDirectory(currentDir)
            }
        }
    }

    fun requestShizukuPermissionOrOpen() {
        val state = shizukuManager.refreshStatus()
        when (state.status) {
            ShizukuStatus.READY -> {
                showStatus("Shizuku is active (${state.privilegeLabel})")
                refreshCurrentDirectory()
            }
            ShizukuStatus.PERMISSION_REQUIRED -> {
                if (!shizukuManager.requestPermission()) {
                    showStatus("Unable to request Shizuku permission. Please open Shizuku app.")
                }
            }
            ShizukuStatus.NOT_RUNNING -> {
                showStatus("Start Shizuku via Wireless Debugging, then return to OpenFile")
                shizukuManager.openShizukuAppOrDownload()
            }
            ShizukuStatus.NOT_INSTALLED -> {
                showStatus("Opening Shizuku download page...")
                shizukuManager.openShizukuAppOrDownload()
            }
        }
    }

    fun openInSystemFilesApp() {
        if (!shizukuManager.openSystemDocumentsUi()) {
            showStatus("System Files (DocumentsUI) is not available on this device.")
        }
    }

    fun onSafTreeGranted(treeUri: Uri) {
        viewModelScope.launch {
            val (label, ref, isValid) = withContext(Dispatchers.IO) {
                val l = safProvider.persistTreePermission(treeUri)
                val valid = safProvider.isUriPermissionValid(treeUri)
                val r = safProvider.fromTreeUri(treeUri, l)
                Triple(l, r, valid)
            }
            if (!isValid) {
                showStatus("Failed to persist SAF permission for '$label'")
                return@launch
            }
            dao.upsertSafGrant(
                SafGrantEntity(
                    treeUriString = treeUri.toString(),
                    displayName = label,
                    isPermissionValid = true
                )
            )
            _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
            val currentDir = _browserState.value.currentDirectory
            if (currentDir != null &&
                currentDir.providerType == ProviderType.LOCAL &&
                localProvider.isRestrictedAndroidDirectory(File(currentDir.uriOrPath))
            ) {
                openDirectory(currentDir)
            } else {
                openDirectory(ref)
            }
            showStatus("Granted SAF access to '$label'")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Archive Management (Browse, Extract, Create, Verify)
    // ---------------------------------------------------------------------------------------------

    fun inspectArchive(archiveRef: FileReference, password: String? = null) {
        viewModelScope.launch {
            _browserState.value = _browserState.value.copy(isLoading = true, errorMessage = null)
            val backingFromMeta = archiveRef.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }?.let { File(it) }
            val file = when {
                backingFromMeta != null && backingFromMeta.exists() -> backingFromMeta
                archiveRef.providerType == ProviderType.SHIZUKU -> {
                    shizukuProvider.stageToCacheFile(archiveRef, cacheSubDir = "shizuku_archive")
                        ?: File(archiveRef.uriOrPath)
                }
                archiveRef.providerType == ProviderType.ROOT -> {
                    rootProvider.stageToCacheFile(archiveRef, cacheSubDir = "root_archive")
                        ?: File(archiveRef.uriOrPath)
                }
                archiveRef.providerType == ProviderType.SAF && !File(archiveRef.uriOrPath).exists() -> {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val uri = Uri.parse(archiveRef.uriOrPath)
                            val safeDirName = archiveRef.displayName
                                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                .trimStart('.')
                                .take(80)
                                .ifBlank { "archive" }
                            com.example.core.storage.AppCacheManager.prune(context.cacheDir)
                            val cacheFile = File(context.cacheDir, "saf_archive_temp_$safeDirName")
                            val stream = context.contentResolver.openInputStream(uri)
                                ?: context.contentResolver.openFileDescriptor(uri, "r")?.let {
                                    android.os.ParcelFileDescriptor.AutoCloseInputStream(it)
                                }
                            stream?.use { input ->
                                cacheFile.outputStream().use { out -> input.copyTo(out) }
                            }
                            cacheFile
                        }.getOrNull()
                    } ?: File(archiveRef.uriOrPath)
                }
                else -> File(archiveRef.uriOrPath)
            }

            if (!file.exists()) {
                _browserState.value = _browserState.value.copy(isLoading = false)
                showStatus("Cannot locate archive file: ${archiveRef.displayName}")
                return@launch
            }

            val effectivePassword = password ?: archivePasswords[file.absolutePath]
            val isEncryptedZip = withContext(Dispatchers.IO) {
                ArchiveEngine.isZipPasswordProtected(file)
            }
            if (isEncryptedZip && effectivePassword.isNullOrEmpty()) {
                _browserState.value = _browserState.value.copy(isLoading = false)
                promptUnlockProtectedFile(
                    archiveRef.copy(metadata = archiveRef.metadata + ("localBackingPath" to file.absolutePath)),
                    isArchive = true
                )
                return@launch
            }
            if (!effectivePassword.isNullOrEmpty()) {
                archivePasswords[file.absolutePath] = effectivePassword
            }

            ArchiveEngine.listArchiveEntries(file, effectivePassword).fold(
                onSuccess = { entries ->
                    _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                    _browserState.value = _browserState.value.copy(
                        inspectArchiveFile = archiveRef.copy(uriOrPath = file.absolutePath),
                        archiveEntries = entries,
                        archiveSubPath = "",
                        isLoading = false
                    )
                },
                onFailure = { err ->
                    _browserState.value = _browserState.value.copy(isLoading = false)
                    showStatus("Cannot read archive: ${err.message}")
                }
            )
        }
    }

    fun openArchiveSubFolder(subPath: String) {
        _browserState.value = _browserState.value.copy(archiveSubPath = subPath)
    }

    fun closeArchiveInspector() {
        _browserState.value = _browserState.value.copy(
            inspectArchiveFile = null,
            archiveEntries = emptyList(),
            archiveSubPath = ""
        )
    }

    fun previewArchiveEntry(archiveRef: FileReference, entry: ArchiveEntryItem) {
        if (entry.isDirectory) {
            openArchiveSubFolder(entry.entryPath.trimEnd('/'))
            return
        }
        viewModelScope.launch {
            val archiveFile = File(archiveRef.uriOrPath)
            if (!archiveFile.exists()) {
                showStatus("Archive file not found: ${archiveRef.displayName}")
                return@launch
            }
            _browserState.value = _browserState.value.copy(isLoading = true)
            val extracted = getOrExtractArchiveEntry(archiveRef, entry)
            _browserState.value = _browserState.value.copy(isLoading = false)

            if (extracted == null) {
                if (ArchiveEngine.isZipPasswordProtected(archiveFile)) {
                    archivePasswords.remove(archiveFile.absolutePath)
                    promptUnlockProtectedFile(archiveRef, isArchive = true)
                } else {
                    showStatus("Cannot view file: ${entry.displayName}")
                }
                return@launch
            }

            val ref = localProvider.toFileReference(extracted).copy(
                displayName = entry.displayName,
                sizeBytes = entry.uncompressedSize
            )

            if (isLockedFile(ref)) {
                promptUnlockProtectedFile(ref, isArchive = false)
                return@launch
            }
            if (isApkFile(ref)) {
                openPropertiesSheet(ref)
                showStatus("Review APK details before installing")
                return@launch
            }
            if (isAudioItem(ref)) {
                mediaPlaybackController.play(ref, listOf(ref), 0)
                openMediaPreview(ref)
                return@launch
            }

            val ext = entry.displayName.substringAfterLast('.', "").lowercase()
            if (ext in FileCategory.IMAGES.extensions) {
                val allArchiveImages = _browserState.value.archiveEntries.filter {
                    !it.isDirectory && it.displayName.substringAfterLast('.', "").lowercase() in FileCategory.IMAGES.extensions
                }
                val currentSub = _browserState.value.archiveSubPath.trim('/')
                val folderImages = if (currentSub.isNotEmpty()) {
                    allArchiveImages.filter {
                        val p = if (it.entryPath.contains('/')) it.entryPath.substringBeforeLast('/') else ""
                        p == currentSub
                    }
                } else {
                    val direct = allArchiveImages.filter { !it.entryPath.contains('/') }
                    if (direct.isNotEmpty()) direct else allArchiveImages
                }
                val rawTarget = if (folderImages.isNotEmpty()) folderImages else allArchiveImages
                val targetImages = rawTarget.sortedWith { a, b -> NaturalOrderComparator.compare(a.displayName, b.displayName) }
                val idx = targetImages.indexOfFirst { it.entryPath == entry.entryPath }.coerceAtLeast(0)

                _previewState.value = FilePreviewState(
                    currentFile = ref,
                    archiveContext = ArchiveImagePreviewContext(
                        archiveRef = archiveRef,
                        imageEntries = targetImages,
                        initialIndex = idx
                    )
                )
            } else {
                _previewState.value = FilePreviewState(currentFile = ref)
            }
            _previewFile.value = ref
        }
    }

    fun extractArchiveToFolder(
        archiveRef: FileReference,
        selectedEntries: Set<String>? = null
    ) {
        viewModelScope.launch {
            val archiveFile = File(archiveRef.uriOrPath)
            if (!archiveFile.exists()) {
                showStatus("Archive file not found")
                return@launch
            }
            val password = archivePasswords[archiveFile.absolutePath]
            if (ArchiveEngine.isZipPasswordProtected(archiveFile) && password.isNullOrEmpty()) {
                promptUnlockProtectedFile(archiveRef, isArchive = true)
                return@launch
            }
            val baseName = archiveFile.name.substringBeforeLast('.')
            val destDir = File(archiveFile.parentFile ?: localProvider.getPrimaryRootDirectory(), "${baseName}_extracted")
            showStatus("Extracting ${archiveFile.name}...")
            val tracker = ArchiveProgressTracker(
                dao = dao,
                operationType = "EXTRACT",
                title = "Extracting ${archiveFile.name}",
                sourcePath = archiveFile.absolutePath,
                destPath = destDir.absolutePath,
                initialTotalBytes = ArchiveEngine.estimateUncompressedBytes(archiveFile)
            )
            tracker.start()
            TransferNotificationService.ensureRunning(context)
            transferEngine.attachJob(tracker.jobId, coroutineContext[Job] ?: return@launch)
            try {
                ArchiveEngine.extractArchive(
                    archiveFile = archiveFile,
                    destinationDir = destDir,
                    selectedEntryPaths = selectedEntries,
                    password = password,
                    onProgress = { files, bytes, _ -> tracker.report(files, bytes) }
                ).fold(
                    onSuccess = { count ->
                        tracker.complete()
                        showStatus("Extracted ${formatPlural(count, "file")} to ${destDir.name}")
                        _browserState.value = _browserState.value.copy(
                            inspectArchiveFile = null,
                            archiveEntries = emptyList()
                        )
                        openDirectory(localProvider.toFileReference(destDir))
                    },
                    onFailure = { err ->
                        tracker.fail(err.message ?: "Extraction failed")
                        showStatus("Extraction blocked or failed: ${err.message}")
                    }
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                tracker.cancel()
                throw ce
            }
        }
    }

    fun createArchiveFromSelection(
        archiveNameWithoutExt: String,
        format: ArchiveCreationFormat,
        password: String? = null,
        customDestinationDir: File? = null,
        conflictResolution: ConflictResolution = ConflictResolution.KEEP_BOTH
    ) {
        createArchiveFromItems(
            selected = getSelectedFileReferences(),
            archiveNameWithoutExt = archiveNameWithoutExt,
            format = format,
            password = password,
            customDestinationDir = customDestinationDir,
            conflictResolution = conflictResolution
        )
    }

    /**
     * Renames the selected files with a numbered pattern, optional padding and
     * extension control. When [replaceOriginal] is false the originals are kept and
     * renamed copies are created instead.
     */
    fun batchRenameSelected(
        baseName: String,
        startNumber: Int,
        padding: Int,
        keepExtension: Boolean,
        newExtension: String?,
        replaceOriginal: Boolean = true
    ) {
        val items = getSelectedFileReferences().filter { !it.isDirectory }
        if (items.isEmpty()) {
            showStatus("Select one or more files to rename")
            return
        }
        viewModelScope.launch {
            val request = BatchRenameRequest(
                baseName = baseName,
                startNumber = startNumber,
                padding = padding,
                keepExtension = keepExtension,
                newExtension = newExtension.orEmpty(),
                replaceOriginal = replaceOriginal
            )
            val plan = BatchRenameEngine.buildPlan(items.map { File(it.uriOrPath) }, request)
            val result = BatchRenameEngine.execute(plan, replaceOriginal)
            clearSelection()
            refreshCurrentDirectory()
            val action = if (replaceOriginal) "Renamed" else "Copied"
            showStatus(
                if (result.failures.isEmpty()) {
                    "$action ${formatPlural(result.renamed, "file")}"
                } else {
                    "$action ${formatPlural(result.renamed, "file")}; failed: ${result.failures.joinToString(", ").take(120)}"
                }
            )
        }
    }

    /**
     * Extracts every selected archive. Default destination is a `<archive>_extracted`
     * folder next to each archive; [targetDirectory] overrides it for all of them.
     */
    fun extractArchiveSelection(
        archives: List<FileReference>,
        targetDirectory: String? = null
    ) {
        if (archives.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var totalExtracted = 0
            var doneBytes = 0L
            var doneFiles = 0
            val failures = mutableListOf<String>()
            var lastDest: File? = null
            val tracker = ArchiveProgressTracker(
                dao = dao,
                operationType = "EXTRACT",
                title = "Extracting ${archives.size} archive(s)",
                sourcePath = archives.first().uriOrPath,
                destPath = targetDirectory.orEmpty(),
                initialTotalBytes = archives.sumOf { ArchiveEngine.estimateUncompressedBytes(File(it.uriOrPath)) }
            )
            tracker.start()
            TransferNotificationService.ensureRunning(context)
            transferEngine.attachJob(tracker.jobId, coroutineContext[Job] ?: return@launch)
            try {
                for (archiveRef in archives) {
                    val archiveFile = File(archiveRef.uriOrPath)
                    if (!archiveFile.exists()) {
                        failures += "${archiveFile.name}: not found"
                        continue
                    }
                    val baseName = archiveFile.name.substringBeforeLast('.')
                    val destDir = if (!targetDirectory.isNullOrBlank()) {
                        File(targetDirectory)
                    } else {
                        File(
                            archiveFile.parentFile ?: localProvider.getPrimaryRootDirectory(),
                            "${baseName}_extracted"
                        )
                    }
                    val password = archivePasswords[archiveFile.absolutePath]
                    if (password.isNullOrEmpty() && ArchiveEngine.isZipPasswordProtected(archiveFile)) {
                        if (archives.size == 1) {
                            withContext(Dispatchers.Main) {
                                promptUnlockProtectedFile(archiveRef, isArchive = true)
                            }
                            tracker.cancel()
                            return@launch
                        } else {
                            failures += "${archiveFile.name}: password required (open individually)"
                            continue
                        }
                    }
                    val baseBytes = doneBytes
                    val baseFiles = doneFiles
                    ArchiveEngine.extractArchive(
                        archiveFile = archiveFile,
                        destinationDir = destDir,
                        password = password,
                        onProgress = { files, bytes, _ ->
                            tracker.report(baseFiles + files, baseBytes + bytes)
                        }
                    ).fold(
                        onSuccess = { count ->
                            doneFiles += count
                            doneBytes = baseBytes + ArchiveEngine.estimateUncompressedBytes(archiveFile)
                            totalExtracted += count
                            lastDest = destDir
                        },
                        onFailure = { err ->
                            failures += "${archiveFile.name}: ${err.message}"
                        }
                    )
                }
                if (failures.isEmpty()) tracker.complete() else tracker.fail(failures.joinToString(", ").take(160))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                tracker.cancel()
                throw ce
            }
            withContext(Dispatchers.Main) {
                if (failures.isEmpty()) {
                    showStatus("Extracted ${formatPlural(totalExtracted, "file")}")
                } else {
                    showStatus(
                        "Extracted ${formatPlural(totalExtracted, "file")}; failed " +
                            failures.joinToString(", ").take(140)
                    )
                }
                lastDest?.let { dest ->
                    if (dest.exists()) {
                        clearSelection()
                        openDirectory(localProvider.toFileReference(dest))
                    }
                }
            }
        }
    }

    fun createArchiveFromItems(
        selected: List<FileReference>,
        archiveNameWithoutExt: String,
        format: ArchiveCreationFormat,
        password: String? = null,
        customDestinationDir: File? = null,
        conflictResolution: ConflictResolution = ConflictResolution.KEEP_BOTH
    ) {
        val currentDir = _browserState.value.currentDirectory
        if (selected.isEmpty()) {
            showStatus("Select at least one file or folder to compress.")
            return
        }
        viewModelScope.launch {
            val cleanBase = archiveNameWithoutExt.trim().ifEmpty { "Archive_${System.currentTimeMillis()}" }
            val localSelected = selected.filter { it.providerType == ProviderType.LOCAL }
            if (localSelected.isEmpty()) {
                showStatus("Select at least one local file or folder to compress.")
                return@launch
            }
            val destinationFolder = customDestinationDir ?: if (currentDir != null && currentDir.providerType == ProviderType.LOCAL) {
                File(currentDir.uriOrPath)
            } else {
                File(localSelected.first().uriOrPath).parentFile ?: localProvider.getPrimaryRootDirectory()
            }
            val desiredName = "$cleanBase.${format.extension}"
            val primaryOut = File(destinationFolder, desiredName)
            val outFile = when {
                !primaryOut.exists() -> primaryOut
                conflictResolution == ConflictResolution.SKIP -> {
                    showStatus("Archive '${primaryOut.name}' already exists (skipped)")
                    return@launch
                }
                conflictResolution == ConflictResolution.OVERWRITE -> primaryOut
                else -> FilePasswordEngine.resolveNonCollidingFile(destinationFolder, desiredName)
            }
            val sources = localSelected.map { File(it.uriOrPath) }
            showStatus("Creating ${outFile.name}...")
            val tracker = ArchiveProgressTracker(
                dao = dao,
                operationType = "COMPRESS",
                title = "Creating ${outFile.name}",
                sourcePath = sources.first().absolutePath,
                destPath = outFile.absolutePath
            )
            tracker.start()
            TransferNotificationService.ensureRunning(context)
            transferEngine.attachJob(tracker.jobId, coroutineContext[Job] ?: return@launch)
            var compressFiles = 0
            var compressBytes = 0L
            val flushJob = launch {
                while (isActive) {
                    tracker.report(compressFiles, compressBytes)
                    kotlinx.coroutines.delay(400)
                }
            }
            try {
                val result = ArchiveEngine.createArchive(
                    sourceFiles = sources,
                    outputArchiveFile = outFile,
                    format = format,
                    password = password?.takeIf { it.isNotEmpty() },
                    onProgress = { files, _ -> compressFiles = files },
                    onBytesProgress = { bytes -> compressBytes = bytes }
                )
                flushJob.cancelAndJoin()
                result.fold(
                    onSuccess = { created ->
                        tracker.complete()
                        clearSelection()
                        categoryCache.clear()
                        mediaStoreProvider.invalidateSupplementalCache()
                        val lockNote = if (!password.isNullOrEmpty() && format == ArchiveCreationFormat.ZIP) " (password-protected)" else ""
                        showStatus("Created archive ${created.name}$lockNote in ${destinationFolder.name}")
                        if (currentDir != null) {
                            refreshCurrentDirectory()
                        }
                    },
                    onFailure = { err ->
                        tracker.fail(err.message ?: "Compression failed")
                        showStatus("Compression failed: ${err.message}")
                    }
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                tracker.cancel()
                throw ce
            } finally {
                flushJob.cancel()
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Storage Analyzer & Duplicate Cleanup
    // ---------------------------------------------------------------------------------------------

    fun runStorageAnalysis(targetRoot: File = _analysisTargetRoot.value ?: localProvider.getPrimaryRootDirectory()) {
        analysisJob?.cancel()
        _analysisTargetRoot.value = targetRoot
        // Drop a stale report that belongs to a different storage so the UI never mixes volumes.
        if (_analysisReport.value?.rootPath != targetRoot.absolutePath) {
            _analysisReport.value = null
        }
        analysisJob = viewModelScope.launch {
            _isAnalyzingStorage.value = true
            _analysisProgressText.value = "Scanning ${targetRoot.absolutePath}..."
            var lastEmitTimeMs = 0L
            storageAnalyzer.analyzeDirectory(
                rootDir = targetRoot,
                includeDuplicateScan = true,
                onProgress = { count, _, name ->
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - lastEmitTimeMs >= 100L) {
                        lastEmitTimeMs = now
                        _analysisProgressText.value = "Scanned $count files ($name)"
                    }
                }
            ).fold(
                onSuccess = { report ->
                    _analysisReport.value = report
                    _isAnalyzingStorage.value = false
                },
                onFailure = { err ->
                    _isAnalyzingStorage.value = false
                    showStatus("Storage scan interrupted: ${err.message}")
                }
            )
        }
    }

    fun cancelStorageAnalysis() {
        analysisJob?.cancel()
        _isAnalyzingStorage.value = false
    }

    // ---------------------------------------------------------------------------------------------
    // Installed Applications & APK Manager
    // ---------------------------------------------------------------------------------------------

    fun loadApplications(includeSystem: Boolean) {
        _includeSystemApps.value = includeSystem
        viewModelScope.launch {
            _isLoadingApps.value = true
            val list = appManager.loadInstalledApps(includeSystem)
            _installedApps.value = list
            _isLoadingApps.value = false
        }
    }

    private val _appApkExportProgress = MutableStateFlow<AppApkExportProgress?>(null)
    val appApkExportProgress: StateFlow<AppApkExportProgress?> = _appApkExportProgress.asStateFlow()
    private var appApkExportJob: Job? = null

    /**
     * Exports the installed APK(s) of [apps] into [targetFolderPath], reporting per-app progress.
     * Split installs are saved as a single `.apks` archive.
     */
    fun exportAppApks(
        apps: List<InstalledAppInfo>,
        targetFolderPath: String,
        conflictResolution: ConflictResolution = ConflictResolution.KEEP_BOTH
    ) {
        val targets = apps.distinctBy { it.packageName }
        if (targets.isEmpty()) {
            showStatus("No apps to export")
            return
        }
        val folder = File(targetFolderPath.trim())
        appApkExportJob?.cancel()
        appApkExportJob = viewModelScope.launch {
            val ready = withContext(Dispatchers.IO) {
                (folder.exists() || folder.mkdirs()) && folder.isDirectory && folder.canWrite()
            }
            if (!ready) {
                showStatus("Backup folder is not writable: ${folder.absolutePath}")
                appApkExportJob = null
                return@launch
            }
            setLastApkBackupDir(folder.absolutePath)
            var exported = 0
            var skipped = 0
            val failures = mutableListOf<String>()
            val startedAtMs = System.currentTimeMillis()
            var cancelled = false
            try {
                targets.forEachIndexed { index, app ->
                    val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
                    val fraction = if (targets.isNotEmpty()) index.toFloat() / targets.size.toFloat() else 0f
                    val eta = if (index > 0 && fraction > 0.01f) {
                        ((elapsedMs / fraction) * (1f - fraction) / 1000.0).toLong().coerceAtLeast(0L)
                    } else null
                    _appApkExportProgress.value = AppApkExportProgress(
                        completed = index,
                        total = targets.size,
                        currentApp = app.appName,
                        failedCount = failures.size,
                        skippedCount = skipped,
                        etaSeconds = eta
                    )
                    appManager.backupInstalledApp(app.packageName, folder, conflictResolution)
                        .onSuccess { files -> if (files.isEmpty()) skipped++ else exported++ }
                        .onFailure { err -> failures += "${app.appName}: ${err.message ?: "failed"}" }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                cancelled = true
                showStatus("APK export cancelled ($exported exported)")
                throw ce
            } finally {
                _appApkExportProgress.value = null
                appApkExportJob = null
            }
            if (!cancelled) {
                val destination = folder.absolutePath
                val parts = buildList {
                    if (exported > 0) add("Exported ${formatPlural(exported, "APK")}")
                    if (skipped > 0) add("skipped $skipped")
                    if (failures.isNotEmpty()) add("failed ${failures.size}: ${failures.take(2).joinToString("; ")}")
                }
                showStatus(
                    if (parts.isEmpty()) "No APKs exported"
                    else parts.joinToString(", ") + if (exported > 0) " to $destination" else ""
                )
            }
        }
    }

    fun cancelAppApkExport() {
        appApkExportJob?.cancel()
        appApkExportJob = null
        _appApkExportProgress.value = null
    }

    // ---------------------------------------------------------------------------------------------
    // Network Suite: Local FTP Server & Remote FTP/FTPS/SFTP/SMB Clients
    // ---------------------------------------------------------------------------------------------

    fun getSavedFtpPassword(): String {
        val alias = settings.value.ftpSecretAlias
        // Never fall back to a well-known constant: a blank password keeps the server
        // from starting until the user sets one (see startLocalFtpServer).
        if (alias.isBlank()) return ""
        return credentialVault.retrieveSecret(alias).orEmpty()
    }

    fun saveFtpServerConfig(
        port: Int,
        passiveStart: Int,
        passiveEnd: Int,
        username: String,
        passwordPlain: String = "",
        anonymousAllowed: Boolean,
        allowWrite: Boolean,
        useTls: Boolean,
        idleTimeoutMinutes: Int,
        rootPath: String,
        showConfirmation: Boolean = false
    ) {
        val cleanUser = username.trim().ifBlank { "openfile" }
        val currentCfg = _settings.value
        // Update in-memory state immediately so starting the server never reads stale settings
        _settings.value = currentCfg.copy(
            ftpPort = port,
            ftpPassivePortStart = passiveStart,
            ftpPassivePortEnd = passiveEnd,
            ftpUsername = cleanUser,
            ftpAnonymousAllowed = anonymousAllowed,
            ftpAllowWrite = allowWrite,
            ftpUseExplicitTls = useTls,
            ftpIdleTimeoutMinutes = idleTimeoutMinutes,
            ftpRootPath = rootPath
        )
        viewModelScope.launch {
            val secretAlias = withContext(Dispatchers.IO) {
                if (passwordPlain.isNotBlank()) {
                    credentialVault.storeSecret(currentCfg.ftpSecretAlias.ifBlank { null }, passwordPlain)
                } else {
                    currentCfg.ftpSecretAlias
                }
            }
            _settings.value = _settings.value.copy(ftpSecretAlias = secretAlias)
            settingsStore.updateFtpServerConfig(
                port = port,
                passiveStart = passiveStart,
                passiveEnd = passiveEnd,
                username = cleanUser,
                secretAlias = secretAlias,
                anonymousAllowed = anonymousAllowed,
                allowWrite = allowWrite,
                useTls = useTls,
                idleTimeoutMinutes = idleTimeoutMinutes,
                rootPath = rootPath
            )
            if (showConfirmation) {
                showStatus("FTP server configuration saved")
            }
        }
    }

    fun startLocalFtpServer(passwordPlain: String) {
        viewModelScope.launch {
            val cfg = _settings.value
            val cleanUser = cfg.ftpUsername.trim().ifBlank { "openfile" }
            val (secretAlias, resolvedPassword, rootPath) = withContext(Dispatchers.IO) {
                val alias = if (passwordPlain.isNotBlank()) {
                    credentialVault.storeSecret(cfg.ftpSecretAlias.ifBlank { null }, passwordPlain)
                } else {
                    cfg.ftpSecretAlias
                }
                val resolved = if (passwordPlain.isNotBlank()) {
                    passwordPlain
                } else {
                    credentialVault.retrieveSecret(alias).orEmpty()
                }
                val primaryPath = localProvider.getPrimaryRootDirectory().absolutePath
                val root = if (cfg.ftpRootPath.isBlank() || cfg.ftpRootPath == primaryPath) {
                    "ALL"
                } else {
                    cfg.ftpRootPath
                }
                Triple(alias, resolved, root)
            }

            if (!cfg.ftpAnonymousAllowed && resolvedPassword.isBlank()) {
                showStatus("Set an FTP password or enable Anonymous mode first.")
                return@launch
            }

            _settings.value = cfg.copy(
                ftpUsername = cleanUser,
                ftpSecretAlias = secretAlias,
                ftpRootPath = rootPath
            )

            settingsStore.updateFtpServerConfig(
                port = cfg.ftpPort,
                passiveStart = cfg.ftpPassivePortStart,
                passiveEnd = cfg.ftpPassivePortEnd,
                username = cleanUser,
                secretAlias = secretAlias,
                anonymousAllowed = cfg.ftpAnonymousAllowed,
                allowWrite = cfg.ftpAllowWrite,
                useTls = cfg.ftpUseExplicitTls,
                idleTimeoutMinutes = cfg.ftpIdleTimeoutMinutes,
                rootPath = rootPath
            )

            val serviceIntent = Intent(context, FtpServerForegroundService::class.java).apply {
                action = FtpServerForegroundService.ACTION_START
                putExtra(FtpServerForegroundService.EXTRA_PORT, cfg.ftpPort)
                putExtra(FtpServerForegroundService.EXTRA_PASV_START, cfg.ftpPassivePortStart)
                putExtra(FtpServerForegroundService.EXTRA_PASV_END, cfg.ftpPassivePortEnd)
                putExtra(FtpServerForegroundService.EXTRA_ROOT_PATH, rootPath)
                putExtra(FtpServerForegroundService.EXTRA_USERNAME, cleanUser)
                putExtra(FtpServerForegroundService.EXTRA_PASSWORD, resolvedPassword)
                putExtra(FtpServerForegroundService.EXTRA_ANONYMOUS, cfg.ftpAnonymousAllowed)
                putExtra(FtpServerForegroundService.EXTRA_ALLOW_WRITE, cfg.ftpAllowWrite)
                putExtra(FtpServerForegroundService.EXTRA_USE_TLS, cfg.ftpUseExplicitTls)
                putExtra(FtpServerForegroundService.EXTRA_TIMEOUT_MIN, cfg.ftpIdleTimeoutMinutes)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        }
    }

    fun stopLocalFtpServer() {
        val stopIntent = Intent(context, FtpServerForegroundService::class.java).apply {
            action = FtpServerForegroundService.ACTION_STOP
        }
        context.startService(stopIntent)
    }

    fun saveNetworkProfile(
        displayName: String,
        protocol: String,
        host: String,
        port: Int,
        username: String,
        passwordOrPrivateKey: String,
        remoteInitialPath: String,
        shareName: String,
        isAnonymous: Boolean,
        usePassiveMode: Boolean,
        connectImmediately: Boolean = false
    ) {
        viewModelScope.launch {
            val cleanHost = host.trim()
            val existing = networkProfiles.value.firstOrNull {
                it.host.equals(cleanHost, ignoreCase = true) &&
                    it.port == port &&
                    it.protocol.equals(protocol, ignoreCase = true)
            }
            val previousSecret = withContext(Dispatchers.IO) {
                credentialVault.retrieveSecret(existing?.secretAlias)
            }
            val alias = if (!isAnonymous && passwordOrPrivateKey.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    credentialVault.storeSecret(existing?.secretAlias, passwordOrPrivateKey)
                }
            } else if (!isAnonymous) {
                existing?.secretAlias
            } else {
                null
            }

            val resolvedName = displayName.trim().ifEmpty { "$protocol://$cleanHost:$port" }
            val entity = NetworkProfileEntity(
                id = existing?.id ?: 0L,
                displayName = resolvedName,
                protocol = protocol,
                host = cleanHost,
                port = port,
                username = username.trim(),
                secretAlias = alias,
                remoteInitialPath = remoteInitialPath.trim().ifEmpty { "/" },
                shareName = shareName.trim(),
                expectedHostKeyFingerprint = existing?.expectedHostKeyFingerprint,
                isAnonymous = isAnonymous,
                usePassiveMode = usePassiveMode
            )
            val rowId = dao.upsertNetworkProfile(entity)
            val savedProfile = entity.copy(id = if (entity.id != 0L) entity.id else rowId)
            if (connectImmediately) {
                showStatus("Connecting to $resolvedName...")
                openRemoteNetworkDirectory(savedProfile, savedProfile.remoteInitialPath) { err ->
                    // Only keep credentials that actually worked (or that await SSH host-key trust),
                    // so a typo never turns into a broken one-tap shortcut.
                    if (err !is SshHostKeyVerificationRequiredException) {
                        viewModelScope.launch {
                            if (existing == null) {
                                withContext(Dispatchers.IO) { credentialVault.deleteSecret(savedProfile.secretAlias) }
                                dao.deleteNetworkProfile(savedProfile.id)
                            } else {
                                dao.upsertNetworkProfile(existing)
                                if (previousSecret != null && existing.secretAlias != null) {
                                    withContext(Dispatchers.IO) {
                                        credentialVault.storeSecret(existing.secretAlias, previousSecret)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                showStatus("Saved network profile '$resolvedName'")
            }
        }
    }

    fun deleteNetworkProfile(profile: NetworkProfileEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                credentialVault.deleteSecret(profile.secretAlias)
            }
            dao.deleteNetworkProfile(profile.id)
            showStatus("Deleted profile '${profile.displayName}'")
        }
    }

    private fun buildRemoteBreadcrumbs(
        profile: NetworkProfileEntity,
        provider: ProviderType,
        path: String
    ): List<FileReference> {
        // Tag every crumb with its server so paste / copy / move can reach the right remote profile.
        val profileMeta = mapOf(RemoteNetworkClients.REMOTE_PROFILE_ID_KEY to profile.id.toString())
        val crumbs = mutableListOf(
            FileReference(
                providerType = provider,
                uriOrPath = "/",
                displayName = profile.displayName,
                parentUriOrPath = null,
                isDirectory = true,
                metadata = profileMeta
            )
        )
        var acc = ""
        path.split('/').filter { it.isNotBlank() }.forEach { segment ->
            acc = "$acc/$segment"
            crumbs += FileReference(
                providerType = provider,
                uriOrPath = acc,
                displayName = segment,
                parentUriOrPath = acc.substringBeforeLast('/').ifEmpty { "/" },
                isDirectory = true,
                metadata = profileMeta
            )
        }
        return crumbs
    }

    fun openRemoteNetworkDirectory(
        profile: NetworkProfileEntity,
        remotePath: String = profile.remoteInitialPath,
        onConnectFailed: (Throwable) -> Unit = {}
    ) {
        viewModelScope.launch {
            val previousRemoteProfile = _browserState.value.activeRemoteProfile
            _browserState.value = _browserState.value.copy(
                isLoading = true,
                errorMessage = null,
                selectedUris = emptySet()
            )
            val secret = withContext(Dispatchers.IO) {
                credentialVault.retrieveSecret(profile.secretAlias).orEmpty()
            }
            RemoteNetworkClients.listRemoteDirectory(profile, secret, remotePath).fold(
                onSuccess = { items ->
                    val provider = when (profile.protocol.uppercase()) {
                        "FTPS" -> ProviderType.FTPS
                        "SFTP" -> ProviderType.SFTP
                        "SMB" -> ProviderType.SMB
                        else -> ProviderType.FTP
                    }
                    val normalizedPath = remotePath.ifBlank { "/" }
                    val crumbs = buildRemoteBreadcrumbs(profile, provider, normalizedPath)
                    val dirRef = crumbs.last().let {
                        if (it.uriOrPath == "/") it.copy(displayName = "${profile.displayName} (/)") else it
                    }
                    val currentSettings = settings.value
                    _currentDestination.value = OpenFileDestination.INTERNAL_STORAGE
                    _browserState.value = _browserState.value.copy(
                        currentDirectory = dirRef,
                        breadcrumbs = crumbs,
                        items = FileSortAndFilterEngine.sortFiles(
                            items,
                            currentSettings.defaultSortField,
                            currentSettings.defaultSortOrder
                        ),
                        isLoading = false,
                        errorMessage = null,
                        activeRemoteProfile = profile,
                        activeCategoryFilter = null,
                        searchQuery = "",
                        recursiveSearchResults = null,
                        isSearchingRecursively = false,
                        inspectArchiveFile = null,
                        archiveEntries = emptyList(),
                        currentSortField = currentSettings.defaultSortField,
                        currentSortOrder = currentSettings.defaultSortOrder
                    )
                },
                onFailure = { err ->
                    // Never leave the browser bound to a remote profile it could not actually open.
                    _browserState.value = _browserState.value.copy(
                        isLoading = false,
                        errorMessage = err.message,
                        activeRemoteProfile = previousRemoteProfile
                    )
                    if (err is SshHostKeyVerificationRequiredException) {
                        _sshHostKeyPrompt.value = SshHostKeyPrompt(
                            profile = profile,
                            keyType = err.keyType,
                            sha256Fingerprint = err.sha256Fingerprint,
                            isMismatchWarning = err.mismatchWithPinned
                        )
                    } else {
                        val reason = err.message ?: err::class.java.simpleName
                        val hint = if (isAuthenticationFailureMessage(reason)) {
                            " — saved password may have changed. Edit the server in Remote Connections to update it."
                        } else {
                            ""
                        }
                        showStatus("Connection failed: $reason$hint")
                    }
                    onConnectFailed(err)
                }
            )
        }
    }

    fun trustAndPinSshHostKey(prompt: SshHostKeyPrompt) {
        viewModelScope.launch {
            val updated = prompt.profile.copy(expectedHostKeyFingerprint = prompt.sha256Fingerprint)
            dao.upsertNetworkProfile(updated)
            _sshHostKeyPrompt.value = null
            showStatus("Pinned SSH host key (${prompt.sha256Fingerprint.take(22)}...)")
            openRemoteNetworkDirectory(updated, updated.remoteInitialPath)
        }
    }

    fun dismissSshHostKeyPrompt() {
        _sshHostKeyPrompt.value = null
    }

    fun downloadRemoteItemToDownloads(item: FileReference) {
        val profile = _browserState.value.activeRemoteProfile
        viewModelScope.launch {
            val downloadsDir = File(localProvider.getPrimaryRootDirectory(), "Download").apply {
                if (!exists()) mkdirs()
            }
            val safeFileName = item.displayName.trim()
            if (!RemoteNetworkClients.isSafeRemoteEntryName(safeFileName)) {
                showStatus("Download blocked: unsafe remote file name")
                return@launch
            }
            val destFile = File(downloadsDir, safeFileName)
            val canonicalDownloads = downloadsDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
            if (!destFile.canonicalPath.startsWith(canonicalDownloads)) {
                showStatus("Download blocked: invalid destination path")
                return@launch
            }
            if (profile != null) {
                val secret = credentialVault.retrieveSecret(profile.secretAlias).orEmpty()
                showStatus("Downloading $safeFileName...")
                RemoteNetworkClients.downloadRemoteFile(profile, secret, item, destFile)
                    .onSuccess { showStatus("Downloaded to Download/${it.name}") }
                    .onFailure { showStatus("Download failed: ${it.message}") }
            }
        }
    }

    fun scanLanForServers() {
        viewModelScope.launch {
            _isScanningLan.value = true
            _discoveredLanHosts.value = emptyList()
            val mergedByKey = java.util.concurrent.ConcurrentHashMap<String, DiscoveredLanHost>()
            val ownDeviceIps = withContext(Dispatchers.IO) {
                FtpServerEngine.resolveAllDeviceIpv4Addresses()
            }

            fun publishHost(host: DiscoveredLanHost) {
                if (RemoteNetworkClients.isLoopbackOrExcludedIp(host.ipAddress, ownDeviceIps)) return
                synchronized(mergedByKey) {
                    val key = "${host.ipAddress}:${host.port}"
                    val existing = mergedByKey[key]
                    // Prefer richer mDNS/banner label over generic "FTP Server"
                    val shouldReplace = existing == null ||
                        (existing.bannerOrName.startsWith("FTP Server") && !host.bannerOrName.startsWith("FTP Server"))
                    if (shouldReplace) {
                        mergedByKey[key] = host
                        _discoveredLanHosts.value = mergedByKey.values
                            .sortedWith(compareBy<DiscoveredLanHost>({ it.ipAddress }, { it.port }))
                    }
                }
            }

            try {
                val lanIps = withContext(Dispatchers.IO) {
                    FtpServerEngine.resolveAllLocalLanIpAddresses()
                }
                kotlinx.coroutines.coroutineScope {
                    val mdnsJob = launch {
                        LanMdnsDiscovery.discoverServices(
                            context = context,
                            durationMs = 4_000L,
                            excludedLocalIps = ownDeviceIps,
                            onHostFound = ::publishHost
                        )
                    }
                    val subnetJob = launch {
                        RemoteNetworkClients.scanLocalNetworkForFileServers(
                            localIps = lanIps,
                            excludedLocalIps = ownDeviceIps,
                            onHostFound = ::publishHost
                        )
                    }
                    mdnsJob.join()
                    subnetJob.join()
                }
                val finalList = mergedByKey.values
                    .sortedWith(compareBy<DiscoveredLanHost>({ it.ipAddress }, { it.port }))
                _discoveredLanHosts.value = finalList
                showStatus("LAN scan finished: ${finalList.size} service(s) found")
            } finally {
                _isScanningLan.value = false
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Settings & Privacy Actions (Optimistic 0ms UI update + background DataStore persistence)
    // ---------------------------------------------------------------------------------------------

    fun setThemeMode(mode: ThemeMode) {
        _settings.value = _settings.value.copy(themeMode = mode)
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setAppThemePreset(preset: com.example.ui.theme.AppThemePreset) {
        _settings.value = _settings.value.copy(
            appThemePreset = preset,
            useDynamicColor = false
        )
        viewModelScope.launch { settingsStore.setAppThemePreset(preset) }
    }

    fun setAppIcon(icon: com.example.core.apps.AppIconOption) {
        val current = _settings.value.appIcon
        if (current == icon && com.example.core.apps.AppIconManager.getActiveIcon(getApplication()) == icon) {
            showStatus("App Icon already set to ${icon.label}")
            return
        }
        val result = com.example.core.apps.AppIconManager.applyAppIcon(getApplication(), icon)
        result.onSuccess {
            _settings.value = _settings.value.copy(appIcon = icon)
            viewModelScope.launch { settingsStore.setAppIcon(icon) }
            showStatus("App Icon changed to ${icon.label} — your launcher will refresh shortly")
        }.onFailure { err ->
            showStatus("Could not switch App Icon: ${err.message ?: "launcher denied change"}")
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        _settings.value = _settings.value.copy(useDynamicColor = enabled)
        viewModelScope.launch { settingsStore.setDynamicColor(enabled) }
    }

    fun setViewMode(mode: ViewMode) {
        _settings.value = _settings.value.copy(defaultViewMode = mode)
        viewModelScope.launch { settingsStore.setViewMode(mode) }
    }

    fun setShowHiddenFiles(enabled: Boolean) {
        _settings.value = _settings.value.copy(showHiddenFiles = enabled)
        viewModelScope.launch {
            settingsStore.setShowHiddenFiles(enabled)
            refreshCategoryCountsAndPrewarm(force = true)
            val activeCategory = _browserState.value.activeCategoryFilter
            if (activeCategory != null) {
                openCategoryOrSpecialFolder(activeCategory)
            } else {
                refreshCurrentDirectory()
            }
        }
    }

    fun setAutoClearCacheOnExit(enabled: Boolean) {
        _settings.value = _settings.value.copy(autoClearCacheOnExit = enabled)
        com.example.core.storage.EphemeralCachePolicy.autoClearOnExit = enabled
        viewModelScope.launch { settingsStore.setAutoClearCacheOnExit(enabled) }
    }

    /** Clears ephemeral preview caches now and reports the freed space. */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearAppCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = runCatching {
                val coilCache = coil.Coil.imageLoader(getApplication()).diskCache
                val thumbnailBytes = coilCache?.size ?: 0L
                coilCache?.clear()
                coil.Coil.imageLoader(getApplication()).memoryCache?.clear()
                com.example.core.media.VideoMetadataCache.clear()
                com.example.core.media.AudioMetadataCache.clear()
                com.example.core.media.ImageMetadataCache.clear()
                com.example.ui.components.MediaThumbnailCache.clear()
                com.example.core.media.FolderCollageCache.clear()
                thumbnailBytes + com.example.core.storage.AppCacheManager.clearAll(
                    context.cacheDir,
                    excludeNames = com.example.core.storage.AppCacheManager.DEFAULT_EXCLUDES
                )
            }.getOrDefault(0L)
            withContext(Dispatchers.Main) {
                showStatus("Freed ${com.example.core.model.formatByteSize(freed)} of cache")
            }
        }
    }

    fun setShowThumbnails(enabled: Boolean) {
        _settings.value = _settings.value.copy(showThumbnails = enabled)
        viewModelScope.launch { settingsStore.setShowThumbnails(enabled) }
    }

    fun setGridCellSizeDp(cellSizeDp: Float) {
        val clamped = com.example.core.datastore.GridDisplayTuning.clampCellSize(cellSizeDp)
        _settings.value = _settings.value.copy(gridCellSizeDp = clamped)
        viewModelScope.launch { settingsStore.setGridCellSizeDp(clamped) }
    }

    fun resetGridCellSizeDp() {
        _settings.value = _settings.value.copy(
            gridCellSizeDp = com.example.core.datastore.GridDisplayTuning.DEFAULT_CELL_SIZE_DP
        )
        viewModelScope.launch { settingsStore.resetGridCellSizeDp() }
        showStatus("Grid size reset to default")
    }

    fun setPreserveThumbnailsInSelection(enabled: Boolean) {
        _settings.value = _settings.value.copy(preserveThumbnailsInSelection = enabled)
        viewModelScope.launch { settingsStore.setPreserveThumbnailsInSelection(enabled) }
    }

    fun setHomeCategoryLayout(order: List<String>, hidden: Set<String>) {
        val cleanOrder = order.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanHidden = hidden.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        _settings.value = _settings.value.copy(
            homeCategoryOrder = cleanOrder,
            hiddenHomeCategories = cleanHidden
        )
        viewModelScope.launch { settingsStore.setHomeCategoryLayout(cleanOrder, cleanHidden) }
    }

    fun resetHomeCategoryLayout() {
        _settings.value = _settings.value.copy(
            homeCategoryOrder = emptyList(),
            hiddenHomeCategories = emptySet()
        )
        viewModelScope.launch { settingsStore.resetHomeCategoryLayout() }
        showStatus("Categories restored to default")
    }

    fun setPdfThumbnailsEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(pdfThumbnailsEnabled = enabled)
        com.example.core.media.FolderCollageCache.clear()
        viewModelScope.launch { settingsStore.setPdfThumbnailsEnabled(enabled) }
    }

    fun setAutoEnableEmbeddedSubtitles(enabled: Boolean) {
        _settings.value = _settings.value.copy(autoEnableEmbeddedSubtitles = enabled)
        viewModelScope.launch { settingsStore.setAutoEnableEmbeddedSubtitles(enabled) }
    }

    fun setPersistSubtitleState(enabled: Boolean) {
        _settings.value = _settings.value.copy(persistSubtitleState = enabled)
        viewModelScope.launch { settingsStore.setPersistSubtitleState(enabled) }
    }

    fun recordSubtitlePreference(enabled: Boolean, preferredLanguage: String?) {
        if (!_settings.value.persistSubtitleState) return
        val normalizedLang = preferredLanguage?.trim().orEmpty()
        _settings.value = _settings.value.copy(
            lastSubtitleEnabled = enabled,
            preferredSubtitleLanguage = if (normalizedLang.isNotEmpty()) normalizedLang else _settings.value.preferredSubtitleLanguage
        )
        viewModelScope.launch { settingsStore.recordSubtitlePreference(enabled, preferredLanguage) }
    }

    fun setRichVideoCards(enabled: Boolean) {
        _settings.value = _settings.value.copy(richVideoCards = enabled)
        viewModelScope.launch { settingsStore.setRichVideoCards(enabled) }
    }

    fun setAudioResumeEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(audioResumeEnabled = enabled)
        com.example.core.media.AudioResumeStore.resumeEnabled = enabled
        viewModelScope.launch { settingsStore.setAudioResumeEnabled(enabled) }
    }

    private fun resolveSingleDocumentRef(context: Application, uri: Uri): FileReference {
        val doc = androidx.documentfile.provider.DocumentFile.fromSingleUri(context, uri)
        val displayName = doc?.name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Document"
        val mime = doc?.type ?: context.contentResolver.getType(uri)
        val size = doc?.length()?.coerceAtLeast(0L) ?: 0L
        return FileReference(
            providerType = ProviderType.SAF,
            uriOrPath = uri.toString(),
            displayName = displayName,
            parentUriOrPath = null,
            isDirectory = false,
            sizeBytes = size,
            lastModifiedEpochMs = doc?.lastModified() ?: 0L,
            mimeType = mime ?: "application/octet-stream",
            extension = displayName.substringAfterLast('.', "").lowercase()
        )
    }

    fun toggleReadingItem(item: FileReference) {
        if (!isReadingListEligible(item.extension, item.isDirectory)) return
        viewModelScope.launch {
            val existing = dao.getReadingItemByPath(item.uriOrPath)
            if (existing != null) {
                dao.deleteReadingItemByPath(item.uriOrPath)
                showStatus("Removed '${item.displayName}' from Reading List")
            } else {
                val extLower = item.extension.ifBlank { item.displayName.substringAfterLast('.', "") }.lowercase()
                val known = lastKnownReadingProgress[item.uriOrPath]
                val totalPages = known?.second?.coerceAtLeast(0) ?: 0
                val lastPage = if (totalPages > 0) (known?.first ?: 1).coerceIn(1, totalPages) else 0
                val pct = if (totalPages > 0) ((lastPage.toFloat() / totalPages.toFloat()) * 100f).toInt().coerceIn(0, 100) else 0
                val completed = totalPages > 0 && pct >= 100
                dao.insertReadingItem(
                    ReadingItemEntity(
                        title = item.displayName,
                        providerType = item.providerType.name,
                        uriOrPath = item.uriOrPath,
                        extension = extLower,
                        mimeType = item.mimeType,
                        sizeBytes = item.sizeBytes,
                        lastPage = lastPage,
                        totalPages = totalPages,
                        progressPercent = if (completed) 100 else pct,
                        isCompleted = completed
                    )
                )
                showStatus("Added '${item.displayName}' to Reading List")
            }
        }
    }

    fun addReadingItemFromUri(uri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val ref = withContext(Dispatchers.IO) { resolveSingleDocumentRef(context, uri) }
            val extLower = ref.extension.ifBlank { ref.displayName.substringAfterLast('.', "") }.lowercase()
            if (!isReadingListEligible(extLower, ref.isDirectory)) {
                showStatus("Reading List supports PDF, EPUB, and DOCX files only.")
                return@launch
            }
            dao.insertReadingItem(
                ReadingItemEntity(
                    title = ref.displayName,
                    providerType = ref.providerType.name,
                    uriOrPath = ref.uriOrPath,
                    extension = extLower,
                    mimeType = ref.mimeType,
                    sizeBytes = ref.sizeBytes
                )
            )
            showStatus("Added '${ref.displayName}' to Reading List")
        }
    }

    fun openReadingItem(item: ReadingItemEntity) {
        viewModelScope.launch {
            val ref = if (item.providerType == ProviderType.SAF.name || item.uriOrPath.startsWith("content://")) {
                withContext(Dispatchers.IO) {
                    resolveSingleDocumentRef(getApplication(), Uri.parse(item.uriOrPath))
                }
            } else {
                withContext(Dispatchers.IO) {
                    val file = File(item.uriOrPath)
                    if (file.exists()) localProvider.toFileReference(file) else null
                }
            }
            if (ref == null) {
                showStatus("'${item.title}' is unavailable (moved or deleted).")
                return@launch
            }
            dao.updateReadingProgress(
                uriOrPath = item.uriOrPath,
                lastPage = item.lastPage,
                totalPages = item.totalPages,
                progressPercent = item.progressPercent,
                isCompleted = item.isCompleted,
                lastOpenedAt = System.currentTimeMillis()
            )
            onFileItemClicked(ref)
        }
    }

    fun updateReadingProgress(uriOrPath: String, currentPage: Int, totalPages: Int) {
        if (totalPages <= 0) return
        val clampedPage = currentPage.coerceIn(1, totalPages)
        lastKnownReadingProgress[uriOrPath] = clampedPage to totalPages
        viewModelScope.launch(Dispatchers.IO) {
            val existing = dao.getReadingItemByPath(uriOrPath) ?: return@launch
            val pct = ((clampedPage.toFloat() / totalPages.toFloat()) * 100f).toInt().coerceIn(0, 100)
            val completed = existing.isCompleted || pct >= 100
            dao.updateReadingProgress(
                uriOrPath = uriOrPath,
                lastPage = clampedPage,
                totalPages = totalPages,
                progressPercent = if (completed) 100 else pct,
                isCompleted = completed,
                lastOpenedAt = System.currentTimeMillis()
            )
        }
    }

    fun toggleReadingCompleted(item: ReadingItemEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val nowCompleted = !item.isCompleted
            val pct = if (nowCompleted) 100 else {
                if (item.totalPages > 0) ((item.lastPage.coerceIn(0, item.totalPages).toFloat() / item.totalPages) * 100f).toInt().coerceIn(0, 99)
                else 0
            }
            dao.setReadingCompleted(item.uriOrPath, nowCompleted, pct)
        }
    }

    fun removeReadingItem(item: ReadingItemEntity) {
        viewModelScope.launch {
            dao.deleteReadingItemById(item.id)
            showStatus("Removed '${item.title}' from Reading List")
        }
    }

    fun setGesturesEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(gesturesEnabled = enabled)
        viewModelScope.launch { settingsStore.setGesturesEnabled(enabled) }
    }

    fun setPullToRefreshEnabled(enabled: Boolean) {
        _settings.value = _settings.value.copy(pullToRefreshEnabled = enabled)
        viewModelScope.launch { settingsStore.setPullToRefreshEnabled(enabled) }
    }

    fun setImageSwipeDownAction(action: com.example.core.datastore.ImageSwipeDownAction) {
        _settings.value = _settings.value.copy(imageSwipeDownAction = action)
        viewModelScope.launch { settingsStore.setImageSwipeDownAction(action) }
    }

    fun setImageBarSwipeUpAction(action: com.example.core.datastore.ImageBarSwipeUpAction) {
        _settings.value = _settings.value.copy(imageBarSwipeUpAction = action)
        viewModelScope.launch { settingsStore.setImageBarSwipeUpAction(action) }
    }

    fun setSelectionBarSwipeUpAction(action: com.example.core.datastore.SelectionBarSwipeUpAction) {
        _settings.value = _settings.value.copy(selectionBarSwipeUpAction = action)
        viewModelScope.launch { settingsStore.setSelectionBarSwipeUpAction(action) }
    }

    fun setLastAudioExportDir(path: String) {
        _settings.value = _settings.value.copy(lastAudioExportDir = path.trim())
        viewModelScope.launch { settingsStore.setLastAudioExportDir(path) }
    }

    fun setLastApkBackupDir(path: String) {
        _settings.value = _settings.value.copy(lastApkBackupDir = path.trim())
        viewModelScope.launch { settingsStore.setLastApkBackupDir(path) }
    }

    private val _folderToCustomize = MutableStateFlow<FileReference?>(null)
    val folderToCustomize: StateFlow<FileReference?> = _folderToCustomize.asStateFlow()

    fun openCustomizeFolderSheet(folder: FileReference) {
        if (!folder.isDirectory) return
        _folderToCustomize.value = folder
    }

    fun dismissCustomizeFolderSheet() {
        _folderToCustomize.value = null
    }

    fun setFolderCollagePreviews(enabled: Boolean) {
        _settings.value = _settings.value.copy(folderCollagePreviews = enabled)
        viewModelScope.launch { settingsStore.setFolderCollagePreviews(enabled) }
    }

    fun setFolderCollageStyle(style: FolderCollageStyle) {
        _settings.value = _settings.value.copy(folderCollageStyle = style)
        viewModelScope.launch { settingsStore.setFolderCollageStyle(style) }
    }

    fun saveFolderCustomization(folderPath: String, customization: FolderCustomization?) {
        val key = FolderCustomizationCodec.normalizeKey(folderPath)
        val updated = _settings.value.folderCustomizations.toMutableMap()
        if (customization == null || !customization.isCustomized) {
            updated.remove(key)
        } else {
            updated[key] = customization.copy(
                customPhotoPaths = customization.customPhotoPaths.distinct().take(4)
            )
        }
        _settings.value = _settings.value.copy(folderCustomizations = updated)
        FolderCollageCache.invalidate(folderPath)
        viewModelScope.launch {
            settingsStore.setFolderCustomization(folderPath, customization)
        }
    }

    fun setAnimatedVideoThumbnails(enabled: Boolean) {
        _settings.value = _settings.value.copy(animatedVideoThumbnails = enabled)
        viewModelScope.launch { settingsStore.setAnimatedVideoThumbnails(enabled) }
    }

    fun setTranslucentQueueSheets(enabled: Boolean) {
        _settings.value = _settings.value.copy(translucentQueueSheets = enabled)
        viewModelScope.launch { settingsStore.setTranslucentQueueSheets(enabled) }
    }

    fun setFollowGlobalThemeInPlayers(enabled: Boolean) {
        _settings.value = _settings.value.copy(followGlobalThemeInPlayers = enabled)
        viewModelScope.launch { settingsStore.setFollowGlobalThemeInPlayers(enabled) }
    }

    fun setPlayerSheetTransparency(transparency: Float) {
        val clamped = com.example.core.datastore.PlayerUiTuning.clampTransparency(transparency)
        _settings.value = _settings.value.copy(
            playerSheetTransparency = clamped,
            translucentQueueSheets = clamped > 0.01f
        )
        viewModelScope.launch { settingsStore.setPlayerSheetTransparency(clamped) }
    }

    fun setAnimationSpeed(speed: Float) {
        val clamped = com.example.core.datastore.PlayerUiTuning.clampAnimationSpeed(speed)
        _settings.value = _settings.value.copy(animationSpeed = clamped)
        viewModelScope.launch { settingsStore.setAnimationSpeed(clamped) }
    }

    fun setKeepSystemStatusBarUntouched(enabled: Boolean) {
        _settings.value = _settings.value.copy(keepSystemStatusBarUntouched = enabled)
        viewModelScope.launch { settingsStore.setKeepSystemStatusBarUntouched(enabled) }
    }

    fun setConfirmBeforeDelete(enabled: Boolean) {
        _settings.value = _settings.value.copy(confirmBeforeDelete = enabled)
        viewModelScope.launch { settingsStore.setConfirmBeforeDelete(enabled) }
    }

    fun setMoveToTrashByDefault(enabled: Boolean) {
        _settings.value = _settings.value.copy(moveToTrashByDefault = enabled)
        viewModelScope.launch { settingsStore.setMoveToTrashByDefault(enabled) }
    }

    fun setVerifyChecksumAfterTransfer(enabled: Boolean) {
        _settings.value = _settings.value.copy(verifyChecksumAfterTransfer = enabled)
        viewModelScope.launch { settingsStore.setVerifyChecksumAfterTransfer(enabled) }
    }

    fun setSorting(field: SortField, order: SortOrder) {
        val isCategory = _browserState.value.activeCategoryFilter != null
        if (!isCategory) {
            _settings.value = _settings.value.copy(defaultSortField = field, defaultSortOrder = order)
            viewModelScope.launch {
                runCatching { settingsStore.setSorting(field, order) }
            }
        }
        viewModelScope.launch {
            val currentItems = _browserState.value.items
            if (currentItems.isNotEmpty()) {
                val resorted = withContext(Dispatchers.Default) {
                    runCatching {
                        FileSortAndFilterEngine.sortFiles(currentItems, field, order)
                    }.getOrDefault(currentItems)
                }
                _browserState.value = _browserState.value.copy(
                    items = resorted,
                    currentSortField = field,
                    currentSortOrder = order
                )
            } else {
                _browserState.value = _browserState.value.copy(
                    currentSortField = field,
                    currentSortOrder = order
                )
            }
        }
    }

    fun clearAllPrivacyHistoryAndCredentials(clearVault: Boolean) {
        viewModelScope.launch {
            dao.clearSearchHistory()
            dao.clearRecentFiles()
            dao.clearFinishedTransferJobs()
            if (clearVault) {
                credentialVault.clearAllSecrets()
            }
            showStatus(if (clearVault) "Cleared history and purged Keystore vault" else "Cleared search & recent history")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // GitHub Releases Auto-Update Actions (https://github.com/sumon317/OpenFile/releases)
    // ---------------------------------------------------------------------------------------------

    fun setAutoCheckUpdates(enabled: Boolean) {
        _settings.value = _settings.value.copy(autoCheckUpdates = enabled)
        viewModelScope.launch { settingsStore.setAutoCheckUpdates(enabled) }
    }

    fun updateMusicPlayerSettings(transform: (MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) {
        val current = _settings.value.musicPlayerSettings
        val updated = transform(current)
        _settings.value = _settings.value.copy(musicPlayerSettings = updated)
        viewModelScope.launch { settingsStore.updateMusicPlayerSettings(transform) }
    }

    fun openAppUpdateDialog() {
        _showAppUpdateDialog.value = true
    }

    fun dismissAppUpdateDialog() {
        _showAppUpdateDialog.value = false
    }

    fun checkForAppUpdates(manualUserTrigger: Boolean = true) {
        if (_appUpdateState.value.isChecking) return
        val (currentVersion, currentCode) = appUpdateEngine.getCurrentVersionInfo()
        _appUpdateState.value = _appUpdateState.value.copy(
            currentVersionName = currentVersion,
            currentVersionCode = currentCode,
            isChecking = true,
            errorMessage = null,
            statusMessage = "Checking GitHub Releases..."
        )
        viewModelScope.launch {
            appUpdateEngine.fetchLatestRelease().fold(
                onSuccess = { release ->
                    val isNewer = AppUpdateEngine.isNewerVersion(release.tagName, currentVersion)
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isChecking = false,
                        updateAvailable = isNewer,
                        latestRelease = release,
                        lastCheckedEpochMs = System.currentTimeMillis(),
                        errorMessage = null,
                        statusMessage = if (isNewer) {
                            "Update available: ${release.tagName} (${release.apkAssetName})"
                        } else {
                            "You are on the latest version (v$currentVersion)"
                        }
                    )
                    if (isNewer) {
                        if (manualUserTrigger) {
                            _showAppUpdateDialog.value = true
                        }
                        showStatus("New update available: ${release.tagName}")
                    } else if (manualUserTrigger) {
                        showStatus("OpenFile v$currentVersion is up to date!")
                    }
                },
                onFailure = { err ->
                    val msg = err.message ?: "Unable to check GitHub Releases"
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isChecking = false,
                        lastCheckedEpochMs = System.currentTimeMillis(),
                        errorMessage = msg,
                        statusMessage = msg
                    )
                    if (manualUserTrigger) {
                        showStatus("Update check: $msg")
                    }
                }
            )
        }
    }

    fun downloadAndInstallAppUpdate() {
        val release = _appUpdateState.value.latestRelease ?: return
        if (_appUpdateState.value.isDownloading) return

        val existingFile = _appUpdateState.value.downloadedApkFile
        if (existingFile != null && existingFile.exists() && existingFile.length() > 0L) {
            triggerApkInstallation(existingFile)
            return
        }

        updateDownloadJob?.cancel()
        _appUpdateState.value = _appUpdateState.value.copy(
            isDownloading = true,
            downloadProgressFraction = 0f,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes,
            errorMessage = null,
            statusMessage = "Downloading ${release.apkAssetName}..."
        )
        updateDownloadJob = viewModelScope.launch {
            appUpdateEngine.downloadReleaseApk(
                release = release,
                onProgress = { downloaded, total ->
                    val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isDownloading = true,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        downloadProgressFraction = frac
                    )
                }
            ).fold(
                onSuccess = { apkFile ->
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isDownloading = false,
                        downloadProgressFraction = 1f,
                        downloadedBytes = apkFile.length(),
                        totalBytes = apkFile.length(),
                        downloadedApkFile = apkFile,
                        statusMessage = "Downloaded ${release.apkAssetName}. Launching installer..."
                    )
                    triggerApkInstallation(apkFile)
                },
                onFailure = { err ->
                    val msg = err.message ?: "Download failed"
                    _appUpdateState.value = _appUpdateState.value.copy(
                        isDownloading = false,
                        errorMessage = msg,
                        statusMessage = "Download failed: $msg"
                    )
                    showStatus("Update download failed: $msg")
                }
            )
        }
    }

    fun triggerApkInstallation(apkFile: File? = _appUpdateState.value.downloadedApkFile) {
        val target = apkFile ?: return
        if (!target.exists()) {
            showStatus("Downloaded APK file not found; please download again.")
            _appUpdateState.value = _appUpdateState.value.copy(downloadedApkFile = null)
            return
        }
        if (!appUpdateEngine.canRequestPackageInstalls()) {
            _appUpdateState.value = _appUpdateState.value.copy(
                waitingForInstallPermission = true,
                statusMessage = "Grant 'Install unknown apps' permission to complete update."
            )
            showStatus("Allow 'Install unknown apps' for OpenFile to install the update")
            appUpdateEngine.openInstallUnknownAppsSettings()
            return
        }
        _appUpdateState.value = _appUpdateState.value.copy(waitingForInstallPermission = false)
        appUpdateEngine.launchPackageInstaller(target).onFailure { err ->
            showStatus("Failed to launch installer: ${err.message}")
        }
    }

    fun onResumeCheckPendingUpdateInstall() {
        val pendingApk = pendingBrowserApkInstall
        if (pendingApk != null && AppManagerEngine.canRequestPackageInstalls(context)) {
            pendingBrowserApkInstall = null
            showStatus("Permission granted! Launching package installer...")
            installApkItem(pendingApk, openPropertiesOnFailure = false)
        }

        val state = _appUpdateState.value
        val apkFile = state.downloadedApkFile
        if (state.waitingForInstallPermission && apkFile != null && apkFile.exists() && appUpdateEngine.canRequestPackageInstalls()) {
            _appUpdateState.value = state.copy(
                waitingForInstallPermission = false,
                statusMessage = "Permission granted! Launching package installer..."
            )
            appUpdateEngine.launchPackageInstaller(apkFile).onFailure { err ->
                showStatus("Failed to launch installer: ${err.message}")
            }
            return
        }

        // If the user returned to the app and the current installed version is now >= the version in the downloaded APK,
        // the installation succeeded -> delete the cached APK to keep app storage minimal.
        if (apkFile != null) {
            val (currentVName, _) = appUpdateEngine.getCurrentVersionInfo()
            val latestRel = state.latestRelease
            if (latestRel != null && !AppUpdateEngine.isNewerVersion(latestRel.tagName, currentVName)) {
                viewModelScope.launch(Dispatchers.IO) {
                    appUpdateEngine.cleanDownloadedUpdateApks()
                }
                _appUpdateState.value = state.copy(
                    downloadedApkFile = null,
                    updateAvailable = false,
                    statusMessage = "OpenFile is up to date (v$currentVName)."
                )
            }
        }
    }

    fun startBatchSingleOflockContainer(
        password: String,
        containerBaseName: String,
        deleteSourceAfterSuccess: Boolean
    ) {
        val state = _batchPasswordDialogState.value ?: return
        val sources = state.localFiles.filter { it.exists() }
        if (sources.isEmpty()) {
            _batchPasswordDialogState.value = null
            showStatus("No local files available to pack")
            return
        }
        val parentDir = sources.first().parentFile ?: return
        val safeBase = containerBaseName
            .removeSuffix(".${FilePasswordEngine.LOCKED_EXTENSION}")
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .trim()
            .ifBlank { "Protected_Files" }
        val outputFile = FilePasswordEngine.resolveNonCollidingFile(
            parentDir,
            "$safeBase.${FilePasswordEngine.LOCKED_EXTENSION}"
        )
        _batchPasswordDialogState.value = null
        activeBatchPasswordJob?.cancel()
        activeBatchPasswordJob = viewModelScope.launch(Dispatchers.IO) {
            val totalBytes = sources.sumOf { FilePasswordEngine.computeRecursiveByteSize(it) }.coerceAtLeast(1L)
            _batchPasswordProgressState.value = BatchCryptoProgressSnapshot(
                mode = BatchCryptoMode.LOCK,
                currentFileName = outputFile.name,
                currentIndex = 1,
                totalItems = 1,
                completedItems = 0,
                succeededItems = 0,
                failedItems = 0,
                skippedItems = 0,
                processedBytes = 0L,
                totalBytes = totalBytes,
                isRunning = true
            )
            val result = FilePasswordEngine.createMultiEntryContainer(
                sources = sources,
                outputFile = outputFile,
                password = password,
                onBytesProcessed = { done, total ->
                    _batchPasswordProgressState.value = _batchPasswordProgressState.value?.copy(
                        processedBytes = done,
                        totalBytes = total.coerceAtLeast(1L)
                    )
                }
            )
            result.fold(
                onSuccess = { created ->
                    if (deleteSourceAfterSuccess) {
                        sources.forEach { src ->
                            runCatching {
                                if (src.isDirectory) src.deleteRecursively() else src.delete()
                            }
                        }
                    }
                    _batchPasswordProgressState.value = BatchCryptoProgressSnapshot(
                        mode = BatchCryptoMode.LOCK,
                        currentFileName = created.name,
                        currentIndex = 1,
                        totalItems = 1,
                        completedItems = 1,
                        succeededItems = 1,
                        failedItems = 0,
                        skippedItems = 0,
                        processedBytes = totalBytes,
                        totalBytes = totalBytes,
                        isRunning = false
                    )
                    withContext(Dispatchers.Main) {
                        clearSelection()
                        refreshCurrentDirectory()
                        showStatus("Created ${created.name} (${formatPlural(sources.size, "source item")})")
                    }
                },
                onFailure = { err ->
                    _batchPasswordProgressState.value = BatchCryptoProgressSnapshot(
                        mode = BatchCryptoMode.LOCK,
                        currentFileName = outputFile.name,
                        currentIndex = 1,
                        totalItems = 1,
                        completedItems = 1,
                        succeededItems = 0,
                        failedItems = 1,
                        skippedItems = 0,
                        processedBytes = 0L,
                        totalBytes = totalBytes,
                        issues = listOf(BatchCryptoItemIssue(outputFile.name, err.message ?: "Encryption failed", isSkipped = false)),
                        isRunning = false
                    )
                }
            )
        }
    }

    fun openManifestEntry(entry: com.example.core.security.LockedContainerEntry) {
        val session = _activeLockedManifestSession.value ?: return
        if (entry.isDirectory) return
        val ext = entry.displayName.substringAfterLast('.', "").lowercase()
        val isStreamableMedia = ext in FileCategory.VIDEOS.extensions || ext in FileCategory.AUDIO.extensions
        if (isStreamableMedia) {
            val streamSession = FilePasswordEngine.openEntryStreamingSession(session, entry)
            LockedStreamSessionRegistry.register(streamSession)
            val streamUri = LockedContainerDataSource.buildUri(streamSession).toString()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: if (ext in FileCategory.VIDEOS.extensions) "video/*" else "audio/*"
            val streamRef = FileReference(
                uriOrPath = streamUri,
                displayName = streamSession.originalName,
                parentUriOrPath = session.lockedFile.parent,
                sizeBytes = streamSession.plaintextSize,
                mimeType = mime,
                isDirectory = false,
                lastModifiedEpochMs = entry.lastModifiedMs,
                providerType = ProviderType.LOCAL,
                metadata = mapOf(
                    "oflockStreamSessionId" to streamSession.sessionId,
                    "oflockSourcePath" to session.lockedFile.absolutePath
                )
            )
            openMediaPreview(streamRef)
            showStatus("Streaming '${entry.displayName}' from container")
            return
        }
        // Single-entry temp preview only for non-streamable formats (never extracts the whole container).
        viewModelScope.launch {
            _manifestExtractionBusy.value = true
            _manifestExtractionProgressText.value = "Opening ${entry.displayName}…"
            val previewDir = File(context.cacheDir, "oflock_unlocked/entry_${java.util.UUID.randomUUID().toString().take(8)}").apply {
                mkdirs()
            }
            val extracted = FilePasswordEngine.extractManifestEntries(
                manifestSession = session,
                entries = listOf(entry),
                destDir = previewDir,
                conflictResolution = ConflictResolution.OVERWRITE
            )
            _manifestExtractionBusy.value = false
            _manifestExtractionProgressText.value = null
            extracted.onSuccess { files ->
                val f = files.firstOrNull { it.isFile }
                if (f == null) {
                    runCatching { previewDir.deleteRecursively() }
                    showStatus("Unable to preview ${entry.displayName}: file missing")
                    return@onSuccess
                }
                com.example.core.storage.AppCacheManager.registerActiveDir(previewDir)
                activeManifestTempDirs.getOrPut(session.sessionId) {
                    java.util.concurrent.ConcurrentHashMap.newKeySet()
                }.add(previewDir)
                val ref = localProvider.toFileReference(f).let {
                    it.copy(metadata = it.metadata + ("tempUnlockDir" to previewDir.absolutePath))
                }
                previewTempUnlockDirByUri[ref.uriOrPath] = previewDir
                openBuiltInPreview(ref)
            }.onFailure { err ->
                runCatching { previewDir.deleteRecursively() }
                showStatus("Unable to preview ${entry.displayName}: ${err.message}")
            }
        }
    }

    fun extractManifestEntriesToContainerFolder(
        entries: List<com.example.core.security.LockedContainerEntry>,
        conflictResolution: ConflictResolution = ConflictResolution.KEEP_BOTH,
        customDestinationDir: File? = null
    ) {
        val session = _activeLockedManifestSession.value ?: return
        if (entries.isEmpty()) return
        val parentDir = session.lockedFile.parentFile ?: return
        val destDir = customDestinationDir ?: File(
            parentDir,
            session.containerName.removeSuffix(".${FilePasswordEngine.LOCKED_EXTENSION}").ifBlank { "Decrypted" }
        )
        viewModelScope.launch {
            _manifestExtractionBusy.value = true
            _manifestExtractionProgressText.value = "Decrypting ${entries.size} ${if (entries.size == 1) "item" else "items"}…"
            val res = FilePasswordEngine.extractManifestEntriesDetailed(
                manifestSession = session,
                entries = entries,
                destDir = destDir,
                conflictResolution = conflictResolution,
                onProgress = { idx, total, name ->
                    _manifestExtractionProgressText.value = "Decrypting $idx/$total: $name"
                }
            )
            _manifestExtractionBusy.value = false
            _manifestExtractionProgressText.value = null
            res.onSuccess { summary ->
                refreshCurrentDirectory()
                val msg = when {
                    summary.createdCount == 0 && summary.skippedCount > 0 ->
                        "Skipped ${summary.skippedCount} existing ${if (summary.skippedCount == 1) "item" else "items"} in ${destDir.name}"
                    summary.skippedCount > 0 ->
                        "Decrypted ${summary.createdCount} ${if (summary.createdCount == 1) "item" else "items"} (${summary.skippedCount} skipped) to ${destDir.name}"
                    else ->
                        "Decrypted ${summary.createdCount} ${if (summary.createdCount == 1) "item" else "items"} to ${destDir.name}"
                }
                showStatus(msg)
            }.onFailure { err ->
                showStatus("Decryption failed: ${err.message}")
            }
        }
    }

    fun openPasswordDialogForActiveManifest() {
        val session = _activeLockedManifestSession.value ?: return
        val lockedRef = localProvider.toFileReference(session.lockedFile)
        closeLockedManifestSession()
        openPasswordManagementDialog(lockedRef)
    }

    fun closeLockedManifestSession() {
        val session = _activeLockedManifestSession.value
        _activeLockedManifestSession.value = null
        val sid = session?.sessionId
        com.example.core.security.LockedManifestSessionRegistry.revoke(sid)
        if (!sid.isNullOrBlank()) {
            activeManifestTempDirs.remove(sid)?.forEach { dir ->
                deleteTempUnlockDirIfUnused(dir)
            }
        }
    }

    fun startBatchAudioExtraction(
        videos: List<FileReference>,
        outputDir: File?,
        conflictResolution: ConflictResolution
    ) {
        if (videos.isEmpty()) return
        activeAudioExtractionJob?.cancel()
        _audioExtractionProgressState.value = com.example.core.media.AudioExtractionProgressSnapshot(
            currentIndex = 1,
            totalCount = videos.size,
            activeFileName = videos.first().displayName,
            isRunning = true,
            outputDirLabel = outputDir?.absolutePath ?: "Same folder as video"
        )
        clearSelection()
        activeAudioExtractionJob = viewModelScope.launch {
            try {
                if (outputDir != null) {
                    val ready = withContext(Dispatchers.IO) {
                        (outputDir.exists() || outputDir.mkdirs()) && outputDir.isDirectory && outputDir.canWrite()
                    }
                    if (ready) {
                        setLastAudioExportDir(outputDir.absolutePath)
                    }
                }
                val res = com.example.core.media.VideoAudioExtractor.extractBatchWithProgress(
                    context = context,
                    videos = videos,
                    outputDirectory = outputDir,
                    conflictResolution = conflictResolution,
                    onProgress = { snap ->
                        val curMin = _audioExtractionProgressState.value?.isMinimized ?: false
                        _audioExtractionProgressState.value = snap.copy(isMinimized = curMin)
                    }
                )
                refreshCurrentDirectory()
                val summary = buildList {
                    if (res.createdFiles.isNotEmpty()) add("Extracted ${res.createdFiles.size}")
                    if (res.skippedNames.isNotEmpty()) add("skipped ${res.skippedNames.size}")
                    if (res.errors.isNotEmpty()) add("failed ${res.errors.size}: ${res.errors.first().take(80)}")
                }.joinToString(", ").ifBlank { "No audio extracted" }
                showStatus(summary)
            } catch (_: kotlinx.coroutines.CancellationException) {
                refreshCurrentDirectory()
                showStatus("Audio extraction cancelled")
            }
        }
    }

    fun cancelAudioExtraction() {
        activeAudioExtractionJob?.cancel()
    }

    fun minimizeAudioExtractionProgress() {
        _audioExtractionProgressState.value = _audioExtractionProgressState.value?.copy(isMinimized = true)
    }

    fun expandAudioExtractionProgress() {
        _audioExtractionProgressState.value = _audioExtractionProgressState.value?.copy(isMinimized = false)
    }

    fun dismissAudioExtractionProgress() {
        if (_audioExtractionProgressState.value?.isRunning != true) {
            _audioExtractionProgressState.value = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { browseDirectoryJob?.cancel() }
        runCatching { propertiesJob?.cancel() }
        runCatching { searchDebounceJob?.cancel() }
        runCatching { recursiveSearchJob?.cancel() }
        runCatching { analysisJob?.cancel() }
        runCatching { updateDownloadJob?.cancel() }
        runCatching { activeAudioExtractionJob?.cancel() }
        runCatching { mediaPlaybackController.release() }
        runCatching { LockedStreamSessionRegistry.clearAll() }
        runCatching { com.example.core.security.LockedManifestSessionRegistry.clearAll() }
        runCatching { shizukuManager.dispose() }
        categoryCache.clear()
        categoryCacheAt.clear()
        archivePasswords.clear()
        _extractedArchiveImageCache.clear()
        scrollPositions.clear()
        runCatching { File(context.cacheDir, "oflock_unlocked").deleteRecursively() }
        runCatching { File(context.cacheDir, "zip_entry_preview").deleteRecursively() }
    }

    companion object {
        fun groupCategoryItemsByFolder(
            items: List<FileReference>,
            category: FileCategory,
            sortField: SortField = SortField.NAME,
            sortOrder: SortOrder = SortOrder.ASCENDING
        ): List<FileReference> {
            if (items.isEmpty()) return emptyList()

            val primaryRoot = "/storage/emulated/0"
            val groups = LinkedHashMap<String, MutableList<FileReference>>()
            for (item in items) {
                val folderKey = item.parentUriOrPath?.trimEnd('/')?.ifEmpty { null }
                    ?: item.metadata["bucketName"]
                    ?: runCatching { File(item.uriOrPath).parent?.trimEnd('/') }.getOrNull()
                    ?: primaryRoot
                groups.getOrPut(folderKey) { mutableListOf() }.add(item)
            }

            val folderList = groups.map { (folderPath, filesInFolder) ->
                val folderFile = File(folderPath)
                val folderName = when {
                    folderPath == primaryRoot || folderPath == "/sdcard" -> "Internal Storage"
                    folderPath.startsWith("/") && folderFile.name.isNotBlank() -> folderFile.name
                    !folderPath.startsWith("/") -> folderPath
                    else -> folderPath
                }

                val relativePath = if (folderPath.startsWith(primaryRoot)) {
                    folderPath.removePrefix(primaryRoot).trimStart('/')
                } else if (folderPath.startsWith("/")) {
                    folderPath.trimStart('/')
                } else {
                    folderPath
                }

                val totalSize = filesInFolder.sumOf { it.sizeBytes }
                val latestModified = filesInFolder.maxOfOrNull { it.lastModifiedEpochMs } ?: 0L
                val coverItem = filesInFolder.maxByOrNull { it.lastModifiedEpochMs } ?: filesInFolder.firstOrNull()

                val unit = when (category) {
                    FileCategory.IMAGES -> if (filesInFolder.size == 1) "photo" else "photos"
                    FileCategory.AUDIO -> if (filesInFolder.size == 1) "song" else "songs"
                    FileCategory.VIDEOS -> if (filesInFolder.size == 1) "video" else "videos"
                    FileCategory.DOCUMENTS -> if (filesInFolder.size == 1) "doc" else "docs"
                    else -> if (filesInFolder.size == 1) "item" else "items"
                }

                FileReference(
                    providerType = ProviderType.LOCAL,
                    uriOrPath = folderPath,
                    displayName = folderName,
                    parentUriOrPath = if (folderPath.startsWith("/")) folderFile.parent else null,
                    isDirectory = true,
                    sizeBytes = totalSize,
                    lastModifiedEpochMs = latestModified,
                    metadata = mapOf(
                        "childCount" to "${filesInFolder.size} $unit",
                        "folderItemCount" to "${filesInFolder.size}",
                        "categoryFolder" to "true",
                        "relativeDisplayPath" to relativePath,
                        "coverUri" to (coverItem?.uriOrPath ?: "")
                    )
                )
            }

            return runCatching {
                FileSortAndFilterEngine.sortFiles(folderList, sortField, sortOrder)
            }.getOrDefault(folderList)
        }

        fun itemBelongsToFolder(item: FileReference, folder: FileReference): Boolean {
            val folderPath = folder.uriOrPath.trimEnd('/')
            val itemParent = item.parentUriOrPath?.trimEnd('/')
                ?: item.metadata["bucketName"]
                ?: runCatching { File(item.uriOrPath).parent?.trimEnd('/') }.getOrNull()
            if (itemParent != null && itemParent == folderPath) return true
            if (folder.metadata["categoryFolder"] == "true") {
                if (item.metadata["bucketName"] != null && item.metadata["bucketName"].equals(folder.displayName, ignoreCase = true)) return true
                if (item.uriOrPath.startsWith("$folderPath/") && !item.uriOrPath.removePrefix("$folderPath/").contains('/')) return true
            }
            return false
        }
    }
}
