package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.example.core.model.ConflictResolution
import com.example.core.model.formatPlural
import com.example.ui.components.barSwipeUpGesture
import java.io.File
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.archive.ArchiveCreationFormat
import com.example.core.archive.ArchiveEngine
import com.example.core.archive.ArchiveEntryItem
import com.example.core.database.BookmarkEntity
import com.example.core.database.NetworkProfileEntity
import com.example.core.database.RecentFileEntity
import com.example.core.database.SearchHistoryHelper
import com.example.core.database.SearchQueryEntity
import com.example.core.datastore.AppSettingsState
import com.example.core.datastore.FolderCustomizationCodec
import com.example.core.datastore.CategoryFolderViewMode
import com.example.core.filesystem.ClipboardMode
import com.example.core.filesystem.ClipboardState
import com.example.core.filesystem.FileSortAndFilterEngine
import com.example.core.filesystem.NaturalOrderComparator
import com.example.core.filesystem.RecentFilesEngine
import com.example.core.filesystem.RecentFilesFilter
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.SortField
import com.example.core.model.SortOrder
import com.example.core.model.StorageVolumeInfo
import com.example.core.model.ViewMode
import com.example.core.model.formatByteSize
import com.example.core.model.isPathInsideHiddenDirectory
import com.example.core.network.FtpServerRuntimeState
import com.example.core.update.AppUpdateUiState
import com.example.ui.BrowserUiState
import com.example.ui.OpenFileDestination
import com.example.ui.components.BreadcrumbBar
import com.example.ui.components.FileItemGridCard
import com.example.ui.components.FileItemRow
import com.example.ui.theme.ApkGreen
import com.example.ui.theme.FolderAmber
import com.example.ui.theme.StorageDangerCrimson
import com.example.ui.theme.StorageWarningOrange

import androidx.compose.runtime.Immutable

private val VolumeCardShape = RoundedCornerShape(18.dp)
private val VolumeIconShape = RoundedCornerShape(14.dp)
private val VolumeBadgeShape = RoundedCornerShape(8.dp)
private val VolumeBarShape = RoundedCornerShape(4.dp)
private val CategoryCardShape = RoundedCornerShape(16.dp)
private val CategoryIconBadgeShape = RoundedCornerShape(14.dp)
private val RecentFileCardShape = RoundedCornerShape(10.dp)

@Immutable
private data class HomeTileSpec(
    val key: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val badgeColor: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    volumes: List<StorageVolumeInfo>,
    bookmarks: List<BookmarkEntity>,
    recentFiles: List<RecentFileEntity>,
    ftpState: FtpServerRuntimeState,
    onVolumeClick: (StorageVolumeInfo) -> Unit,
    onRequestSafAccess: () -> Unit,
    onNavigateDestination: (OpenFileDestination) -> Unit,
    onBookmarkClick: (BookmarkEntity) -> Unit,
    onRecentFileClick: (RecentFileEntity) -> Unit,
    categoryCounts: Map<FileCategory, Int> = emptyMap(),
    remoteProfilesCount: Int = 0,
    remoteProfiles: List<NetworkProfileEntity> = emptyList(),
    activeRemoteProfileId: Long? = null,
    onRemoteProfileClick: (NetworkProfileEntity) -> Unit = {},
    hasAllFilesAccess: Boolean = true,
    onRequestAllFilesAccess: () -> Unit = {},
    onOpenAccessFromPc: () -> Unit = { onNavigateDestination(OpenFileDestination.NETWORK) },
    onOpenRemoteConnections: () -> Unit = { onNavigateDestination(OpenFileDestination.NETWORK) },
    appUpdateState: AppUpdateUiState? = null,
    onOpenUpdateDialog: () -> Unit = {},
    showHiddenFiles: Boolean = false,
    homeCategoryOrder: List<String> = emptyList(),
    hiddenHomeCategories: Set<String> = emptySet(),
    onSaveHomeCategoryLayout: (List<String>, Set<String>) -> Unit = { _, _ -> },
    onResetHomeCategoryLayout: () -> Unit = {},
    onClearRecentFiles: () -> Unit = {},
    onSaveScrollPosition: ((key: String, index: Int, offset: Int) -> Unit)? = null,
    onGetScrollPosition: ((key: String) -> Pair<Int, Int>)? = null,
    readingCount: Int = 0
) {
    val initialHomePos = remember {
        onGetScrollPosition?.invoke("HOME") ?: (0 to 0)
    }
    val homeListState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState(initialHomePos.first, initialHomePos.second)
    }
    LaunchedEffect(homeListState) {
        snapshotFlow { homeListState.firstVisibleItemIndex to homeListState.firstVisibleItemScrollOffset }
            .collect { (idx, offset) ->
                if (idx >= 0) {
                    onSaveScrollPosition?.invoke("HOME", idx, offset)
                }
            }
    }
    val displayRecentFiles = remember(recentFiles, showHiddenFiles) {
        if (showHiddenFiles) recentFiles else recentFiles.filter { !it.displayName.startsWith(".") && !isPathInsideHiddenDirectory(it.uriOrPath) }
    }
    val screenConfig = LocalConfiguration.current
    val homeScreenWidthDp = screenConfig.screenWidthDp
    val adaptiveShortcutColumns = remember(homeScreenWidthDp) {
        when {
            homeScreenWidthDp < 360 -> 2
            homeScreenWidthDp >= 840 -> 6
            homeScreenWidthDp >= 600 -> 4
            else -> 3
        }
    }
    var showReorderCategoriesDialog by remember { mutableStateOf(false) }
    val allHomeTiles = remember(categoryCounts, bookmarks, readingCount, remoteProfilesCount, ftpState.isRunning) {
        fun countLabel(cat: FileCategory, fallback: String): String {
            val c = categoryCounts[cat]
            return if (c != null) "$c ${if (c == 1) "item" else "items"}" else fallback
        }
        listOf(
            HomeTileSpec(
                key = "recent",
                label = "New Files",
                subtitle = countLabel(FileCategory.RECENT_FILES, "Recent"),
                icon = Icons.Filled.History,
                badgeColor = Color(0xFF29B6F6),
                testTag = "shortcut_${OpenFileDestination.RECENT_FILES.route}",
                onClick = { onNavigateDestination(OpenFileDestination.RECENT_FILES) }
            ),
            HomeTileSpec(
                key = "favorites",
                label = "Favorites",
                subtitle = if (bookmarks.isNotEmpty()) "${bookmarks.size} saved" else "Liked Folders",
                icon = Icons.Filled.Favorite,
                badgeColor = Color(0xFFE91E63),
                testTag = "shortcut_favorites",
                onClick = { onNavigateDestination(OpenFileDestination.BOOKMARKS) }
            ),
            HomeTileSpec(
                key = "reading",
                label = "Reading",
                subtitle = if (readingCount > 0) "$readingCount ${if (readingCount == 1) "book" else "books"}" else "Books & PDF",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                badgeColor = Color(0xFF00897B),
                testTag = "shortcut_reading",
                onClick = { onNavigateDestination(OpenFileDestination.READING) }
            ),
            HomeTileSpec(
                key = "documents",
                label = "Documents",
                subtitle = countLabel(FileCategory.DOCUMENTS, "PDF & Office"),
                icon = Icons.Filled.Description,
                badgeColor = Color(0xFF42A5F5),
                testTag = "shortcut_${OpenFileDestination.DOCUMENTS.route}",
                onClick = { onNavigateDestination(OpenFileDestination.DOCUMENTS) }
            ),
            HomeTileSpec(
                key = "images",
                label = "Images",
                subtitle = countLabel(FileCategory.IMAGES, "Photos"),
                icon = Icons.Filled.Image,
                badgeColor = Color(0xFFFF7043),
                testTag = "shortcut_${OpenFileDestination.IMAGES.route}",
                onClick = { onNavigateDestination(OpenFileDestination.IMAGES) }
            ),
            HomeTileSpec(
                key = "audio",
                label = "Audio",
                subtitle = countLabel(FileCategory.AUDIO, "Music"),
                icon = Icons.Filled.AudioFile,
                badgeColor = Color(0xFFAB47BC),
                testTag = "shortcut_${OpenFileDestination.AUDIO.route}",
                onClick = { onNavigateDestination(OpenFileDestination.AUDIO) }
            ),
            HomeTileSpec(
                key = "videos",
                label = "Videos",
                subtitle = countLabel(FileCategory.VIDEOS, "Movies"),
                icon = Icons.Filled.VideoFile,
                badgeColor = Color(0xFFEF5350),
                testTag = "shortcut_${OpenFileDestination.VIDEOS.route}",
                onClick = { onNavigateDestination(OpenFileDestination.VIDEOS) }
            ),
            HomeTileSpec(
                key = "apps",
                label = "Apps & APKs",
                subtitle = categoryCounts[FileCategory.APPLICATIONS]?.let { formatPlural(it, "app") } ?: "Installed",
                icon = Icons.Filled.Android,
                badgeColor = ApkGreen,
                testTag = "shortcut_${OpenFileDestination.APPLICATIONS.route}",
                onClick = { onNavigateDestination(OpenFileDestination.APPLICATIONS) }
            ),
            HomeTileSpec(
                key = "archives",
                label = "Archives",
                subtitle = countLabel(FileCategory.ARCHIVES, "ZIP / 7Z"),
                icon = Icons.Filled.FolderZip,
                badgeColor = FolderAmber,
                testTag = "shortcut_${OpenFileDestination.ARCHIVES.route}",
                onClick = { onNavigateDestination(OpenFileDestination.ARCHIVES) }
            ),
            HomeTileSpec(
                key = "large_files",
                label = "Large Files",
                subtitle = countLabel(FileCategory.LARGE_FILES, "> 25 MB"),
                icon = Icons.Filled.Storage,
                badgeColor = Color(0xFFEC407A),
                testTag = "shortcut_${OpenFileDestination.LARGE_FILES.route}",
                onClick = { onNavigateDestination(OpenFileDestination.LARGE_FILES) }
            ),
            HomeTileSpec(
                key = "remote",
                label = "Remote",
                subtitle = if (remoteProfilesCount > 0) "$remoteProfilesCount server(s)" else "SMB / SFTP / FTP",
                icon = Icons.Filled.Lan,
                badgeColor = Color(0xFFFFA726),
                testTag = "home_network_button",
                onClick = onOpenRemoteConnections
            ),
            HomeTileSpec(
                key = "pc_access",
                label = "Access from PC",
                subtitle = if (ftpState.isRunning) "Server Active" else "Wi-Fi FTP",
                icon = Icons.Filled.Computer,
                badgeColor = Color(0xFF00ACC1),
                testTag = "home_access_pc_button",
                onClick = onOpenAccessFromPc
            ),
            HomeTileSpec(
                key = "analysis",
                label = "Storage Analysis",
                subtitle = "Space & Dups",
                icon = Icons.Filled.Analytics,
                badgeColor = Color(0xFF7E57C2),
                testTag = "shortcut_${OpenFileDestination.STORAGE_ANALYSIS.route}",
                onClick = { onNavigateDestination(OpenFileDestination.STORAGE_ANALYSIS) }
            )
        )
    }
    val orderedHomeTiles = remember(allHomeTiles, homeCategoryOrder) {
        if (homeCategoryOrder.isEmpty()) {
            allHomeTiles
        } else {
            val byKey = allHomeTiles.associateBy { it.key }
            val arranged = homeCategoryOrder.mapNotNull { byKey[it] }
            val remaining = allHomeTiles.filter { it.key !in homeCategoryOrder }
            arranged + remaining
        }
    }
    val gridTiles = remember(orderedHomeTiles, hiddenHomeCategories, adaptiveShortcutColumns) {
        val visible = orderedHomeTiles.filter { it.key !in hiddenHomeCategories }
        visible.chunked(adaptiveShortcutColumns)
    }

    if (showReorderCategoriesDialog) {
        HomeCategoriesCustomizeDialog(
            orderedTiles = orderedHomeTiles,
            hiddenKeys = hiddenHomeCategories,
            onSave = { order, hidden ->
                onSaveHomeCategoryLayout(order, hidden)
                showReorderCategoriesDialog = false
            },
            onReset = {
                onResetHomeCategoryLayout()
                showReorderCategoriesDialog = false
            },
            onDismiss = { showReorderCategoriesDialog = false }
        )
    }

    LazyColumn(
        state = homeListState,
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Full Storage Access (MANAGE_EXTERNAL_STORAGE) Banner when not yet granted on Android 11+
        if (!hasAllFilesAccess) {
            item(key = "all_files_access_banner", contentType = "permission_banner") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    shape = VolumeCardShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("all_files_access_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isAndroid11Plus = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isAndroid11Plus) "Full File System Access Required" else "Storage Write Permission Required",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = if (isAndroid11Plus) {
                                "Android hides non-media files (PDFs, ZIPs, APKs, Documents, and folders) unless 'All files access' is enabled. Grant access to see your complete file system."
                            } else {
                                "Grant Storage permission (read and write) so OpenFile can create, rename, move to Trash, and delete files on this device."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Button(
                            onClick = onRequestAllFilesAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grant_all_files_access_button")
                        ) {
                            Text(if (isAndroid11Plus) "Grant All Files Access" else "Open Storage Permission Settings")
                        }
                    }
                }
            }
        }

        // In-App GitHub Release Update Available Banner
        if (appUpdateState != null && appUpdateState.updateAvailable && appUpdateState.latestRelease != null) {
            val rel = appUpdateState.latestRelease
            item(key = "github_update_banner", contentType = "update_banner") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    shape = VolumeCardShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenUpdateDialog() }
                        .testTag("home_update_available_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Update Available: ${rel.tagName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Tap to download & install directly from GitHub Releases (${formatByteSize(rel.apkSizeBytes)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onOpenUpdateDialog,
                            modifier = Modifier.testTag("home_update_now_button")
                        ) {
                            Text("Update")
                        }
                    }
                }
            }
        }

        // Active Wi-Fi FTP Server Status Banner if running
        if (ftpState.isRunning) {
            item(key = "ftp_active_banner", contentType = "ftp_banner") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAccessFromPc() }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Computer, contentDescription = null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Access from PC Active",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = ftpState.connectionUrl,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Text("Manage", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Section 1: Storage Volumes (File Manager + Top Storage Cards)
        item(key = "storage_volumes_header", contentType = "section_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Storage Devices",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false)
                )
                TextButton(
                    onClick = { onNavigateDestination(OpenFileDestination.STORAGE_ANALYSIS) },
                    modifier = Modifier.testTag("home_analyzer_button")
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Analyze")
                }
            }
        }

        items(
            items = volumes,
            key = { it.id },
            contentType = { "volume_card" }
        ) { vol ->
            val isCritical = !vol.isSafGrantRevoked && vol.usageFraction >= 0.95f
            val isHighUsage = !vol.isSafGrantRevoked && !isCritical && vol.usageFraction >= 0.80f
            val isLightBg = (0.299f * MaterialTheme.colorScheme.surface.red +
                0.587f * MaterialTheme.colorScheme.surface.green +
                0.114f * MaterialTheme.colorScheme.surface.blue) > 0.5f
            val warningAccent = if (isLightBg) Color(0xFFB45309) else StorageWarningOrange
            val barColor = when {
                isCritical -> StorageDangerCrimson
                isHighUsage -> StorageWarningOrange
                else -> MaterialTheme.colorScheme.primary
            }
            val accentTextColor = when {
                isCritical -> StorageDangerCrimson
                isHighUsage -> warningAccent
                else -> MaterialTheme.colorScheme.primary
            }
            val storageIcon = when {
                vol.isSafGrantRevoked -> Icons.Filled.Warning
                vol.title.contains("USB", ignoreCase = true) || vol.title.contains("OTG", ignoreCase = true) -> Icons.Filled.Usb
                vol.isRemovable || vol.title.contains("SD", ignoreCase = true) -> Icons.Filled.SdStorage
                else -> Icons.Filled.PhoneAndroid
            }
            val usagePct = (vol.usageFraction * 100).toInt()
            Card(
                onClick = {
                    if (vol.isSafGrantRevoked) onRequestSafAccess() else onVolumeClick(vol)
                },
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isCritical -> StorageDangerCrimson.copy(alpha = 0.06f)
                        isHighUsage -> StorageWarningOrange.copy(alpha = 0.05f)
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                ),
                border = BorderStroke(
                    width = if (isCritical) 1.5.dp else 1.dp,
                    color = when {
                        isCritical -> StorageDangerCrimson.copy(alpha = 0.72f)
                        isHighUsage -> StorageWarningOrange.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                    }
                ),
                shape = VolumeCardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("volume_card_${vol.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val configuration = LocalConfiguration.current
                    val screenWidthDp = configuration.screenWidthDp
                    val deviceTitle = remember(vol.title, screenWidthDp) {
                        adaptiveStorageDeviceName(vol, screenWidthDp)
                    }
                    val titleStyle = when {
                        screenWidthDp < 360 -> MaterialTheme.typography.titleSmall
                        screenWidthDp >= 600 -> MaterialTheme.typography.titleLarge
                        else -> MaterialTheme.typography.titleMedium
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(
                                        if (vol.isSafGrantRevoked) MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                                        else barColor.copy(alpha = 0.16f),
                                        VolumeIconShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = storageIcon,
                                    contentDescription = null,
                                    tint = if (vol.isSafGrantRevoked) MaterialTheme.colorScheme.error else accentTextColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = deviceTitle,
                                    style = titleStyle,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = vol.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (vol.isSafGrantRevoked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = when {
                                isCritical -> StorageDangerCrimson
                                isHighUsage -> StorageWarningOrange.copy(alpha = 0.16f)
                                else -> barColor.copy(alpha = 0.14f)
                            },
                            shape = VolumeBadgeShape,
                            modifier = when {
                                isCritical -> Modifier.testTag("critical_storage_badge_${vol.id}")
                                isHighUsage -> Modifier.testTag("high_storage_badge_${vol.id}")
                                else -> Modifier
                            }
                        ) {
                            Text(
                                text = when {
                                    isCritical -> "⚠ $usagePct% CRITICAL"
                                    isHighUsage -> "$usagePct% HIGH"
                                    else -> "$usagePct%"
                                },
                                style = if (isCritical || isHighUsage) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isCritical) Color.White else accentTextColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { vol.usageFraction.coerceIn(0f, 1f) },
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(VolumeBarShape)
                            .testTag("storage_usage_bar_${vol.id}")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatByteSize(vol.usedBytes)} / ${formatByteSize(vol.totalBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                        )
                        Text(
                            text = "${formatByteSize(vol.availableBytes)} free",
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                isCritical -> StorageDangerCrimson
                                isHighUsage -> warningAccent
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (isCritical || isHighUsage) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                    if (isCritical) {
                        Surface(
                            onClick = { onNavigateDestination(OpenFileDestination.LARGE_FILES) },
                            shape = RoundedCornerShape(10.dp),
                            color = StorageDangerCrimson.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, StorageDangerCrimson.copy(alpha = 0.45f)),
                            modifier = Modifier.testTag("critical_free_up_${vol.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CleaningServices,
                                    contentDescription = null,
                                    tint = StorageDangerCrimson,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Free Up / Large Files",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StorageDangerCrimson
                                )
                            }
                        }
                    }
                }
            }
        }

        // Saved network devices (FTP / SFTP / SMB) are listed with the storage devices for one-tap access.
        items(
            items = remoteProfiles,
            key = { "remote_profile_${it.id}" },
            contentType = { "remote_device_card" }
        ) { profile ->
            val isConnected = profile.id == activeRemoteProfileId
            val accent = if (isConnected) ApkGreen else MaterialTheme.colorScheme.primary
            Card(
                onClick = { onRemoteProfileClick(profile) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                shape = VolumeCardShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("remote_device_card_${profile.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(accent.copy(alpha = 0.16f), VolumeIconShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lan,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${profile.protocol} • ${profile.host}:${profile.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = VolumeBadgeShape
                    ) {
                        Text(
                            text = if (isConnected) "Connected" else "Tap to open",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Section 2: File Manager + Symmetrical 3-Column Circular-Badge Grid
        item(key = "home_categories_grid", contentType = "categories_grid") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Categories & Quick Access",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    TextButton(
                        onClick = { showReorderCategoriesDialog = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("home_reorder_categories_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reorder", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (gridTiles.isEmpty()) {
                    TextButton(onClick = { showReorderCategoriesDialog = true }) {
                        Text("All categories hidden — tap to restore")
                    }
                } else {
                    gridTiles.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { tile ->
                                CategoryShortcutCard(
                                    label = tile.label,
                                    subtitle = tile.subtitle,
                                    icon = tile.icon,
                                    badgeColor = tile.badgeColor,
                                    onClick = tile.onClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag(tile.testTag)
                                )
                            }
                            repeat(adaptiveShortcutColumns - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Recently Accessed Files (auto-collapsed completely when empty — #33)
        if (displayRecentFiles.isNotEmpty()) {
            item(key = "recent_files_header", contentType = "section_header") {
                val isSmallScreen = LocalConfiguration.current.screenWidthDp < 390
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSmallScreen) "Recent Files" else "Recently Opened Files",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TextButton(
                            onClick = onClearRecentFiles,
                            modifier = Modifier.testTag("home_clear_recent_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Clear Recent",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = if (isSmallScreen) "Clear" else "Clear Recent",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                        TextButton(
                            onClick = { onNavigateDestination(OpenFileDestination.RECENT_FILES) },
                            modifier = Modifier.testTag("home_more_recent_button"),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text(
                                text = "More",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            items(
                items = displayRecentFiles.take(8),
                key = { it.uriOrPath },
                contentType = { "recent_file" }
            ) { recent ->
                Surface(
                    onClick = { onRecentFileClick(recent) },
                    shape = RecentFileCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val recentFileRef = remember(recent) {
                            com.example.core.model.FileReference(
                                providerType = runCatching {
                                    com.example.core.model.ProviderType.valueOf(recent.providerType)
                                }.getOrDefault(com.example.core.model.ProviderType.LOCAL),
                                uriOrPath = recent.uriOrPath,
                                displayName = recent.displayName,
                                parentUriOrPath = recent.parentUriOrPath,
                                isDirectory = false,
                                sizeBytes = recent.sizeBytes,
                                lastModifiedEpochMs = recent.lastModifiedAt,
                                mimeType = recent.mimeType
                            )
                        }
                        com.example.ui.components.FileIconBadge(
                            file = recentFileRef,
                            showThumbnails = true,
                            isSelected = false,
                            badgeSize = 38.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recent.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatByteSize(recent.sizeBytes)} • ${recent.providerType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeCategoriesCustomizeDialog(
    orderedTiles: List<HomeTileSpec>,
    hiddenKeys: Set<String>,
    onSave: (order: List<String>, hidden: Set<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var workingOrder by remember { mutableStateOf(orderedTiles) }
    var workingHidden by remember { mutableStateOf(hiddenKeys) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reorder & Hide Categories") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Move tiles up/down or toggle visibility. Names stay consistent with system categories.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                workingOrder.forEachIndexed { index, tile ->
                    val isHidden = tile.key in workingHidden
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isHidden) {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = null,
                                tint = if (isHidden) MaterialTheme.colorScheme.outline else tile.badgeColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = tile.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isHidden) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    val mutable = workingOrder.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index - 1, item)
                                    workingOrder = mutable
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "Move ${tile.label} up",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                enabled = index < workingOrder.lastIndex,
                                onClick = {
                                    val mutable = workingOrder.toMutableList()
                                    val item = mutable.removeAt(index)
                                    mutable.add(index + 1, item)
                                    workingOrder = mutable
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Move ${tile.label} down",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    workingHidden = if (isHidden) workingHidden - tile.key else workingHidden + tile.key
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isHidden) {
                                        androidx.compose.material.icons.Icons.Filled.VisibilityOff
                                    } else {
                                        androidx.compose.material.icons.Icons.Filled.Visibility
                                    },
                                    contentDescription = if (isHidden) "Show ${tile.label}" else "Hide ${tile.label}",
                                    tint = if (isHidden) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(workingOrder.map { it.key }, workingHidden) },
                modifier = Modifier.testTag("home_categories_save_button")
            ) {
                Text("Done")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onReset) { Text("Reset") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun CategoryShortcutCard(
    label: String,
    subtitle: String,
    icon: ImageVector,
    badgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val labelStyle = when {
        screenWidthDp < 360 -> MaterialTheme.typography.labelMedium
        else -> MaterialTheme.typography.labelLarge
    }
    Surface(
        onClick = onClick,
        shape = CategoryCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(badgeColor.copy(alpha = 0.18f), CategoryIconBadgeShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = badgeColor,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = label,
                style = labelStyle,
                fontWeight = FontWeight.SemiBold,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Resolves an adaptive display name for a storage device based on the available screen width.
 * - Compact screens (<360dp, small phones / split-screen): "Main Storage", "SD Card", "USB Drive"
 * - Medium screens (360dp - 599dp, standard phones): "Internal Storage", "SD Card (ID)", "USB Drive"
 * - Expanded screens (>=600dp, tablets / foldables unfolded / desktop): Full descriptive names ("Internal Shared Storage", etc.)
 */
fun adaptiveStorageDeviceName(volume: StorageVolumeInfo, screenWidthDp: Int): String {
    val raw = volume.title
    return when {
        screenWidthDp < 360 -> {
            when {
                raw.contains("Internal", ignoreCase = true) -> "Main Storage"
                raw.contains("SD Card", ignoreCase = true) || raw.contains("MicroSD", ignoreCase = true) -> "SD Card"
                raw.contains("USB", ignoreCase = true) || raw.contains("OTG", ignoreCase = true) -> "USB Drive"
                else -> raw
            }
        }
        screenWidthDp < 600 -> {
            when {
                raw.equals("Internal Shared Storage", ignoreCase = true) -> "Internal Storage"
                raw.startsWith("Physical SD Card", ignoreCase = true) -> raw.replace("Physical ", "")
                raw.contains("USB Storage", ignoreCase = true) -> "USB Drive"
                else -> raw
            }
        }
        else -> {
            raw
        }
    }
}

/**
 * Full-featured File Browser screen with Breadcrumbs, Search & Filter chips, List/Grid toggle,
 * Multi-selection bar, Archive virtual entry inspector, and New Folder/File/Archive dialogs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileBrowserScreen(
    browserState: BrowserUiState,
    settings: AppSettingsState,
    bookmarks: List<BookmarkEntity>,
    clipboard: ClipboardState,
    onCrumbClick: (FileReference) -> Unit,
    onFileClick: (FileReference) -> Unit,
    onFileLongClick: (FileReference) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleViewMode: (ViewMode) -> Unit,
    onChangeSort: (SortField, SortOrder) -> Unit,
    onCreateFolder: (String) -> Unit,
    onCreateTextFile: (String, String) -> Unit,
    onRenameItem: (FileReference, String) -> Unit,
    onCopyItems: (List<FileReference>, ClipboardMode) -> Unit,
    onPasteHere: () -> Unit,
    onClearClipboard: () -> Unit,
    onDeleteItems: (List<FileReference>, Boolean) -> Unit,
    onToggleBookmark: (FileReference) -> Unit,
    readingPaths: Set<String> = emptySet(),
    onToggleReading: ((FileReference) -> Unit)? = null,
    onShareItem: (FileReference) -> Unit,
    onShareItems: (List<FileReference>) -> Unit = { list -> list.firstOrNull()?.let(onShareItem) },
    onOpenProperties: (FileReference) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onCompressSelected: (String, ArchiveCreationFormat) -> Unit,
    onCompressSelectedWithPassword: ((String, ArchiveCreationFormat, String?) -> Unit)? = null,
    onCompressSelectedWithOptions: ((String, ArchiveCreationFormat, String?, File?, ConflictResolution) -> Unit)? = null,
    onExtractArchives: ((List<FileReference>, String?) -> Unit)? = null,
    onBatchRenameSelected: ((String, Int, Int, Boolean, String?, Boolean) -> Unit)? = null,
    onPasswordProtect: ((FileReference) -> Unit)? = null,
    onBatchPasswordProtect: ((List<FileReference>) -> Unit)? = null,
    onToggleNoMedia: ((FileReference) -> Unit)? = null,
    onCustomizeFolder: ((FileReference) -> Unit)? = null,
    onExtractArchive: (FileReference, Set<String>?) -> Unit,
    onCloseArchiveInspector: () -> Unit,
    onDownloadRemoteItem: (FileReference) -> Unit,
    onOpenWithExternal: ((FileReference) -> Unit)? = null,
    onQuickPreview: ((FileReference) -> Unit)? = null,
    onOpenParentFolder: ((FileReference) -> Unit)? = null,
    onOpenLocalRoot: (() -> Unit)? = null,
    onPreviewArchiveEntry: ((FileReference, ArchiveEntryItem) -> Unit)? = null,
    onOpenArchiveSubFolder: ((String) -> Unit)? = null,
    onViewArchive: ((FileReference) -> Unit)? = null,
    hasAllFilesAccess: Boolean = true,
    onRequestAllFilesAccess: (() -> Unit)? = null,
    onToggleShowHidden: (() -> Unit)? = null,
    onRequestSafForPath: ((String?) -> Unit)? = null,
    onClearRecentFiles: (() -> Unit)? = null,
    onRecentFilterChange: ((RecentFilesFilter) -> Unit)? = null,
    onRefreshRecentFiles: (() -> Unit)? = null,
    onPullToRefresh: (() -> Unit)? = null,
    onOpenAs: ((FileReference) -> Unit)? = null,
    onToggleCategoryFolderView: ((CategoryFolderViewMode) -> Unit)? = null,
    onNavigateUpCategoryFolder: (() -> Unit)? = null,
    onSaveScrollPosition: ((key: String, index: Int, offset: Int) -> Unit)? = null,
    onGetScrollPosition: ((key: String) -> Pair<Int, Int>)? = null,
    onToggleRecursiveSearch: ((Boolean) -> Unit)? = null,
    searchHistory: List<SearchQueryEntity> = emptyList(),
    onSearchSubmit: ((String) -> Unit)? = null,
    onRemoveSearchHistoryItem: ((String) -> Unit)? = null,
    onClearSearchHistory: (() -> Unit)? = null,
    onOpenMultiPhotoTools: ((List<FileReference>) -> Unit)? = null,
    onOpenMultiAudioTools: ((List<FileReference>) -> Unit)? = null,
    onOpenMultiVideoTools: ((List<FileReference>) -> Unit)? = null,
    onOpenSelectionSummary: ((List<FileReference>) -> Unit)? = null,
    onGridCellSizeChange: ((Float) -> Unit)? = null,
    shizukuState: com.example.core.shizuku.ShizukuState = com.example.core.shizuku.ShizukuState(),
    onRequestShizukuAccess: (() -> Unit)? = null,
    onOpenSystemFiles: (() -> Unit)? = null
) {
    if (browserState.inspectArchiveFile != null) {
        NativeZipViewer(
            archiveRef = browserState.inspectArchiveFile,
            entries = browserState.archiveEntries,
            currentSubPath = browserState.archiveSubPath,
            onNavigateUp = onCloseArchiveInspector,
            onOpenSubFolder = { onOpenArchiveSubFolder?.invoke(it) },
            onPreviewEntry = { entry -> onPreviewArchiveEntry?.invoke(browserState.inspectArchiveFile, entry) },
            onExtractArchive = onExtractArchive,
            onClose = onCloseArchiveInspector
        )
        return
    }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    var showExtractDialog by remember { mutableStateOf(false) }
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    // Gallery-style pinch resizing for the grid view, persisted globally (#34)
    var gridCellSize by remember {
        mutableFloatStateOf(com.example.core.datastore.GridDisplayTuning.clampCellSize(settings.gridCellSizeDp))
    }
    LaunchedEffect(settings.gridCellSizeDp) {
        gridCellSize = com.example.core.datastore.GridDisplayTuning.clampCellSize(settings.gridCellSizeDp)
    }
    var showSortMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileReference?>(null) }
    var deleteConfirmTargets by remember { mutableStateOf<List<FileReference>?>(null) }
    var extensionFilter by remember { mutableStateOf<String?>(null) }
    var isSearchFocused by remember { mutableStateOf(false) }
    var isHistoryManuallyOpen by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val filteredSearchHistory = remember(searchHistory, browserState.searchQuery) {
        SearchHistoryHelper.filterSuggestions(searchHistory, browserState.searchQuery)
    }
    val showRecentSearchesPanel = (isSearchFocused || isHistoryManuallyOpen) && filteredSearchHistory.isNotEmpty()

    val bookmarkedPaths = remember(bookmarks) { bookmarks.map { it.uriOrPath }.toHashSet() }

    val canSearchRecursively = browserState.currentDirectory != null &&
        browserState.activeCategoryFilter == null &&
        browserState.activeRemoteProfile == null &&
        (browserState.currentDirectory.providerType == ProviderType.LOCAL ||
            browserState.currentDirectory.providerType == ProviderType.SAF ||
            browserState.currentDirectory.providerType == ProviderType.SHIZUKU ||
            browserState.currentDirectory.providerType == ProviderType.ROOT)
    val isRecursiveSearchActive = browserState.searchQuery.isNotBlank() &&
        browserState.recursiveSearchResults != null

    // Fast path: use relevance-ranked recursive results when active, or filter current directory items
    val filteredItems = remember(
        browserState.items,
        browserState.recursiveSearchResults,
        browserState.searchQuery,
        extensionFilter,
        settings.showHiddenFiles
    ) {
        val hasQuery = browserState.searchQuery.isNotBlank()
        val hasExtFilter = extensionFilter != null
        val showHidden = settings.showHiddenFiles
        val recursiveResults = if (hasQuery) browserState.recursiveSearchResults else null
        when {
            recursiveResults != null -> {
                if (!hasExtFilter && showHidden) {
                    recursiveResults
                } else {
                    val trimmedExt = extensionFilter?.trim()?.removePrefix(".")?.lowercase()
                    recursiveResults.filter { item ->
                        (showHidden || !item.isHidden) &&
                            (trimmedExt.isNullOrEmpty() || item.extension == trimmedExt)
                    }
                }
            }
            !hasQuery && !hasExtFilter && showHidden -> browserState.items
            !hasQuery && !hasExtFilter -> browserState.items.filter { !it.isHidden }
            else -> FileSortAndFilterEngine.filterFiles(
                files = browserState.items,
                query = browserState.searchQuery,
                extensionFilter = extensionFilter,
                showHidden = showHidden
            )
        }
    }

    val locationKey = remember(
        browserState.currentDirectory?.uriOrPath,
        browserState.activeCategoryFilter,
        browserState.categoryFolderViewMode,
        browserState.activeCategoryFolder?.uriOrPath,
        browserState.activeRemoteProfile?.id,
        browserState.recentFilesFilter
    ) {
        when {
            browserState.activeCategoryFilter == FileCategory.RECENT_FILES ->
                "RECENT:${browserState.recentFilesFilter.name}:${browserState.categoryFolderViewMode.name}:${browserState.activeCategoryFolder?.uriOrPath ?: "ROOT"}"
            browserState.activeCategoryFilter != null ->
                "CATEGORY:${browserState.activeCategoryFilter.name}:${browserState.categoryFolderViewMode.name}:${browserState.activeCategoryFolder?.uriOrPath ?: "ROOT"}"
            browserState.currentDirectory != null ->
                "DIR:${browserState.currentDirectory.uriOrPath}"
            browserState.activeRemoteProfile != null ->
                "REMOTE:${browserState.activeRemoteProfile.id}:${browserState.currentDirectory?.uriOrPath}"
            else -> "BROWSER_DEFAULT"
        }
    }

    val initialPos = remember(locationKey) {
        onGetScrollPosition?.invoke(locationKey) ?: (0 to 0)
    }
    val listState = rememberSaveable(
        locationKey,
        saver = LazyListState.Saver
    ) {
        LazyListState(initialPos.first, initialPos.second)
    }
    val gridState = rememberSaveable(
        locationKey,
        saver = LazyGridState.Saver
    ) {
        LazyGridState(initialPos.first, initialPos.second)
    }

    LaunchedEffect(listState, locationKey) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (idx, offset) ->
                if (filteredItems.isNotEmpty() && idx >= 0) {
                    onSaveScrollPosition?.invoke(locationKey, idx, offset)
                }
            }
    }
    LaunchedEffect(gridState, locationKey) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .collect { (idx, offset) ->
                if (filteredItems.isNotEmpty() && idx >= 0) {
                    onSaveScrollPosition?.invoke(locationKey, idx, offset)
                }
            }
    }

    LaunchedEffect(locationKey, filteredItems.isNotEmpty()) {
        if (filteredItems.isNotEmpty() && initialPos.first > 0) {
            val targetIdx = initialPos.first.coerceAtMost(filteredItems.lastIndex)
            if (listState.firstVisibleItemIndex == 0) {
                listState.scrollToItem(targetIdx, initialPos.second)
            }
            if (gridState.firstVisibleItemIndex == 0) {
                gridState.scrollToItem(targetIdx, initialPos.second)
            }
        }
    }

    LaunchedEffect(locationKey) {
        isHistoryManuallyOpen = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Search Box (full-width & slim with generous text breathing room) + Action Toolbar Row directly beneath
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    width = if (isSearchFocused) 1.5.dp else 1.dp,
                    color = if (isSearchFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = if (isSearchFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (browserState.searchQuery.isEmpty()) {
                            Text(
                                text = "Search files & folders...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = browserState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    isHistoryManuallyOpen = false
                                    if (onSearchSubmit != null) {
                                        onSearchSubmit(browserState.searchQuery)
                                    } else {
                                        onSearchQueryChange(browserState.searchQuery)
                                    }
                                    focusManager.clearFocus()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    isSearchFocused = focusState.isFocused
                                    if (!focusState.isFocused) {
                                        isHistoryManuallyOpen = false
                                    }
                                }
                                .testTag("browser_search_input")
                        )
                    }
                    when {
                        browserState.searchQuery.isNotEmpty() -> {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                        searchHistory.isNotEmpty() -> {
                            IconButton(
                                onClick = { isHistoryManuallyOpen = !isHistoryManuallyOpen },
                                modifier = Modifier.size(32.dp).testTag("browser_search_history_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = "Recent searches",
                                    tint = if (showRecentSearchesPanel) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Action options row placed directly beneath the search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("browser_action_toolbar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // View Mode Toggle
                IconButton(
                    onClick = {
                        onToggleViewMode(if (settings.defaultViewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST)
                    },
                    modifier = Modifier.size(36.dp).testTag("browser_toggle_view_mode")
                ) {
                    Icon(
                        imageVector = if (settings.defaultViewMode == ViewMode.LIST) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                        contentDescription = "Toggle List or Grid view",
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Sort Menu
                Box {
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.size(36.dp).testTag("browser_sort_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort files", modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        val activeSortField = browserState.currentSortField
                        val activeSortOrder = browserState.currentSortOrder
                        SortField.entries.forEach { field ->
                            DropdownMenuItem(
                                text = {
                                    val active = activeSortField == field
                                    Text(
                                        text = if (active) "✓ Sort by ${field.label}" else "Sort by ${field.label}",
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showSortMenu = false
                                    onChangeSort(field, activeSortOrder)
                                }
                            )
                        }
                        HorizontalDivider()
                        SortOrder.entries.forEach { order ->
                            DropdownMenuItem(
                                text = {
                                    val active = activeSortOrder == order
                                    Text(
                                        text = if (active) "✓ ${order.label}" else order.label,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showSortMenu = false
                                    onChangeSort(activeSortField, order)
                                }
                            )
                        }
                        if (onToggleShowHidden != null) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (settings.showHiddenFiles) "✓ Show Hidden Files (.dot)" else "Show Hidden Files (.dot)",
                                        fontWeight = if (settings.showHiddenFiles) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showSortMenu = false
                                    onToggleShowHidden()
                                }
                            )
                        }
                    }
                }

                if (browserState.currentDirectory != null) {
                    val currentDir = browserState.currentDirectory
                    val isCurrentDirFavorite = bookmarks.any { it.uriOrPath == currentDir.uriOrPath }
                    IconButton(
                        onClick = { onToggleBookmark(currentDir) },
                        modifier = Modifier.size(36.dp).testTag("browser_favorite_current_dir_button")
                    ) {
                        Icon(
                            imageVector = if (isCurrentDirFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isCurrentDirFavorite) "Remove from Favorites" else "Add to Favorites",
                            tint = if (isCurrentDirFavorite) Color(0xFFE91E63) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { showNewFolderDialog = true },
                        modifier = Modifier.size(36.dp).testTag("browser_new_folder_button")
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = "New Folder", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { showNewFileDialog = true },
                        modifier = Modifier.size(36.dp).testTag("browser_new_file_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = "New Text File", modifier = Modifier.size(20.dp))
                    }
                } else if (browserState.activeCategoryFilter == FileCategory.RECENT_FILES && onRefreshRecentFiles != null) {
                    IconButton(
                        onClick = onRefreshRecentFiles,
                        modifier = Modifier.size(36.dp).testTag("browser_refresh_recents_button")
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Refresh Recent Files",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Recent Searches History Panel (appears when search bar is focused or history button toggled)
        AnimatedVisibility(visible = showRecentSearchesPanel) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("browser_recent_searches_panel")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (browserState.searchQuery.isBlank()) "Recent Searches" else "Matching Recent Searches",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (onClearSearchHistory != null) {
                            TextButton(
                                onClick = {
                                    isHistoryManuallyOpen = false
                                    onClearSearchHistory()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(28.dp)
                                    .testTag("browser_clear_search_history")
                            ) {
                                Text("Clear all", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        filteredSearchHistory.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        isHistoryManuallyOpen = false
                                        if (onSearchSubmit != null) {
                                            onSearchSubmit(entry.query)
                                        } else {
                                            onSearchQueryChange(entry.query)
                                        }
                                        focusManager.clearFocus()
                                    }
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                    .testTag("browser_recent_search_item_${entry.query}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = entry.query,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (onRemoveSearchHistoryItem != null) {
                                    IconButton(
                                        onClick = { onRemoveSearchHistoryItem(entry.query) },
                                        modifier = Modifier
                                            .size(30.dp)
                                            .testTag("browser_remove_search_history_${entry.query}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove '${entry.query}' from recent searches",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < filteredSearchHistory.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Breadcrumb Navigation Bar or Virtual Category Context Bar
        if (browserState.breadcrumbs.isNotEmpty()) {
            BreadcrumbBar(
                breadcrumbs = browserState.breadcrumbs,
                providerType = browserState.currentDirectory?.providerType,
                onCrumbClick = onCrumbClick
            )
        } else if (browserState.activeCategoryFilter != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_context_banner")
            ) {
                if (browserState.activeCategoryFolder != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onNavigateUpCategoryFolder?.invoke() },
                            modifier = Modifier.testTag("category_folder_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to folder list",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Text(
                                text = browserState.activeCategoryFolder.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val relativePath = browserState.activeCategoryFolder.metadata["relativeDisplayPath"]
                            val subtitle = if (!relativePath.isNullOrBlank()) {
                                "$relativePath  •  ${filteredItems.size} ${if (filteredItems.size == 1) "item" else "items"}"
                            } else {
                                "${browserState.activeCategoryFilter.title}  •  ${filteredItems.size} ${if (filteredItems.size == 1) "item" else "items"}"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (onOpenParentFolder != null && browserState.activeCategoryFolder.isDirectory) {
                                IconButton(
                                    onClick = { onOpenParentFolder(browserState.activeCategoryFolder) },
                                    modifier = Modifier.size(34.dp).testTag("category_open_in_browser_button")
                                ) {
                                    Icon(
                                        Icons.Filled.FolderOpen,
                                        contentDescription = "Open in file browser",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .clickable { onToggleCategoryFolderView?.invoke(CategoryFolderViewMode.ALL_FILES) }
                                    .testTag("category_view_all_files_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ViewList,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "All Files",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else if (browserState.activeCategoryFilter == FileCategory.RECENT_FILES) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
                                Text(
                                    text = "Recent & New Files",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val count = filteredItems.size
                                val subtitle = when (browserState.recentFilesFilter) {
                                    RecentFilesFilter.OPENED -> "$count recently opened ${if (count == 1) "file" else "files"}"
                                    RecentFilesFilter.TODAY -> "$count ${if (count == 1) "file" else "files"} from today"
                                    RecentFilesFilter.WEEK -> "$count ${if (count == 1) "file" else "files"} from last 7 days"
                                    RecentFilesFilter.MONTH -> "$count ${if (count == 1) "file" else "files"} from last 30 days"
                                    RecentFilesFilter.ALL -> "$count new & recent ${if (count == 1) "file" else "files"}"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val hasOpenedHistory = browserState.recentFilesFilter == RecentFilesFilter.OPENED && filteredItems.isNotEmpty() ||
                                filteredItems.any { RecentFilesEngine.isOpenedInApp(it) }
                            if (onClearRecentFiles != null && hasOpenedHistory) {
                                TextButton(
                                    onClick = onClearRecentFiles,
                                    modifier = Modifier.testTag("category_clear_recents_button"),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Clear History",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        if (onRecentFilterChange != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RecentFilesFilter.entries.forEach { filter ->
                                    val selected = browserState.recentFilesFilter == filter
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onRecentFilterChange(filter) },
                                        label = {
                                            Text(
                                                text = filter.label,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier.testTag("recent_filter_${filter.name}")
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                        ) {
                            Text(
                                text = "Category: ${browserState.activeCategoryFilter.title}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val count = filteredItems.size
                            val countText = if (browserState.categoryFolderViewMode == CategoryFolderViewMode.BY_FOLDER) {
                                "$count ${if (count == 1) "folder" else "folders"}"
                            } else {
                                "$count ${if (count == 1) "item" else "items"}"
                            }
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Toggle capsule [ All | Folders ]
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.testTag("category_view_mode_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val isAll = browserState.categoryFolderViewMode == CategoryFolderViewMode.ALL_FILES
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isAll) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        modifier = Modifier
                                            .clickable { onToggleCategoryFolderView?.invoke(CategoryFolderViewMode.ALL_FILES) }
                                            .testTag("category_view_all_files")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ViewList,
                                                contentDescription = null,
                                                tint = if (isAll) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "All",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isAll) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isAll) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    val isFolders = browserState.categoryFolderViewMode == CategoryFolderViewMode.BY_FOLDER
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isFolders) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        modifier = Modifier
                                            .clickable { onToggleCategoryFolderView?.invoke(CategoryFolderViewMode.BY_FOLDER) }
                                            .testTag("category_view_by_folder")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.Folder,
                                                contentDescription = null,
                                                tint = if (isFolders) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "Folders",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isFolders) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isFolders) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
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

        // Quick subfolder scope toggle + extension filter chips when searching
        if (browserState.searchQuery.isNotEmpty() || extensionFilter != null) {
            Column(modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (canSearchRecursively && onToggleRecursiveSearch != null) {
                        FilterChip(
                            selected = browserState.includeSubfoldersInSearch,
                            onClick = { onToggleRecursiveSearch(!browserState.includeSubfoldersInSearch) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Subfolders") },
                            modifier = Modifier.testTag("browser_search_subfolders_chip")
                        )
                    }
                    val quickExtensions = when (browserState.activeCategoryFilter) {
                        FileCategory.DOCUMENTS -> listOf("pdf", "docx", "doc", "txt", "epub", "pptx", "xlsx", "md", "json")
                        FileCategory.IMAGES -> listOf("jpg", "jpeg", "png", "webp", "gif", "svg", "heic")
                        FileCategory.VIDEOS -> listOf("mp4", "mkv", "webm", "mov", "avi")
                        FileCategory.AUDIO -> listOf("mp3", "flac", "wav", "m4a", "ogg", "opus")
                        FileCategory.ARCHIVES -> listOf("zip", "rar", "7z", "tar", "gz")
                        FileCategory.APPLICATIONS -> listOf("apk", "apks", "xapk", "aab")
                        else -> listOf("pdf", "zip", "jpg", "mp4", "mp3", "txt", "json", "apk")
                    }
                    quickExtensions.forEach { ext ->
                        FilterChip(
                            selected = extensionFilter == ext,
                            onClick = { extensionFilter = if (extensionFilter == ext) null else ext },
                            label = { Text(".$ext") }
                        )
                    }
                }
                if (browserState.searchQuery.isNotBlank() && canSearchRecursively) {
                    val folderLabel = browserState.currentDirectory?.displayName ?: "folder"
                    val statusText = when {
                        browserState.isSearchingRecursively && filteredItems.isEmpty() ->
                            "Searching $folderLabel & subfolders…"
                        browserState.isSearchingRecursively ->
                            "Searching $folderLabel & subfolders… (${filteredItems.size} found)"
                        browserState.includeSubfoldersInSearch ->
                            "${filteredItems.size} ${if (filteredItems.size == 1) "match" else "matches"} in $folderLabel & subfolders"
                        else ->
                            "${filteredItems.size} ${if (filteredItems.size == 1) "match" else "matches"} in $folderLabel only"
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 2.dp)
                            .testTag("browser_search_status_label")
                    )
                }
            }
        }

        // Multi-Selection Top Header Strip
        if (browserState.isMultiSelectActive) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                        }
                        val selectedCount = browserState.selectedUris.size
                        Text(
                            text = "$selectedCount ${if (selectedCount == 1) "item" else "items"} selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onSelectAll,
                            modifier = Modifier.testTag("multiselect_select_all")
                        ) {
                            Icon(Icons.Filled.SelectAll, contentDescription = "Select all", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Select All")
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        if (!hasAllFilesAccess &&
            browserState.activeRemoteProfile == null &&
            onRequestAllFilesAccess != null
        ) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("browser_all_files_access_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val isAndroid11Plus = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R
                        Text(
                            text = if (isAndroid11Plus) {
                                "Grant 'All files access' to view all non-media files & folders"
                            } else {
                                "Grant Storage permission to move to Trash, edit & delete files"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onRequestAllFilesAccess,
                        modifier = Modifier.testTag("browser_grant_all_files_button")
                    ) {
                        Text("Allow", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Restricted /Android/obb and /Android/data helper banner with Shizuku + SAF fallback
        val currentLocalPath = browserState.currentDirectory?.uriOrPath.orEmpty().replace('\\', '/')
        val isInsideRestrictedAndroidDir = (browserState.currentDirectory?.providerType == ProviderType.LOCAL ||
            browserState.currentDirectory?.providerType == ProviderType.SHIZUKU) &&
            (currentLocalPath.endsWith("/Android/obb", ignoreCase = true) ||
                currentLocalPath.contains("/Android/obb/", ignoreCase = true) ||
                currentLocalPath.endsWith("/Android/data", ignoreCase = true) ||
                currentLocalPath.contains("/Android/data/", ignoreCase = true))

        if (isInsideRestrictedAndroidDir && (onRequestShizukuAccess != null || onRequestSafForPath != null)) {
            Surface(
                color = if (shizukuState.isReady) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("browser_restricted_saf_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (shizukuState.isReady) {
                                "Shizuku Active (${shizukuState.privilegeLabel})"
                            } else {
                                "Restricted Android Folder: ${browserState.currentDirectory?.displayName}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (shizukuState.isReady) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = if (shizukuState.isReady) {
                                "Full read/write access enabled for Android/data and Android/obb."
                            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                "Android 13+ blocks SAF here. Use Shizuku for full access without root."
                            } else {
                                "Use Shizuku or tap Mount SAF to grant direct folder access."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (shizukuState.isReady) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    if (!shizukuState.isReady) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (onOpenSystemFiles != null) {
                            OutlinedButton(
                                onClick = onOpenSystemFiles,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("browser_system_files_button")
                            ) {
                                Text("System Files", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (onRequestSafForPath != null) {
                            FilledTonalButton(
                                onClick = { onRequestSafForPath(browserState.currentDirectory?.uriOrPath) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("browser_mount_saf_button")
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Grant SAF", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (onRequestShizukuAccess != null) {
                            val shizukuBtnLabel = when (shizukuState.status) {
                                com.example.core.shizuku.ShizukuStatus.PERMISSION_REQUIRED -> "Shizuku"
                                com.example.core.shizuku.ShizukuStatus.NOT_RUNNING -> "Shizuku"
                                com.example.core.shizuku.ShizukuStatus.NOT_INSTALLED -> "Shizuku"
                                com.example.core.shizuku.ShizukuStatus.READY -> "Shizuku"
                            }
                            OutlinedButton(
                                onClick = onRequestShizukuAccess,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("browser_shizuku_access_button")
                            ) {
                                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(shizukuBtnLabel, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        }
                    }
                }
            }
        }



        // Main File List or Grid + Optional Two-Pane Tablet Inspector
        val isWideDualPane = LocalConfiguration.current.screenWidthDp >= 700
        val context = androidx.compose.ui.platform.LocalContext.current
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val singleSelectedItem = remember(isWideDualPane, browserState.selectedUris, filteredItems) {
                if (isWideDualPane && browserState.selectedUris.size == 1) {
                    val targetUri = browserState.selectedUris.first()
                    filteredItems.firstOrNull { it.uriOrPath == targetUri }
                } else null
            }

            val isAtTopForRefresh by remember(settings.defaultViewMode, listState, gridState) {
                derivedStateOf {
                    if (settings.defaultViewMode == ViewMode.GRID) {
                        gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
                    } else {
                        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                    }
                }
            }
            Row(modifier = Modifier.fillMaxSize()) {
                val ptrEnabled = settings.gesturesEnabled && settings.pullToRefreshEnabled && onPullToRefresh != null && isAtTopForRefresh
                @OptIn(ExperimentalMaterial3Api::class)
                val pullToRefreshState = rememberPullToRefreshState()
                @OptIn(ExperimentalMaterial3Api::class)
                LaunchedEffect(browserState.isRefreshing, browserState.currentDirectory?.uriOrPath) {
                    if (!browserState.isRefreshing) {
                        pullToRefreshState.animateToHidden()
                    }
                }
                @OptIn(ExperimentalMaterial3Api::class)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pullToRefresh(
                            isRefreshing = browserState.isRefreshing,
                            state = pullToRefreshState,
                            enabled = ptrEnabled,
                            onRefresh = { onPullToRefresh?.invoke() }
                        )
                ) {
                    if ((browserState.isLoading || browserState.isSearchingRecursively) && filteredItems.isNotEmpty()) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .align(Alignment.TopCenter),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    when {
                        browserState.isLoading && filteredItems.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        browserState.isSearchingRecursively && filteredItems.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Searching subfolders for '${browserState.searchQuery.trim()}'…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        browserState.errorMessage != null -> {
                            val errMsg = browserState.errorMessage
                            val isSafRequired = errMsg.startsWith("SAF_REQUIRED:")
                            val targetRestrictedPath = if (isSafRequired) {
                                errMsg.removePrefix("SAF_REQUIRED:")
                            } else {
                                browserState.currentDirectory?.uriOrPath
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isSafRequired) Icons.Filled.FolderOpen else Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = if (isSafRequired) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (isSafRequired) {
                                        "Unlock '${browserState.currentDirectory?.displayName ?: "App Folder"}'"
                                    } else {
                                        errMsg
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSafRequired) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                                )
                                if (isSafRequired) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                            "Android 13+ blocks standard file access and SAF for Android/data and Android/obb. Use Shizuku (via Wireless Debugging, no root needed) to unlock full access."
                                        } else {
                                            "Android 11+ requires Shizuku or a one-time Storage Access Framework (SAF) confirmation for this folder."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (onRequestShizukuAccess != null) {
                                        val shizukuActionText = when (shizukuState.status) {
                                            com.example.core.shizuku.ShizukuStatus.PERMISSION_REQUIRED -> "Grant Shizuku Permission"
                                            com.example.core.shizuku.ShizukuStatus.NOT_RUNNING -> "Open & Start Shizuku"
                                            com.example.core.shizuku.ShizukuStatus.NOT_INSTALLED -> "Install Shizuku"
                                            com.example.core.shizuku.ShizukuStatus.READY -> "Retry with Shizuku"
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Button(
                                            onClick = onRequestShizukuAccess,
                                            modifier = Modifier.testTag("grant_shizuku_access_button")
                                        ) {
                                            Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(shizukuActionText)
                                        }
                                    }
                                    if (onOpenSystemFiles != null) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        FilledTonalButton(
                                            onClick = onOpenSystemFiles,
                                            modifier = Modifier.testTag("open_system_files_button")
                                        ) {
                                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Open in System Files (Zero Setup)")
                                        }
                                    }
                                    if (onRequestSafForPath != null) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = { onRequestSafForPath(targetRestrictedPath) },
                                            modifier = Modifier.testTag("grant_targeted_saf_button")
                                        ) {
                                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Grant Folder Access (SAF)")
                                        }
                                    }
                                }
                            }
                        }
                        filteredItems.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (browserState.activeCategoryFilter == FileCategory.RECENT_FILES) Icons.Filled.History else Icons.Filled.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        browserState.searchQuery.isNotEmpty() ->
                                            "No files match '${browserState.searchQuery}'"
                                        browserState.activeCategoryFilter == FileCategory.RECENT_FILES &&
                                            browserState.recentFilesFilter == RecentFilesFilter.OPENED ->
                                            "No recently opened files"
                                        browserState.activeCategoryFilter == FileCategory.RECENT_FILES ->
                                            "No recent or new files found"
                                        browserState.activeCategoryFilter != null &&
                                            browserState.currentDirectory == null ->
                                            "No files in this category"
                                        else -> "This folder is empty"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                                if (browserState.activeCategoryFilter == FileCategory.RECENT_FILES && browserState.searchQuery.isEmpty()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (browserState.recentFilesFilter == RecentFilesFilter.OPENED) {
                                            "Files you open in OpenFile will appear here."
                                        } else {
                                            "New photos, downloads, and documents modified in this timeframe appear here."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (browserState.currentDirectory != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(onClick = { showNewFolderDialog = true }) {
                                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Create First Folder")
                                    }
                                }
                            }
                        }
                        settings.defaultViewMode == ViewMode.GRID -> {
                            // Issue #14: Single sequential coordinator for top-to-bottom animated video thumbnails
                            var activeAnimatedVideoUri by remember { mutableStateOf<String?>(null) }
                            var animatedVideoStepNonce by remember { mutableIntStateOf(0) }
                            LaunchedEffect(
                                settings.animatedVideoThumbnails,
                                settings.showThumbnails,
                                filteredItems,
                                gridState.isScrollInProgress,
                                animatedVideoStepNonce
                            ) {
                                if (!settings.animatedVideoThumbnails || !settings.showThumbnails || gridState.isScrollInProgress) {
                                    activeAnimatedVideoUri = null
                                    return@LaunchedEffect
                                }
                                val visibleVideoUris = gridState.layoutInfo.visibleItemsInfo
                                    .sortedWith(compareBy({ it.offset.y }, { it.offset.x }))
                                    .mapNotNull { info -> filteredItems.getOrNull(info.index) }
                                    .filter { !it.isDirectory && it.extension.lowercase() in FileCategory.VIDEOS.extensions }
                                    .map { it.uriOrPath }
                                if (visibleVideoUris.isEmpty()) {
                                    activeAnimatedVideoUri = null
                                    return@LaunchedEffect
                                }
                                val currentIdx = visibleVideoUris.indexOf(activeAnimatedVideoUri)
                                activeAnimatedVideoUri = if (currentIdx < 0) {
                                    visibleVideoUris.first()
                                } else {
                                    visibleVideoUris[(currentIdx + 1) % visibleVideoUris.size]
                                }
                            }
                            val isRemoteGrid = browserState.activeRemoteProfile != null
                            androidx.compose.foundation.layout.BoxWithConstraints(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                val effectiveCellSize = com.example.core.datastore.GridDisplayTuning.effectiveMinCellSizeDp(
                                    savedDp = gridCellSize,
                                    availableWidthDp = maxWidth.value.toInt()
                                )
                                val currentEffectiveCellSize by rememberUpdatedState(effectiveCellSize)
                                val currentOnGridCellSizeChange by rememberUpdatedState(onGridCellSizeChange)
                                val currentGesturesEnabled by rememberUpdatedState(settings.gesturesEnabled)
                                LazyVerticalGrid(
                                    state = gridState,
                                    columns = GridCells.Adaptive(minSize = effectiveCellSize.dp),
                                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 72.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(Unit) {
                                            // Pinch to grow/shrink the tiles like a gallery app (#34, #55).
                                            // Keep key stable (Unit) so updating gridCellSize mid-gesture never cancels
                                            // awaitEachGesture before onGridCellSizeChange persists the new size.
                                            // Observe on Initial pass so pull-to-refresh, scroll, and card taps cannot
                                            // steal a two-finger pinch gesture.
                                            awaitEachGesture {
                                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                                if (!currentGesturesEnabled) return@awaitEachGesture
                                                var pinchActive = false
                                                var didZoom = false
                                                var liveCellSize = currentEffectiveCellSize
                                                try {
                                                    do {
                                                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                                        val pressedCount = event.changes.count { it.pressed }
                                                        if (pressedCount >= 2) {
                                                            if (!pinchActive) {
                                                                pinchActive = true
                                                                liveCellSize = currentEffectiveCellSize
                                                            }
                                                            val zoom = event.calculateZoom()
                                                            if (zoom != 1f && !zoom.isNaN() && !zoom.isInfinite()) {
                                                                didZoom = true
                                                                // Fingers apart (zoom > 1) enlarges tiles from the visible size.
                                                                liveCellSize = com.example.core.datastore.GridDisplayTuning.clampCellSize(
                                                                    liveCellSize * zoom
                                                                )
                                                                gridCellSize = liveCellSize
                                                            }
                                                            event.changes.forEach { ch ->
                                                                if (ch.positionChanged()) ch.consume()
                                                            }
                                                        } else if (didZoom) {
                                                            // Prevent trailing finger release/drag from scrolling, pulling to refresh,
                                                            // or accidentally clicking a card right after a pinch gesture.
                                                            event.changes.forEach { ch ->
                                                                if (ch.positionChanged() || !ch.pressed) ch.consume()
                                                            }
                                                        }
                                                    } while (event.changes.any { it.pressed })
                                                } finally {
                                                    if (didZoom) {
                                                        currentOnGridCellSizeChange?.invoke(liveCellSize)
                                                    }
                                                }
                                            }
                                        }
                                        .testTag("browser_grid_view")
                                ) {
                                items(
                                    items = filteredItems,
                                    key = { it.uriOrPath },
                                    contentType = { if (it.isDirectory) "dir" else "file" }
                                ) { item ->
                                    FileItemGridCard(
                                        file = item,
                                        isSelected = item.uriOrPath in browserState.selectedUris,
                                        showThumbnails = settings.showThumbnails,
                                        showPdfThumbnails = settings.pdfThumbnailsEnabled,
                                        preserveThumbnailsInSelection = settings.preserveThumbnailsInSelection,
                                        onClick = { onFileClick(item) },
                                        onLongClick = { onFileLongClick(item) },
                                        onProperties = { onOpenProperties(item) },
                                        highlightQuery = browserState.searchQuery,
                                        showParentPath = browserState.currentDirectory == null || isRecursiveSearchActive,
                                        richVideoCards = settings.richVideoCards,
                                        folderCollagePreviews = settings.folderCollagePreviews,
                                        folderCollageStyle = settings.folderCollageStyle,
                                        folderCustomization = if (item.isDirectory) settings.folderCustomizations[FolderCustomizationCodec.normalizeKey(item.uriOrPath)] else null,
                                        onCustomizeFolder = if (onCustomizeFolder != null && item.isDirectory && !isRemoteGrid) ({ onCustomizeFolder(item) }) else null,
                                        showHiddenFiles = settings.showHiddenFiles,
                                        isAnimatingVideoPreview = settings.animatedVideoThumbnails && activeAnimatedVideoUri == item.uriOrPath,
                                        onVideoPreviewCycleComplete = {
                                            if (activeAnimatedVideoUri == item.uriOrPath) {
                                                animatedVideoStepNonce++
                                            }
                                        },
                                        isBookmarked = item.uriOrPath in bookmarkedPaths,
                                        isReadingItem = item.uriOrPath in readingPaths,
                                        onRename = { renameTarget = item },
                                        onCopy = { onCopyItems(listOf(item), ClipboardMode.COPY) },
                                        onCut = { onCopyItems(listOf(item), ClipboardMode.CUT) },
                                        onToggleBookmark = { onToggleBookmark(item) },
                                        onToggleReading = onToggleReading?.let { toggle -> { toggle(item) } },
                                        onQuickPreview = if (onQuickPreview != null) ({ onQuickPreview(item) }) else null,
                                        onOpenParentFolder = if ((browserState.currentDirectory == null || isRecursiveSearchActive) && onOpenParentFolder != null) ({ onOpenParentFolder(item) }) else null,
                                        onViewArchive = if (onViewArchive != null && (item.extension.lowercase() in setOf("zip", "tar", "gz", "xz", "7z", "jar", "apk", "tgz", "txz") || item.displayName.endsWith(".zip", ignoreCase = true) || item.displayName.endsWith(".tar", ignoreCase = true) || item.displayName.endsWith(".7z", ignoreCase = true))) ({ onViewArchive(item) }) else null,
                                        onDownloadRemote = if (isRemoteGrid) ({ onDownloadRemoteItem(item) }) else null,
                                        onPasswordProtect = if (onPasswordProtect != null && !isRemoteGrid && item.providerType == ProviderType.LOCAL) ({ onPasswordProtect(item) }) else null,
                                        onToggleNoMedia = if (onToggleNoMedia != null && !isRemoteGrid && item.providerType == ProviderType.LOCAL) ({ onToggleNoMedia(item) }) else null,
                                        onShare = { onShareItem(item) },
                                        onDelete = {
                                            if (settings.confirmBeforeDelete) {
                                                deleteConfirmTargets = listOf(item)
                                            } else {
                                                val isSecondary = item.uriOrPath.startsWith("/storage/") && !item.uriOrPath.startsWith("/storage/emulated")
                                                onDeleteItems(listOf(item), settings.moveToTrashByDefault && !isSecondary)
                                            }
                                        },
                                        onOpenWith = if (onOpenWithExternal != null && !isRemoteGrid) ({ onOpenWithExternal(item) }) else null,
                                        onOpenAs = if (onOpenAs != null && !isRemoteGrid) ({ onOpenAs(item) }) else null,
                                        context = context
                                    )
                                }
                                }
                            }
                        }
                        else -> {
                            val isRemote = browserState.activeRemoteProfile != null
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(bottom = 72.dp),
                                modifier = Modifier.fillMaxSize().testTag("browser_list_view")
                            ) {
                                items(
                                    items = filteredItems,
                                    key = { it.uriOrPath },
                                    contentType = { if (it.isDirectory) "dir" else "file" }
                                ) { item ->
                                    FileItemRow(
                                        file = item,
                                        isSelected = item.uriOrPath in browserState.selectedUris,
                                        isBookmarked = item.uriOrPath in bookmarkedPaths,
                                        isReadingItem = item.uriOrPath in readingPaths,
                                        showThumbnails = settings.showThumbnails,
                                        showPdfThumbnails = settings.pdfThumbnailsEnabled,
                                        preserveThumbnailsInSelection = settings.preserveThumbnailsInSelection,
                                        showExtensions = settings.showFileExtensions,
                                        onClick = { onFileClick(item) },
                                        onLongClick = { onFileLongClick(item) },
                                        onRename = { renameTarget = item },
                                        onCopy = { onCopyItems(listOf(item), ClipboardMode.COPY) },
                                        onCut = { onCopyItems(listOf(item), ClipboardMode.CUT) },
                                        onDelete = {
                                            if (settings.confirmBeforeDelete) {
                                                deleteConfirmTargets = listOf(item)
                                            } else {
                                                val isSecondary = item.uriOrPath.startsWith("/storage/") && !item.uriOrPath.startsWith("/storage/emulated")
                                                onDeleteItems(listOf(item), settings.moveToTrashByDefault && !isSecondary)
                                            }
                                        },
                                        onToggleBookmark = { onToggleBookmark(item) },
                                        onToggleReading = onToggleReading?.let { toggle -> { toggle(item) } },
                                        onShare = { onShareItem(item) },
                                        onProperties = { onOpenProperties(item) },
                                        onDownloadRemote = if (isRemote) ({ onDownloadRemoteItem(item) }) else null,
                                        onOpenWith = if (onOpenWithExternal != null && (browserState.activeRemoteProfile == null)) ({ onOpenWithExternal(item) }) else null,
                                        onOpenAs = if (onOpenAs != null && browserState.activeRemoteProfile == null) ({ onOpenAs(item) }) else null,
                                        onQuickPreview = if (onQuickPreview != null) ({ onQuickPreview(item) }) else null,
                                        onOpenParentFolder = if ((browserState.currentDirectory == null || isRecursiveSearchActive) && onOpenParentFolder != null) ({ onOpenParentFolder(item) }) else null,
                                        onViewArchive = if (onViewArchive != null && (item.extension.lowercase() in setOf("zip", "tar", "gz", "xz", "7z", "jar", "apk", "tgz", "txz") || item.displayName.endsWith(".zip", ignoreCase = true) || item.displayName.endsWith(".tar", ignoreCase = true) || item.displayName.endsWith(".7z", ignoreCase = true))) ({ onViewArchive(item) }) else null,
                                        onPasswordProtect = if (onPasswordProtect != null && !isRemote && item.providerType == ProviderType.LOCAL) ({ onPasswordProtect(item) }) else null,
                                        onToggleNoMedia = if (onToggleNoMedia != null && !isRemote && item.providerType == ProviderType.LOCAL) ({ onToggleNoMedia(item) }) else null,
                                        folderCustomization = if (item.isDirectory) settings.folderCustomizations[FolderCustomizationCodec.normalizeKey(item.uriOrPath)] else null,
                                        onCustomizeFolder = if (onCustomizeFolder != null && item.isDirectory && !isRemote) ({ onCustomizeFolder(item) }) else null,
                                        showParentPath = browserState.currentDirectory == null || isRecursiveSearchActive,
                                        highlightQuery = browserState.searchQuery,
                                        context = context
                                    )
                                }
                            }
                        }
                    }
                    if (browserState.isRefreshing || pullToRefreshState.distanceFraction > 0.01f) {
                        PullToRefreshDefaults.Indicator(
                            state = pullToRefreshState,
                            isRefreshing = browserState.isRefreshing,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }
                }

                // Canonical Tablet Two-Pane Inspector Side Panel when wide and an item is selected
                if (isWideDualPane && singleSelectedItem != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .width(280.dp)
                            .fillMaxHeight()
                            .testTag("tablet_inspector_pane")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Inspector",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = singleSelectedItem.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = singleSelectedItem.mimeType,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider()
                            Text(
                                text = "Size: ${singleSelectedItem.formattedSize}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Permissions: ${singleSelectedItem.permissionsString}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Provider: ${singleSelectedItem.providerType.label}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            OutlinedButton(
                                onClick = { onOpenProperties(singleSelectedItem) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Full Hashes & Info")
                            }
                        }
                    }
                }
            }
        }

        // File Manager + Contextual Bottom Selection Toolbar (Copy, Move, Rename, Delete, Share, Compress, Photo Tools)
        if (browserState.isMultiSelectActive) {
            // Use the already-computed filteredItemsByUri map for O(1) lookup instead of O(n) filter
            val selectedItemsList = remember(browserState.items, browserState.selectedUris) {
                browserState.items.filter { it.uriOrPath in browserState.selectedUris }
            }
            val selectedPhotosList = remember(selectedItemsList) {
                selectedItemsList.filter { com.example.ui.components.isPhotoFileReference(it) }
            }
            val selectedAudioList = remember(selectedItemsList) {
                selectedItemsList.filter { com.example.core.media.isAudioFileReference(it) }
            }
            val selectedVideoList = remember(selectedItemsList) {
                selectedItemsList.filter { com.example.core.media.isVideoFileReference(it) }
            }
            val allSelectedAreAudio = selectedItemsList.size >= 2 && selectedAudioList.size == selectedItemsList.size
            val allSelectedAreVideo = selectedItemsList.size >= 2 && selectedVideoList.size == selectedItemsList.size
            val selectionSwipeAction = settings.selectionBarSwipeUpAction
            val densityForBar = androidx.compose.ui.platform.LocalDensity.current
            val barSwipeThresholdPx = with(densityForBar) { 32.dp.toPx() }
            val triggerSelectionSwipeUp: () -> Unit = {
                when (selectionSwipeAction) {
                    com.example.core.datastore.SelectionBarSwipeUpAction.PROPERTIES -> {
                        if (selectedItemsList.size == 1) {
                            onOpenProperties(selectedItemsList.first())
                        } else if (selectedItemsList.size > 1 && onOpenSelectionSummary != null) {
                            onOpenSelectionSummary(selectedItemsList)
                        }
                    }
                    com.example.core.datastore.SelectionBarSwipeUpAction.SHARE -> onShareItems(selectedItemsList)
                    com.example.core.datastore.SelectionBarSwipeUpAction.MOVE -> onCopyItems(selectedItemsList, ClipboardMode.CUT)
                    com.example.core.datastore.SelectionBarSwipeUpAction.COMPRESS -> showCompressDialog = true
                    com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED -> Unit
                }
            }
            val currentTriggerSelectionSwipeUp by rememberUpdatedState(triggerSelectionSwipeUp)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (selectionSwipeAction != com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED) {
                            Modifier.barSwipeUpGesture(currentTriggerSelectionSwipeUp)
                        } else Modifier
                    )
                    .testTag("bottom_selection_bar")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (selectionSwipeAction != com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .width(32.dp)
                                .height(3.dp)
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                    CircleShape
                                )
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                    if (allSelectedAreAudio && onOpenMultiAudioTools != null) {
                        BottomActionBarItem(
                            icon = Icons.Filled.AudioFile,
                            label = "Audio Tools",
                            testTag = "multiselect_audio_tools",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = { onOpenMultiAudioTools(selectedAudioList) }
                        )
                    } else if (allSelectedAreVideo && onOpenMultiVideoTools != null) {
                        BottomActionBarItem(
                            icon = Icons.Filled.VideoFile,
                            label = "Video Tools",
                            testTag = "multiselect_video_tools",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = { onOpenMultiVideoTools(selectedVideoList) }
                        )
                    } else if (selectedPhotosList.size >= 2 && onOpenMultiPhotoTools != null) {
                        BottomActionBarItem(
                            icon = Icons.Filled.AutoAwesome,
                            label = "Photo Tools",
                            testTag = "multiselect_photo_tools",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = { onOpenMultiPhotoTools(selectedPhotosList) }
                        )
                    }
                    if (selectedItemsList.size == 1) {
                        BottomActionBarItem(
                            icon = Icons.Filled.Info,
                            label = "Properties",
                            testTag = "multiselect_properties",
                            onClick = { onOpenProperties(selectedItemsList.first()) }
                        )
                    } else if (selectedItemsList.size > 1 && onOpenSelectionSummary != null) {
                        BottomActionBarItem(
                            icon = Icons.Filled.Info,
                            label = "Summary",
                            testTag = "multiselect_summary",
                            onClick = { onOpenSelectionSummary(selectedItemsList) }
                        )
                    }
                    BottomActionBarItem(
                        icon = Icons.Filled.ContentCopy,
                        label = "Copy",
                        testTag = "multiselect_copy",
                        onClick = { onCopyItems(selectedItemsList, ClipboardMode.COPY) }
                    )
                    BottomActionBarItem(
                        icon = Icons.Filled.ContentCut,
                        label = "Move",
                        testTag = "multiselect_cut",
                        onClick = { onCopyItems(selectedItemsList, ClipboardMode.CUT) }
                    )
                    if (selectedItemsList.size == 1) {
                        BottomActionBarItem(
                            icon = Icons.Filled.Edit,
                            label = "Rename",
                            testTag = "multiselect_rename",
                            onClick = { renameTarget = selectedItemsList.first() }
                        )
                    } else if (selectedItemsList.size > 1 && onBatchRenameSelected != null) {
                        BottomActionBarItem(
                            icon = Icons.Filled.Edit,
                            label = "Batch Rename",
                            testTag = "multiselect_batch_rename",
                            onClick = { showBatchRenameDialog = true }
                        )
                    }
                    BottomActionBarItem(
                        icon = Icons.Filled.Delete,
                        label = "Delete",
                        testTag = "multiselect_delete",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            if (settings.confirmBeforeDelete) {
                                deleteConfirmTargets = selectedItemsList
                            } else {
                                val hasSecondary = selectedItemsList.any { it.uriOrPath.startsWith("/storage/") && !it.uriOrPath.startsWith("/storage/emulated") }
                                onDeleteItems(selectedItemsList, settings.moveToTrashByDefault && !hasSecondary)
                            }
                        }
                    )
                    BottomActionBarItem(
                        icon = Icons.Filled.Share,
                        label = "Share",
                        testTag = "multiselect_share",
                        onClick = { onShareItems(selectedItemsList) }
                    )
                    BottomActionBarItem(
                        icon = Icons.Filled.FolderZip,
                        label = "Compress",
                        testTag = "multiselect_compress",
                        onClick = { showCompressDialog = true }
                    )
                    val allSelectedAreArchives = selectedItemsList.isNotEmpty() &&
                        selectedItemsList.all {
                            !it.isDirectory &&
                                it.extension.lowercase() in setOf(
                                    "zip", "7z", "tar", "gz", "tgz", "xz", "txz", "bz2", "tbz2", "jar", "apk"
                                )
                        }
                    if (allSelectedAreArchives && onExtractArchives != null) {
                        BottomActionBarItem(
                            icon = Icons.Filled.Unarchive,
                            label = "Extract",
                            testTag = "multiselect_extract",
                            tint = MaterialTheme.colorScheme.tertiary,
                            onClick = { showExtractDialog = true }
                        )
                    }
                    val localPasswordTargets = selectedItemsList.filter { item ->
                        item.providerType == ProviderType.LOCAL ||
                            !item.metadata["localBackingPath"].isNullOrBlank()
                    }
                    if (localPasswordTargets.isNotEmpty() && onBatchPasswordProtect != null) {
                        val lockedCount = localPasswordTargets.count { item ->
                            !item.isDirectory &&
                                item.extension.equals(
                                    com.example.core.security.FilePasswordEngine.LOCKED_EXTENSION,
                                    ignoreCase = true
                                )
                        }
                        val unlockedCount = localPasswordTargets.size - lockedCount
                        val (pwdIcon, pwdLabel) = when {
                            lockedCount > 0 && unlockedCount == 0 -> Icons.Filled.LockOpen to "Unlock"
                            lockedCount > 0 && unlockedCount > 0 -> Icons.Filled.Lock to "Lock / Unlock"
                            else -> Icons.Filled.Lock to "Lock"
                        }
                        BottomActionBarItem(
                            icon = pwdIcon,
                            label = pwdLabel,
                            testTag = "multiselect_password_protect",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = { onBatchPasswordProtect(localPasswordTargets) }
                        )
                    }
                    }
                }
            }
        }

        // File Manager + Persistent Bottom Clipboard Paste Bar
        if (clipboard.isNotEmpty && browserState.currentDirectory != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bottom_clipboard_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val clipCount = clipboard.items.size
                    Text(
                        text = "$clipCount ${if (clipCount == 1) "item" else "items"} ready to ${if (clipboard.mode == ClipboardMode.CUT) "move" else "copy"}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = onClearClipboard) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = onPasteHere,
                            modifier = Modifier.testTag("browser_paste_button")
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Paste Here")
                        }
                    }
                }
            }
        }

        // KDE Dolphin-Style Directory Summary Footer Bar
        val dirSummary = remember(filteredItems) {
            var folders = 0
            var files = 0
            var totalBytes = 0L
            for (item in filteredItems) {
                if (item.isDirectory) folders++ else {
                    files++
                    totalBytes += item.sizeBytes
                }
            }
            Triple(folders, files, totalBytes)
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("status_footer_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val folderSummary = when (dirSummary.first) {
                    0 -> null
                    1 -> "1 folder"
                    else -> "${dirSummary.first} folders"
                }
                val fileSummary = when (dirSummary.second) {
                    1 -> "1 file"
                    else -> "${dirSummary.second} files"
                }
                val totalSummary = listOfNotNull(folderSummary, fileSummary).joinToString(", ") + " • ${formatByteSize(dirSummary.third)}"
                Text(
                    text = totalSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                )
                Text(
                    text = "${browserState.currentSortField.label} (${if (browserState.currentSortOrder == SortOrder.ASCENDING) "↑" else "↓"})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }

    // Create Folder Dialog
    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create New Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.testTag("dialog_folder_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            onCreateFolder(folderName)
                            showNewFolderDialog = false
                        }
                    },
                    modifier = Modifier.testTag("dialog_confirm_create_folder")
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Create Text File Dialog
    if (showNewFileDialog) {
        var fileName by remember { mutableStateOf("note.txt") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create New Text File") },
            text = {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("File name (e.g. notes.md)") },
                    singleLine = true,
                    modifier = Modifier.testTag("dialog_file_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (fileName.isNotBlank()) {
                            onCreateTextFile(fileName, "")
                            showNewFileDialog = false
                        }
                    },
                    modifier = Modifier.testTag("dialog_confirm_create_file")
                ) {
                    Text("Save File")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Rename Dialog
    if (renameTarget != null) {
        val target = renameTarget!!
        var updatedName by remember(target) { mutableStateOf(target.displayName) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Item") },
            text = {
                OutlinedTextField(
                    value = updatedName,
                    onValueChange = { updatedName = it },
                    label = { Text("New name") },
                    singleLine = true,
                    modifier = Modifier.testTag("dialog_rename_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (updatedName.isNotBlank()) {
                            onRenameItem(target, updatedName)
                            renameTarget = null
                        }
                    }
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Batch Rename Dialog
    if (showBatchRenameDialog) {
        val renameTargets = browserState.items.filter {
            it.uriOrPath in browserState.selectedUris && !it.isDirectory
        }
        BatchRenameDialog(
            files = renameTargets,
            onDismiss = { showBatchRenameDialog = false },
            onApply = { base, start, pad, keepExt, newExt, replaceOriginal ->
                showBatchRenameDialog = false
                onBatchRenameSelected?.invoke(base, start, pad, keepExt, newExt, replaceOriginal)
            }
        )
    }

    // Extract Archives Dialog
    if (showExtractDialog) {
        val selectedArchives = browserState.items.filter { it.uriOrPath in browserState.selectedUris }
        ExtractArchivesDialog(
            archives = selectedArchives,
            defaultFolder = browserState.currentDirectory?.uriOrPath,
            onDismiss = { showExtractDialog = false },
            onExtract = { target ->
                showExtractDialog = false
                onExtractArchives?.invoke(selectedArchives, target)
            }
        )
    }

    // Compress Archive Dialog
    if (showCompressDialog) {
        var archiveBaseName by remember { mutableStateOf("Archive_${System.currentTimeMillis() / 1000}") }
        var selectedFormat by remember { mutableStateOf(ArchiveCreationFormat.ZIP) }
        var archivePassword by remember { mutableStateOf("") }
        var compressDestDir by remember {
            mutableStateOf(browserState.currentDirectory?.takeIf { it.providerType == ProviderType.LOCAL }?.let { File(it.uriOrPath) })
        }
        var compressConflict by remember { mutableStateOf(ConflictResolution.KEEP_BOTH) }
        var showCompressFolderPicker by remember { mutableStateOf(false) }
        val compressDirError = compressDestDir?.let {
            com.example.ui.components.validateWritableDestinationDir(it.absolutePath)
        }
        if (showCompressFolderPicker) {
            com.example.ui.components.LocalFolderPickerDialog(
                title = "Archive Destination",
                initialDirectory = compressDestDir,
                onSelect = { dir ->
                    compressDestDir = dir
                    showCompressFolderPicker = false
                },
                onDismiss = { showCompressFolderPicker = false }
            )
        }
        AlertDialog(
            onDismissRequest = { showCompressDialog = false },
            title = { Text("Create Archive") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = archiveBaseName,
                        onValueChange = { archiveBaseName = it },
                        label = { Text("Archive name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Format (7Z is extract-only on mobile):", style = MaterialTheme.typography.labelMedium)
                    ArchiveCreationFormat.entries.forEach { fmt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedFormat = fmt }
                                .padding(vertical = 2.dp)
                        ) {
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(fmt.label) }
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "To: ${compressDestDir?.absolutePath ?: "Current folder"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (compressDirError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showCompressFolderPicker = true }) { Text("Browse") }
                    }
                    if (compressDirError != null) {
                        Text(compressDirError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = compressConflict == ConflictResolution.KEEP_BOTH,
                            onClick = { compressConflict = ConflictResolution.KEEP_BOTH },
                            label = { Text("Rename") }
                        )
                        FilterChip(
                            selected = compressConflict == ConflictResolution.SKIP,
                            onClick = { compressConflict = ConflictResolution.SKIP },
                            label = { Text("Skip") }
                        )
                        FilterChip(
                            selected = compressConflict == ConflictResolution.OVERWRITE,
                            onClick = { compressConflict = ConflictResolution.OVERWRITE },
                            label = { Text("Overwrite") }
                        )
                    }
                    if (selectedFormat == ArchiveCreationFormat.ZIP) {
                        OutlinedTextField(
                            value = archivePassword,
                            onValueChange = { archivePassword = it },
                            label = { Text("Password (optional, AES-256)") },
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("compress_archive_password_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = archiveBaseName.trim().isNotEmpty() && compressDirError == null,
                    onClick = {
                        val pwd = archivePassword.takeIf { it.isNotEmpty() && selectedFormat == ArchiveCreationFormat.ZIP }
                        when {
                            onCompressSelectedWithOptions != null ->
                                onCompressSelectedWithOptions(archiveBaseName.trim(), selectedFormat, pwd, compressDestDir, compressConflict)
                            onCompressSelectedWithPassword != null ->
                                onCompressSelectedWithPassword(archiveBaseName.trim(), selectedFormat, pwd)
                            else -> onCompressSelected(archiveBaseName.trim(), selectedFormat)
                        }
                        showCompressDialog = false
                    }
                ) {
                    Text("Compress")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCompressDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Delete Confirmation Dialog
    if (deleteConfirmTargets != null) {
        val targets = deleteConfirmTargets!!
        val isAllLocalOrSaf = targets.all { it.providerType == ProviderType.LOCAL || it.providerType == ProviderType.SAF }
        val hasSecondaryOrRemote = targets.any {
            it.providerType != ProviderType.LOCAL && it.providerType != ProviderType.SAF ||
                (it.providerType == ProviderType.LOCAL && it.uriOrPath.startsWith("/storage/") && !it.uriOrPath.startsWith("/storage/emulated"))
        }
        var useTrash by remember(deleteConfirmTargets, settings.moveToTrashByDefault) {
            mutableStateOf(settings.moveToTrashByDefault && isAllLocalOrSaf && !hasSecondaryOrRemote)
        }
        val count = targets.size
        val totalSize = formatByteSize(targets.sumOf { it.sizeBytes })

        AlertDialog(
            onDismissRequest = { deleteConfirmTargets = null },
            icon = {
                Icon(
                    imageVector = if (useTrash) Icons.Filled.Delete else Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = if (useTrash) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = when {
                        useTrash && count == 1 -> "Move to Recycle Bin?"
                        useTrash -> "Move $count items to Recycle Bin?"
                        count == 1 -> "Delete \"${targets.first().displayName}\"?"
                        else -> "Delete $count items directly?"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = when {
                            useTrash && count == 1 -> "\"${targets.first().displayName}\" ($totalSize) will be moved to the Recycle Bin. You can restore it anytime."
                            useTrash -> "$count items ($totalSize) will be moved to the Recycle Bin. You can restore them anytime."
                            count == 1 -> "\"${targets.first().displayName}\" ($totalSize) will be deleted directly and permanently. This action cannot be undone."
                            else -> "$count items ($totalSize) will be deleted directly and permanently. This action cannot be undone."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hasSecondaryOrRemote) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Items on SD Card / USB storage skip Recycle Bin and are deleted directly.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    } else if (isAllLocalOrSaf) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (useTrash) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                if (useTrash) MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { useTrash = !useTrash }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = useTrash,
                                    onCheckedChange = { useTrash = it }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Move to Recycle Bin",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = if (useTrash) "Files can be recovered from Trash later" else "Skip Recycle Bin and delete directly (instant)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (useTrash) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItems(targets, useTrash)
                        deleteConfirmTargets = null
                    },
                    colors = if (useTrash) {
                        ButtonDefaults.buttonColors()
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    },
                    modifier = Modifier.testTag("dialog_confirm_delete")
                ) {
                    Text(if (useTrash) "Move to Trash" else "Delete Directly")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTargets = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun BottomActionBarItem(
    icon: ImageVector,
    label: String,
    testTag: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint
        )
    }
}

/**
 * Model representing an entry (direct file, explicit directory, or inferred folder)
 * inside a zip/archive for hierarchical or flat browsing.
 */
data class ArchiveVirtualItem(
    val entryPath: String,
    val displayName: String,
    val isDirectory: Boolean,
    val uncompressedSize: Long,
    val compressedSize: Long,
    val lastModifiedEpochMs: Long,
    val isSuspiciousPath: Boolean,
    val childCount: Int = 0,
    val originalEntry: ArchiveEntryItem? = null
)

fun resolveArchiveVirtualItems(
    entries: List<ArchiveEntryItem>,
    subPath: String,
    searchQuery: String,
    isFlatView: Boolean
): List<ArchiveVirtualItem> {
    if (searchQuery.isNotBlank()) {
        val q = searchQuery.trim().lowercase()
        return entries
            .filter { it.displayName.lowercase().contains(q) || it.entryPath.lowercase().contains(q) }
            .map { entry ->
                ArchiveVirtualItem(
                    entryPath = entry.entryPath,
                    displayName = entry.displayName.ifEmpty { entry.entryPath },
                    isDirectory = entry.isDirectory,
                    uncompressedSize = entry.uncompressedSize,
                    compressedSize = entry.compressedSize,
                    lastModifiedEpochMs = entry.lastModifiedEpochMs,
                    isSuspiciousPath = entry.isSuspiciousPath,
                    originalEntry = entry
                )
            }
            .sortedWith { a, b ->
                if (a.isDirectory != b.isDirectory) {
                    if (a.isDirectory) -1 else 1
                } else {
                    NaturalOrderComparator.compare(a.displayName, b.displayName)
                }
            }
    }

    if (isFlatView) {
        return entries.map { entry ->
            ArchiveVirtualItem(
                entryPath = entry.entryPath,
                displayName = entry.displayName.ifEmpty { entry.entryPath },
                isDirectory = entry.isDirectory,
                uncompressedSize = entry.uncompressedSize,
                compressedSize = entry.compressedSize,
                lastModifiedEpochMs = entry.lastModifiedEpochMs,
                isSuspiciousPath = entry.isSuspiciousPath,
                originalEntry = entry
            )
        }.sortedWith { a, b ->
            if (a.isDirectory != b.isDirectory) {
                if (a.isDirectory) -1 else 1
            } else {
                NaturalOrderComparator.compare(a.entryPath, b.entryPath)
            }
        }
    }

    // Hierarchical Folder Navigation
    val cleanSub = subPath.trim().trim('/')
    val prefix = if (cleanSub.isEmpty()) "" else "$cleanSub/"

    val folderChildrenCount = mutableMapOf<String, Int>()
    val folderMaxModified = mutableMapOf<String, Long>()
    val directFiles = mutableListOf<ArchiveVirtualItem>()
    val explicitFolders = mutableMapOf<String, ArchiveEntryItem>()

    for (entry in entries) {
        val cleanEntry = entry.entryPath.replace('\\', '/').trimStart('/')
        if (prefix.isNotEmpty() && !cleanEntry.startsWith(prefix)) {
            continue
        }
        val rel = if (prefix.isEmpty()) cleanEntry else cleanEntry.removePrefix(prefix)
        val trimmedRel = rel.trim('/')
        if (trimmedRel.isEmpty()) continue

        val slashIdx = trimmedRel.indexOf('/')
        if (slashIdx != -1) {
            val folderName = trimmedRel.substring(0, slashIdx)
            val fullFolderPath = if (prefix.isEmpty()) folderName else "$prefix$folderName"
            folderChildrenCount[fullFolderPath] = (folderChildrenCount[fullFolderPath] ?: 0) + 1
            if (entry.lastModifiedEpochMs > (folderMaxModified[fullFolderPath] ?: 0L)) {
                folderMaxModified[fullFolderPath] = entry.lastModifiedEpochMs
            }
        } else {
            if (entry.isDirectory) {
                val fullFolderPath = if (prefix.isEmpty()) trimmedRel else "$prefix$trimmedRel"
                explicitFolders[fullFolderPath] = entry
            } else {
                directFiles.add(
                    ArchiveVirtualItem(
                        entryPath = entry.entryPath,
                        displayName = entry.displayName.ifEmpty { trimmedRel },
                        isDirectory = false,
                        uncompressedSize = entry.uncompressedSize,
                        compressedSize = entry.compressedSize,
                        lastModifiedEpochMs = entry.lastModifiedEpochMs,
                        isSuspiciousPath = entry.isSuspiciousPath,
                        originalEntry = entry
                    )
                )
            }
        }
    }

    val allFolderPaths = (folderChildrenCount.keys + explicitFolders.keys).distinct()
    val folderItems = allFolderPaths.map { folderPath ->
        val folderName = folderPath.substringAfterLast('/')
        val explicit = explicitFolders[folderPath]
        ArchiveVirtualItem(
            entryPath = "$folderPath/",
            displayName = folderName,
            isDirectory = true,
            uncompressedSize = 0L,
            compressedSize = 0L,
            lastModifiedEpochMs = explicit?.lastModifiedEpochMs ?: (folderMaxModified[folderPath] ?: 0L),
            isSuspiciousPath = explicit?.isSuspiciousPath ?: false,
            childCount = folderChildrenCount[folderPath] ?: 0,
            originalEntry = explicit
        )
    }.sortedWith { a, b -> NaturalOrderComparator.compare(a.displayName, b.displayName) }

    val sortedFiles = directFiles.sortedWith { a, b -> NaturalOrderComparator.compare(a.displayName, b.displayName) }

    return folderItems + sortedFiles
}

fun getArchiveFileIcon(fileName: String): ImageVector {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
        in FileCategory.IMAGES.extensions -> Icons.Filled.Image
        in FileCategory.VIDEOS.extensions -> Icons.Filled.VideoFile
        in FileCategory.AUDIO.extensions -> Icons.Filled.AudioFile
        in FileCategory.DOCUMENTS.extensions -> {
            if (ext == "pdf") Icons.Filled.PictureAsPdf else Icons.Filled.Description
        }
        in setOf("kt", "java", "xml", "json", "py", "js", "ts", "html", "css", "c", "cpp", "h", "rs", "go", "sh", "yml", "yaml", "gradle") -> Icons.Filled.Code
        in FileCategory.ARCHIVES.extensions, "zip", "tar", "gz", "xz", "7z", "jar", "apk" -> Icons.Filled.FolderZip
        else -> Icons.Filled.Description
    }
}

@Composable
fun ArchiveEntryThumbnailBadge(
    archiveRef: FileReference,
    entryPath: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val thumbFile by produceState<java.io.File?>(initialValue = null, key1 = archiveRef.uriOrPath, key2 = entryPath) {
        value = withContext(Dispatchers.IO) {
            val file = java.io.File(archiveRef.uriOrPath)
            if (file.exists() && file.canRead()) {
                ArchiveEngine.getOrExtractEntryThumbnail(
                    archiveFile = file,
                    entryPath = entryPath,
                    cacheDir = context.cacheDir
                )
            } else null
        }
    }

    val thumb = thumbFile
    if (thumb != null && thumb.exists()) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(thumb)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(RoundedCornerShape(6.dp))
        )
    } else {
        Icon(
            imageVector = Icons.Filled.Image,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier
        )
    }
}

/**
 * Native Zip & Archive Viewer.
 * Allows instant inspection, breadcrumb navigation, search, and on-the-fly previewing
 * of individual files within any archive without decompressing the entire archive to storage.
 */
@Composable
fun NativeZipViewer(
    archiveRef: FileReference,
    entries: List<ArchiveEntryItem>,
    currentSubPath: String,
    onNavigateUp: () -> Unit,
    onOpenSubFolder: (String) -> Unit,
    onPreviewEntry: (ArchiveEntryItem) -> Unit,
    onExtractArchive: (FileReference, Set<String>?) -> Unit,
    onClose: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var isFlatView by remember { mutableStateOf(false) }

    val totalUncompressed = remember(entries) { entries.sumOf { it.uncompressedSize } }
    val archiveSize = archiveRef.sizeBytes
    val savingsPercent = remember(totalUncompressed, archiveSize) {
        if (totalUncompressed > archiveSize && totalUncompressed > 0L) {
            ((1.0 - archiveSize.toDouble() / totalUncompressed.toDouble()) * 100.0).toInt().coerceIn(0, 99)
        } else 0
    }

    val virtualItems = remember(entries, currentSubPath, searchQuery, isFlatView) {
        resolveArchiveVirtualItems(entries, currentSubPath, searchQuery, isFlatView)
    }

    val hasSuspiciousEntries = remember(entries) { entries.any { it.isSuspiciousPath } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("native_zip_viewer")
    ) {
        // 1. Archive Header & Summary Banner
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("zip_viewer_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to files",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.FolderZip,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = archiveRef.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("${formatPlural(entries.size, "item")} • ${formatByteSize(archiveSize)}")
                                    if (savingsPercent > 0) {
                                        append(" • $savingsPercent% compressed")
                                    }
                                    if (totalUncompressed > 0) {
                                        append(" (raw: ${formatByteSize(totalUncompressed)})")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onExtractArchive(archiveRef, null) },
                        modifier = Modifier.testTag("extract_all_archive_button")
                    ) {
                        Icon(Icons.Filled.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Extract All")
                    }
                }

                // Security & Protection Badge
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (hasSuspiciousEntries) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = if (hasSuspiciousEntries) Icons.Filled.Warning else Icons.Filled.Security,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = if (hasSuspiciousEntries) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (hasSuspiciousEntries) "Zip-Slip Traversal Blocked" else "Zip-Slip Guard Active • Safe Inspection",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (hasSuspiciousEntries) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // 2. Breadcrumbs Bar (when in folder hierarchy view)
        if (!isFlatView && searchQuery.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Archive Root crumb
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onOpenSubFolder("") }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderZip,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (currentSubPath.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Root",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (currentSubPath.isEmpty()) FontWeight.Bold else FontWeight.Normal,
                            color = if (currentSubPath.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val segments = currentSubPath.trim('/').split('/').filter { it.isNotEmpty() }
                    var accumulated = ""
                    segments.forEachIndexed { index, seg ->
                        accumulated = if (accumulated.isEmpty()) seg else "$accumulated/$seg"
                        val isLast = index == segments.size - 1
                        val pathForSeg = accumulated
                        Text(
                            text = "/",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        Text(
                            text = seg,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                            color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onOpenSubFolder(pathForSeg) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // 3. Search and Flat/Folder View Mode Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search inside archive...", style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("zip_search_input")
            )
            IconButton(
                onClick = { isFlatView = !isFlatView },
                modifier = Modifier
                    .size(44.dp)
                    .testTag("zip_toggle_flat_view")
            ) {
                Icon(
                    imageVector = if (isFlatView) Icons.Filled.Folder else Icons.AutoMirrored.Filled.ViewList,
                    contentDescription = if (isFlatView) "Switch to Folder View" else "Switch to Flat View",
                    tint = if (isFlatView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider()

        // 4. Archive Entry List
        val showParentRow = !isFlatView && currentSubPath.isNotEmpty() && searchQuery.isEmpty()

        if (virtualItems.isEmpty() && !showParentRow) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (searchQuery.isNotEmpty()) "No entries match '$searchQuery'" else "This folder is empty",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val zipListState = rememberSaveable(
                archiveRef.uriOrPath,
                currentSubPath,
                saver = LazyListState.Saver
            ) {
                LazyListState()
            }
            LazyColumn(
                state = zipListState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("zip_entry_list")
            ) {
                // Parent ".." row when nested
                if (showParentRow) {
                    item(key = "archive_parent_dir") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val current = currentSubPath.trim('/')
                                    val lastSlash = current.lastIndexOf('/')
                                    val parent = if (lastSlash != -1) current.substring(0, lastSlash) else ""
                                    onOpenSubFolder(parent)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Go up",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = ".. (Parent directory)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider()
                    }
                }

                items(
                    items = virtualItems,
                    key = { it.entryPath },
                    contentType = { if (it.isDirectory) "dir" else "file" }
                ) { item ->
                    val isSuspicious = item.isSuspiciousPath
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSuspicious) {
                                if (item.isDirectory) {
                                    onOpenSubFolder(item.entryPath.trimEnd('/'))
                                } else {
                                    val entryToPreview = item.originalEntry ?: ArchiveEntryItem(
                                        entryPath = item.entryPath,
                                        displayName = item.displayName,
                                        isDirectory = false,
                                        uncompressedSize = item.uncompressedSize,
                                        compressedSize = item.compressedSize,
                                        lastModifiedEpochMs = item.lastModifiedEpochMs,
                                        isSuspiciousPath = false
                                    )
                                    onPreviewEntry(entryToPreview)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ext = item.displayName.substringAfterLast('.', "").lowercase()
                            val isImageEntry = !item.isDirectory && !isSuspicious && ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")
                            if (isImageEntry) {
                                ArchiveEntryThumbnailBadge(
                                    archiveRef = archiveRef,
                                    entryPath = item.entryPath,
                                    modifier = Modifier.size(32.dp)
                                )
                            } else {
                                val icon = when {
                                    isSuspicious -> Icons.Filled.Warning
                                    item.isDirectory -> Icons.Filled.Folder
                                    else -> getArchiveFileIcon(item.displayName)
                                }
                                val iconTint = when {
                                    isSuspicious -> MaterialTheme.colorScheme.error
                                    item.isDirectory -> FolderAmber
                                    else -> MaterialTheme.colorScheme.primary
                                }

                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = iconTint,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isFlatView || searchQuery.isNotEmpty()) item.entryPath else item.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (item.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSuspicious) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        item.isDirectory -> formatPlural(item.childCount, "item")
                                        item.compressedSize > 0 -> "${formatByteSize(item.uncompressedSize)} • compressed: ${formatByteSize(item.compressedSize)}"
                                        else -> formatByteSize(item.uncompressedSize)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Action Buttons on Right
                        if (isSuspicious) {
                            Text(
                                text = "BLOCKED",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!item.isDirectory) {
                                    // Direct Preview Button
                                    IconButton(
                                        onClick = {
                                            val entryToPreview = item.originalEntry ?: ArchiveEntryItem(
                                                entryPath = item.entryPath,
                                                displayName = item.displayName,
                                                isDirectory = false,
                                                uncompressedSize = item.uncompressedSize,
                                                compressedSize = item.compressedSize,
                                                lastModifiedEpochMs = item.lastModifiedEpochMs,
                                                isSuspiciousPath = false
                                            )
                                            onPreviewEntry(entryToPreview)
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Visibility,
                                            contentDescription = "Preview file",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                // Single-file / Single-folder extract button
                                IconButton(
                                    onClick = { onExtractArchive(archiveRef, setOf(item.entryPath)) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Unarchive,
                                        contentDescription = "Extract entry",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}



@Composable
private fun ExtractArchivesDialog(
    archives: List<FileReference>,
    defaultFolder: String?,
    onDismiss: () -> Unit,
    onExtract: (String?) -> Unit
) {
    var useCustomFolder by remember { mutableStateOf(false) }
    var customFolder by remember { mutableStateOf(defaultFolder.orEmpty()) }
    var showFolderPicker by remember { mutableStateOf(false) }
    val folderError = if (useCustomFolder) {
        com.example.ui.components.validateWritableDestinationDir(customFolder)
    } else null

    if (showFolderPicker) {
        com.example.ui.components.LocalFolderPickerDialog(
            title = "Extract Destination",
            initialDirectory = File(customFolder.trim()).takeIf { customFolder.isNotBlank() },
            onSelect = { dir ->
                customFolder = dir.absolutePath
                useCustomFolder = true
                showFolderPicker = false
            },
            onDismiss = { showFolderPicker = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extract ${formatPlural(archives.size, "archive")}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Each archive is extracted into its own <name>_extracted folder unless you choose a destination.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useCustomFolder,
                        onClick = { useCustomFolder = false },
                        label = { Text("Next to archive") }
                    )
                    FilterChip(
                        selected = useCustomFolder,
                        onClick = { useCustomFolder = true },
                        label = { Text("Custom folder") }
                    )
                }
                if (useCustomFolder) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = customFolder,
                            onValueChange = { customFolder = it },
                            label = { Text("Destination folder") },
                            isError = folderError != null,
                            supportingText = folderError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showFolderPicker = true }) { Text("Browse") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !useCustomFolder || folderError == null,
                onClick = { onExtract(if (useCustomFolder) customFolder.trim() else null) }
            ) { Text("Extract") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
@Composable
private fun BatchRenameDialog(
    files: List<FileReference>,
    onDismiss: () -> Unit,
    onApply: (String, Int, Int, Boolean, String?, Boolean) -> Unit
) {
    var baseName by remember { mutableStateOf(files.firstOrNull()?.displayName?.substringBeforeLast('.') ?: "file") }
    var startNumber by remember { mutableStateOf("1") }
    var padding by remember { mutableStateOf("2") }
    var keepExtension by remember { mutableStateOf(true) }
    var newExtension by remember { mutableStateOf("") }
    var replaceOriginal by remember { mutableStateOf(true) }

    val preview = remember(files, baseName, startNumber, padding, keepExtension, newExtension) {
        val start = startNumber.toIntOrNull() ?: 1
        val pad = (padding.toIntOrNull() ?: 2).coerceIn(1, 6)
        files.take(4).mapIndexed { index, file ->
            val ext = if (keepExtension) file.extension else newExtension.trim().removePrefix(".")
            val numbered = "${baseName.trim().ifBlank { "file" }}${(start + index).toString().padStart(pad, '0')}"
            val targetName = if (ext.isBlank()) numbered else "$numbered.$ext"
            val parent = file.parentUriOrPath?.let { File(it) }
            val collides = parent != null && File(parent, targetName).exists() &&
                !targetName.equals(file.displayName, ignoreCase = false)
            "${file.displayName} → $targetName" + if (collides) " (exists)" else ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Batch Rename ${files.size} Files") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = baseName,
                    onValueChange = { baseName = it },
                    label = { Text("Base name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startNumber,
                        onValueChange = { startNumber = it.filter(Char::isDigit) },
                        label = { Text("Start") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = padding,
                        onValueChange = { padding = it.filter(Char::isDigit) },
                        label = { Text("Padding") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = keepExtension, onCheckedChange = { keepExtension = it })
                    Text("Keep original extension", style = MaterialTheme.typography.bodyMedium)
                }
                if (!keepExtension) {
                    OutlinedTextField(
                        value = newExtension,
                        onValueChange = { newExtension = it },
                        label = { Text("New extension (e.g. jpg)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = replaceOriginal, onCheckedChange = { replaceOriginal = it })
                    Text("Replace original files", style = MaterialTheme.typography.bodyMedium)
                }
                if (!replaceOriginal) {
                    Text(
                        "Originals are kept; renamed copies are created next to them.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider()
                Text("Preview", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                preview.forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (files.size > preview.size) {
                    Text(
                        "…and ${files.size - preview.size} more",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(
                        baseName,
                        startNumber.toIntOrNull() ?: 1,
                        (padding.toIntOrNull() ?: 2).coerceIn(1, 6),
                        keepExtension,
                        if (keepExtension) null else newExtension.trim().removePrefix("."),
                        replaceOriginal
                    )
                }
            ) { Text("Rename") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}