package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.core.archive.ArchiveCreationFormat
import com.example.core.model.ConflictResolution
import com.example.core.model.formatPlural
import com.example.ui.components.barSwipeUpGesture
import com.example.core.apps.AppApkExportProgress
import com.example.core.database.BookmarkEntity
import com.example.core.database.TrashItemEntity
import com.example.core.datastore.AppSettingsState
import com.example.core.filesystem.ClipboardMode
import com.example.core.filesystem.ClipboardState
import com.example.core.filesystem.FileSortAndFilterEngine
import com.example.core.model.FileCategory
import com.example.core.model.FileModifiedRangeBucket
import com.example.core.model.FileReference
import com.example.core.model.FileSizeRangeBucket
import com.example.core.model.InstalledAppInfo
import com.example.core.model.ProviderType
import com.example.ui.components.FileIconBadge
import com.example.core.model.SortField
import com.example.core.model.SortOrder
import com.example.core.model.StorageAnalysisReport
import com.example.core.model.StorageVolumeInfo
import com.example.core.model.formatByteSize
import com.example.ui.components.AppIcon
import com.example.ui.components.DiskUsageBreakdownChartCard
import com.example.ui.components.FileItemRow
import com.example.ui.theme.ApkGreen
import com.example.ui.theme.FolderAmber
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Interactive Visual Storage Analyzer with Canvas ring chart, category breakdown,
 * largest files, largest directories drill-down, extension distribution, SHA-256 Duplicate Finder,
 * and full file management actions (Copy, Cut/Move, Rename, Delete, Share, Bookmark, Compress,
 * Open Containing Folder, Open With, Quick Preview, Properties & Hashes, and Multi-Selection).
 */
@Composable
fun StorageAnalysisScreen(
    report: StorageAnalysisReport?,
    isScanning: Boolean,
    progressText: String,
    onRefreshScan: (File?) -> Unit,
    onCancelScan: () -> Unit,
    onOpenFileOrDirectory: (FileReference) -> Unit,
    onDeleteDuplicateFile: (FileReference) -> Unit,
    settings: AppSettingsState = AppSettingsState(),
    bookmarks: List<BookmarkEntity> = emptyList(),
    clipboard: ClipboardState = ClipboardState(),
    onRenameItem: (FileReference, String) -> Unit = { _, _ -> },
    onCopyItems: (List<FileReference>, ClipboardMode) -> Unit = { _, _ -> },
    onClearClipboard: () -> Unit = {},
    onNavigateToStorageForPaste: () -> Unit = {},
    onDeleteItems: (List<FileReference>, Boolean) -> Unit = { items, _ ->
        items.forEach(onDeleteDuplicateFile)
    },
    onToggleBookmark: (FileReference) -> Unit = {},
    onShareItem: (FileReference) -> Unit = {},
    onShareItems: (List<FileReference>) -> Unit = { list -> list.firstOrNull()?.let(onShareItem) },
    onOpenProperties: (FileReference) -> Unit = {},
    onOpenParentFolder: (FileReference) -> Unit = {},
    onOpenWithExternal: ((FileReference) -> Unit)? = null,
    onOpenAs: ((FileReference) -> Unit)? = null,
    onOpenSelectionSummary: ((List<FileReference>) -> Unit)? = null,
    onQuickPreview: ((FileReference) -> Unit)? = null,
    onCompressItems: (List<FileReference>, String, ArchiveCreationFormat) -> Unit = { _, _, _ -> },
    onOpenMultiPhotoTools: ((List<FileReference>) -> Unit)? = null,
    volumes: List<StorageVolumeInfo> = emptyList(),
    activeRootPath: String? = null
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Largest Files", "Largest Folders", "Duplicates")

    // Local sorting, search, and breakdown filter state for Storage Analyzer results
    var sortField by remember { mutableStateOf(SortField.SIZE) }
    var sortOrder by remember { mutableStateOf(SortOrder.DESCENDING) }
    var searchQuery by remember { mutableStateOf("") }
    var activeCategoryNameFilter by remember { mutableStateOf<String?>(null) }
    var activeSizeRangeFilter by remember { mutableStateOf<FileSizeRangeBucket?>(null) }
    var activeModifiedRangeFilter by remember { mutableStateOf<FileModifiedRangeBucket?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    // Multi-selection & Action Dialog states inside Storage Analyzer
    var selectedUris by remember(report) { mutableStateOf<Set<String>>(emptySet()) }
    var renameTarget by remember { mutableStateOf<FileReference?>(null) }
    var deleteConfirmTargets by remember { mutableStateOf<List<FileReference>?>(null) }
    var compressTargets by remember { mutableStateOf<List<FileReference>?>(null) }

    val bookmarkedPaths = remember(bookmarks) { bookmarks.map { it.uriOrPath }.toHashSet() }
    val isMultiSelectActive = selectedUris.isNotEmpty()

    // Compute sorted & filtered lists for Largest Files & Largest Folders
    val sortedLargestFiles = remember(
        report?.largestFiles,
        report?.scannedAtMs,
        sortField,
        sortOrder,
        searchQuery,
        activeCategoryNameFilter,
        activeSizeRangeFilter,
        activeModifiedRangeFilter
    ) {
        val raw = report?.largestFiles.orEmpty()
        val scanRefMs = report?.scannedAtMs ?: System.currentTimeMillis()
        val filtered = raw.filter { file ->
            val matchesQuery = searchQuery.isBlank() ||
                file.displayName.contains(searchQuery.trim(), ignoreCase = true) ||
                file.uriOrPath.contains(searchQuery.trim(), ignoreCase = true)
            val matchesCategory = activeCategoryNameFilter == null ||
                (FileCategory.categorize(file)?.title ?: "Other").equals(activeCategoryNameFilter, ignoreCase = true)
            val matchesSize = activeSizeRangeFilter == null ||
                activeSizeRangeFilter!!.matches(file.sizeBytes)
            val matchesDate = activeModifiedRangeFilter == null ||
                FileModifiedRangeBucket.classify(file.lastModifiedEpochMs, scanRefMs) == activeModifiedRangeFilter
            matchesQuery && matchesCategory && matchesSize && matchesDate
        }
        FileSortAndFilterEngine.sortFiles(filtered, sortField, sortOrder)
    }

    val sortedLargestDirs = remember(
        report?.largestDirectories,
        sortField,
        sortOrder,
        searchQuery
    ) {
        val rawDirs = report?.largestDirectories.orEmpty().map { (dirRef, totalSize) ->
            if (dirRef.sizeBytes == totalSize) dirRef else dirRef.copy(sizeBytes = totalSize)
        }
        val filtered = if (searchQuery.isBlank()) {
            rawDirs
        } else {
            val q = searchQuery.trim()
            rawDirs.filter {
                it.displayName.contains(q, ignoreCase = true) ||
                    it.uriOrPath.contains(q, ignoreCase = true)
            }
        }
        FileSortAndFilterEngine.sortFiles(filtered, sortField, sortOrder)
    }

    val filteredDuplicateGroups = remember(report?.duplicateGroups, searchQuery) {
        val rawGroups = report?.duplicateGroups.orEmpty()
        if (searchQuery.isBlank()) {
            rawGroups
        } else {
            val q = searchQuery.trim()
            rawGroups.filter { group ->
                group.files.any {
                    it.displayName.contains(q, ignoreCase = true) ||
                        it.uriOrPath.contains(q, ignoreCase = true)
                }
            }
        }
    }

    // Lookup map for all items in the report so multi-select actions work across tabs
    val allSelectableByUri = remember(report) {
        val map = LinkedHashMap<String, FileReference>()
        report?.largestFiles?.forEach { map[it.uriOrPath] = it }
        report?.largestDirectories?.forEach { (dir, size) ->
            map[dir.uriOrPath] = dir.copy(sizeBytes = size)
        }
        report?.duplicateGroups?.forEach { grp ->
            grp.files.forEach { map[it.uriOrPath] = it }
        }
        map
    }

    val selectedItemsList = remember(selectedUris, allSelectableByUri) {
        selectedUris.mapNotNull { allSelectableByUri[it] }
    }

    fun toggleSelect(item: FileReference) {
        val next = selectedUris.toMutableSet()
        if (!next.add(item.uriOrPath)) {
            next.remove(item.uriOrPath)
        }
        selectedUris = next
    }

    fun selectAllInCurrentTab() {
        val tabUris = when (selectedTab) {
            1 -> sortedLargestFiles.map { it.uriOrPath }.toSet()
            2 -> sortedLargestDirs.map { it.uriOrPath }.toSet()
            3 -> filteredDuplicateGroups.flatMap { grp -> grp.files.drop(1).map { it.uriOrPath } }.toSet()
            else -> emptySet()
        }
        selectedUris = selectedUris + tabUris
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("storage_analysis_screen")
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Storage Analyzer", style = MaterialTheme.typography.titleLarge)
                if (report != null) {
                    Text(
                        text = "${formatPlural(report.scannedFilesCount, "file")} across ${formatPlural(report.scannedDirectoriesCount, "folder")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isScanning) {
                OutlinedButton(onClick = onCancelScan) {
                    Text("Cancel Scan")
                }
            } else {
                Button(
                    onClick = {
                        selectedUris = emptySet()
                        onRefreshScan(null)
                    },
                    modifier = Modifier.testTag("analyzer_rescan_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rescan")
                }
            }
        }

        // Storage selector: analyze internal storage, SD card, USB OTG or any other mounted volume.
        val selectableVolumes = remember(volumes) {
            volumes.filter { it.rootReference.providerType == ProviderType.LOCAL && !it.isSafGrantRevoked }
        }
        if (selectableVolumes.isNotEmpty()) {
            var showVolumeMenu by remember { mutableStateOf(false) }
            val currentRoot = activeRootPath ?: report?.rootPath
            val activeVolume = selectableVolumes.firstOrNull { it.rootReference.uriOrPath == currentRoot }
                ?: selectableVolumes.first()
            Box(modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                OutlinedButton(
                    onClick = { showVolumeMenu = true },
                    modifier = Modifier.testTag("analyzer_storage_selector")
                ) {
                    Icon(
                        if (activeVolume.isRemovable) Icons.Filled.SdStorage else Icons.Filled.Storage,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Storage: ${activeVolume.title}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose storage")
                }
                DropdownMenu(expanded = showVolumeMenu, onDismissRequest = { showVolumeMenu = false }) {
                    selectableVolumes.forEach { vol ->
                        val isActive = vol.rootReference.uriOrPath == activeVolume.rootReference.uriOrPath
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(vol.title, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal)
                                    Text(
                                        text = "${formatByteSize(vol.usedBytes)} used of ${formatByteSize(vol.totalBytes)} • ${vol.subtitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    if (vol.isRemovable) Icons.Filled.SdStorage else Icons.Filled.Storage,
                                    contentDescription = null
                                )
                            },
                            trailingIcon = {
                                if (isActive) Icon(Icons.Filled.Check, contentDescription = "Selected")
                            },
                            onClick = {
                                showVolumeMenu = false
                                selectedUris = emptySet()
                                onRefreshScan(File(vol.rootReference.uriOrPath))
                            }
                        )
                    }
                }
            }
        }

        // Sub-navigation tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { idx, label ->
                val tabTag = when (idx) {
                    0 -> "analyzer_tab_overview"
                    1 -> "analyzer_tab_largest_files"
                    2 -> "analyzer_tab_largest_folders"
                    else -> "analyzer_tab_duplicates"
                }
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(label) },
                    modifier = Modifier.testTag(tabTag)
                )
            }
            if (activeCategoryNameFilter != null && selectedTab == 1) {
                FilterChip(
                    selected = true,
                    onClick = { activeCategoryNameFilter = null },
                    trailingIcon = {
                        Icon(Icons.Filled.Close, contentDescription = "Clear category filter", modifier = Modifier.size(14.dp))
                    },
                    label = { Text("Category: $activeCategoryNameFilter") }
                )
            }
            if (activeSizeRangeFilter != null && selectedTab == 1) {
                FilterChip(
                    selected = true,
                    onClick = { activeSizeRangeFilter = null },
                    trailingIcon = {
                        Icon(Icons.Filled.Close, contentDescription = "Clear size filter", modifier = Modifier.size(14.dp))
                    },
                    label = { Text("Size: ${activeSizeRangeFilter!!.displayLabel}") }
                )
            }
            if (activeModifiedRangeFilter != null && selectedTab == 1) {
                FilterChip(
                    selected = true,
                    onClick = { activeModifiedRangeFilter = null },
                    trailingIcon = {
                        Icon(Icons.Filled.Close, contentDescription = "Clear date filter", modifier = Modifier.size(14.dp))
                    },
                    label = { Text("Modified: ${activeModifiedRangeFilter!!.displayLabel}") }
                )
            }
        }

        // Search & Sort Controls (shown on Largest Files, Largest Folders, and Duplicates tabs)
        if (!isScanning && report != null && selectedTab in 1..3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = when (selectedTab) {
                                1 -> "Filter largest files..."
                                2 -> "Filter largest folders..."
                                else -> "Filter duplicate files..."
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("analyzer_search_input")
                )

                if (selectedTab in 1..2) {
                    Box {
                        OutlinedButton(
                            onClick = { showSortMenu = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("analyzer_sort_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${sortField.label} ${if (sortOrder == SortOrder.ASCENDING) "↑" else "↓"}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            SortField.entries.forEach { field ->
                                DropdownMenuItem(
                                    text = {
                                        val active = sortField == field
                                        Text(
                                            text = if (active) "✓ Sort by ${field.label}" else "Sort by ${field.label}",
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        showSortMenu = false
                                        sortField = field
                                    }
                                )
                            }
                            HorizontalDivider()
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        val active = sortOrder == order
                                        Text(
                                            text = if (active) "✓ ${order.label}" else order.label,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        showSortMenu = false
                                        sortOrder = order
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Multi-Selection Top Header Strip
        if (isMultiSelectActive) {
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
                        IconButton(onClick = { selectedUris = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                        }
                        val count = selectedUris.size
                        Text(
                            text = "$count ${if (count == 1) "item" else "items"} selected (${formatByteSize(selectedItemsList.sumOf { it.sizeBytes })})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (selectedTab in 1..3) {
                        TextButton(
                            onClick = { selectAllInCurrentTab() },
                            modifier = Modifier.testTag("analyzer_select_all_button")
                        ) {
                            Icon(Icons.Filled.SelectAll, contentDescription = "Select all", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (selectedTab == 3) "Select All Copies" else "Select All")
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))

        if (isScanning) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text(progressText, style = MaterialTheme.typography.bodyMedium)
                }
            }
            return
        }

        if (report == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Button(onClick = { onRefreshScan(null) }) {
                    Text("Start Storage Analysis")
                }
            }
            return
        }

        // Main Tab Content
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> StorageOverviewTab(
                    report = report,
                    onCategoryClick = { categoryName ->
                        activeCategoryNameFilter = categoryName
                        activeSizeRangeFilter = null
                        activeModifiedRangeFilter = null
                        selectedTab = 1
                    },
                    onSizeRangeClick = { sizeRange ->
                        activeCategoryNameFilter = null
                        activeSizeRangeFilter = sizeRange
                        activeModifiedRangeFilter = null
                        selectedTab = 1
                    },
                    onModifiedRangeClick = { modifiedRange ->
                        activeCategoryNameFilter = null
                        activeSizeRangeFilter = null
                        activeModifiedRangeFilter = modifiedRange
                        selectedTab = 1
                    }
                )
                1 -> LargestFilesTab(
                    files = sortedLargestFiles,
                    selectedUris = selectedUris,
                    bookmarkedPaths = bookmarkedPaths,
                    settings = settings,
                    onItemClick = { item ->
                        if (isMultiSelectActive) {
                            toggleSelect(item)
                        } else {
                            onOpenFileOrDirectory(item)
                        }
                    },
                    onItemLongClick = { item -> toggleSelect(item) },
                    onRename = { renameTarget = it },
                    onCopy = { item -> onCopyItems(listOf(item), ClipboardMode.COPY) },
                    onCut = { item -> onCopyItems(listOf(item), ClipboardMode.CUT) },
                    onDelete = { item ->
                        if (settings.confirmBeforeDelete) {
                            deleteConfirmTargets = listOf(item)
                        } else {
                            val isSecondary = item.uriOrPath.startsWith("/storage/") && !item.uriOrPath.startsWith("/storage/emulated")
                            onDeleteItems(listOf(item), settings.moveToTrashByDefault && !isSecondary)
                        }
                    },
                    onToggleBookmark = onToggleBookmark,
                    onShare = onShareItem,
                    onProperties = onOpenProperties,
                    onOpenParentFolder = onOpenParentFolder,
                    onOpenWith = onOpenWithExternal,
                    onOpenAs = onOpenAs,
                    onQuickPreview = onQuickPreview,
                    onCompress = { item -> compressTargets = listOf(item) }
                )
                2 -> LargestDirectoriesTab(
                    directories = sortedLargestDirs,
                    selectedUris = selectedUris,
                    bookmarkedPaths = bookmarkedPaths,
                    settings = settings,
                    onItemClick = { dirRef ->
                        if (isMultiSelectActive) {
                            toggleSelect(dirRef)
                        } else {
                            onOpenFileOrDirectory(dirRef)
                        }
                    },
                    onItemLongClick = { dirRef -> toggleSelect(dirRef) },
                    onDrillDown = { dirRef ->
                        selectedUris = emptySet()
                        onRefreshScan(File(dirRef.uriOrPath))
                        selectedTab = 0
                    },
                    onRename = { renameTarget = it },
                    onCopy = { dirRef -> onCopyItems(listOf(dirRef), ClipboardMode.COPY) },
                    onCut = { dirRef -> onCopyItems(listOf(dirRef), ClipboardMode.CUT) },
                    onDelete = { dirRef ->
                        if (settings.confirmBeforeDelete) {
                            deleteConfirmTargets = listOf(dirRef)
                        } else {
                            val isSecondary = dirRef.uriOrPath.startsWith("/storage/") && !dirRef.uriOrPath.startsWith("/storage/emulated")
                            onDeleteItems(listOf(dirRef), settings.moveToTrashByDefault && !isSecondary)
                        }
                    },
                    onToggleBookmark = onToggleBookmark,
                    onShare = onShareItem,
                    onProperties = onOpenProperties,
                    onOpenParentFolder = onOpenParentFolder,
                    onCompress = { dirRef -> compressTargets = listOf(dirRef) }
                )
                3 -> DuplicateFilesTab(
                    groups = filteredDuplicateGroups,
                    selectedUris = selectedUris,
                    bookmarkedPaths = bookmarkedPaths,
                    settings = settings,
                    onItemClick = { fileRef ->
                        if (isMultiSelectActive) {
                            toggleSelect(fileRef)
                        } else {
                            onOpenFileOrDirectory(fileRef)
                        }
                    },
                    onItemLongClick = { fileRef -> toggleSelect(fileRef) },
                    onSelectRedundantInGroup = { groupFiles ->
                        selectedUris = selectedUris + groupFiles.drop(1).map { it.uriOrPath }
                    },
                    onSelectAllCopies = {
                        val allCopies = filteredDuplicateGroups.flatMap { grp -> grp.files.drop(1).map { it.uriOrPath } }.toSet()
                        selectedUris = selectedUris + allCopies
                    },
                    onRename = { renameTarget = it },
                    onCopy = { fileRef -> onCopyItems(listOf(fileRef), ClipboardMode.COPY) },
                    onCut = { fileRef -> onCopyItems(listOf(fileRef), ClipboardMode.CUT) },
                    onDelete = { fileRef ->
                        if (settings.confirmBeforeDelete) {
                            deleteConfirmTargets = listOf(fileRef)
                        } else {
                            val isSecondary = fileRef.uriOrPath.startsWith("/storage/") && !fileRef.uriOrPath.startsWith("/storage/emulated")
                            onDeleteItems(listOf(fileRef), settings.moveToTrashByDefault && !isSecondary)
                        }
                    },
                    onToggleBookmark = onToggleBookmark,
                    onShare = onShareItem,
                    onProperties = onOpenProperties,
                    onOpenParentFolder = onOpenParentFolder,
                    onOpenWith = onOpenWithExternal,
                    onOpenAs = onOpenAs,
                    onQuickPreview = onQuickPreview,
                    onCompress = { fileRef -> compressTargets = listOf(fileRef) }
                )
            }
        }

        // Contextual Bottom Selection Toolbar (Photo Tools, Copy, Move, Rename, Delete, Share, Compress, Info)
        if (isMultiSelectActive && selectedItemsList.isNotEmpty()) {
            val selectedPhotosList = remember(selectedItemsList) {
                selectedItemsList.filter { com.example.ui.components.isPhotoFileReference(it) }
            }
            val analyzerSwipeAction = settings.selectionBarSwipeUpAction
            val triggerAnalyzerSwipeUp: () -> Unit = {
                when (analyzerSwipeAction) {
                    com.example.core.datastore.SelectionBarSwipeUpAction.PROPERTIES -> {
                        if (selectedItemsList.size == 1) onOpenProperties(selectedItemsList.first())
                        else onOpenSelectionSummary?.invoke(selectedItemsList)
                    }
                    com.example.core.datastore.SelectionBarSwipeUpAction.SHARE -> onShareItems(selectedItemsList)
                    com.example.core.datastore.SelectionBarSwipeUpAction.MOVE -> {
                        onCopyItems(selectedItemsList, ClipboardMode.CUT)
                        selectedUris = emptySet()
                    }
                    com.example.core.datastore.SelectionBarSwipeUpAction.COMPRESS -> compressTargets = selectedItemsList
                    com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED -> Unit
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (analyzerSwipeAction != com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED) {
                            Modifier.barSwipeUpGesture(triggerAnalyzerSwipeUp)
                        } else Modifier
                    )
                    .testTag("analyzer_bottom_selection_bar")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (analyzerSwipeAction != com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED) {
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
                    if (selectedPhotosList.size >= 2 && onOpenMultiPhotoTools != null) {
                        AnalyzerBottomActionItem(
                            icon = Icons.Filled.AutoAwesome,
                            label = "Photo Tools",
                            testTag = "analyzer_multiselect_photo_tools",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = {
                                onOpenMultiPhotoTools(selectedPhotosList)
                                selectedUris = emptySet()
                            }
                        )
                    }
                    AnalyzerBottomActionItem(
                        icon = Icons.Filled.ContentCopy,
                        label = "Copy",
                        testTag = "analyzer_multiselect_copy",
                        onClick = {
                            onCopyItems(selectedItemsList, ClipboardMode.COPY)
                            selectedUris = emptySet()
                        }
                    )
                    AnalyzerBottomActionItem(
                        icon = Icons.Filled.ContentCut,
                        label = "Move",
                        testTag = "analyzer_multiselect_cut",
                        onClick = {
                            onCopyItems(selectedItemsList, ClipboardMode.CUT)
                            selectedUris = emptySet()
                        }
                    )
                    if (selectedItemsList.size == 1) {
                        AnalyzerBottomActionItem(
                            icon = Icons.Filled.Edit,
                            label = "Rename",
                            testTag = "analyzer_multiselect_rename",
                            onClick = { renameTarget = selectedItemsList.first() }
                        )
                    }
                    AnalyzerBottomActionItem(
                        icon = Icons.Filled.Delete,
                        label = "Delete",
                        testTag = "analyzer_multiselect_delete",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            if (settings.confirmBeforeDelete) {
                                deleteConfirmTargets = selectedItemsList
                            } else {
                                val hasSecondary = selectedItemsList.any { it.uriOrPath.startsWith("/storage/") && !it.uriOrPath.startsWith("/storage/emulated") }
                                onDeleteItems(selectedItemsList, settings.moveToTrashByDefault && !hasSecondary)
                                selectedUris = emptySet()
                            }
                        }
                    )
                    AnalyzerBottomActionItem(
                        icon = Icons.Filled.Share,
                        label = "Share",
                        testTag = "analyzer_multiselect_share",
                        onClick = { onShareItems(selectedItemsList) }
                    )
                    AnalyzerBottomActionItem(
                        icon = Icons.Filled.FolderZip,
                        label = "Compress",
                        testTag = "analyzer_multiselect_compress",
                        onClick = { compressTargets = selectedItemsList }
                    )
                    if (selectedItemsList.size == 1) {
                        AnalyzerBottomActionItem(
                            icon = Icons.Filled.Info,
                            label = "Info",
                            testTag = "analyzer_multiselect_info",
                            onClick = { onOpenProperties(selectedItemsList.first()) }
                        )
                    } else if (onOpenSelectionSummary != null) {
                        AnalyzerBottomActionItem(
                            icon = Icons.Filled.Info,
                            label = "Summary",
                            testTag = "analyzer_multiselect_summary",
                            onClick = { onOpenSelectionSummary(selectedItemsList) }
                        )
                    }
                }
                }
            }
        }

        // Persistent Bottom Clipboard Bar (allows jumping to a destination folder to Paste)
        if (clipboard.isNotEmpty) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analyzer_bottom_clipboard_bar")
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
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = onClearClipboard) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = onNavigateToStorageForPaste,
                            modifier = Modifier.testTag("analyzer_choose_paste_folder_button")
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Select Destination Folder")
                        }
                    }
                }
            }
        }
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
                    modifier = Modifier.testTag("analyzer_dialog_rename_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (updatedName.isNotBlank()) {
                            onRenameItem(target, updatedName)
                            selectedUris = selectedUris - target.uriOrPath
                            renameTarget = null
                        }
                    },
                    modifier = Modifier.testTag("analyzer_dialog_confirm_rename")
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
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
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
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
                        selectedUris = selectedUris - targets.map { it.uriOrPath }.toSet()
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
                    modifier = Modifier.testTag("analyzer_dialog_confirm_delete")
                ) {
                    Text(if (useTrash) "Move to Trash" else "Delete Directly")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTargets = null }) { Text("Cancel") }
            }
        )
    }

    // Compress Archive Dialog
    if (compressTargets != null) {
        val targets = compressTargets!!
        var archiveBaseName by remember(targets) {
            val defaultName = if (targets.size == 1) {
                targets.first().displayName.substringBeforeLast('.').ifBlank { "Archive" }
            } else {
                "Archive_${System.currentTimeMillis() / 1000}"
            }
            mutableStateOf(defaultName)
        }
        var selectedFormat by remember { mutableStateOf(ArchiveCreationFormat.ZIP) }
        AlertDialog(
            onDismissRequest = { compressTargets = null },
            title = { Text("Create Archive") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = archiveBaseName,
                        onValueChange = { archiveBaseName = it },
                        label = { Text("Archive name") },
                        singleLine = true
                    )
                    Text("Format (7Z is extract-only on mobile):", style = MaterialTheme.typography.labelMedium)
                    ArchiveCreationFormat.entries.forEach { fmt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedFormat = fmt }
                                .padding(vertical = 4.dp)
                        ) {
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(fmt.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCompressItems(targets, archiveBaseName, selectedFormat)
                        selectedUris = emptySet()
                        compressTargets = null
                    }
                ) {
                    Text("Compress")
                }
            },
            dismissButton = {
                TextButton(onClick = { compressTargets = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AnalyzerBottomActionItem(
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

@Composable
private fun StorageOverviewTab(
    report: StorageAnalysisReport,
    onCategoryClick: (String) -> Unit,
    onSizeRangeClick: (FileSizeRangeBucket) -> Unit,
    onModifiedRangeClick: (FileModifiedRangeBucket) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val configuration = LocalConfiguration.current
                    val isSmallScreen = configuration.screenWidthDp < 360
                    val chartBoxSize = if (isSmallScreen) 96.dp else 120.dp
                    val ringSpacerSize = if (isSmallScreen) 88.dp else 110.dp

                    // Custom Canvas Multi-Segment Ring Chart cached across recompositions
                    Box(
                        modifier = Modifier.size(chartBoxSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Spacer(
                            modifier = Modifier
                                .size(ringSpacerSize)
                                .drawWithCache {
                                    val strokeWidth = (if (isSmallScreen) 14.dp else 18.dp).toPx()
                                    val baseStroke = Stroke(width = strokeWidth)
                                    val arcStroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                    onDrawBehind {
                                        drawArc(
                                            color = Color.Gray.copy(alpha = 0.2f),
                                            startAngle = 0f,
                                            sweepAngle = 360f,
                                            useCenter = false,
                                            style = baseStroke
                                        )
                                        var currentStartAngle = -90f
                                        report.categoryBuckets.forEach { bucket ->
                                            val sweep = (bucket.fractionOfTotal * 360f).coerceAtLeast(2f)
                                            drawArc(
                                                color = Color(bucket.colorHex),
                                                startAngle = currentStartAngle,
                                                sweepAngle = sweep,
                                                useCenter = false,
                                                style = arcStroke
                                            )
                                            currentStartAngle += sweep
                                        }
                                    }
                                }
                        )
                        val pct = if (report.totalBytes > 0) {
                            ((report.usedBytes.toDouble() / report.totalBytes.toDouble()) * 100).toInt()
                        } else 0
                        Text(
                            text = "$pct%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isSmallScreen) "Total: ${formatByteSize(report.totalBytes)}" else "Total Capacity: ${formatByteSize(report.totalBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Used: ${formatByteSize(report.usedBytes)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isSmallScreen) "Free: ${formatByteSize(report.freeBytes)}" else "Available: ${formatByteSize(report.freeBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApkGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        item {
            DiskUsageBreakdownChartCard(
                report = report,
                onFilterByCategory = onCategoryClick,
                onFilterBySizeRange = onSizeRangeClick,
                onFilterByModifiedRange = onModifiedRangeClick
            )
        }

        item {
            Text("Usage by Category (Tap to filter files)", style = MaterialTheme.typography.titleMedium)
        }

        items(
            items = report.categoryBuckets,
            key = { it.categoryName },
            contentType = { "category_bucket" }
        ) { bucket ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onCategoryClick(bucket.categoryName) }
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(bucket.colorHex))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${bucket.categoryName} (${formatPlural(bucket.fileCount, "file")})",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatByteSize(bucket.bytesUsed),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
                LinearProgressIndicator(
                    progress = { bucket.fractionOfTotal },
                    color = Color(bucket.colorHex),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (report.extensionDistribution.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Top File Extensions", style = MaterialTheme.typography.titleMedium)
            }
            items(
                items = report.extensionDistribution,
                key = { it.first },
                contentType = { "ext_dist" }
            ) { (ext, count, bytes) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$ext (${formatPlural(count, "file")})",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily
                    )
                    Text(
                        text = formatByteSize(bytes),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun LargestFilesTab(
    files: List<FileReference>,
    selectedUris: Set<String>,
    bookmarkedPaths: Set<String>,
    settings: AppSettingsState,
    onItemClick: (FileReference) -> Unit,
    onItemLongClick: (FileReference) -> Unit,
    onRename: (FileReference) -> Unit,
    onCopy: (FileReference) -> Unit,
    onCut: (FileReference) -> Unit,
    onDelete: (FileReference) -> Unit,
    onToggleBookmark: (FileReference) -> Unit,
    onShare: (FileReference) -> Unit,
    onProperties: (FileReference) -> Unit,
    onOpenParentFolder: (FileReference) -> Unit,
    onOpenWith: ((FileReference) -> Unit)?,
    onOpenAs: ((FileReference) -> Unit)? = null,
    onQuickPreview: ((FileReference) -> Unit)?,
    onCompress: (FileReference) -> Unit
) {
    val context = LocalContext.current
    if (files.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No matching files found.", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("analyzer_largest_files_list")
    ) {
        items(
            items = files,
            key = { it.uriOrPath },
            contentType = { "file" }
        ) { file ->
            FileItemRow(
                file = file,
                isSelected = file.uriOrPath in selectedUris,
                isBookmarked = file.uriOrPath in bookmarkedPaths,
                showThumbnails = settings.showThumbnails,
                showPdfThumbnails = settings.pdfThumbnailsEnabled,
                preserveThumbnailsInSelection = settings.preserveThumbnailsInSelection,
                showExtensions = settings.showFileExtensions,
                onClick = { onItemClick(file) },
                onLongClick = { onItemLongClick(file) },
                onRename = { onRename(file) },
                onCopy = { onCopy(file) },
                onCut = { onCut(file) },
                onDelete = { onDelete(file) },
                onToggleBookmark = { onToggleBookmark(file) },
                onShare = { onShare(file) },
                onProperties = { onProperties(file) },
                onOpenParentFolder = { onOpenParentFolder(file) },
                onOpenWith = if (onOpenWith != null) ({ onOpenWith(file) }) else null,
                onOpenAs = if (onOpenAs != null) ({ onOpenAs(file) }) else null,
                onQuickPreview = if (onQuickPreview != null) ({ onQuickPreview(file) }) else null,
                onCompress = { onCompress(file) },
                showParentPath = true,
                context = context
            )
        }
    }
}

@Composable
private fun LargestDirectoriesTab(
    directories: List<FileReference>,
    selectedUris: Set<String>,
    bookmarkedPaths: Set<String>,
    settings: AppSettingsState,
    onItemClick: (FileReference) -> Unit,
    onItemLongClick: (FileReference) -> Unit,
    onDrillDown: (FileReference) -> Unit,
    onRename: (FileReference) -> Unit,
    onCopy: (FileReference) -> Unit,
    onCut: (FileReference) -> Unit,
    onDelete: (FileReference) -> Unit,
    onToggleBookmark: (FileReference) -> Unit,
    onShare: (FileReference) -> Unit,
    onProperties: (FileReference) -> Unit,
    onOpenParentFolder: (FileReference) -> Unit,
    onCompress: (FileReference) -> Unit
) {
    val context = LocalContext.current
    if (directories.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No matching folders found.", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("analyzer_largest_folders_list")
    ) {
        items(
            items = directories,
            key = { it.uriOrPath },
            contentType = { "dir" }
        ) { dirRef ->
            FileItemRow(
                file = dirRef,
                isSelected = dirRef.uriOrPath in selectedUris,
                isBookmarked = dirRef.uriOrPath in bookmarkedPaths,
                showThumbnails = settings.showThumbnails,
                showPdfThumbnails = settings.pdfThumbnailsEnabled,
                preserveThumbnailsInSelection = settings.preserveThumbnailsInSelection,
                showExtensions = settings.showFileExtensions,
                onClick = { onItemClick(dirRef) },
                onLongClick = { onItemLongClick(dirRef) },
                onRename = { onRename(dirRef) },
                onCopy = { onCopy(dirRef) },
                onCut = { onCut(dirRef) },
                onDelete = { onDelete(dirRef) },
                onToggleBookmark = { onToggleBookmark(dirRef) },
                onShare = { onShare(dirRef) },
                onProperties = { onProperties(dirRef) },
                onOpenParentFolder = { onOpenParentFolder(dirRef) },
                onDrillDownAnalyze = { onDrillDown(dirRef) },
                onCompress = { onCompress(dirRef) },
                showParentPath = true,
                context = context
            )
        }
    }
}

@Composable
private fun DuplicateFilesTab(
    groups: List<com.example.core.model.DuplicateFileGroup>,
    selectedUris: Set<String>,
    bookmarkedPaths: Set<String>,
    settings: AppSettingsState,
    onItemClick: (FileReference) -> Unit,
    onItemLongClick: (FileReference) -> Unit,
    onSelectRedundantInGroup: (List<FileReference>) -> Unit,
    onSelectAllCopies: () -> Unit,
    onRename: (FileReference) -> Unit,
    onCopy: (FileReference) -> Unit,
    onCut: (FileReference) -> Unit,
    onDelete: (FileReference) -> Unit,
    onToggleBookmark: (FileReference) -> Unit,
    onShare: (FileReference) -> Unit,
    onProperties: (FileReference) -> Unit,
    onOpenParentFolder: (FileReference) -> Unit,
    onOpenWith: ((FileReference) -> Unit)?,
    onOpenAs: ((FileReference) -> Unit)? = null,
    onQuickPreview: ((FileReference) -> Unit)?,
    onCompress: (FileReference) -> Unit
) {
    val context = LocalContext.current
    if (groups.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No duplicate files detected (verified by SHA-256).")
        }
        return
    }

    val totalCopiesCount = remember(groups) {
        groups.sumOf { (it.files.size - 1).coerceAtLeast(0) }
    }
    val totalReclaimableBytes = remember(groups) {
        groups.sumOf { it.reclaimableBytes }
    }
    val allCopiesUris = remember(groups) {
        groups.flatMap { grp -> grp.files.drop(1).map { it.uriOrPath } }.toSet()
    }
    val allCopiesSelected = allCopiesUris.isNotEmpty() && allCopiesUris.all { it in selectedUris }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("analyzer_duplicates_list")
    ) {
        if (totalCopiesCount > 0) {
            item(key = "duplicate_summary_action_header") {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${formatPlural(totalCopiesCount, "redundant copy", "redundant copies")} found",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Can reclaim up to ${formatByteSize(totalReclaimableBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onSelectAllCopies,
                            colors = if (allCopiesSelected) {
                                ButtonDefaults.filledTonalButtonColors()
                            } else {
                                ButtonDefaults.buttonColors()
                            },
                            modifier = Modifier.testTag("analyzer_select_all_copies_button")
                        ) {
                            Icon(
                                imageVector = if (allCopiesSelected) Icons.Filled.Check else Icons.Filled.SelectAll,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (allCopiesSelected) "All Copies Selected" else "Select All Copies")
                        }
                    }
                }
            }
        }
        items(
            items = groups,
            key = { it.sha256Hash },
            contentType = { "dup_group" }
        ) { group ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${group.files.size} Identical Copies (${formatByteSize(group.fileSizeBytes)} each)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Reclaim ${formatByteSize(group.reclaimableBytes)} • SHA-256: ${group.sha256Hash.take(16)}...",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (group.files.size > 1) {
                            TextButton(onClick = { onSelectRedundantInGroup(group.files) }) {
                                Text("Select Copies")
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                    group.files.forEach { fileRef ->
                        FileItemRow(
                            file = fileRef,
                            isSelected = fileRef.uriOrPath in selectedUris,
                            isBookmarked = fileRef.uriOrPath in bookmarkedPaths,
                            showThumbnails = settings.showThumbnails,
                            showPdfThumbnails = settings.pdfThumbnailsEnabled,
                            preserveThumbnailsInSelection = settings.preserveThumbnailsInSelection,
                            showExtensions = settings.showFileExtensions,
                            onClick = { onItemClick(fileRef) },
                            onLongClick = { onItemLongClick(fileRef) },
                            onRename = { onRename(fileRef) },
                            onCopy = { onCopy(fileRef) },
                            onCut = { onCut(fileRef) },
                            onDelete = { onDelete(fileRef) },
                            onToggleBookmark = { onToggleBookmark(fileRef) },
                            onShare = { onShare(fileRef) },
                            onProperties = { onProperties(fileRef) },
                            onOpenParentFolder = { onOpenParentFolder(fileRef) },
                            onOpenWith = if (onOpenWith != null) ({ onOpenWith(fileRef) }) else null,
                            onOpenAs = if (onOpenAs != null) ({ onOpenAs(fileRef) }) else null,
                            onQuickPreview = if (onQuickPreview != null) ({ onQuickPreview(fileRef) }) else null,
                            onCompress = { onCompress(fileRef) },
                            showParentPath = true,
                            context = context
                        )
                    }
                }
            }
        }
    }
}

/**
 * Installed Application & APK Manager Screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApplicationsScreen(
    apps: List<InstalledAppInfo>,
    includeSystemApps: Boolean,
    isLoading: Boolean,
    onToggleSystemApps: (Boolean) -> Unit,
    onLaunchApp: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onShareApk: (File) -> Unit,
    onExportApks: ((List<InstalledAppInfo>, String, ConflictResolution) -> Unit)? = null,
    lastBackupDirPath: String = "",
    exportProgress: AppApkExportProgress? = null,
    onCancelExport: (() -> Unit)? = null,
    pullToRefreshEnabled: Boolean = true
) {
    var searchQuery by remember { mutableStateOf("") }
    var exportTargets by remember { mutableStateOf<List<InstalledAppInfo>?>(null) }
    var showBackupFolderPicker by remember { mutableStateOf(false) }
    var conflictPolicy by remember { mutableStateOf(ConflictResolution.KEEP_BOTH) }
    var backupFolder by rememberSaveable(lastBackupDirPath) {
        mutableStateOf(
            lastBackupDirPath.ifBlank {
                File(android.os.Environment.getExternalStorageDirectory(), "Download/AppBackups").absolutePath
            }
        )
    }
    val backupFolderError = remember(backupFolder) {
        com.example.ui.components.validateWritableDestinationDir(backupFolder)
    }
    val filtered by produceState(initialValue = apps, apps, searchQuery) {
        value = if (searchQuery.isBlank()) {
            apps
        } else {
            withContext(Dispatchers.Default) {
                apps.filter {
                    it.appName.contains(searchQuery, ignoreCase = true) ||
                        it.packageName.contains(searchQuery, ignoreCase = true)
                }
            }
        }
    }
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    if (showBackupFolderPicker) {
        com.example.ui.components.LocalFolderPickerDialog(
            title = "APK Backup Folder",
            initialDirectory = File(backupFolder.trim()).takeIf { backupFolder.isNotBlank() },
            onSelect = { dir ->
                backupFolder = dir.absolutePath
                showBackupFolderPicker = false
            },
            onDismiss = { showBackupFolderPicker = false }
        )
    }

    exportTargets?.let { targets ->
        AlertDialog(
            onDismissRequest = { exportTargets = null },
            title = { Text(if (targets.size == 1) "Export APK" else "Export ${targets.size} APKs") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        (if (targets.size == 1) {
                            "Save the installed APK of '${targets.first().appName}'"
                        } else {
                            "Save the installed APKs of ${targets.size} apps"
                        }) + " to this folder:" +
                            if (targets.any { it.hasSplitApks }) " (split installs are saved as one .apks archive)" else "",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = backupFolder,
                            onValueChange = { backupFolder = it },
                            label = { Text("Export folder") },
                            isError = backupFolderError != null,
                            supportingText = backupFolderError?.let { msg -> { Text(msg) } },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showBackupFolderPicker = true }) {
                            Text("Browse")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = conflictPolicy == ConflictResolution.KEEP_BOTH,
                            onClick = { conflictPolicy = ConflictResolution.KEEP_BOTH },
                            label = { Text("Rename") }
                        )
                        FilterChip(
                            selected = conflictPolicy == ConflictResolution.SKIP,
                            onClick = { conflictPolicy = ConflictResolution.SKIP },
                            label = { Text("Skip") }
                        )
                        FilterChip(
                            selected = conflictPolicy == ConflictResolution.OVERWRITE,
                            onClick = { conflictPolicy = ConflictResolution.OVERWRITE },
                            label = { Text("Overwrite") }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = backupFolderError == null,
                    onClick = {
                        onExportApks?.invoke(targets, backupFolder.trim(), conflictPolicy)
                        exportTargets = null
                    }
                ) { Text("Export") }
            },
            dismissButton = {
                TextButton(onClick = { exportTargets = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("applications_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search installed packages...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = includeSystemApps,
                onClick = { onToggleSystemApps(!includeSystemApps) },
                label = { Text("System Apps") }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formatPlural(filtered.size, "app"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (exportProgress != null) {
                TextButton(onClick = { onCancelExport?.invoke() }) { Text("Cancel") }
            }
            OutlinedButton(
                onClick = { exportTargets = filtered },
                enabled = filtered.isNotEmpty() && exportProgress == null && onExportApks != null
            ) {
                Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Export All")
            }
        }

        if (exportProgress != null) {
            val pct = if (exportProgress.total > 0) {
                ((exportProgress.completed.toFloat() / exportProgress.total.toFloat()) * 100f).toInt().coerceIn(0, 100)
            } else 0
            val etaPart = exportProgress.etaSeconds?.let {
                " • ETA ${com.example.core.security.FilePasswordEngine.formatEtaDuration(it)}"
            }.orEmpty()
            val countsPart = buildList {
                if (exportProgress.skippedCount > 0) add("${exportProgress.skippedCount} skipped")
                if (exportProgress.failedCount > 0) add("${exportProgress.failedCount} failed")
            }.joinToString(", ").let { if (it.isNotEmpty()) " • $it" else "" }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Exporting ${exportProgress.currentApp} " +
                        "(${(exportProgress.completed + 1).coerceAtMost(exportProgress.total)}/${exportProgress.total}, $pct%)$etaPart$countsPart",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressIndicator(
                    progress = {
                        if (exportProgress.total <= 0) 0f
                        else exportProgress.completed.toFloat() / exportProgress.total
                    },
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        HorizontalDivider()

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    items = filtered,
                    key = { it.packageName },
                    contentType = { "app_card" }
                ) { app ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                ) {
                                    AppIcon(
                                        packageName = app.packageName,
                                        apkPath = app.apkPath.takeIf { it.isNotBlank() },
                                        size = 40.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = formatByteSize(app.apkSizeBytes),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }

                            Text(
                                text = "v${app.versionName.removePrefix("v").removePrefix("V")} (${app.versionCode}) • SDK ${app.targetSdk} • Installed ${dateFormat.format(Date(app.firstInstallTimeMs))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TextButton(onClick = { onOpenAppInfo(app.packageName) }) {
                                    Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Info")
                                }
                                if (app.canShareApk) {
                                    TextButton(onClick = { onShareApk(File(app.apkPath)) }) {
                                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Share APK")
                                    }
                                }
                                if (onExportApks != null) {
                                    TextButton(onClick = { exportTargets = listOf(app) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Archive,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Export APK")
                                    }
                                }
                                TextButton(onClick = { onLaunchApp(app.packageName) }) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Open")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class FavoriteMediaFolder(
    val title: String,
    val itemSingular: String,
    val itemPlural: String
) {
    AUDIO("Audio", "audio file", "audio files"),
    PHOTOS("Photos", "photo", "photos"),
    VIDEOS("Videos", "video", "videos"),
    DOCUMENTS("Documents", "document", "documents"),
    ARCHIVES("Archives", "archive", "archives"),
    OTHER("Other Files", "file", "files");

    companion object {
        fun classify(bm: BookmarkEntity): FavoriteMediaFolder {
            val ext = bm.uriOrPath.substringAfterLast('.', "")
                .ifBlank { bm.title.substringAfterLast('.', "") }
                .lowercase()
            val mime = bm.mimeType.lowercase()
            return when {
                !com.example.core.media.isPlaylistFile(ext, mime) &&
                    (ext in FileCategory.AUDIO.extensions || mime.startsWith("audio/")) -> AUDIO
                ext in FileCategory.IMAGES.extensions || mime.startsWith("image/") -> PHOTOS
                ext in FileCategory.VIDEOS.extensions || mime.startsWith("video/") -> VIDEOS
                ext in FileCategory.DOCUMENTS.extensions ||
                    mime.startsWith("text/") ||
                    mime.contains("pdf") ||
                    mime.contains("word") ||
                    mime.contains("document") ||
                    mime.contains("spreadsheet") ||
                    mime.contains("presentation") -> DOCUMENTS
                ext in FileCategory.ARCHIVES.extensions ||
                    mime.contains("zip") ||
                    mime.contains("rar") ||
                    mime.contains("7z") -> ARCHIVES
                else -> OTHER
            }
        }
    }
}

/**
 * Favorites & Liked Folders / Bookmarks Manager Screen.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarksScreen(
    bookmarks: List<BookmarkEntity>,
    onOpenBookmark: (BookmarkEntity) -> Unit,
    onRenameBookmark: (BookmarkEntity, String) -> Unit,
    onDeleteBookmark: (BookmarkEntity) -> Unit,
    onAddFavoriteDirectory: ((path: String, title: String?) -> Unit)? = null,
    onNavigateToStorage: (() -> Unit)? = null,
    availableVolumes: List<StorageVolumeInfo> = emptyList(),
    onCopyBookmarks: ((List<BookmarkEntity>, ClipboardMode) -> Unit)? = null,
    onShareBookmarks: ((List<BookmarkEntity>) -> Unit)? = null,
    onOpenBookmarkProperties: ((BookmarkEntity) -> Unit)? = null,
    onOpenBookmarkParentFolder: ((BookmarkEntity) -> Unit)? = null,
    onDeleteBookmarksFromDisk: ((List<BookmarkEntity>, Boolean) -> Unit)? = null,
    onRenameBookmarkOnDisk: ((BookmarkEntity, String) -> Unit)? = null,
    onOpenWithBookmark: ((BookmarkEntity) -> Unit)? = null,
    onOpenAsBookmark: ((BookmarkEntity) -> Unit)? = null,
    onOpenBookmarkSummary: ((List<BookmarkEntity>) -> Unit)? = null,
    showThumbnails: Boolean = true,
    showPdfThumbnails: Boolean = true,
    preserveThumbnailsInSelection: Boolean = true,
    selectionBarSwipeUpAction: com.example.core.datastore.SelectionBarSwipeUpAction = com.example.core.datastore.SelectionBarSwipeUpAction.PROPERTIES,
    confirmBeforeDelete: Boolean = true,
    moveToTrashByDefault: Boolean = true
) {
    var selectedFilterIndex by remember { mutableIntStateOf(0) } // 0: Folders, 1: All, 2: Files
    var activeCategoryFolder by remember { mutableStateOf<FavoriteMediaFolder?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var editingBookmark by remember { mutableStateOf<BookmarkEntity?>(null) }
    var renameOnDiskTarget by remember { mutableStateOf<BookmarkEntity?>(null) }
    var diskDeleteTargets by remember { mutableStateOf<List<BookmarkEntity>>(emptyList()) }
    var showAddFolderDialog by remember { mutableStateOf(false) }
    var selectedBookmarkIds by remember { mutableStateOf(setOf<Long>()) }
    var showMoreActionsMenu by remember { mutableStateOf(false) }

    // Keep selection in sync if bookmarks change
    val validIds = remember(bookmarks) { bookmarks.map { it.id }.toSet() }
    val activeSelectedIds = remember(selectedBookmarkIds, validIds) {
        selectedBookmarkIds.intersect(validIds)
    }
    val isSelectionMode = activeSelectedIds.isNotEmpty()

    val folderBookmarks = remember(bookmarks) { bookmarks.filter { it.isDirectory } }
    val fileBookmarks = remember(bookmarks) { bookmarks.filter { !it.isDirectory } }

    // Auto-group liked files into respective category folders (Audio, Photos, Videos, Documents, etc.)
    val categorizedFileFolders = remember(fileBookmarks) {
        val grouped = fileBookmarks.groupBy { FavoriteMediaFolder.classify(it) }
        FavoriteMediaFolder.entries.mapNotNull { folder ->
            val items = grouped[folder].orEmpty()
            if (items.isNotEmpty()) folder to items else null
        }
    }

    // If the user un-favorites the last file in the open category folder, pop back to root
    LaunchedEffect(categorizedFileFolders, activeCategoryFolder) {
        val current = activeCategoryFolder
        if (current != null && categorizedFileFolders.none { it.first == current }) {
            activeCategoryFolder = null
        }
    }

    BackHandler(enabled = activeCategoryFolder != null) {
        activeCategoryFolder = null
    }

    val displayedBookmarks = remember(bookmarks, selectedFilterIndex, searchQuery, activeCategoryFolder, categorizedFileFolders) {
        val baseList = if (activeCategoryFolder != null) {
            categorizedFileFolders.firstOrNull { it.first == activeCategoryFolder }?.second.orEmpty()
        } else {
            when (selectedFilterIndex) {
                0 -> folderBookmarks
                2 -> fileBookmarks
                else -> bookmarks
            }
        }
        if (searchQuery.isBlank()) {
            baseList
        } else {
            val q = searchQuery.trim()
            baseList.filter {
                it.title.contains(q, ignoreCase = true) || it.uriOrPath.contains(q, ignoreCase = true)
            }
        }
    }

    val selectedBookmarks = remember(bookmarks, activeSelectedIds) {
        bookmarks.filter { it.id in activeSelectedIds }
    }

    fun toggleSelection(id: Long) {
        selectedBookmarkIds = if (id in activeSelectedIds) {
            activeSelectedIds - id
        } else {
            activeSelectedIds + id
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("bookmarks_screen")
    ) {
        // Multi-Selection Top Header Strip (appears on long-press of any favorite file or folder)
        if (isSelectionMode) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("favorites_selection_header")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { selectedBookmarkIds = emptySet() },
                            modifier = Modifier.testTag("favorites_clear_selection")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                        }
                        val count = activeSelectedIds.size
                        Text(
                            text = "$count ${if (count == 1) "item" else "items"} selected",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = {
                            val allDisplayedIds = displayedBookmarks.map { it.id }.toSet()
                            selectedBookmarkIds = if (activeSelectedIds.containsAll(allDisplayedIds) && allDisplayedIds.isNotEmpty()) {
                                emptySet()
                            } else {
                                allDisplayedIds
                            }
                        },
                        modifier = Modifier.testTag("favorites_select_all")
                    ) {
                        Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Select All")
                    }
                }
            }
        } else {
            // Hero Header: Title, Counts, and "+ Add Favorite Folder" Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = Color(0xFFE91E63),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Favorites & Liked Folders",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "${folderBookmarks.size} favorite ${if (folderBookmarks.size == 1) "folder" else "folders"} • " +
                            "${fileBookmarks.size} favorite ${if (fileBookmarks.size == 1) "file" else "files"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onAddFavoriteDirectory != null) {
                    Button(
                        onClick = { showAddFolderDialog = true },
                        modifier = Modifier.testTag("favorites_add_folder_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Folder")
                    }
                }
            }
        }

        // Sub-navigation Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val filterOptions = listOf(
                "Folders (${folderBookmarks.size})",
                "All (${bookmarks.size})",
                "Files (${fileBookmarks.size})"
            )
            filterOptions.forEachIndexed { index, label ->
                FilterChip(
                    selected = selectedFilterIndex == index,
                    onClick = {
                        selectedFilterIndex = index
                        activeCategoryFolder = null
                    },
                    label = { Text(label) },
                    modifier = Modifier.testTag("favorites_tab_$index")
                )
            }
        }

        // Breadcrumb bar when inside an auto-created Favorites category folder (e.g. Favorites / Audio)
        activeCategoryFolder?.let { folder ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { activeCategoryFolder = null },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("favorites_folder_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Favorites",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Favorites / ${folder.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${displayedBookmarks.size} ${if (displayedBookmarks.size == 1) folder.itemSingular else folder.itemPlural}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
        }

        if (bookmarks.size >= 4) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter favorites...") },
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
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))

        val showCategoryFolders = activeCategoryFolder == null && searchQuery.isBlank() && categorizedFileFolders.isNotEmpty()
        val listItemsToShow = if (selectedFilterIndex == 2 && showCategoryFolders) {
            emptyList()
        } else {
            displayedBookmarks
        }

        if (listItemsToShow.isEmpty() && !showCategoryFolders) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .background(Color(0xFFE91E63).copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FavoriteBorder,
                            contentDescription = null,
                            tint = Color(0xFFE91E63),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Text(
                        text = if (selectedFilterIndex == 0) "No favorite folders yet" else "No favorites yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Pin frequent folders or files here so you can access them with one tap from anywhere in OpenFile. Tap the heart icon while browsing to add any folder or file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    if (onAddFavoriteDirectory != null) {
                        Button(
                            onClick = { showAddFolderDialog = true },
                            modifier = Modifier.testTag("favorites_empty_add_folder_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Favorite Folder")
                        }
                    }

                    // Popular Quick-Add suggestions
                    Text(
                        text = "Or tap to add popular folders:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val popularPresets = listOf(
                            "Downloads" to "/storage/emulated/0/Download",
                            "Camera" to "/storage/emulated/0/DCIM/Camera",
                            "Documents" to "/storage/emulated/0/Documents",
                            "Pictures" to "/storage/emulated/0/Pictures",
                            "Music" to "/storage/emulated/0/Music"
                        )
                        popularPresets.forEach { (title, path) ->
                            OutlinedButton(
                                onClick = { onAddFavoriteDirectory?.invoke(path, title) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = FolderAmber)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+ $title")
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (showCategoryFolders) {
                    items(
                        items = categorizedFileFolders,
                        key = { (folder, _) -> "fav_cat_${folder.name}" },
                        contentType = { "favorite_category_folder" }
                    ) { (folder, folderItems) ->
                        val folderIcon = when (folder) {
                            FavoriteMediaFolder.AUDIO -> Icons.Filled.AudioFile
                            FavoriteMediaFolder.PHOTOS -> Icons.Filled.Image
                            FavoriteMediaFolder.VIDEOS -> Icons.Filled.VideoFile
                            FavoriteMediaFolder.DOCUMENTS -> Icons.Filled.Description
                            FavoriteMediaFolder.ARCHIVES -> Icons.Filled.FolderZip
                            FavoriteMediaFolder.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile
                        }
                        val folderTint = when (folder) {
                            FavoriteMediaFolder.AUDIO -> Color(0xFF9C27B0)
                            FavoriteMediaFolder.PHOTOS -> Color(0xFF2196F3)
                            FavoriteMediaFolder.VIDEOS -> Color(0xFFF44336)
                            FavoriteMediaFolder.DOCUMENTS -> Color(0xFF009688)
                            FavoriteMediaFolder.ARCHIVES -> Color(0xFFFF9800)
                            FavoriteMediaFolder.OTHER -> FolderAmber
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("favorite_category_folder_${folder.name}")
                                .clickable { activeCategoryFolder = folder }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(folderTint.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = folderIcon,
                                        contentDescription = folder.title,
                                        tint = folderTint,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val count = folderItems.size
                                    Text(
                                        text = "$count ${if (count == 1) folder.itemSingular else folder.itemPlural} in Favorites",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Open ${folder.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(
                    items = listItemsToShow,
                    key = { it.id },
                    contentType = { if (it.isDirectory) "folder_bookmark" else "file_bookmark" }
                ) { bm ->
                    val isSelected = bm.id in activeSelectedIds
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .combinedClickable(
                                onClick = {
                                    if (isSelectionMode) {
                                        toggleSelection(bm.id)
                                    } else {
                                        onOpenBookmark(bm)
                                    }
                                },
                                onLongClick = { toggleSelection(bm.id) }
                            )
                            .testTag("favorite_card_${bm.title}")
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
                                if (isSelectionMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { toggleSelection(bm.id) },
                                        modifier = Modifier.padding(end = 6.dp)
                                    )
                                }
                                val localFile = remember(bm.uriOrPath) { File(bm.uriOrPath) }
                                val bmFileRef = remember(bm.id, bm.uriOrPath, bm.title, bm.isDirectory, bm.mimeType, bm.providerType) {
                                    val resolvedProvider = runCatching {
                                        ProviderType.valueOf(bm.providerType)
                                    }.getOrDefault(ProviderType.LOCAL)
                                    FileReference(
                                        providerType = resolvedProvider,
                                        uriOrPath = bm.uriOrPath,
                                        displayName = bm.title.ifBlank { localFile.name },
                                        parentUriOrPath = localFile.parent,
                                        isDirectory = bm.isDirectory,
                                        sizeBytes = if (!bm.isDirectory && localFile.exists()) localFile.length() else 0L,
                                        lastModifiedEpochMs = if (localFile.exists()) localFile.lastModified() else 0L,
                                        mimeType = bm.mimeType
                                    )
                                }
                                FileIconBadge(
                                    file = bmFileRef,
                                    showThumbnails = showThumbnails,
                                    showPdfThumbnails = showPdfThumbnails,
                                    isSelected = isSelected,
                                    preserveThumbnailsInSelection = preserveThumbnailsInSelection,
                                    badgeSize = 44.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bm.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bm.uriOrPath,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontFamily = JetBrainsMonoFamily
                                    )
                                    if (bm.isDirectory && localFile.exists()) {
                                        val childCount = remember(bm.uriOrPath) { localFile.listFiles()?.size ?: 0 }
                                        Text(
                                            text = "${formatPlural(childCount, "item")} • Long press for actions",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else if (!bm.isDirectory && localFile.exists()) {
                                        Text(
                                            text = "${formatByteSize(localFile.length())} • Long press for actions",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (!isSelectionMode) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { editingBookmark = bm },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("favorite_rename_${bm.title}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = "Rename favorite",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteBookmark(bm) },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("favorite_unfav_${bm.title}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Favorite,
                                            contentDescription = "Remove from Favorites",
                                            tint = Color(0xFFE91E63),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Contextual Bottom Action Bar when one or more Favorites are long-pressed / selected
        if (isSelectionMode) {
            val singleSelected = if (selectedBookmarks.size == 1) selectedBookmarks.first() else null
            val hasSelectedFiles = selectedBookmarks.any { !it.isDirectory }
            val triggerBookmarkSwipeUp: () -> Unit = {
                when (selectionBarSwipeUpAction) {
                    com.example.core.datastore.SelectionBarSwipeUpAction.PROPERTIES -> {
                        if (singleSelected != null) onOpenBookmarkProperties?.invoke(singleSelected)
                        else onOpenBookmarkSummary?.invoke(selectedBookmarks)
                    }
                    com.example.core.datastore.SelectionBarSwipeUpAction.SHARE -> {
                        val files = selectedBookmarks.filter { !it.isDirectory }
                        if (files.isNotEmpty()) onShareBookmarks?.invoke(files)
                    }
                    com.example.core.datastore.SelectionBarSwipeUpAction.MOVE -> {
                        onCopyBookmarks?.invoke(selectedBookmarks, ClipboardMode.CUT)
                        selectedBookmarkIds = emptySet()
                    }
                    com.example.core.datastore.SelectionBarSwipeUpAction.COMPRESS,
                    com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED -> Unit
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (selectionBarSwipeUpAction != com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED) {
                            Modifier.barSwipeUpGesture(triggerBookmarkSwipeUp)
                        } else Modifier
                    )
                    .testTag("favorites_bottom_selection_bar")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (selectionBarSwipeUpAction != com.example.core.datastore.SelectionBarSwipeUpAction.DISABLED) {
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
                    if (onCopyBookmarks != null) {
                        FavoriteActionBarItem(
                            icon = Icons.Filled.ContentCopy,
                            label = "Copy",
                            testTag = "favorites_action_copy",
                            onClick = {
                                onCopyBookmarks(selectedBookmarks, ClipboardMode.COPY)
                                selectedBookmarkIds = emptySet()
                            }
                        )
                        FavoriteActionBarItem(
                            icon = Icons.Filled.ContentCut,
                            label = "Move",
                            testTag = "favorites_action_move",
                            onClick = {
                                onCopyBookmarks(selectedBookmarks, ClipboardMode.CUT)
                                selectedBookmarkIds = emptySet()
                            }
                        )
                    }
                    FavoriteActionBarItem(
                        icon = Icons.Filled.FavoriteBorder,
                        label = "Unfav",
                        tint = Color(0xFFE91E63),
                        testTag = "favorites_action_unfavorite",
                        onClick = {
                            selectedBookmarks.forEach { onDeleteBookmark(it) }
                            selectedBookmarkIds = emptySet()
                        }
                    )
                    if (hasSelectedFiles && onShareBookmarks != null) {
                        FavoriteActionBarItem(
                            icon = Icons.Filled.Share,
                            label = "Share",
                            testTag = "favorites_action_share",
                            onClick = {
                                onShareBookmarks(selectedBookmarks.filter { !it.isDirectory })
                                selectedBookmarkIds = emptySet()
                            }
                        )
                    }
                    if (singleSelected != null && onOpenBookmarkProperties != null) {
                        FavoriteActionBarItem(
                            icon = Icons.Filled.Info,
                            label = "Properties",
                            testTag = "favorites_action_properties",
                            onClick = {
                                onOpenBookmarkProperties(singleSelected)
                                selectedBookmarkIds = emptySet()
                            }
                        )
                    } else if (selectedBookmarks.size > 1 && onOpenBookmarkSummary != null) {
                        FavoriteActionBarItem(
                            icon = Icons.Filled.Info,
                            label = "Summary",
                            testTag = "favorites_action_summary",
                            onClick = { onOpenBookmarkSummary(selectedBookmarks) }
                        )
                    }
                    Box {
                        FavoriteActionBarItem(
                            icon = Icons.Filled.MoreVert,
                            label = "More",
                            testTag = "favorites_action_more",
                            onClick = { showMoreActionsMenu = true }
                        )
                        DropdownMenu(
                            expanded = showMoreActionsMenu,
                            onDismissRequest = { showMoreActionsMenu = false }
                        ) {
                            if (singleSelected != null) {
                                DropdownMenuItem(
                                    text = { Text("Open") },
                                    leadingIcon = { Icon(Icons.Filled.FolderOpen, contentDescription = null) },
                                    onClick = {
                                        showMoreActionsMenu = false
                                        selectedBookmarkIds = emptySet()
                                        onOpenBookmark(singleSelected)
                                    }
                                )
                                if (!singleSelected.isDirectory && onOpenWithBookmark != null) {
                                    DropdownMenuItem(
                                        text = { Text("Open With...") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            selectedBookmarkIds = emptySet()
                                            onOpenWithBookmark(singleSelected)
                                        }
                                    )
                                }
                                if (!singleSelected.isDirectory && onOpenAsBookmark != null) {
                                    DropdownMenuItem(
                                        text = { Text("Open as...") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            selectedBookmarkIds = emptySet()
                                            onOpenAsBookmark(singleSelected)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Rename Favorite") },
                                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                    onClick = {
                                        showMoreActionsMenu = false
                                        editingBookmark = singleSelected
                                        selectedBookmarkIds = emptySet()
                                    }
                                )
                                if (onRenameBookmarkOnDisk != null && singleSelected.providerType == ProviderType.LOCAL.name) {
                                    DropdownMenuItem(
                                        text = { Text("Rename on Storage") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            renameOnDiskTarget = singleSelected
                                            selectedBookmarkIds = emptySet()
                                        }
                                    )
                                }
                                if (onOpenBookmarkParentFolder != null) {
                                    DropdownMenuItem(
                                        text = { Text("Open Containing Folder") },
                                        leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            selectedBookmarkIds = emptySet()
                                            onOpenBookmarkParentFolder(singleSelected)
                                        }
                                    )
                                }
                                if (onOpenBookmarkProperties != null) {
                                    DropdownMenuItem(
                                        text = { Text("Properties") },
                                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                        onClick = {
                                            showMoreActionsMenu = false
                                            selectedBookmarkIds = emptySet()
                                            onOpenBookmarkProperties(singleSelected)
                                        }
                                    )
                                }
                            }
                            if (onDeleteBookmarksFromDisk != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Delete from Storage",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showMoreActionsMenu = false
                                        if (confirmBeforeDelete) {
                                            diskDeleteTargets = selectedBookmarks
                                        } else {
                                            val hasSecondary = selectedBookmarks.any {
                                                it.uriOrPath.startsWith("/storage/") && !it.uriOrPath.startsWith("/storage/emulated")
                                            }
                                            onDeleteBookmarksFromDisk(selectedBookmarks, moveToTrashByDefault && !hasSecondary)
                                        }
                                        selectedBookmarkIds = emptySet()
                                    }
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }

    if (showAddFolderDialog && onAddFavoriteDirectory != null) {
        AddFavoriteFolderDialog(
            bookmarks = bookmarks,
            availableVolumes = availableVolumes,
            onDismiss = { showAddFolderDialog = false },
            onAddFolder = { path, title ->
                onAddFavoriteDirectory(path, title)
            },
            onBrowseStorage = onNavigateToStorage
        )
    }

    if (editingBookmark != null) {
        val bm = editingBookmark!!
        var newTitle by remember(bm) { mutableStateOf(bm.title) }
        AlertDialog(
            onDismissRequest = { editingBookmark = null },
            title = { Text("Rename Favorite") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text("Favorite title") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameBookmark(bm, newTitle)
                        editingBookmark = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingBookmark = null }) { Text("Cancel") }
            }
        )
    }

    if (renameOnDiskTarget != null && onRenameBookmarkOnDisk != null) {
        val bm = renameOnDiskTarget!!
        val initialFileName = remember(bm) { File(bm.uriOrPath).name.ifBlank { bm.title } }
        var newName by remember(bm) { mutableStateOf(initialFileName) }
        AlertDialog(
            onDismissRequest = { renameOnDiskTarget = null },
            title = { Text("Rename on Storage") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New file or folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            onRenameBookmarkOnDisk(bm, newName.trim())
                        }
                        renameOnDiskTarget = null
                    }
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameOnDiskTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (diskDeleteTargets.isNotEmpty() && onDeleteBookmarksFromDisk != null) {
        val targets = diskDeleteTargets
        var useTrash by remember(targets) {
            val hasSecondary = targets.any {
                it.uriOrPath.startsWith("/storage/") && !it.uriOrPath.startsWith("/storage/emulated")
            }
            mutableStateOf(moveToTrashByDefault && !hasSecondary)
        }
        AlertDialog(
            onDismissRequest = { diskDeleteTargets = emptyList() },
            title = {
                Text(
                    if (targets.size == 1) "Delete '${targets.first().title}'?"
                    else "Delete ${targets.size} items from storage?"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (useTrash) {
                            "Selected item(s) will be moved to Trash and removed from Favorites."
                        } else {
                            "Selected item(s) will be permanently deleted from storage and removed from Favorites."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { useTrash = !useTrash }
                    ) {
                        Checkbox(checked = useTrash, onCheckedChange = { useTrash = it })
                        Text("Move to Trash instead of permanent delete", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBookmarksFromDisk(targets, useTrash)
                        diskDeleteTargets = emptyList()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(if (useTrash) "Move to Trash" else "Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { diskDeleteTargets = emptyList() }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FavoriteActionBarItem(
    icon: ImageVector,
    label: String,
    testTag: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
fun AddFavoriteFolderDialog(
    bookmarks: List<BookmarkEntity>,
    availableVolumes: List<StorageVolumeInfo>,
    onDismiss: () -> Unit,
    onAddFolder: (path: String, title: String?) -> Unit,
    onBrowseStorage: (() -> Unit)? = null
) {
    var customPath by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }
    val existingPaths = remember(bookmarks) { bookmarks.map { it.uriOrPath }.toSet() }

    val presetFolders = remember(availableVolumes) {
        val list = mutableListOf<Pair<String, String>>()
        list.add("Downloads" to "/storage/emulated/0/Download")
        list.add("Camera" to "/storage/emulated/0/DCIM/Camera")
        list.add("DCIM" to "/storage/emulated/0/DCIM")
        list.add("Documents" to "/storage/emulated/0/Documents")
        list.add("Pictures" to "/storage/emulated/0/Pictures")
        list.add("Music" to "/storage/emulated/0/Music")
        list.add("Movies" to "/storage/emulated/0/Movies")
        list.add("Internal Storage Root" to "/storage/emulated/0")
        availableVolumes.filter { it.isRemovable }.forEach { vol ->
            list.add(vol.title to vol.rootReference.uriOrPath)
        }
        list
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Favorite, contentDescription = null, tint = Color(0xFFE91E63), modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Folder to Favorites")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Quick Suggestions:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                presetFolders.forEach { (name, path) ->
                    val isAlreadyFav = path in existingPaths
                    Surface(
                        onClick = {
                            if (!isAlreadyFav) {
                                onAddFolder(path, name)
                                onDismiss()
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isAlreadyFav) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Folder, contentDescription = null, tint = FolderAmber, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (isAlreadyFav) {
                                Icon(Icons.Filled.Check, contentDescription = "Already favorite", tint = ApkGreen, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Filled.Add, contentDescription = "Add", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Or Enter Custom Path:",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = customPath,
                    onValueChange = { customPath = it },
                    label = { Text("Directory Path (e.g. /storage/emulated/0/Work)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Favorite Name (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (onBrowseStorage != null) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onBrowseStorage()
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Browse Folders in File Manager")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (customPath.isNotBlank()) {
                        onAddFolder(customPath.trim(), customTitle.trim().ifEmpty { null })
                        onDismiss()
                    }
                },
                enabled = customPath.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Scoped Trash Screen with Restore, Permanent Delete, and Empty Trash actions.
 */
@Composable
fun TrashScreen(
    trashItems: List<TrashItemEntity>,
    onRestoreItem: (TrashItemEntity) -> Unit,
    onDeletePermanently: (TrashItemEntity) -> Unit,
    onEmptyTrash: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("trash_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Trash (${trashItems.size})", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Local & SAF soft-deleted items. Remote FTP/SFTP/SMB/Cloud deletions bypass local trash.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (trashItems.isNotEmpty()) {
                Button(onClick = onEmptyTrash) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Empty Trash")
                }
            }
        }
        HorizontalDivider()

        if (trashItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Trash is empty.")
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = trashItems,
                    key = { it.id },
                    contentType = { "trash" }
                ) { item ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${formatByteSize(item.sizeBytes)} • From: ${item.originalParentUriOrPath}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row {
                                IconButton(onClick = { onRestoreItem(item) }) {
                                    Icon(
                                        Icons.Filled.RestoreFromTrash,
                                        contentDescription = "Restore ${item.displayName}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { onDeletePermanently(item) }) {
                                    Icon(
                                        Icons.Filled.DeleteForever,
                                        contentDescription = "Delete permanently",
                                        tint = MaterialTheme.colorScheme.error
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
