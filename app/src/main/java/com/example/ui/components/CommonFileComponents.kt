package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material.icons.filled.Category
import androidx.compose.ui.graphics.ImageBitmap
import com.example.core.media.FolderCollageCache
import com.example.core.media.DefaultSoundType
import com.example.core.media.ImageMetadataCache
import com.example.core.media.MediaDetails
import com.example.core.media.MediaDetailsEngine
import com.example.core.media.MediaSetterEngine
import com.example.core.media.FolderCollageSummary
import com.example.core.media.FolderCollageTile
import com.example.core.media.VideoAnimatedFramesCache
import com.example.core.media.VideoCardMetadata
import com.example.core.media.VideoMetadataCache
import com.example.core.media.VideoResumeStore
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlinx.coroutines.delay
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.Toast
import com.example.core.datastore.MusicPlayerCustomSettings
import com.example.core.datastore.FolderCollageStyle
import com.example.core.datastore.FolderCustomization
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import com.example.core.archive.ArchiveEntryItem
import com.example.ui.FilePreviewState
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VisibilityOff
import android.graphics.BitmapFactory
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Save
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.dictionary.DictionaryEngine
import com.example.core.document.DocumentOcrAndTextEngine
import com.example.core.document.PageTextContent
import com.example.core.security.FilePasswordEngine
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.Coil
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.core.database.TransferJobEntity
import com.example.core.database.isReadingListEligible
import com.example.core.filesystem.ConflictPromptRequest
import com.example.core.filesystem.FileChecksums
import com.example.core.filesystem.RecursiveFileSearchEngine
import com.example.core.model.ApkArchiveInfo
import com.example.core.model.ConflictResolution
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.formatByteSize
import com.example.core.model.formatPlural
import com.example.ui.theme.ApkGreen
import com.example.ui.theme.ArchiveBrown
import com.example.ui.theme.AudioPurple
import com.example.ui.theme.DocumentIndigo
import com.example.ui.theme.FolderAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MediaTeal
import com.example.ui.theme.OpenFileDarkroomTheme
import com.example.ui.theme.VideoCoral
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CodeExtensions = setOf(
    "kt", "java", "py", "js", "ts", "json", "xml", "html", "sh", "yaml", "yml"
)

internal fun resolveLocalBackingFile(file: FileReference): File? {
    file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }?.let { path ->
        val f = File(path)
        if (f.exists()) return f
    }
    if (file.providerType == ProviderType.LOCAL) {
        return File(file.uriOrPath)
    }
    return null
}

private fun resolveFastThumbnailPath(file: FileReference): String? {
    val localBackingPath = file.metadata["localBackingPath"]
    if (!localBackingPath.isNullOrBlank()) return localBackingPath
    if (file.providerType == ProviderType.LOCAL) return file.uriOrPath
    if (file.uriOrPath.startsWith("content://")) return file.uriOrPath
    return null
}

private val FileIconBadgeShape = RoundedCornerShape(10.dp)
private val GridCardShape = RoundedCornerShape(12.dp)

private class FastDateCache(private val capacity: Int = 128) {
    private val keys = LongArray(capacity) { -1L }
    private val values = arrayOfNulls<String>(capacity)

    fun format(epochMs: Long, formatter: SimpleDateFormat): String {
        if (epochMs <= 0L) return ""
        val idx = ((epochMs xor (epochMs ushr 16)).toInt() and (capacity - 1))
        if (keys[idx] == epochMs) {
            val cached = values[idx]
            if (cached != null) return cached
        }
        val formatted = formatter.format(Date(epochMs))
        keys[idx] = epochMs
        values[idx] = formatted
        return formatted
    }
}

private val dateCache = FastDateCache()

@Composable
fun FileIconBadge(
    file: FileReference,
    showThumbnails: Boolean,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 42.dp,
    showPdfThumbnails: Boolean = true,
    preserveThumbnailsInSelection: Boolean = false,
    folderCustomization: FolderCustomization? = null,
    context: android.content.Context = LocalContext.current
) {
    if (isSelected && !preserveThumbnailsInSelection) {
        Box(
            modifier = modifier
                .size(badgeSize)
                .background(MaterialTheme.colorScheme.primary, FileIconBadgeShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
        return
    }

    if (isSelected && preserveThumbnailsInSelection) {
        Box(
            modifier = modifier
                .size(badgeSize)
                .clip(FileIconBadgeShape)
                .border(1.5.dp, MaterialTheme.colorScheme.primary, FileIconBadgeShape)
        ) {
            FileIconBadgeContent(
                file = file,
                showThumbnails = showThumbnails,
                badgeSize = badgeSize,
                showPdfThumbnails = showPdfThumbnails,
                folderCustomization = folderCustomization,
                context = context
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size((badgeSize * 0.36f).coerceIn(16.dp, 22.dp))
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    .testTag("selection_badge_overlay_${file.displayName}"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size((badgeSize * 0.24f).coerceIn(10.dp, 14.dp))
                )
            }
        }
        return
    }

    FileIconBadgeContent(
        file = file,
        showThumbnails = showThumbnails,
        modifier = modifier,
        badgeSize = badgeSize,
        showPdfThumbnails = showPdfThumbnails,
        folderCustomization = folderCustomization,
        context = context
    )
}

@Composable
private fun FileIconBadgeContent(
    file: FileReference,
    showThumbnails: Boolean,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 42.dp,
    showPdfThumbnails: Boolean = true,
    folderCustomization: FolderCustomization? = null,
    context: android.content.Context = LocalContext.current,
    showHiddenFiles: Boolean = false
) {
    val ext = file.extension

    // 0. Smart Folder Collage Preview (List View & Category Folder Mode)
    if (file.isDirectory) {
        val folderTint = FolderCustomizationCatalog.resolveColor(folderCustomization)
        val folderBadgeIcon = FolderCustomizationCatalog.resolveIcon(folderCustomization?.iconKey)
        val customPhotos = folderCustomization?.customPhotoPaths.orEmpty()
        val shouldLoadCollage = showThumbnails &&
            ((file.providerType == ProviderType.LOCAL && !file.uriOrPath.startsWith("content://")) || customPhotos.isNotEmpty())
        var folderSummary by remember(file.uriOrPath, file.lastModifiedEpochMs, shouldLoadCollage, customPhotos, showPdfThumbnails, showHiddenFiles) {
            mutableStateOf(
                if (shouldLoadCollage) {
                    FolderCollageCache.getSummary(
                        file,
                        customPhotos,
                        includePdfThumbnails = showPdfThumbnails,
                        showHiddenFiles = showHiddenFiles
                    )
                } else null
            )
        }
        LaunchedEffect(file.uriOrPath, file.lastModifiedEpochMs, shouldLoadCollage, customPhotos, showPdfThumbnails, showHiddenFiles) {
            if (shouldLoadCollage && folderSummary == null) {
                folderSummary = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    FolderCollageCache.loadSummary(
                        context = context,
                        folder = file,
                        showHiddenFiles = showHiddenFiles,
                        targetPx = 112,
                        customPhotoPaths = customPhotos,
                        includePdfThumbnails = showPdfThumbnails
                    )
                }
            }
        }

        val summary = folderSummary
        if (summary != null && summary.tiles.isNotEmpty()) {
            Box(
                modifier = modifier
                    .size(badgeSize)
                    .clip(FileIconBadgeShape)
                    .background(folderTint.copy(alpha = 0.14f))
            ) {
                FolderCollageGrid(
                    tiles = summary.tiles,
                    contentDescription = file.displayName,
                    compact = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(2.dp)
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(1.dp)
                ) {
                    Icon(
                        imageVector = folderBadgeIcon,
                        contentDescription = null,
                        tint = folderTint,
                        modifier = Modifier.size(11.dp).padding(1.dp)
                    )
                }
            }
            return
        }

        val coverPath = if (showThumbnails && !file.metadata["coverUri"].isNullOrBlank()) {
            file.metadata["coverUri"]
        } else null
        val coverExt = coverPath?.substringAfterLast('.', "")?.lowercase().orEmpty()
        if (coverPath != null && coverExt in FileCategory.IMAGES.extensions) {
            val model: Any = if (coverPath.startsWith("content://")) Uri.parse(coverPath) else File(coverPath)
            val imageRequest = remember(coverPath, context) {
                ImageRequest.Builder(context)
                    .data(model)
                    .size(120, 120)
                    .bitmapConfig(Bitmap.Config.RGB_565)
                    .memoryCacheKey(coverPath)
                    .diskCacheKey(coverPath)
                    .crossfade(false)
                    .build()
            }
            Box(modifier = modifier.size(badgeSize)) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = file.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(FileIconBadgeShape)
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = FolderAmber,
                        modifier = Modifier.size(12.dp).padding(1.dp)
                    )
                }
            }
            return
        }

        // Empty folder (or non-thumbnail folder): large full-frame folder icon filling the badge
        Box(
            modifier = modifier
                .size(badgeSize)
                .background(folderTint.copy(alpha = 0.14f), FileIconBadgeShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Folder,
                contentDescription = file.displayName,
                tint = folderTint,
                modifier = Modifier.size(badgeSize * 0.82f)
            )
            if (!folderCustomization?.iconKey.isNullOrBlank()) {
                Icon(
                    imageVector = folderBadgeIcon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(badgeSize * 0.36f)
                )
            }
        }
        return
    }

    // 1. Image Thumbnail (Local path or Content URI)
    val thumbPath = if (showThumbnails && !file.isDirectory && ext in FileCategory.IMAGES.extensions) {
        resolveFastThumbnailPath(file)
    } else null

    var thumbnailFailed by remember(thumbPath) { mutableStateOf(false) }
    if (thumbPath != null && !thumbnailFailed) {
        val model: Any = if (thumbPath.startsWith("content://")) Uri.parse(thumbPath) else File(thumbPath)
        val imageRequest = remember(thumbPath, context) {
            ImageRequest.Builder(context)
                .data(model)
                .size(120, 120)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .memoryCacheKey(thumbPath)
                .diskCacheKey(thumbPath)
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = file.displayName,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(badgeSize)
                .clip(FileIconBadgeShape),
            onError = { thumbnailFailed = true }
        )
        return
    }

    // 2. Video Thumbnail (Decoded video frame with subtle play overlay)
    if (showThumbnails && !file.isDirectory && ext in FileCategory.VIDEOS.extensions) {
        VideoThumbnailBadge(
            file = file,
            size = badgeSize,
            modifier = modifier
        )
        return
    }

    // 3. Audio Thumbnail (Embedded album cover art with corner music indicator)
    if (showThumbnails && !file.isDirectory && ext in FileCategory.AUDIO.extensions) {
        AudioThumbnailBadge(
            file = file,
            size = badgeSize,
            modifier = modifier
        )
        return
    }

    // 3b. PDF Page-1 Thumbnail Preview (Issue #18)
    if (showThumbnails && showPdfThumbnails && !file.isDirectory && ext == "pdf") {
        PdfThumbnailBadge(
            file = file,
            size = badgeSize,
            modifier = modifier
        )
        return
    }

    // 3c. EPUB Cover Thumbnail Preview (#40 Phase 1)
    if (showThumbnails && !file.isDirectory && ext == "epub") {
        EpubThumbnailBadge(
            file = file,
            size = badgeSize,
            modifier = modifier
        )
        return
    }

    // 3d. DOCX Embedded Thumbnail Preview (#47)
    if (showThumbnails && !file.isDirectory && ext == "docx") {
        DocxThumbnailBadge(
            file = file,
            size = badgeSize,
            modifier = modifier
        )
        return
    }

    // 4. Display actual application icon for APK files when thumbnails are enabled
    if (showThumbnails && !file.isDirectory && ext.equals("apk", ignoreCase = true)) {
        val apkPath = resolveFastThumbnailPath(file)
        if (apkPath != null && (apkPath.startsWith("content://") || File(apkPath).exists())) {
            AppIcon(
                apkPath = apkPath,
                size = badgeSize,
                modifier = modifier
            )
            return
        }
    }

    val defaultSecondaryColor = MaterialTheme.colorScheme.secondary
    val (icon, tintColor) = remember(file.isDirectory, ext, defaultSecondaryColor) {
        when {
            file.isDirectory -> Icons.Filled.Folder to FolderAmber
            ext == FilePasswordEngine.LOCKED_EXTENSION -> Icons.Filled.Lock to DocumentIndigo
            ext in FileCategory.ARCHIVES.extensions -> Icons.Filled.FolderZip to ArchiveBrown
            ext in FileCategory.IMAGES.extensions -> Icons.Filled.Image to MediaTeal
            ext in FileCategory.VIDEOS.extensions -> Icons.Filled.VideoFile to VideoCoral
            ext in FileCategory.AUDIO.extensions -> Icons.Filled.AudioFile to AudioPurple
            ext == "pdf" -> Icons.Filled.PictureAsPdf to VideoCoral
            ext == "apk" -> Icons.Filled.Android to ApkGreen
            ext in CodeExtensions -> Icons.Filled.Code to DocumentIndigo
            ext in FileCategory.DOCUMENTS.extensions -> Icons.Filled.Description to DocumentIndigo
            else -> Icons.AutoMirrored.Filled.InsertDriveFile to defaultSecondaryColor
        }
    }

    Box(
        modifier = modifier
            .size(badgeSize)
            .background(tintColor.copy(alpha = 0.14f), FileIconBadgeShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = file.displayName,
            tint = tintColor,
            modifier = Modifier.size(badgeSize * 0.57f)
        )
    }
}

@Composable
fun BreadcrumbBar(
    breadcrumbs: List<FileReference>,
    providerType: ProviderType?,
    onCrumbClick: (FileReference) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (providerType != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = providerType.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }

        breadcrumbs.forEachIndexed { index, crumb ->
            val isLast = index == breadcrumbs.lastIndex
            Surface(
                onClick = { onCrumbClick(crumb) },
                color = if (isLast) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("breadcrumb_${crumb.displayName}")
            ) {
                Text(
                    text = crumb.displayName.ifBlank { "/" },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isLast) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            if (!isLast) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private val rowDateFormat = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
}

fun formatParentPathForDisplay(rawPath: String): String {
    val normalized = rawPath.replace('\\', '/').trimEnd('/')
    return when {
        normalized == "/storage/emulated/0" || normalized == "/storage/emulated/0/" -> "Internal Storage"
        normalized.startsWith("/storage/emulated/0/") -> {
            "Internal Storage › " + normalized.removePrefix("/storage/emulated/0/").replace("/", " › ")
        }
        normalized == "/sdcard" || normalized == "/sdcard/" -> "Internal Storage"
        normalized.startsWith("/sdcard/") -> {
            "Internal Storage › " + normalized.removePrefix("/sdcard/").replace("/", " › ")
        }
        else -> normalized.replace("/", " › ").trimStart(' ', '›', ' ')
    }
}

internal fun buildSearchHighlightedText(
    text: String,
    query: String,
    highlightStyle: SpanStyle
): AnnotatedString {
    if (text.isEmpty() || query.isBlank()) {
        return AnnotatedString(text)
    }
    val ranges = RecursiveFileSearchEngine.findHighlightRanges(text, query)
    if (ranges.isEmpty()) {
        return AnnotatedString(text)
    }
    return buildAnnotatedString {
        append(text)
        for (range in ranges) {
            val start = range.first.coerceIn(0, text.length)
            val endExclusive = (range.last + 1).coerceIn(start, text.length)
            if (endExclusive > start) {
                addStyle(highlightStyle, start, endExclusive)
            }
        }
    }
}

/**
 * Master toggle controlling swipe and pull gestures across viewers and browser lists (#61).
 */
val LocalGesturesEnabled = androidx.compose.runtime.compositionLocalOf { true }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemRow(
    file: FileReference,
    isSelected: Boolean,
    isBookmarked: Boolean,
    showThumbnails: Boolean,
    showExtensions: Boolean,
    showPdfThumbnails: Boolean = true,
    preserveThumbnailsInSelection: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDelete: () -> Unit,
    onToggleBookmark: () -> Unit,
    isReadingItem: Boolean = false,
    onToggleReading: (() -> Unit)? = null,
    onShare: () -> Unit,
    onProperties: () -> Unit,
    onDownloadRemote: (() -> Unit)? = null,
    onOpenWith: (() -> Unit)? = null,
    onOpenAs: (() -> Unit)? = null,
    onQuickPreview: (() -> Unit)? = null,
    onViewArchive: (() -> Unit)? = null,
    onOpenParentFolder: (() -> Unit)? = null,
    onCompress: (() -> Unit)? = null,
    onPasswordProtect: (() -> Unit)? = null,
    onToggleNoMedia: (() -> Unit)? = null,
    folderCustomization: FolderCustomization? = null,
    onCustomizeFolder: (() -> Unit)? = null,
    onDrillDownAnalyze: (() -> Unit)? = null,
    showParentPath: Boolean = false,
    highlightQuery: String = "",
    context: android.content.Context = LocalContext.current
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val displayTitle = remember(file.displayName, file.isDirectory, showExtensions) {
        if (!showExtensions && !file.isDirectory && file.displayName.contains('.')) {
            file.displayName.substringBeforeLast('.')
        } else {
            file.displayName
        }
    }
    val highlightBg = MaterialTheme.colorScheme.primaryContainer
    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
    val titleHighlightStyle = remember(highlightBg, highlightFg) {
        SpanStyle(
            fontWeight = FontWeight.Bold,
            color = highlightFg,
            background = highlightBg
        )
    }
    val highlightedTitle = remember(displayTitle, highlightQuery, titleHighlightStyle) {
        buildSearchHighlightedText(displayTitle, highlightQuery, titleHighlightStyle)
    }
    val childCountMeta = file.metadata["childCount"]
    val permissionsMeta = file.metadata["permissions"]
    val appLabelMeta = file.metadata["appLabel"]
    val safMountedMeta = file.metadata["safMounted"]
    val shizukuMountedMeta = file.metadata["shizukuMounted"]
    val rootResolvedMeta = file.metadata["rootResolved"]
    val restrictedMeta = file.metadata["restrictedAppFolder"]
    // Memoize the complete subtitle string — date formatting is relatively expensive
    val subtitleText = remember(
        file.isDirectory,
        file.sizeBytes,
        file.lastModifiedEpochMs,
        childCountMeta,
        permissionsMeta,
        appLabelMeta,
        safMountedMeta,
        shizukuMountedMeta,
        rootResolvedMeta,
        restrictedMeta
    ) {
        val dateStr = if (file.lastModifiedEpochMs <= 0L) ""
        else dateCache.format(
            file.lastModifiedEpochMs,
            rowDateFormat.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        )
        // formattedSize is evaluated once here
        val sizePart = file.formattedSize
        val prefix = if (!appLabelMeta.isNullOrBlank()) "$appLabelMeta  •  " else ""
        val statusSuffix = when {
            shizukuMountedMeta == "true" -> "  •  Shizuku"
            rootResolvedMeta == "true" -> "  •  Root"
            safMountedMeta == "true" -> "  •  SAF Mounted"
            restrictedMeta == "true" -> "  •  Tap to open / mount"
            else -> ""
        }
        if (dateStr.isEmpty()) {
            "$prefix$sizePart$statusSuffix"
        } else {
            "$prefix$sizePart  •  $dateStr$statusSuffix"
        }
    }
    val bookmarked = isBookmarked
    val dividerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    val selectedBgColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (isSelected) {
                    drawRect(color = selectedBgColor)
                }
                val stroke = 1.dp.toPx()
                drawLine(
                    color = dividerColor,
                    start = Offset(0f, size.height - stroke / 2),
                    end = Offset(size.width, size.height - stroke / 2),
                    strokeWidth = stroke
                )
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("file_row_${file.displayName}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
            FileIconBadge(
                file = file,
                showThumbnails = showThumbnails,
                isSelected = isSelected,
                showPdfThumbnails = showPdfThumbnails,
                preserveThumbnailsInSelection = preserveThumbnailsInSelection,
                folderCustomization = folderCustomization,
                context = context
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val isRowVideo = !file.isDirectory && file.extension.lowercase() in FileCategory.VIDEOS.extensions
                val isRowAudio = !file.isDirectory && file.extension.lowercase() in FileCategory.AUDIO.extensions
                var rowVideoMeta by remember(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, isRowVideo) {
                    mutableStateOf(if (isRowVideo) VideoMetadataCache.get(file) else null)
                }
                LaunchedEffect(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, isRowVideo) {
                    if (isRowVideo && rowVideoMeta == null && !VideoMetadataCache.hasFailed(file)) {
                        rowVideoMeta = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            VideoMetadataCache.load(context, file)
                        }
                    }
                }
                var rowAudioMeta by remember(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, isRowAudio) {
                    mutableStateOf(if (isRowAudio) com.example.core.media.AudioMetadataCache.get(file) else null)
                }
                LaunchedEffect(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, isRowAudio) {
                    if (isRowAudio && rowAudioMeta == null && !com.example.core.media.AudioMetadataCache.hasFailed(file)) {
                        rowAudioMeta = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.example.core.media.AudioMetadataCache.load(context, file)
                        }
                    }
                }
                val showRowBadges = !isSelected || preserveThumbnailsInSelection
                val rowAudioResumeRev by com.example.core.media.AudioResumeStore.revision.collectAsState()
                val rowVideoResumeRev by com.example.core.media.VideoResumeStore.revision.collectAsState()
                val rowAudioProgress = remember(file.uriOrPath, rowAudioResumeRev, isRowAudio, showRowBadges) {
                    if (showRowBadges && isRowAudio && com.example.core.media.AudioResumeStore.resumeEnabled) {
                        com.example.core.media.AudioResumeStore.getProgress(context, file.uriOrPath)
                    } else null
                }
                val rowVideoProgress = remember(file.uriOrPath, rowVideoResumeRev, isRowVideo, showRowBadges) {
                    if (showRowBadges && isRowVideo) {
                        com.example.core.media.VideoResumeStore.getProgress(context, file.uriOrPath)
                    } else null
                }
                val rowResolution = if (isRowVideo) {
                    rowVideoMeta?.resolutionLabel ?: VideoMetadataCache.parseResolutionFromFilename(file.displayName)
                } else null
                val rowVideoDuration = if (isRowVideo) rowVideoMeta?.formattedDuration?.takeIf { it.isNotBlank() } else null
                val rowAudioDuration = if (isRowAudio) rowAudioMeta?.formattedDuration?.takeIf { it.isNotBlank() } else null
                val rowResumeProgress = rowAudioProgress ?: rowVideoProgress

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = highlightedTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (file.isDirectory) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (rowResolution != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = Color(0xCC0D2338),
                            border = BorderStroke(0.75.dp, Color(0xFF38BDF8).copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = rowResolution,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF7DD3FC),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (rowVideoDuration != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = rowVideoDuration,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    } else if (rowAudioDuration != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.testTag("audio_row_duration_${file.displayName}")
                        ) {
                            Text(
                                text = rowAudioDuration,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (rowResumeProgress != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(rowResumeProgress.fraction.coerceIn(0.06f, 1f))
                                    .background(Color(0xFF38BDF8))
                            )
                        }
                    }
                    if (bookmarked) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = "Favorited",
                            tint = Color(0xFFE91E63),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showParentPath && !file.parentUriOrPath.isNullOrBlank()) {
                    val formattedParent = remember(file.parentUriOrPath) {
                        formatParentPathForDisplay(file.parentUriOrPath)
                    }
                    val pathHighlightStyle = remember(highlightBg, highlightFg) {
                        SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            color = highlightFg,
                            background = highlightBg.copy(alpha = 0.75f)
                        )
                    }
                    val highlightedParent = remember(formattedParent, highlightQuery, pathHighlightStyle) {
                        buildSearchHighlightedText(formattedParent, highlightQuery, pathHighlightStyle)
                    }
                    Text(
                        text = highlightedParent,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("file_menu_${file.displayName}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "More actions for ${file.displayName}"
                    )
                }
                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        if (onDrillDownAnalyze != null && file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Analyze This Folder") },
                                leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onDrillDownAnalyze()
                                }
                            )
                        }
                        if (onCustomizeFolder != null && file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Customize Folder") },
                                leadingIcon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onCustomizeFolder()
                                }
                            )
                        }
                        if (onOpenParentFolder != null && !file.parentUriOrPath.isNullOrBlank()) {
                            DropdownMenuItem(
                                text = { Text("Open Containing Folder") },
                                leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenParentFolder()
                                }
                            )
                        }
                        if (onOpenWith != null && !file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Open With...") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenWith()
                                }
                            )
                        }
                        if (onOpenAs != null && !file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Open as...") },
                                leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenAs()
                                }
                            )
                        }
                        if (onQuickPreview != null && !file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Quick Preview") },
                                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onQuickPreview()
                                }
                            )
                        }
                        if (onViewArchive != null) {
                            DropdownMenuItem(
                                text = { Text("View Archive") },
                                leadingIcon = { Icon(Icons.Filled.FolderZip, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onViewArchive()
                                }
                            )
                        }
                        if (onDownloadRemote != null && !file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Download to Local") },
                                leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onDownloadRemote()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy") },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onCopy()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Cut / Move") },
                            leadingIcon = { Icon(Icons.Filled.ContentCut, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onCut()
                            }
                        )
                        if (onCompress != null) {
                            DropdownMenuItem(
                                text = { Text("Compress to Archive") },
                                leadingIcon = { Icon(Icons.Filled.FolderZip, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onCompress()
                                }
                            )
                        }
                        if (onPasswordProtect != null) {
                            val isLocked = file.extension.equals(FilePasswordEngine.LOCKED_EXTENSION, ignoreCase = true)
                            DropdownMenuItem(
                                text = {
                                    Text(if (isLocked) "Unlock / Manage Password" else "Password Protection...")
                                },
                                leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onPasswordProtect()
                                }
                            )
                        }
                        if (onToggleNoMedia != null && file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Media Visibility (.nomedia)") },
                                leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onToggleNoMedia()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (bookmarked) "Remove from Favorites" else "Add to Favorites") },
                            leadingIcon = {
                                Icon(
                                    if (bookmarked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (bookmarked) Color(0xFFE91E63) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleBookmark()
                            }
                        )
                        if (onToggleReading != null && isReadingListEligible(file.extension, file.isDirectory)) {
                            DropdownMenuItem(
                                text = { Text(if (isReadingItem) "Remove from Reading" else "Add to Reading") },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        tint = if (isReadingItem) Color(0xFF00897B) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleReading()
                                }
                            )
                        }
                        if (!file.isDirectory) {
                            DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onShare()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Properties & Hashes") },
                            leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onProperties()
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileItemGridCard(
    file: FileReference,
    isSelected: Boolean,
    showThumbnails: Boolean,
    onClick: () -> Unit,
    showPdfThumbnails: Boolean = true,
    preserveThumbnailsInSelection: Boolean = false,
    onLongClick: () -> Unit,
    onProperties: () -> Unit,
    highlightQuery: String = "",
    showParentPath: Boolean = false,
    richVideoCards: Boolean = true,
    folderCollagePreviews: Boolean = true,
    folderCollageStyle: FolderCollageStyle = FolderCollageStyle.POLAROID_FOLDER,
    folderCustomization: FolderCustomization? = null,
    onCustomizeFolder: (() -> Unit)? = null,
    showHiddenFiles: Boolean = false,
    isAnimatingVideoPreview: Boolean = false,
    onVideoPreviewCycleComplete: (() -> Unit)? = null,
    isBookmarked: Boolean = false,
    onRename: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onCut: (() -> Unit)? = null,
    onToggleBookmark: (() -> Unit)? = null,
    isReadingItem: Boolean = false,
    onToggleReading: (() -> Unit)? = null,
    onQuickPreview: (() -> Unit)? = null,
    onOpenParentFolder: (() -> Unit)? = null,
    onViewArchive: (() -> Unit)? = null,
    onDownloadRemote: (() -> Unit)? = null,
    onPasswordProtect: (() -> Unit)? = null,
    onToggleNoMedia: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onOpenWith: (() -> Unit)? = null,
    onOpenAs: (() -> Unit)? = null,
    context: android.content.Context = LocalContext.current
) {
    val formattedSize = remember(file.isDirectory, file.sizeBytes, file.metadata["childCount"]) {
        file.formattedSize
    }
    val highlightBg = MaterialTheme.colorScheme.primaryContainer
    val highlightFg = MaterialTheme.colorScheme.onPrimaryContainer
    val gridHighlightStyle = remember(highlightBg, highlightFg) {
        SpanStyle(
            fontWeight = FontWeight.Bold,
            color = highlightFg,
            background = highlightBg
        )
    }
    val highlightedName = remember(file.displayName, highlightQuery, gridHighlightStyle) {
        buildSearchHighlightedText(file.displayName, highlightQuery, gridHighlightStyle)
    }
    val childCountLabel = if (file.isDirectory) {
        file.metadata["childCount"]?.takeIf { it.isNotBlank() }?.let { count ->
            if (count == "1") "1 item" else "$count items"
        }
    } else null
    val extensionChip = if (!file.isDirectory) {
        file.extension.takeIf { it.isNotBlank() }?.uppercase()?.take(5)
    } else null

    val extLower = file.extension.lowercase()
    val isImageMedia = showThumbnails && !file.isDirectory && extLower in FileCategory.IMAGES.extensions
    val isVideoFile = !file.isDirectory && extLower in FileCategory.VIDEOS.extensions
    val isVideoMedia = showThumbnails && isVideoFile
    val isAudioMedia = showThumbnails && !file.isDirectory && extLower in FileCategory.AUDIO.extensions
    val isAudioFile = !file.isDirectory && extLower in FileCategory.AUDIO.extensions
    val isPdfMedia = showThumbnails && showPdfThumbnails && !file.isDirectory && extLower == "pdf"
    val isEpubMedia = showThumbnails && !file.isDirectory && extLower == "epub"
    val isDocxMedia = showThumbnails && !file.isDirectory && extLower == "docx"
    val isImageFile = !file.isDirectory && extLower in FileCategory.IMAGES.extensions
    val hidePreviewForSelection = isSelected && !preserveThumbnailsInSelection
    val showRichVideoUi = isVideoFile && richVideoCards && !hidePreviewForSelection
    val showRichAudioUi = isAudioFile && richVideoCards && !hidePreviewForSelection
    val showRichImageUi = isImageFile && richVideoCards && !hidePreviewForSelection

    // Always load video metadata (resolution badge 4K/1080p/720p + duration) for ALL video files
    val shouldLoadVideoMeta = isVideoFile && !hidePreviewForSelection
    var videoMeta by remember(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, shouldLoadVideoMeta) {
        mutableStateOf(if (shouldLoadVideoMeta) VideoMetadataCache.get(file) else null)
    }
    LaunchedEffect(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, shouldLoadVideoMeta) {
        if (shouldLoadVideoMeta && videoMeta == null && !VideoMetadataCache.hasFailed(file)) {
            videoMeta = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                VideoMetadataCache.load(context, file)
            }
        }
    }
    // Bounds-only image metadata (resolution tier + megapixel badge) for rich image cards (#28)
    val shouldLoadImageMeta = isImageFile && richVideoCards && !hidePreviewForSelection
    var imageMeta by remember(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, shouldLoadImageMeta) {
        mutableStateOf(if (shouldLoadImageMeta) ImageMetadataCache.get(file) else null)
    }
    LaunchedEffect(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, shouldLoadImageMeta) {
        if (shouldLoadImageMeta && imageMeta == null && !ImageMetadataCache.hasFailed(file)) {
            imageMeta = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ImageMetadataCache.load(context, file)
            }
        }
    }
    val resumeRevision by VideoResumeStore.revision.collectAsState()
    val audioResumeRevision by com.example.core.media.AudioResumeStore.revision.collectAsState()
    var audioMeta by remember(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, isAudioFile, hidePreviewForSelection) {
        mutableStateOf(if (isAudioFile && !hidePreviewForSelection) com.example.core.media.AudioMetadataCache.get(file) else null)
    }
    LaunchedEffect(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, isAudioFile, hidePreviewForSelection) {
        if (isAudioFile && !hidePreviewForSelection && audioMeta == null && !com.example.core.media.AudioMetadataCache.hasFailed(file)) {
            audioMeta = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.example.core.media.AudioMetadataCache.load(context, file)
            }
        }
    }
    val resumeProgress = remember(file.uriOrPath, resumeRevision, audioResumeRevision, showRichVideoUi, showRichAudioUi) {
        when {
            showRichVideoUi -> VideoResumeStore.getProgress(context, file.uriOrPath)
            showRichAudioUi && com.example.core.media.AudioResumeStore.resumeEnabled ->
                com.example.core.media.AudioResumeStore.getProgress(context, file.uriOrPath)
            else -> null
        }
    }
    var showCardOverflowMenu by remember(file.uriOrPath) { mutableStateOf(false) }
    var showMoreOverflowOptions by remember(file.uriOrPath) { mutableStateOf(false) }
    val cardScope = rememberCoroutineScope()

    // Smart folder collage previews (loose files, mixed files+subfolders, 1..4 subfolders, or big empty folder)
    val customFolderPhotos = folderCustomization?.customPhotoPaths.orEmpty()
    val shouldLoadFolderCollage = file.isDirectory && (folderCollagePreviews || customFolderPhotos.isNotEmpty()) && !hidePreviewForSelection
    var folderCollageSummary by remember(file.uriOrPath, file.lastModifiedEpochMs, shouldLoadFolderCollage, showHiddenFiles, customFolderPhotos, showPdfThumbnails) {
        mutableStateOf(
            if (shouldLoadFolderCollage) {
                FolderCollageCache.getSummary(
                    file,
                    customFolderPhotos,
                    includePdfThumbnails = showPdfThumbnails,
                    showHiddenFiles = showHiddenFiles
                )
            } else null
        )
    }
    LaunchedEffect(file.uriOrPath, file.lastModifiedEpochMs, shouldLoadFolderCollage, showHiddenFiles, customFolderPhotos, showPdfThumbnails) {
        if (shouldLoadFolderCollage && folderCollageSummary == null) {
            folderCollageSummary = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                FolderCollageCache.loadSummary(
                    context = context,
                    folder = file,
                    showHiddenFiles = showHiddenFiles,
                    targetPx = 160,
                    customPhotoPaths = customFolderPhotos,
                    includePdfThumbnails = showPdfThumbnails
                )
            }
        }
    }
    val folderCoverPath = if (showThumbnails && file.isDirectory && !folderCollagePreviews) {
        file.metadata["coverUri"]?.takeIf { path ->
            path.isNotBlank() && path.substringAfterLast('.', "").lowercase() in FileCategory.IMAGES.extensions
        }
    } else null

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isSelected && preserveThumbnailsInSelection) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        shape = GridCardShape,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("file_grid_${file.displayName}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val imageThumbPath = remember(file.uriOrPath, isImageMedia) {
                if (isImageMedia) resolveFastThumbnailPath(file) else null
            }
            var imageThumbnailFailed by remember(imageThumbPath) { mutableStateOf(false) }
            val hasUsableImageThumb = imageThumbPath != null && !imageThumbnailFailed
            val mediaCacheKey = remember(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes, isPdfMedia, isEpubMedia, isDocxMedia) {
                when {
                    isPdfMedia -> MediaThumbnailCache.getPdfCacheKey(file)
                    isEpubMedia -> MediaThumbnailCache.getEpubCacheKey(file)
                    isDocxMedia -> MediaThumbnailCache.getDocxCacheKey(file)
                    else -> MediaThumbnailCache.getCacheKey(file)
                }
            }
            var heroMediaBitmap by remember(mediaCacheKey, isVideoMedia, isAudioMedia, isPdfMedia, isEpubMedia, isDocxMedia) {
                mutableStateOf(
                    if (isVideoMedia || isAudioMedia || isPdfMedia || isEpubMedia || isDocxMedia) MediaThumbnailCache.get(mediaCacheKey) else null
                )
            }
            LaunchedEffect(mediaCacheKey, isVideoMedia, isAudioMedia, isPdfMedia, isEpubMedia, isDocxMedia) {
                if ((isVideoMedia || isAudioMedia || isPdfMedia || isEpubMedia || isDocxMedia) &&
                    heroMediaBitmap == null &&
                    !MediaThumbnailCache.hasNoThumbnail(mediaCacheKey)
                ) {
                    val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        when {
                            isVideoMedia -> MediaThumbnailCache.loadVideoThumbnail(context, file, targetPx = 320)
                            isPdfMedia -> MediaThumbnailCache.loadPdfThumbnail(context, file, targetPx = 280)
                            isEpubMedia -> MediaThumbnailCache.loadEpubThumbnail(context, file, targetPx = 280)
                            isDocxMedia -> MediaThumbnailCache.loadDocxThumbnail(context, file, targetPx = 280)
                            else -> MediaThumbnailCache.loadAudioThumbnail(context, file, targetPx = 320)
                        }
                    }
                    if (loaded != null) heroMediaBitmap = loaded
                }
            }

            // Issue #14: Sequential animated video preview frames when this card is active in queue
            var activeAnimatedFrame by remember(mediaCacheKey) { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(mediaCacheKey, isAnimatingVideoPreview, isVideoMedia, isSelected) {
                if (!isAnimatingVideoPreview || !isVideoMedia || isSelected) {
                    activeAnimatedFrame = null
                    return@LaunchedEffect
                }
                val frames = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    VideoAnimatedFramesCache.loadFrames(context, file, targetPx = 240)
                }
                if (frames.size < 2) {
                    delay(200L)
                    onVideoPreviewCycleComplete?.invoke()
                    return@LaunchedEffect
                }
                try {
                    for (frame in frames) {
                        activeAnimatedFrame = frame
                        delay(650L)
                    }
                } finally {
                    activeAnimatedFrame = null
                }
                onVideoPreviewCycleComplete?.invoke()
            }

            val displayedVideoBitmap = activeAnimatedFrame ?: heroMediaBitmap
            val folderTiles = folderCollageSummary?.tiles.orEmpty()
            val hasFullBleedHero = !hidePreviewForSelection && (
                folderCoverPath != null ||
                    folderTiles.any { it is FolderCollageTile.Thumbnail } ||
                    hasUsableImageThumb ||
                    displayedVideoBitmap != null
                )
            val resolvedVideoResolution = if (isVideoFile) {
                videoMeta?.resolutionLabel ?: VideoMetadataCache.parseResolutionFromFilename(file.displayName)
            } else null
            val resolvedImageTier = if (showRichImageUi) {
                imageMeta?.let { ImageMetadataCache.resolutionTier(it.width, it.height) }
            } else null
            val topLeftBadgeText = when {
                resolvedVideoResolution != null -> resolvedVideoResolution
                resolvedImageTier != null -> resolvedImageTier
                else -> extensionChip
            }
            val isResolutionBadge = resolvedVideoResolution != null || resolvedImageTier != null
            val cornerBadgeText = when {
                file.isDirectory -> childCountLabel
                showRichVideoUi -> videoMeta?.formattedDuration ?: formattedSize.takeIf { it.isNotBlank() }
                showRichAudioUi -> audioMeta?.formattedDuration?.takeIf { it.isNotBlank() } ?: formattedSize.takeIf { it.isNotBlank() }
                showRichImageUi -> imageMeta?.let { ImageMetadataCache.megapixelLabel(it.width, it.height) }
                    ?: formattedSize.takeIf { it.isNotBlank() }
                else -> formattedSize.takeIf { it.isNotBlank() }
            }
            val badgeBg = if (hasFullBleedHero) {
                Color.Black.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
            }
            val badgeFg = if (hasFullBleedHero) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.05f)
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    !hidePreviewForSelection && folderCoverPath != null -> {
                        val model: Any = if (folderCoverPath.startsWith("content://")) Uri.parse(folderCoverPath) else File(folderCoverPath)
                        val req = remember(folderCoverPath, context) {
                            ImageRequest.Builder(context)
                                .data(model)
                                .size(360, 260)
                                .bitmapConfig(Bitmap.Config.RGB_565)
                                .memoryCacheKey("grid_cover_$folderCoverPath")
                                .diskCacheKey("grid_cover_$folderCoverPath")
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = file.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    !hidePreviewForSelection && file.isDirectory -> {
                        StyledFolderCollageView(
                            style = folderCollageStyle,
                            tiles = if (folderCollagePreviews || customFolderPhotos.isNotEmpty()) folderTiles else emptyList(),
                            folderName = file.displayName,
                            customization = folderCustomization,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    !hidePreviewForSelection && imageThumbPath != null && !imageThumbnailFailed -> {
                        val model: Any = if (imageThumbPath.startsWith("content://")) Uri.parse(imageThumbPath) else File(imageThumbPath)
                        val req = remember(imageThumbPath, context) {
                            ImageRequest.Builder(context)
                                .data(model)
                                .size(360, 260)
                                .bitmapConfig(Bitmap.Config.RGB_565)
                                .memoryCacheKey("grid_img_$imageThumbPath")
                                .diskCacheKey("grid_img_$imageThumbPath")
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = file.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            onError = { imageThumbnailFailed = true }
                        )
                    }
                    !hidePreviewForSelection && displayedVideoBitmap != null -> {
                        Crossfade(
                            targetState = displayedVideoBitmap,
                            label = "video_thumb_frame"
                        ) { bmp ->
                            Image(
                                bitmap = bmp,
                                contentDescription = file.displayName,
                                contentScale = ContentScale.Crop,
                                alignment = if (isPdfMedia) Alignment.TopCenter else Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (isPdfMedia) Color.White else Color.Transparent)
                            )
                        }
                        if (isVideoMedia) {
                            if (showRichVideoUi) {
                                // Compact bottom-left play pill matching rich video card layout (#10)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 6.dp, bottom = if (resumeProgress != null) 9.dp else 6.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        FileIconBadge(
                            file = file,
                            showThumbnails = showThumbnails,
                            isSelected = isSelected && !preserveThumbnailsInSelection,
                            badgeSize = 72.dp,
                            showPdfThumbnails = showPdfThumbnails,
                            preserveThumbnailsInSelection = preserveThumbnailsInSelection,
                            context = context
                        )
                    }
                }
                if (isSelected && preserveThumbnailsInSelection) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(26.dp)
                            .testTag("grid_selection_badge_${file.displayName}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                if (topLeftBadgeText != null && !hidePreviewForSelection) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg,
                        border = if (isResolutionBadge) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.20f)) else null,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = topLeftBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                // Top-right 3-dot overflow menu (⋮) for ALL boxed/grid items with expandable "More options"
                if (!isSelected) {
                    val hasExtraOptions = onRename != null || onCopy != null || onCut != null ||
                        onToggleBookmark != null || onQuickPreview != null || onOpenParentFolder != null ||
                        onViewArchive != null || onDownloadRemote != null || onPasswordProtect != null ||
                        (onToggleNoMedia != null && file.isDirectory)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (hasFullBleedHero) Color.Black.copy(alpha = 0.78f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                            border = if (hasFullBleedHero) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.28f)) else null,
                            modifier = Modifier.size(28.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    showMoreOverflowOptions = false
                                    showCardOverflowMenu = true
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag(if (isVideoFile) "video_card_overflow_${file.displayName}" else "grid_card_overflow_${file.displayName}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "More actions for ${file.displayName}",
                                    tint = if (hasFullBleedHero) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showCardOverflowMenu,
                            onDismissRequest = {
                                showCardOverflowMenu = false
                                showMoreOverflowOptions = false
                            }
                        ) {
                            if (file.isDirectory && onCustomizeFolder != null) {
                                DropdownMenuItem(
                                    text = { Text("Customize Folder") },
                                    leadingIcon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                                    onClick = {
                                        showCardOverflowMenu = false
                                        onCustomizeFolder()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        when {
                                            (isVideoFile || isAudioFile) && resumeProgress != null -> "Resume"
                                            isVideoFile || isAudioFile -> "Play"
                                            else -> "Open"
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (isVideoFile) Icons.Filled.PlayArrow else Icons.Filled.Folder,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showCardOverflowMenu = false
                                    onClick()
                                }
                            )
                            if (onOpenWith != null && !file.isDirectory) {
                                DropdownMenuItem(
                                    text = { Text("Open With...") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                                    onClick = {
                                        showCardOverflowMenu = false
                                        onOpenWith()
                                    }
                                )
                            }
                            if (onOpenAs != null && !file.isDirectory) {
                                DropdownMenuItem(
                                    text = { Text("Open as...") },
                                    leadingIcon = { Icon(Icons.Filled.Category, contentDescription = null) },
                                    onClick = {
                                        showCardOverflowMenu = false
                                        onOpenAs()
                                    }
                                )
                            }
                            if (onShare != null && !file.isDirectory) {
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                    onClick = {
                                        showCardOverflowMenu = false
                                        onShare()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Properties & Hashes") },
                                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                onClick = {
                                    showCardOverflowMenu = false
                                    onProperties()
                                }
                            )
                            if (hasExtraOptions) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (showMoreOverflowOptions) "Hide More Options" else "More Options",
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (showMoreOverflowOptions) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = { showMoreOverflowOptions = !showMoreOverflowOptions }
                                )
                                if (showMoreOverflowOptions) {
                                    if (onQuickPreview != null && !file.isDirectory) {
                                        DropdownMenuItem(
                                            text = { Text("Quick Preview") },
                                            leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onQuickPreview()
                                            }
                                        )
                                    }
                                    if (onOpenParentFolder != null && !file.parentUriOrPath.isNullOrBlank()) {
                                        DropdownMenuItem(
                                            text = { Text("Open Containing Folder") },
                                            leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onOpenParentFolder()
                                            }
                                        )
                                    }
                                    if (onViewArchive != null) {
                                        DropdownMenuItem(
                                            text = { Text("View Archive") },
                                            leadingIcon = { Icon(Icons.Filled.FolderZip, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onViewArchive()
                                            }
                                        )
                                    }
                                    if (onDownloadRemote != null && !file.isDirectory) {
                                        DropdownMenuItem(
                                            text = { Text("Download to Local") },
                                            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onDownloadRemote()
                                            }
                                        )
                                    }
                                    if (onRename != null) {
                                        DropdownMenuItem(
                                            text = { Text("Rename") },
                                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onRename()
                                            }
                                        )
                                    }
                                    if (onCopy != null) {
                                        DropdownMenuItem(
                                            text = { Text("Copy") },
                                            leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onCopy()
                                            }
                                        )
                                    }
                                    if (onCut != null) {
                                        DropdownMenuItem(
                                            text = { Text("Cut / Move") },
                                            leadingIcon = { Icon(Icons.Filled.ContentCut, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onCut()
                                            }
                                        )
                                    }
                                    if (onPasswordProtect != null) {
                                        val isLocked = file.extension.equals(FilePasswordEngine.LOCKED_EXTENSION, ignoreCase = true)
                                        DropdownMenuItem(
                                            text = { Text(if (isLocked) "Unlock / Manage Password" else "Password Protection...") },
                                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onPasswordProtect()
                                            }
                                        )
                                    }
                                    if (isImageFile) {
                                        DropdownMenuItem(
                                            text = { Text("Set as Home Wallpaper") },
                                            leadingIcon = { Icon(Icons.Filled.Wallpaper, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                cardScope.launch {
                                                    val res = MediaSetterEngine.setWallpaper(context, file, lockScreen = false)
                                                    Toast.makeText(
                                                        context,
                                                        res.fold({ "Home screen wallpaper set" }, { "Could not set wallpaper: ${it.message}" }),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        )
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                            DropdownMenuItem(
                                                text = { Text("Set as Lock Screen Wallpaper") },
                                                leadingIcon = { Icon(Icons.Filled.Wallpaper, contentDescription = null) },
                                                onClick = {
                                                    showCardOverflowMenu = false
                                                    cardScope.launch {
                                                        val res = MediaSetterEngine.setWallpaper(context, file, lockScreen = true)
                                                        Toast.makeText(
                                                            context,
                                                            res.fold({ "Lock screen wallpaper set" }, { "Could not set wallpaper: ${it.message}" }),
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    if (isAudioFile) {
                                        DefaultSoundType.entries.forEach { soundType ->
                                            val soundIcon = when (soundType) {
                                                DefaultSoundType.RINGTONE -> Icons.Filled.MusicNote
                                                DefaultSoundType.NOTIFICATION -> Icons.Filled.Notifications
                                                DefaultSoundType.ALARM -> Icons.Filled.Alarm
                                            }
                                            DropdownMenuItem(
                                                text = { Text("Set as ${soundType.label}") },
                                                leadingIcon = { Icon(soundIcon, contentDescription = null) },
                                                onClick = {
                                                    showCardOverflowMenu = false
                                                    if (MediaSetterEngine.needsWriteSettings(context)) {
                                                        Toast.makeText(
                                                            context,
                                                            "Allow OpenFile to modify system settings, then try again",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                        MediaSetterEngine.openWriteSettingsPermission(context)
                                                    } else {
                                                        cardScope.launch {
                                                            val res = MediaSetterEngine.setDefaultSound(context, file, soundType)
                                                            Toast.makeText(
                                                                context,
                                                                res.fold({ "${soundType.label} set" }, { "Could not set ${soundType.label}: ${it.message}" }),
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    if (onToggleNoMedia != null && file.isDirectory) {
                                        DropdownMenuItem(
                                            text = { Text("Media Visibility (.nomedia)") },
                                            leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onToggleNoMedia()
                                            }
                                        )
                                    }
                                    if (onToggleBookmark != null) {
                                        DropdownMenuItem(
                                            text = { Text(if (isBookmarked) "Remove from Favorites" else "Add to Favorites") },
                                            leadingIcon = {
                                                Icon(
                                                    if (isBookmarked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                                    contentDescription = null,
                                                    tint = if (isBookmarked) Color(0xFFE91E63) else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onToggleBookmark()
                                            }
                                        )
                                    }
                                    if (onToggleReading != null && isReadingListEligible(file.extension, file.isDirectory)) {
                                        DropdownMenuItem(
                                            text = { Text(if (isReadingItem) "Remove from Reading" else "Add to Reading") },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.MenuBook,
                                                    contentDescription = null,
                                                    tint = if (isReadingItem) Color(0xFF00897B) else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            },
                                            onClick = {
                                                showCardOverflowMenu = false
                                                onToggleReading()
                                            }
                                        )
                                    }
                                }
                            }
                            if (onDelete != null) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showCardOverflowMenu = false
                                        onDelete()
                                    }
                                )
                            }
                        }
                    }
                }
                // Conditional bottom-left tag (RAW / HDR) on rich image cards (#28)
                val imageFormatTag = remember(file.uriOrPath, file.displayName, file.metadata, showRichImageUi) {
                    if (showRichImageUi) ImageMetadataCache.detectFormatTag(file) else null
                }
                if (imageFormatTag != null && !isSelected && imageFormatTag != topLeftBadgeText) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 6.dp, bottom = 6.dp)
                            .testTag("image_card_format_tag_${file.displayName}")
                    ) {
                        Text(
                            text = imageFormatTag,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                val activeProgress = if (showRichVideoUi || showRichAudioUi) resumeProgress else null
                if (cornerBadgeText != null && !isSelected) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(
                                end = 6.dp,
                                bottom = if (activeProgress != null) 9.dp else 6.dp
                            )
                            .then(
                                if (showRichAudioUi) Modifier.testTag("audio_card_duration_${file.displayName}")
                                else Modifier
                            )
                    ) {
                        Text(
                            text = cornerBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                // Issue #10 & #43: Playback progress bar along the bottom edge of video & audio thumbnails
                if (activeProgress != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(activeProgress.fraction.coerceIn(0.04f, 1f))
                                .background(Color(0xFF38BDF8))
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = highlightedName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isBookmarked) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = "Favorited",
                            tint = Color(0xFFE91E63),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (showRichVideoUi || showRichAudioUi || showRichImageUi) {
                    if (resumeProgress != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = FolderAmber.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, FolderAmber.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "Resume",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FolderAmber,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    val metaLabel = buildString {
                        append(extensionChip ?: if (showRichAudioUi) "Audio" else "Video")
                        if (formattedSize.isNotBlank()) {
                            append(" • ")
                            append(formattedSize)
                        }
                    }
                    Text(
                        text = metaLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Smart 1-to-4 cell collage filling a folder grid tile:
 * supports loose media thumbnails, non-media loose file icons, mixed file+subfolder tiles,
 * and 1..4 nested subfolder icons (#11).
 */
@Composable
internal fun FolderCollageGrid(
    tiles: List<FolderCollageTile>,
    contentDescription: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val items = tiles.take(4)
    val gap = if (compact) 1.5.dp else 3.dp
    when (items.size) {
        1 -> {
            FolderCollageCell(
                tile = items[0],
                contentDescription = contentDescription,
                compact = compact,
                modifier = modifier
            )
        }
        2 -> {
            Row(
                modifier = modifier,
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                FolderCollageCell(
                    tile = items[0],
                    contentDescription = contentDescription,
                compact = compact,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                FolderCollageCell(
                    tile = items[1],
                    contentDescription = contentDescription,
                compact = compact,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
        3 -> {
            Row(
                modifier = modifier,
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                FolderCollageCell(
                    tile = items[0],
                    contentDescription = contentDescription,
                compact = compact,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    FolderCollageCell(
                        tile = items[1],
                        contentDescription = contentDescription,
                compact = compact,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    FolderCollageCell(
                        tile = items[2],
                        contentDescription = contentDescription,
                compact = compact,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }
        }
        else -> {
            Column(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    FolderCollageCell(
                        tile = items[0],
                        contentDescription = contentDescription,
                compact = compact,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    FolderCollageCell(
                        tile = items[1],
                        contentDescription = contentDescription,
                compact = compact,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    FolderCollageCell(
                        tile = items[2],
                        contentDescription = contentDescription,
                compact = compact,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    FolderCollageCell(
                        tile = items[3],
                        contentDescription = contentDescription,
                compact = compact,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderCollageCell(
    tile: FolderCollageTile,
    contentDescription: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val cornerRadius = if (compact) 3.dp else 6.dp
    when (tile) {
        is FolderCollageTile.Thumbnail -> {
            Image(
                bitmap = tile.bitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier.clip(RoundedCornerShape(cornerRadius))
            )
        }
        is FolderCollageTile.Subfolder -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(FolderAmber.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = tile.name,
                    tint = FolderAmber,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (compact) 2.dp else 6.dp)
                )
            }
        }
        is FolderCollageTile.FileIcon -> {
            val ext = tile.extension.lowercase()
            val (icon, tint) = when {
                ext == "apk" -> Icons.Filled.Android to Color(0xFF4CAF50)
                ext in FileCategory.ARCHIVES.extensions -> Icons.Filled.FolderZip to Color(0xFFFF9800)
                ext in FileCategory.AUDIO.extensions -> Icons.Filled.AudioFile to Color(0xFFAB47BC)
                ext in FileCategory.VIDEOS.extensions -> Icons.Filled.PlayArrow to Color(0xFFEF5350)
                ext in FileCategory.DOCUMENTS.extensions -> Icons.Filled.Description to Color(0xFF42A5F5)
                else -> Icons.AutoMirrored.Filled.InsertDriveFile to MaterialTheme.colorScheme.primary
            }
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                if (compact) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tile.displayName,
                        tint = tint,
                        modifier = Modifier.fillMaxSize().padding(2.dp)
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tile.displayName,
                            tint = tint,
                            modifier = Modifier.size(26.dp)
                        )
                        if (ext.isNotBlank()) {
                            Text(
                                text = ext.uppercase().take(4),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConflictResolutionDialog(
    prompt: ConflictPromptRequest,
    onResolve: (ConflictResolution, Boolean) -> Unit
) {
    var applyToAll by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {},
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = FolderAmber
            )
        },
        title = { Text("File Conflict Detected") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "An item named '${prompt.conflictingName}' already exists in '${prompt.destinationDirectory.displayName}'.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Source size: ${formatByteSize(prompt.sourceFile.sizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Checkbox(
                        checked = applyToAll,
                        onCheckedChange = { applyToAll = it }
                    )
                    Text(
                        text = "Apply this choice to all remaining conflicts",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = { onResolve(ConflictResolution.KEEP_BOTH, applyToAll) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conflict_keep_both")
                ) {
                    Text("Keep Both (Auto-Rename)")
                }
                FilledTonalButton(
                    onClick = { onResolve(ConflictResolution.OVERWRITE, applyToAll) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conflict_overwrite")
                ) {
                    Text("Overwrite Destination")
                }
                OutlinedButton(
                    onClick = { onResolve(ConflictResolution.SKIP, applyToAll) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("conflict_skip")
                ) {
                    Text("Skip This File")
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilePropertiesModalSheet(
    file: FileReference,
    checksums: FileChecksums?,
    isComputingChecksums: Boolean = false,
    onComputeFullChecksums: (() -> Unit)? = null,
    apkInfo: ApkArchiveInfo?,
    onDismiss: () -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenExternal: (FileReference) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val modifiedFormatted = remember(file.lastModifiedEpochMs) {
        if (file.lastModifiedEpochMs <= 0L) "Unknown"
        else SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(file.lastModifiedEpochMs))
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                FileIconBadge(
                    file = file,
                    showThumbnails = true,
                    isSelected = false,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = file.uriOrPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider()

            PropertyKeyValueRow("Provider", file.providerType.label)
            PropertyKeyValueRow("Type / MIME", file.mimeType)
            PropertyKeyValueRow("Size", "${formatByteSize(file.sizeBytes)} (${file.sizeBytes} bytes)")
            PropertyKeyValueRow("Last Modified", modifiedFormatted)
            PropertyKeyValueRow("Permissions", file.permissionsString)

            // Type-aware media metadata (#27): loaded asynchronously so the sheet opens instantly.
            if (MediaDetailsEngine.isMediaFile(file)) {
                HorizontalDivider()
                Text(
                    text = "Media Details",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                val mediaContext = LocalContext.current
                val mediaDetails by produceState<MediaDetails?>(initialValue = null, file) {
                    value = MediaDetailsEngine.load(mediaContext, file)
                }
                val details = mediaDetails
                when {
                    details == null -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Reading media metadata...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    details.fields.isEmpty() -> {
                        Text(
                            text = "No media metadata available for this file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        details.fields.forEach { field ->
                            PropertyKeyValueRow(field.label, field.value)
                        }
                    }
                }
            }

            // Rich folder analytics (#27 follow-up): async, cancellable, symlink-safe scan.
            val localDir = remember(file) { com.example.core.media.FolderDetailsEngine.localDirectoryFor(file) }
            if (localDir != null) {
                HorizontalDivider()
                var scanCancelled by remember(localDir) { mutableStateOf(false) }
                var folderDetails by remember(localDir) { mutableStateOf<com.example.core.media.FolderDetails?>(null) }
                LaunchedEffect(localDir, scanCancelled) {
                    if (!scanCancelled && folderDetails == null) {
                        folderDetails = runCatching {
                            com.example.core.media.FolderDetailsEngine.analyze(localDir)
                        }.getOrNull()
                    }
                }
                val fd = folderDetails
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Folder Details",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    when {
                        fd == null && !scanCancelled -> {
                            TextButton(
                                onClick = { scanCancelled = true },
                                modifier = Modifier.testTag("folder_details_cancel")
                            ) {
                                Text("Cancel Scan")
                            }
                        }
                        fd != null -> {
                            val summaryContext = LocalContext.current
                            TextButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(fd.formatSummary(file.displayName)))
                                    Toast.makeText(summaryContext, "Folder summary copied", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("folder_details_copy_summary")
                            ) {
                                Text("Copy Summary")
                            }
                        }
                    }
                }
                when {
                    scanCancelled && fd == null -> {
                        Text(
                            text = "Folder scan cancelled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    fd == null -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scanning folder contents...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    else -> {
                        PropertyKeyValueRow(
                            "Direct Items",
                            "${formatPlural(fd.directFiles, "file")} • ${formatPlural(fd.directSubfolders, "subfolder")}"
                        )
                        PropertyKeyValueRow(
                            "Total (Recursive)",
                            "${formatPlural(fd.recursiveFiles, "file")} • ${formatPlural(fd.recursiveSubfolders, "subfolder")}"
                        )
                        PropertyKeyValueRow("Total Size", com.example.core.media.FolderDetails.formatBytes(fd.totalSizeBytes))
                        if (fd.hiddenItems > 0) {
                            PropertyKeyValueRow("Hidden Items", "${fd.hiddenItems}")
                        }
                        if (fd.largestFileName != null) {
                            PropertyKeyValueRow(
                                "Largest File",
                                "${fd.largestFileName} (${com.example.core.media.FolderDetails.formatBytes(fd.largestFileSizeBytes)})"
                            )
                        }
                        if (fd.newestModifiedEpochMs > 0L) {
                            PropertyKeyValueRow(
                                "Newest Modified",
                                com.example.core.media.FolderDetails.formatTimestamp(fd.newestModifiedEpochMs)
                            )
                        }
                        if (fd.oldestModifiedEpochMs > 0L) {
                            PropertyKeyValueRow(
                                "Oldest Modified",
                                com.example.core.media.FolderDetails.formatTimestamp(fd.oldestModifiedEpochMs)
                            )
                        }
                        if (fd.categoryBreakdown.isNotEmpty()) {
                            Text(
                                text = "Breakdown by Type",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            fd.categoryBreakdown.forEach { stat ->
                                PropertyKeyValueRow(
                                    stat.label,
                                    "${stat.count} • ${com.example.core.media.FolderDetails.formatBytes(stat.bytes)} (${stat.sharePercent(fd.totalSizeBytes)}%)"
                                )
                            }
                        }
                        if (fd.truncated) {
                            Text(
                                text = "Note: Scan stopped at safety limit (${com.example.core.media.FolderDetailsEngine.DEFAULT_MAX_ENTRIES} entries).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (apkInfo != null) {
                HorizontalDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val localApk = resolveLocalBackingFile(file)?.absolutePath ?: file.uriOrPath
                    AppIcon(
                        packageName = apkInfo.packageName,
                        apkPath = localApk,
                        size = 48.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = apkInfo.appName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = apkInfo.packageName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                PropertyKeyValueRow("App Label", apkInfo.appName)
                PropertyKeyValueRow("Package Name", apkInfo.packageName)
                PropertyKeyValueRow("Version", "${apkInfo.versionName} (${apkInfo.versionCode})")
                PropertyKeyValueRow("SDK Target", "minSdk ${apkInfo.minSdk} • targetSdk ${apkInfo.targetSdk}")
                Button(
                    onClick = { onInstallApk(resolveLocalBackingFile(file) ?: File(file.uriOrPath)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Android, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Install APK via System Package Installer")
                }
            }

            if (!file.isDirectory && resolveFastThumbnailPath(file) != null) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Integrity Checksums",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (checksums != null) {
                        val elapsedLabel = if (checksums.elapsedMs < 1000L) {
                            "${checksums.elapsedMs} ms"
                        } else {
                            String.format(Locale.US, "%.1fs", checksums.elapsedMs / 1000.0)
                        }
                        val modeLabel = if (checksums.isPartialSample) {
                            "Fast Sample • $elapsedLabel"
                        } else {
                            "Full Hash • $elapsedLabel"
                        }
                        Text(
                            text = modeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isComputingChecksums) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Computing fast MD5 & SHA-256...", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (checksums != null) {
                    PropertyKeyValueRow(
                        if (checksums.isPartialSample) "MD5 (Fast Sample)" else "MD5",
                        checksums.md5Hex,
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(checksums.md5Hex))
                        }
                    )
                    PropertyKeyValueRow(
                        if (checksums.isPartialSample) "SHA-256 (Fast Sample)" else "SHA-256",
                        checksums.sha256Hex,
                        onCopy = {
                            clipboardManager.setText(AnnotatedString(checksums.sha256Hex))
                        }
                    )
                    if (checksums.isPartialSample && onComputeFullChecksums != null) {
                        TextButton(
                            onClick = onComputeFullChecksums,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Compute Full File Hash")
                        }
                    }
                } else {
                    Text(
                        text = "Checksums unavailable for this file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!file.isDirectory) {
                OutlinedButton(
                    onClick = { onOpenExternal(file) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open With System Application")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PropertyKeyValueRow(
    label: String,
    value: String,
    onCopy: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = JetBrainsMonoFamily
            )
        }
        if (onCopy != null) {
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy $label", modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Full-Window File Preview System (File Manager + style):
 * Dedicated window views for Text/Code/JSON/Markdown, Pinch-to-Zoom Image Gallery with horizontal
 * swiping across siblings and archive entries, PDF Page Rendering, and inline Audio/Video players.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilePreviewScreen(
    state: FilePreviewState,
    musicSettings: MusicPlayerCustomSettings = MusicPlayerCustomSettings(),
    translucentQueueSheets: Boolean = true,
    followGlobalThemeInPlayers: Boolean = false,
    playerSheetTransparency: Float = com.example.core.datastore.PlayerUiTuning.DEFAULT_TRANSPARENCY,
    onPlayerSheetTransparencyChange: ((Float) -> Unit)? = null,
    animationSpeed: Float = com.example.core.datastore.PlayerUiTuning.DEFAULT_ANIMATION_SPEED,
    keepSystemStatusBarUntouched: Boolean = true,
    autoEnableEmbeddedSubtitles: Boolean = true,
    persistSubtitleState: Boolean = true,
    lastSubtitleEnabled: Boolean? = null,
    preferredSubtitleLanguage: String = "",
    onSubtitlePreferenceChanged: ((Boolean, String?) -> Unit)? = null,
    onDismiss: () -> Unit,
    onOpenExternal: (FileReference) -> Unit,
    onOpenAs: ((FileReference) -> Unit)? = null,
    imageSwipeDownAction: com.example.core.datastore.ImageSwipeDownAction = com.example.core.datastore.ImageSwipeDownAction.DISMISS,
    imageBarSwipeUpAction: com.example.core.datastore.ImageBarSwipeUpAction = com.example.core.datastore.ImageBarSwipeUpAction.MORE,
    audioResumeEnabled: Boolean = true,
    onSaveTextContent: ((FileReference, String) -> Unit)? = null,
    onLoadArchiveImage: (suspend (ArchiveEntryItem) -> File?)? = null,
    onPreviousMedia: (() -> Unit)? = null,
    onNextMedia: (() -> Unit)? = null,
    onSelectMedia: ((FileReference) -> Unit)? = null,
    isFavorite: Boolean = false,
    isBookmarkedPredicate: ((FileReference) -> Boolean)? = null,
    onToggleFavorite: ((FileReference) -> Unit)? = null,
    isReadingItem: Boolean = false,
    onToggleReading: ((FileReference) -> Unit)? = null,
    onReadingProgressChanged: ((FileReference, Int, Int) -> Unit)? = null,
    onMusicPlayerSettingsChange: (((MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) -> Unit)? = null,
    onNavigateToSettings: (() -> Unit)? = null,
    pdfPageWiseZoom: Boolean = true,
    onTogglePdfPageWiseZoom: ((Boolean) -> Unit)? = null,
    dictionaryEngine: DictionaryEngine? = null,
    onPasswordProtect: ((FileReference) -> Unit)? = null,
    onOpenProperties: ((FileReference) -> Unit)? = null,
    onImageEdited: ((File, Boolean) -> Unit)? = null,
    onShareFile: ((FileReference) -> Unit)? = null,
    onDeleteFile: ((FileReference, Boolean) -> Unit)? = null,
    onRenameFile: ((FileReference, String) -> Unit)? = null,
    onClipboardTransfer: ((FileReference, Boolean) -> Unit)? = null,
    onOpenContainingFolder: ((FileReference) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val file = state.currentFile
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(file.uriOrPath, keyboardController) {
        keyboardController?.hide()
    }
    val ext = file.extension.lowercase()
    val mime = file.mimeType.lowercase()

    val isPdf = ext == "pdf" || mime in setOf(
        "application/pdf",
        "application/x-pdf",
        "application/acrobat",
        "application/vnd.pdf"
    )
    val isEpub = ext == "epub" || mime == "application/epub+zip"
    val isImage = ext in FileCategory.IMAGES.extensions ||
        mime.startsWith("image/") ||
        state.archiveContext != null
    val isPlaylist = com.example.core.media.isPlaylistFileReference(file)
    val isAudio = !isPlaylist && (ext in FileCategory.AUDIO.extensions || mime.startsWith("audio/"))
    val isVideo = !isPlaylist && (ext in FileCategory.VIDEOS.extensions || mime.startsWith("video/"))
    val isDocx = ext in setOf("docx", "doc", "odt", "odf") ||
        mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
        mime == "application/msword" ||
        mime == "application/vnd.oasis.opendocument.text"
    val isPptx = ext in setOf("pptx", "ppt", "odp") ||
        mime == "application/vnd.openxmlformats-officedocument.presentationml.presentation" ||
        mime == "application/vnd.ms-powerpoint" ||
        mime == "application/vnd.oasis.opendocument.presentation"
    val isSpreadsheet = ext in setOf("xlsx", "xls", "ods", "csv", "tsv") ||
        mime == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ||
        mime == "application/vnd.ms-excel" ||
        mime == "application/vnd.oasis.opendocument.spreadsheet" ||
        mime == "text/csv" || mime == "application/csv"
    val isCbz = ext in setOf("cbz", "cbr")
    val isMarkdown = ext in setOf("md", "markdown") || mime == "text/markdown"
    val isMedia = isAudio || isVideo
    val useDarkroomForPreview = isImage || isCbz || (isMedia && !followGlobalThemeInPlayers)
    val isImageOrDarkMedia = useDarkroomForPreview
    val isPlainTextLike = !isPdf && !isEpub && !isImage && !isAudio && !isVideo && !isDocx && !isPptx && !isSpreadsheet && !isCbz && !isMarkdown

    val currentMediaIndex = state.siblingMedia.indexOfFirst { it.matchesMedia(file) }.let {
        if (it >= 0) it else state.initialMediaIndex.coerceIn(0, (state.siblingMedia.size - 1).coerceAtLeast(0))
    }
    val hasPreviousMedia = currentMediaIndex > 0
    val hasNextMedia = currentMediaIndex >= 0 && currentMediaIndex < state.siblingMedia.size - 1

    var activeTitle by remember(file) { mutableStateOf(file.displayName) }

    // Viewer tool states (actions live in the floating bottom bar + drop-up More sheet)
    var isViewerImmersive by remember(file) { mutableStateOf(false) }

    // Hide both status bar and bottom navigation bar when viewing photos or docs in fullscreen
    DisposableEffect(isViewerImmersive, isMedia) {
        val window = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>()
            .firstOrNull()
            ?.window
        if (!isMedia && window != null) {
            runCatching {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (isViewerImmersive) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        onDispose {
            if (!isMedia && window != null) {
                runCatching {
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }
    var localPageWiseZoom by remember(pdfPageWiseZoom) { mutableStateOf(pdfPageWiseZoom) }
    var showSearchBar by remember(file) { mutableStateOf(false) }
    var isTextSelectionActive by remember(file) { mutableStateOf(false) }
    var isTextEditing by remember(file) { mutableStateOf(false) }
    var canEditTextFile by remember(file) { mutableStateOf(false) }
    var saveTextNonce by remember(file) { mutableIntStateOf(0) }
    var cancelTextEditNonce by remember(file) { mutableIntStateOf(0) }
    var pdfOcrTriggerNonce by remember(file) { mutableIntStateOf(0) }
    var pdfSelectTextTriggerNonce by remember(file) { mutableIntStateOf(0) }
    var showDictionaryDialog by remember { mutableStateOf(false) }
    var activeEpubTheme by remember(file.uriOrPath) { mutableStateOf(com.example.core.document.EpubReaderTheme.DAY) }
    var activePdfTheme by remember(file.uriOrPath) {
        val savedName = com.example.core.document.PdfReadingThemeStore.loadThemeName(context)
        val initial = PdfReadingTheme.entries.firstOrNull { it.name.equals(savedName, ignoreCase = true) }
            ?: PdfReadingTheme.DAY
        mutableStateOf(initial)
    }

    // Keep system status/nav bar icons legible when EPUB/PDF reader theme differs from global app theme
    val isReaderThemeActive = isEpub || isPdf
    val useLightReaderBars = when {
        isEpub -> activeEpubTheme != com.example.core.document.EpubReaderTheme.NIGHT
        isPdf -> activePdfTheme != PdfReadingTheme.NIGHT && activePdfTheme != PdfReadingTheme.SMART_DARK
        else -> true
    }
    DisposableEffect(isReaderThemeActive, useLightReaderBars) {
        val window = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>()
            .firstOrNull()
            ?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        if (isReaderThemeActive && controller != null) {
            runCatching {
                controller.isAppearanceLightStatusBars = useLightReaderBars
                controller.isAppearanceLightNavigationBars = useLightReaderBars
            }
        }
        onDispose {
            if (isReaderThemeActive && controller != null) {
                runCatching {
                    if (prevLightStatus != null) controller.isAppearanceLightStatusBars = prevLightStatus
                    if (prevLightNav != null) controller.isAppearanceLightNavigationBars = prevLightNav
                }
            }
        }
    }
    var pendingDeleteFile by remember { mutableStateOf<FileReference?>(null) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileReference?>(null) }
    var renameText by remember { mutableStateOf("") }

    // Image OCR & Studio Editor state (tracks the currently visible gallery/archive image)
    var activeImageRef by remember(file) { mutableStateOf(file) }
    var activeArchiveImageFile by remember(file) { mutableStateOf<File?>(null) }
    var isEditingImage by remember(file) { mutableStateOf(false) }
    var isMakingCollageFromViewer by remember(file) { mutableStateOf(false) }
    var editorInitialTab by remember(file) { mutableStateOf(ImageEditorTab.FILTERS) }
    var editorAutoRunBgRemoval by remember(file) { mutableStateOf(false) }
    var imageReloadNonce by remember { mutableIntStateOf(0) }
    var showImageOcrSheet by remember(file) { mutableStateOf(false) }
    var imageOcrResult by remember(file) { mutableStateOf<PageTextContent?>(null) }
    var isRunningImageOcr by remember(file) { mutableStateOf(false) }

    fun triggerImageOcr() {
        showImageOcrSheet = true
        isRunningImageOcr = true
        val targetRef = activeImageRef
        val targetArchiveFile = activeArchiveImageFile
        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                val localImg = targetArchiveFile?.takeIf { it.exists() }
                    ?: resolveOrCacheLocalFile(targetRef, context)
                    ?: return@withContext null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(localImg.absolutePath, bounds)
                val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (maxDim / sample > 1600) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeFile(localImg.absolutePath, opts) ?: return@withContext null
                try {
                    DocumentOcrAndTextEngine.runOcrOnBitmap(bmp, 0).getOrNull()
                } finally {
                    runCatching { bmp.recycle() }
                }
            }
            imageOcrResult = result
            isRunningImageOcr = false
        }
    }

    // Intercept back gesture: exit text edit mode first, otherwise dismiss preview
    BackHandler {
        if (isTextEditing) {
            cancelTextEditNonce++
            isTextEditing = false
        } else {
            onDismiss()
        }
    }

    val readerBarBg = when {
        isImageOrDarkMedia -> Color.Black.copy(alpha = 0.85f)
        isEpub -> when (activeEpubTheme) {
            com.example.core.document.EpubReaderTheme.DAY -> Color(0xFFFFFFFF)
            com.example.core.document.EpubReaderTheme.WARM -> Color(0xFFF4EAD5)
            com.example.core.document.EpubReaderTheme.NIGHT -> Color(0xFF1A1D26)
        }
        isPdf -> when (activePdfTheme) {
            PdfReadingTheme.DAY -> MaterialTheme.colorScheme.surfaceContainer
            PdfReadingTheme.SEPIA -> Color(0xFFECE0C8)
            PdfReadingTheme.NIGHT -> Color(0xFF121212)
            PdfReadingTheme.SMART_DARK -> Color(0xFF14161A)
        }
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val readerBarFg = when {
        isImageOrDarkMedia -> Color.White
        isEpub -> when (activeEpubTheme) {
            com.example.core.document.EpubReaderTheme.DAY -> Color(0xFF1E222A)
            com.example.core.document.EpubReaderTheme.WARM -> Color(0xFF3E2F1C)
            com.example.core.document.EpubReaderTheme.NIGHT -> Color(0xFFE6E9F0)
        }
        isPdf -> when (activePdfTheme) {
            PdfReadingTheme.DAY -> MaterialTheme.colorScheme.onSurface
            PdfReadingTheme.SEPIA -> Color(0xFF3A2B1D)
            PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFFE6E9F0)
        }
        else -> MaterialTheme.colorScheme.onSurface
    }
    val readerDividerColor = when {
        isEpub || isPdf -> readerBarFg.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val previewRootBg = when {
        isImageOrDarkMedia -> Color.Black
        isEpub || isPdf -> readerBarBg
        else -> MaterialTheme.colorScheme.background
    }

    val viewerContent: @Composable () -> Unit = {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = previewRootBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isMedia || isViewerImmersive) Modifier
                    else Modifier.statusBarsPadding().navigationBarsPadding().imePadding()
                )
        ) {
            // Full-Window Top App Bar: hidden in fullscreen immersive mode for photos & docs
            AnimatedVisibility(
                visible = !isMedia && !isViewerImmersive,
                enter = slideInVertically(initialOffsetY = { -it }) + expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TopAppBar(
                        title = {
                            Text(
                                text = activeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = readerBarFg
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = readerBarBg,
                            titleContentColor = readerBarFg,
                            navigationIconContentColor = readerBarFg,
                            actionIconContentColor = if (isImageOrDarkMedia || isEpub || isPdf) readerBarFg else MaterialTheme.colorScheme.primary
                        )
                    )

                    if (!isImageOrDarkMedia) {
                        HorizontalDivider(color = readerDividerColor)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(if (isImage || isVideo || isAudio || isCbz || isPdf || isEpub || isDocx || isMarkdown) 0.dp else 12.dp)
            ) {
                when {
                    isImage -> {
                        ImagePagerPreview(
                            state = state,
                            reloadNonce = imageReloadNonce,
                            onLoadArchiveImage = onLoadArchiveImage,
                            onPageTitleChanged = { title, _ ->
                                activeTitle = title
                            },
                            onActiveImageChanged = { ref, archiveLocal ->
                                activeImageRef = ref
                                activeArchiveImageFile = archiveLocal
                            },
                            onToggleImmersive = { isViewerImmersive = !isViewerImmersive },
                            showFloatingActions = !isViewerImmersive,
                            onEditImage = {
                                editorInitialTab = ImageEditorTab.FILTERS
                                editorAutoRunBgRemoval = false
                                isEditingImage = true
                            },
                            isFavorite = isBookmarkedPredicate?.invoke(activeImageRef) ?: isFavorite,
                            onToggleFavorite = onToggleFavorite?.let { toggle -> { toggle(activeImageRef) } },
                            onOpenProperties = onOpenProperties?.let { open -> { open(activeImageRef) } },
                            onShareImage = if (state.archiveContext == null) onShareFile else null,
                            onDeleteImage = if (state.archiveContext == null) {
                                { target -> pendingDeleteFile = target }
                            } else null,
                            onMore = { showMoreSheet = true },
                            onDismiss = onDismiss,
                            swipeDownAction = imageSwipeDownAction,
                            barSwipeUpAction = imageBarSwipeUpAction
                        )
                    }
                    isPdf -> {
                        PdfDocumentViewer(
                            file = file,
                            isBarsVisible = !isViewerImmersive,
                            onToggleImmersive = { isViewerImmersive = !isViewerImmersive },
                            onOpenExternal = { onOpenExternal(file) },
                            isPageWiseZoom = localPageWiseZoom,
                            dictionaryEngine = dictionaryEngine,
                            showSearchBar = showSearchBar,
                            onShowSearchBarChange = { showSearchBar = it },
                            ocrTriggerNonce = pdfOcrTriggerNonce,
                            selectTextTriggerNonce = pdfSelectTextTriggerNonce,
                            onShare = onShareFile?.let { share -> { share(file) } },
                            onOpenMore = { showMoreSheet = true },
                            onOpenDictionary = if (dictionaryEngine != null) {
                                { showDictionaryDialog = true }
                            } else null,
                            onReadingThemeChanged = { activePdfTheme = it },
                            onReadingProgressChanged = onReadingProgressChanged?.let { cb ->
                                { cur, total -> cb(file, cur, total) }
                            }
                        )
                    }
                    isEpub -> {
                        EpubDocumentViewer(
                            file = file,
                            isBarsVisible = !isViewerImmersive,
                            onToggleImmersive = { isViewerImmersive = !isViewerImmersive },
                            onOpenExternal = { onOpenExternal(file) },
                            onOpenMore = { showMoreSheet = true },
                            onReaderThemeChanged = { activeEpubTheme = it },
                            onReadingProgressChanged = onReadingProgressChanged?.let { cb ->
                                { cur, total -> cb(file, cur, total) }
                            }
                        )
                    }
                    isDocx -> {
                        DocxDocumentPreview(
                            file = file,
                            dictionaryEngine = dictionaryEngine,
                            isBarsVisible = !isViewerImmersive,
                            onToggleImmersive = { isViewerImmersive = !isViewerImmersive },
                            showSearchBar = showSearchBar,
                            onShowSearchBarChange = { showSearchBar = it },
                            onSelectionActiveChange = { isTextSelectionActive = it },
                            onReadingProgressChanged = onReadingProgressChanged?.let { cb ->
                                { cur, total -> cb(file, cur, total) }
                            }
                        )
                    }
                    isPptx -> {
                        PptxDocumentPreview(
                            file = file,
                            dictionaryEngine = dictionaryEngine,
                            onSelectionActiveChange = { isTextSelectionActive = it }
                        )
                    }
                    isSpreadsheet -> {
                        SpreadsheetPreview(file)
                    }
                    isCbz -> {
                        CbzComicPreview(
                            file = file,
                            onToggleImmersive = { isViewerImmersive = !isViewerImmersive },
                            onSwipeDownDismiss = if (LocalGesturesEnabled.current && imageSwipeDownAction == com.example.core.datastore.ImageSwipeDownAction.DISMISS) {
                                onDismiss
                            } else null
                        )
                    }
                    isMarkdown -> {
                        MarkdownDocumentPreview(
                            file = file,
                            onSaveText = onSaveTextContent,
                            dictionaryEngine = dictionaryEngine,
                            showSearchBar = showSearchBar,
                            onShowSearchBarChange = { showSearchBar = it },
                            isEditing = isTextEditing,
                            onEditingChange = { editing ->
                                isTextEditing = editing
                                if (editing) showSearchBar = false
                            },
                            onCanEditChange = { canEditTextFile = it },
                            saveTriggerNonce = saveTextNonce,
                            cancelTriggerNonce = cancelTextEditNonce,
                            onSelectionActiveChange = { isTextSelectionActive = it }
                        )
                    }
                    isAudio -> {
                        AudioPlayerPreview(
                            file = file,
                            playlist = state.siblingMedia,
                            musicSettings = musicSettings,
                            translucentQueueSheets = translucentQueueSheets,
                            playerSheetTransparency = playerSheetTransparency,
                            onPlayerSheetTransparencyChange = onPlayerSheetTransparencyChange,
                            animationSpeed = animationSpeed,
                            keepSystemStatusBarUntouched = keepSystemStatusBarUntouched,
                            onSelectMedia = onSelectMedia,
                            onOpenExternal = { onOpenExternal(file) },
                            onOpenAs = onOpenAs,
                            onOpenProperties = onOpenProperties,
                            onPrevious = onPreviousMedia,
                            onNext = onNextMedia,
                            hasPrevious = hasPreviousMedia,
                            hasNext = hasNextMedia,
                            isFavoriteInitial = isFavorite,
                            onToggleFavorite = onToggleFavorite,
                            onMusicPlayerSettingsChange = onMusicPlayerSettingsChange,
                            onNavigateToSettings = onNavigateToSettings,
                            onDismiss = onDismiss
                        )
                    }
                    isVideo -> {
                        VideoPlayerPreview(
                            file = file,
                            playlist = state.siblingMedia,
                            translucentQueueSheets = translucentQueueSheets,
                            playerSheetTransparency = playerSheetTransparency,
                            onPlayerSheetTransparencyChange = onPlayerSheetTransparencyChange,
                            animationSpeed = animationSpeed,
                            autoEnableEmbeddedSubtitles = autoEnableEmbeddedSubtitles,
                            persistSubtitleState = persistSubtitleState,
                            lastSubtitleEnabled = lastSubtitleEnabled,
                            preferredSubtitleLanguage = preferredSubtitleLanguage,
                            onSubtitlePreferenceChanged = onSubtitlePreferenceChanged,
                            onSelectMedia = onSelectMedia,
                            onOpenExternal = { onOpenExternal(file) },
                            onOpenAs = onOpenAs,
                            onOpenProperties = onOpenProperties,
                            onPrevious = onPreviousMedia,
                            onNext = onNextMedia,
                            hasPrevious = hasPreviousMedia,
                            hasNext = hasNextMedia,
                            onDismiss = onDismiss
                        )
                    }
                    else -> {
                        TextAndCodePreview(
                            file = file,
                            onSaveTextContent = onSaveTextContent,
                            dictionaryEngine = dictionaryEngine,
                            showSearchBar = showSearchBar,
                            onShowSearchBarChange = { showSearchBar = it },
                            isEditing = isTextEditing,
                            onEditingChange = { editing ->
                                isTextEditing = editing
                                if (editing) showSearchBar = false
                            },
                            onCanEditChange = { canEditTextFile = it },
                            saveTriggerNonce = saveTextNonce,
                            cancelTriggerNonce = cancelTextEditNonce,
                            onSelectionActiveChange = { isTextSelectionActive = it }
                        )
                    }
                }
            }

            if (!isMedia && !isImage && !isPdf && !isEpub) {
                val viewerBarSwipeUp: (() -> Unit)? = when (imageBarSwipeUpAction) {
                    com.example.core.datastore.ImageBarSwipeUpAction.MORE -> ({ showMoreSheet = true })
                    com.example.core.datastore.ImageBarSwipeUpAction.SHARE ->
                        onShareFile?.let { share -> { share(file) } } ?: { showMoreSheet = true }
                    com.example.core.datastore.ImageBarSwipeUpAction.PROPERTIES ->
                        onOpenProperties?.let { open -> { open(file) } } ?: { showMoreSheet = true }
                    com.example.core.datastore.ImageBarSwipeUpAction.DISABLED -> null
                }
                ViewerFloatingPillBar(
                    visible = (!isViewerImmersive || isTextEditing) && !isTextSelectionActive,
                    dark = isImageOrDarkMedia,
                    showSearch = isMarkdown || isPlainTextLike || isDocx,
                    isSearchActive = showSearchBar,
                    onToggleSearch = { showSearchBar = !showSearchBar },
                    showEdit = (isMarkdown || isPlainTextLike) && canEditTextFile && onSaveTextContent != null,
                    isEditing = isTextEditing,
                    onStartEdit = {
                        showSearchBar = false
                        isTextEditing = true
                    },
                    onCancelEdit = {
                        cancelTextEditNonce++
                        isTextEditing = false
                    },
                    onSaveEdit = {
                        saveTextNonce++
                    },
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite?.let { toggle -> { toggle(file) } },
                    onShare = onShareFile?.let { share -> { share(file) } },
                    onOpenProperties = onOpenProperties?.let { open -> { open(file) } },
                    onOpenMore = { showMoreSheet = true },
                    onSwipeUp = viewerBarSwipeUp
                )
            }
        }
    }

    pendingDeleteFile?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteFile = null },
            icon = {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(26.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "Delete file?",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "Move it to Trash to restore later, or delete it permanently - that cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(10.dp)
                    ) {
                        FileIconBadge(
                            file = target,
                            showThumbnails = true,
                            isSelected = false,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    target.extension.uppercase().takeIf { it.isNotBlank() },
                                    target.formattedSize
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextButton(
                        onClick = { pendingDeleteFile = null },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            val toDelete = target
                            pendingDeleteFile = null
                            onDeleteFile?.invoke(toDelete, true)
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("viewer_delete_trash")
                    ) {
                        Text("Trash", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            val toDelete = target
                            pendingDeleteFile = null
                            onDeleteFile?.invoke(toDelete, false)
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("viewer_delete_confirm")
                    ) {
                        Text("Delete", maxLines = 1, softWrap = false)
                    }
                }
            }
        )
    }

    if (showMoreSheet) {
        // The sheet targets the currently visible pager image, not the file the viewer opened with.
        val target = activeImageRef
        val isArchiveEntry = state.archiveContext != null
        val isImageTarget = isImage || target.extension.lowercase() in FileCategory.IMAGES.extensions
        MediaMoreActionsSheet(
            file = target,
            isFavorite = isFavorite,
            isReadingItem = isReadingItem,
            onDismiss = { showMoreSheet = false },
            onToggleFavorite = if (!isArchiveEntry) onToggleFavorite?.let { toggle -> { toggle(target) } } else null,
            onToggleReading = if (!isArchiveEntry && isReadingListEligible(target.extension, target.isDirectory)) {
                onToggleReading?.let { toggle -> { toggle(target) } }
            } else null,
            onShare = if (!isArchiveEntry) onShareFile?.let { share -> { showMoreSheet = false; share(target) } } else null,
            onRename = if (!isArchiveEntry && onRenameFile != null) {
                {
                    showMoreSheet = false
                    renameTarget = target
                    renameText = target.displayName
                }
            } else null,
            onCopy = if (!isArchiveEntry) onClipboardTransfer?.let { transfer -> { showMoreSheet = false; transfer(target, false) } } else null,
            onMove = if (!isArchiveEntry) onClipboardTransfer?.let { transfer -> { showMoreSheet = false; transfer(target, true) } } else null,
            onOpenWith = { showMoreSheet = false; onOpenExternal(target) },
            onOpenAs = onOpenAs?.let { openAs -> { showMoreSheet = false; openAs(target) } },
            onContainingFolder = if (!isArchiveEntry) {
                onOpenContainingFolder?.let { open ->
                    {
                        showMoreSheet = false
                        open(target)
                        onDismiss()
                    }
                }
            } else null,
            onSetWallpaper = if (!isArchiveEntry && isImageTarget) {
                {
                    showMoreSheet = false
                    coroutineScope.launch {
                        val res = MediaSetterEngine.setWallpaper(context, target)
                        Toast.makeText(
                            context,
                            res.fold({ "Wallpaper set" }, { "Could not set wallpaper: ${it.message}" }),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else null,
            onLockFile = if (!isArchiveEntry || resolveLocalBackingFile(target) != null) {
                onPasswordProtect?.let { lock -> { showMoreSheet = false; lock(target) } }
            } else null,
            onProperties = onOpenProperties?.let { open -> { showMoreSheet = false; open(target) } },
            onDelete = if (!isArchiveEntry && onDeleteFile != null) {
                { showMoreSheet = false; pendingDeleteFile = target }
            } else null,
            pageWiseZoomEnabled = if (isPdf) localPageWiseZoom else null,
            onTogglePageWiseZoom = if (isPdf) {
                {
                    val next = !localPageWiseZoom
                    localPageWiseZoom = next
                    onTogglePdfPageWiseZoom?.invoke(next)
                    showMoreSheet = false
                }
            } else null,
            onSelectText = if (isPdf) {
                { showMoreSheet = false; pdfSelectTextTriggerNonce++ }
            } else null,
            onOcr = if (isPdf) {
                { showMoreSheet = false; pdfOcrTriggerNonce++ }
            } else null,
            onRemoveBackground = if (isImage) {
                {
                    showMoreSheet = false
                    editorInitialTab = ImageEditorTab.CUTOUT
                    editorAutoRunBgRemoval = true
                    isEditingImage = true
                }
            } else null,
            onMakeCollage = if (isImage) {
                { showMoreSheet = false; isMakingCollageFromViewer = true }
            } else null,
            onImageOcr = if (isImage) {
                { showMoreSheet = false; triggerImageOcr() }
            } else null,
            onDictionary = if (dictionaryEngine != null && !isImageOrDarkMedia) {
                { showMoreSheet = false; showDictionaryDialog = true }
            } else null,
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("File name") },
                    modifier = Modifier.testTag("viewer_rename_field")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newName = renameText.trim()
                        renameTarget = null
                        if (newName.isNotEmpty() && newName != target.displayName) {
                            onRenameFile?.invoke(target, newName)
                        }
                    },
                    enabled = renameText.isNotBlank(),
                    modifier = Modifier.testTag("viewer_rename_confirm")
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (isEditingImage && isImage) {
        ImageEditorScreen(
            sourceFileRef = activeImageRef,
            explicitLocalFile = activeArchiveImageFile,
            siblingImages = state.siblingImages,
            initialTab = editorInitialTab,
            autoRunBackgroundRemoval = editorAutoRunBgRemoval,
            onSaved = { savedFile, overwrote ->
                runCatching { Coil.imageLoader(context).memoryCache?.clear() }
                imageReloadNonce++
                isEditingImage = false
                editorAutoRunBgRemoval = false
                onImageEdited?.invoke(savedFile, overwrote)
            },
            onDismiss = {
                isEditingImage = false
                editorAutoRunBgRemoval = false
            }
        )
    }

    if (isMakingCollageFromViewer && isImage) {
        val viewerSources = remember(activeImageRef, activeArchiveImageFile) {
            val localFile = activeArchiveImageFile?.takeIf { it.exists() }
                ?: resolveLocalBackingFile(activeImageRef)
            listOf(
                com.example.core.image.CollagePhotoSource(
                    id = "viewer_${activeImageRef.uriOrPath}",
                    displayName = activeImageRef.displayName,
                    localFile = localFile,
                    contentUri = if (localFile == null && activeImageRef.uriOrPath.startsWith("content://")) {
                        android.net.Uri.parse(activeImageRef.uriOrPath)
                    } else null
                )
            )
        }
        val outDir = remember(activeImageRef) {
            resolveLocalBackingFile(activeImageRef)?.parentFile?.takeIf { !it.absolutePath.contains("/cache/") }
        }
        PhotoCollageStudioScreen(
            initialPhotos = viewerSources,
            suggestedSiblingPhotos = state.siblingImages,
            outputDirectory = outDir,
            onSaved = { savedFile ->
                runCatching { Coil.imageLoader(context).memoryCache?.clear() }
                imageReloadNonce++
                isMakingCollageFromViewer = false
                onImageEdited?.invoke(savedFile, false)
            },
            onDismiss = { isMakingCollageFromViewer = false }
        )
    }

    if (showImageOcrSheet) {
        SelectablePageTextSheet(
            title = "Extracted Image Text (OCR)",
            pageText = imageOcrResult,
            isProcessing = isRunningImageOcr,
            dictionaryEngine = dictionaryEngine,
            onRunOcr = { triggerImageOcr() },
            onDismiss = { showImageOcrSheet = false }
        )
    }

    if (showDictionaryDialog && dictionaryEngine != null) {
        val dictStatus by dictionaryEngine.status.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { showDictionaryDialog = false },
            title = { Text("Offline English Dictionary") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (dictStatus.isDownloaded) {
                        Text(
                            text = "Installed (${dictStatus.wordCount} entries • ${formatByteSize(dictStatus.sizeBytes)}). Long-press any word in a PDF or select text in any document to view definitions offline.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        OfflineDictionaryDownloadCard(
                            status = dictStatus,
                            onDownloadClick = {
                                coroutineScope.launch { dictionaryEngine.downloadOfflineDictionary() }
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDictionaryDialog = false }) {
                    Text("Close")
                }
            },
            dismissButton = if (dictStatus.isDownloaded) {
                {
                    TextButton(
                        onClick = {
                            coroutineScope.launch { dictionaryEngine.deleteOfflineDictionary() }
                        }
                    ) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            } else null
        )
    }
    }

    if (useDarkroomForPreview) {
        androidx.compose.runtime.CompositionLocalProvider(
            com.example.ui.theme.LocalForceDarkroomTheme provides true
        ) {
            OpenFileDarkroomTheme(forceSystemBarsDark = !isMedia || !keepSystemStatusBarUntouched) {
                viewerContent()
            }
        }
    } else {
        androidx.compose.runtime.CompositionLocalProvider(
            com.example.ui.theme.LocalForceDarkroomTheme provides false
        ) {
            viewerContent()
        }
    }
}

@Composable
fun FilePreviewDialog(
    file: FileReference,
    onDismiss: () -> Unit,
    onOpenExternal: (FileReference) -> Unit,
    onSaveTextContent: ((FileReference, String) -> Unit)? = null
) {
    FilePreviewScreen(
        state = FilePreviewState(currentFile = file),
        onDismiss = onDismiss,
        onOpenExternal = onOpenExternal,
        onSaveTextContent = onSaveTextContent
    )
}

@Composable
private fun ImagePagerPreview(
    state: FilePreviewState,
    reloadNonce: Int = 0,
    onLoadArchiveImage: (suspend (ArchiveEntryItem) -> File?)? = null,
    onPageTitleChanged: (title: String, subtitle: String) -> Unit,
    onActiveImageChanged: ((FileReference, File?) -> Unit)? = null,
    onToggleImmersive: (() -> Unit)? = null,
    showFloatingActions: Boolean = false,
    onEditImage: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onOpenProperties: (() -> Unit)? = null,
    onShareImage: ((FileReference) -> Unit)? = null,
    onDeleteImage: ((FileReference) -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    swipeDownAction: com.example.core.datastore.ImageSwipeDownAction = com.example.core.datastore.ImageSwipeDownAction.DISMISS,
    barSwipeUpAction: com.example.core.datastore.ImageBarSwipeUpAction = com.example.core.datastore.ImageBarSwipeUpAction.MORE
) {
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    val hazeState = remember { HazeState() }
    val allowSwipeDown = LocalGesturesEnabled.current &&
        swipeDownAction == com.example.core.datastore.ImageSwipeDownAction.DISMISS &&
        onDismiss != null
    val resolveBarSwipeUp: ((FileReference?) -> (() -> Unit)?) = { target ->
        when (barSwipeUpAction) {
            com.example.core.datastore.ImageBarSwipeUpAction.MORE -> onMore
            com.example.core.datastore.ImageBarSwipeUpAction.SHARE ->
                if (onShareImage != null && target != null) ({ onShareImage(target) }) else onMore
            com.example.core.datastore.ImageBarSwipeUpAction.PROPERTIES -> onOpenProperties ?: onMore
            com.example.core.datastore.ImageBarSwipeUpAction.DISABLED -> null
        }
    }

    val archiveContext = state.archiveContext
    if (archiveContext != null) {
        val entries = archiveContext.imageEntries
        val initialIdx = archiveContext.initialIndex.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
        val pagerState = rememberPagerState(initialPage = initialIdx) { entries.size }

        LaunchedEffect(pagerState.currentPage) {
            isCurrentPageZoomed = false
            val cur = pagerState.currentPage
            if (cur in entries.indices) {
                val entry = entries[cur]
                onPageTitleChanged(
                    entry.displayName,
                    "${cur + 1} of ${entries.size} • ${formatByteSize(entry.uncompressedSize)}"
                )
            }
            if (cur > 0 && onLoadArchiveImage != null) {
                onLoadArchiveImage(entries[cur - 1])
            }
            if (cur < entries.size - 1 && onLoadArchiveImage != null) {
                onLoadArchiveImage(entries[cur + 1])
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                key = { entries[it].entryPath },
                userScrollEnabled = !isCurrentPageZoomed,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .testTag("archive_image_pager")
            ) { page ->
                val entry = entries[page]
                val fileState by produceState<File?>(
                    initialValue = if (page == initialIdx) File(state.currentFile.uriOrPath) else null,
                    key1 = entry.entryPath
                ) {
                    if (value == null && onLoadArchiveImage != null) {
                        value = onLoadArchiveImage(entry)
                    }
                }

                LaunchedEffect(pagerState.currentPage, fileState) {
                    if (pagerState.currentPage == page && fileState != null) {
                        val local = fileState!!
                        onActiveImageChanged?.invoke(
                            FileReference(
                                providerType = ProviderType.LOCAL,
                                uriOrPath = local.absolutePath,
                                displayName = entry.displayName,
                                parentUriOrPath = local.parent,
                                isDirectory = false,
                                sizeBytes = local.length(),
                                mimeType = "image/*"
                            ),
                            local
                        )
                    }
                }

                if (fileState != null) {
                    ZoomableImagePreview(
                        imageModel = fileState!!,
                        title = entry.displayName,
                        reloadNonce = reloadNonce,
                        onZoomChanged = { isZoomed ->
                            if (pagerState.currentPage == page) {
                                isCurrentPageZoomed = isZoomed
                            }
                        },
                        onSingleTap = onToggleImmersive,
                        onSwipeDownDismiss = if (allowSwipeDown) onDismiss else null
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }
            val activeArchiveRef = state.archiveContext.imageEntries.getOrNull(pagerState.currentPage)?.let { entry ->
                FileReference(
                    uriOrPath = entry.entryPath,
                    displayName = entry.displayName,
                    parentUriOrPath = state.currentFile.parentUriOrPath,
                    sizeBytes = entry.uncompressedSize,
                    mimeType = "image/*",
                    isDirectory = false,
                    lastModifiedEpochMs = 0L,
                    providerType = ProviderType.LOCAL
                )
            }
            ImageViewerFloatingBar(
                modifier = Modifier.align(Alignment.BottomCenter),
                visible = showFloatingActions,
                hazeState = hazeState,
                onEdit = onEditImage,
                onOpenProperties = onOpenProperties,
                onMore = onMore,
                onSwipeUp = resolveBarSwipeUp(activeArchiveRef)
            )
        }
    } else {
        val images = if (state.siblingImages.isNotEmpty()) state.siblingImages else listOf(state.currentFile)
        val initialIdx = state.initialImageIndex.coerceIn(0, (images.size - 1).coerceAtLeast(0))
        val pagerState = rememberPagerState(initialPage = initialIdx) { images.size }

        LaunchedEffect(state.currentFile.uriOrPath, images.size) {
            val targetIdx = images.indexOfFirst { it.uriOrPath == state.currentFile.uriOrPath }
            if (targetIdx in images.indices && targetIdx != pagerState.currentPage) {
                pagerState.scrollToPage(targetIdx)
            }
        }

        LaunchedEffect(pagerState.currentPage, images) {
            isCurrentPageZoomed = false
            val cur = pagerState.currentPage
            if (cur in images.indices) {
                val f = images[cur]
                onActiveImageChanged?.invoke(f, null)
                onPageTitleChanged(
                    f.displayName,
                    "${cur + 1} of ${images.size} • ${f.formattedSize}"
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                key = { images[it].uriOrPath },
                userScrollEnabled = !isCurrentPageZoomed,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .testTag("folder_image_pager")
            ) { page ->
                val f = images[page]
                val imgModel = resolveFastThumbnailPath(f)?.let { File(it) } ?: f.uriOrPath
                ZoomableImagePreview(
                    imageModel = imgModel,
                    title = f.displayName,
                    reloadNonce = reloadNonce,
                    onZoomChanged = { isZoomed ->
                        if (pagerState.currentPage == page) {
                            isCurrentPageZoomed = isZoomed
                        }
                    },
                    onSingleTap = onToggleImmersive,
                    onSwipeDownDismiss = if (allowSwipeDown) onDismiss else null
                )
            }
            val currentImage = images.getOrNull(pagerState.currentPage)
            ImageViewerFloatingBar(
                modifier = Modifier.align(Alignment.BottomCenter),
                visible = showFloatingActions,
                hazeState = hazeState,
                onEdit = onEditImage,
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite,
                onShare = if (onShareImage != null && currentImage != null) {
                    { onShareImage.invoke(currentImage) }
                } else null,
                onDelete = if (onDeleteImage != null && currentImage != null) {
                    { onDeleteImage.invoke(currentImage) }
                } else null,
                onOpenProperties = onOpenProperties,
                onMore = onMore,
                onSwipeUp = resolveBarSwipeUp(currentImage)
            )
        }
    }
}

/**
 * Floating glass action bar for the image viewer (#30): a detached properties orb, a labeled
 * Favorite / Share / Delete pill and a detached filled Edit orb, synced with the viewer chrome
 * (hidden in immersive mode). Uses Haze backdrop blur when a [HazeState] is provided.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun ImageViewerFloatingBar(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    hazeState: HazeState? = null,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onOpenProperties: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    onSwipeUp: (() -> Unit)? = null
) {
    val currentOnSwipeUp by rememberUpdatedState(onSwipeUp)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
        modifier = modifier.padding(bottom = 18.dp)
    ) {
        val circle = CircleShape
        val glassStyle = HazeMaterials.ultraThin(containerColor = Color.Black.copy(alpha = 0.42f))
        val glassModifier = Modifier
            .shadow(elevation = 10.dp, shape = circle, clip = false)
            .clip(circle)
            .then(
                if (hazeState != null) {
                    Modifier.hazeEffect(state = hazeState, style = glassStyle)
                } else {
                    Modifier.background(Color.Black.copy(alpha = 0.62f))
                }
            )
            .border(0.5.dp, Color.White.copy(alpha = 0.16f), circle)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .barSwipeUpGesture(currentOnSwipeUp)
                .testTag("image_viewer_floating_bar")
        ) {
            if (onOpenProperties != null) {
                Box(
                    modifier = glassModifier
                        .size(50.dp)
                        .clickable(onClick = onOpenProperties)
                        .testTag("image_viewer_floating_info"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = "Properties",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                modifier = glassModifier
                    .height(58.dp)
                    .padding(horizontal = 16.dp)
            ) {
                if (onToggleFavorite != null) {
                    LabeledMediaAction(
                        icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        label = "Favorite",
                        onClick = onToggleFavorite,
                        active = isFavorite,
                        testTag = "image_viewer_floating_favorite"
                    )
                }
                if (onShare != null) {
                    LabeledMediaAction(
                        icon = Icons.Filled.Share,
                        label = "Share",
                        onClick = onShare,
                        testTag = "image_viewer_floating_share"
                    )
                }
                if (onDelete != null) {
                    LabeledMediaAction(
                        icon = Icons.Filled.Delete,
                        label = "Delete",
                        onClick = onDelete,
                        testTag = "image_viewer_floating_delete"
                    )
                }
                if (onMore != null) {
                    LabeledMediaAction(
                        icon = Icons.Filled.MoreHoriz,
                        label = "More",
                        onClick = onMore,
                        testTag = "image_viewer_floating_more"
                    )
                }
            }

            if (onEdit != null) {
                Box(
                    modifier = Modifier
                        .shadow(elevation = 10.dp, shape = circle, clip = false)
                        .size(50.dp)
                        .clip(circle)
                        .background(Color.White)
                        .clickable(onClick = onEdit)
                        .testTag("image_viewer_floating_edit"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "Edit image",
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/** Icon + tiny label action used inside floating glass viewer bars. */
@Composable
private fun LabeledMediaAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    active: Boolean = false,
    contentColor: Color = Color.White,
    activeColor: Color = FolderAmber
) {
    val tint by animateColorAsState(
        targetValue = if (active) activeColor else contentColor,
        label = "labeled_media_action_tint"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = tint.copy(alpha = if (active) 1f else 0.92f),
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

/**
 * Rich "More" action sheet for the image viewer: file header with favorite toggle,
 * primary file operations (Share / Rename / Copy / Move), secondary actions and a
 * danger-styled Delete. Contextual entries (wallpaper, lock, containing folder) are
 * only shown when a callback is supplied.
 */
/**
 * Floating bottom glass pill bar + detached orbs for non-image, non-PDF, non-media viewer
 * windows (DOCX, ODT, XLSX, ODS, PPTX, ODP, CBZ, Markdown, Text/Code). Mirrors
 * [ImageViewerFloatingBar] so all viewers share one cohesive visual language.
 */
/**
 * Shared upward-swipe gesture for floating viewer bars and bottom selection bars (#44, #45).
 */
@Composable
fun Modifier.barSwipeUpGesture(onSwipeUp: (() -> Unit)?): Modifier {
    val gesturesEnabled = LocalGesturesEnabled.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val thresholdPx = with(density) { 36.dp.toPx() }
    val latestOnSwipeUp by rememberUpdatedState(onSwipeUp)
    return if (!gesturesEnabled || onSwipeUp == null) {
        this
    } else {
        this.pointerInput(thresholdPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalDy = 0f
                var totalDx = 0f
                var triggered = false
                val slop = viewConfiguration.touchSlop
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val delta = change.position - change.previousPosition
                    totalDx += delta.x
                    totalDy += delta.y
                    if (!triggered && -totalDy > thresholdPx &&
                        kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx) * 1.2f &&
                        -totalDy > slop
                    ) {
                        triggered = true
                        change.consume()
                        latestOnSwipeUp?.invoke()
                        break
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerFloatingPillBar(
    visible: Boolean,
    dark: Boolean,
    showSearch: Boolean,
    isSearchActive: Boolean,
    onToggleSearch: () -> Unit,
    showEdit: Boolean = false,
    isEditing: Boolean = false,
    onStartEdit: () -> Unit = {},
    onCancelEdit: () -> Unit = {},
    onSaveEdit: () -> Unit = {},
    isFavorite: Boolean,
    onToggleFavorite: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onOpenProperties: (() -> Unit)? = null,
    onOpenMore: () -> Unit,
    onSwipeUp: (() -> Unit)? = null
) {
    val bgColor = MaterialTheme.colorScheme.background
    val isDarkSurface = dark || (0.299f * bgColor.red + 0.587f * bgColor.green + 0.114f * bgColor.blue) < 0.5f
    val circle = CircleShape
    val glassBg = if (isDarkSurface) Color(0xFF14161B).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.92f)
    val glassBorder = if (isDarkSurface) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)
    val contentTint = if (isDarkSurface) Color.White else Color(0xFF1C1C1E)
    val accentOrbBg = if (isDarkSurface) Color.White else Color(0xFF1C1C1E)
    val accentOrbTint = if (isDarkSurface) Color.Black else Color.White
    val glassModifier = Modifier
        .shadow(elevation = 10.dp, shape = circle, clip = false)
        .clip(circle)
        .background(glassBg)
        .border(0.5.dp, glassBorder, circle)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it })
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = 6.dp, bottom = 14.dp)
                .barSwipeUpGesture(if (!isEditing) onSwipeUp else null),
            contentAlignment = Alignment.Center
        ) {
            if (isEditing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = glassModifier
                        .height(56.dp)
                        .padding(horizontal = 10.dp)
                        .testTag("viewer_floating_bar")
                ) {
                    TextButton(
                        onClick = onCancelEdit,
                        modifier = Modifier.testTag("cancel_text_edit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            tint = contentTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel", color = contentTint)
                    }
                    Button(
                        onClick = onSaveEdit,
                        shape = circle,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentOrbBg,
                            contentColor = accentOrbTint
                        ),
                        modifier = Modifier.testTag("save_text_file_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("viewer_floating_bar")
                ) {
                    if (onOpenProperties != null) {
                        Box(
                            modifier = glassModifier
                                .size(50.dp)
                                .clickable(onClick = onOpenProperties)
                                .testTag("viewer_bar_info"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = "Properties",
                                tint = contentTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = glassModifier
                            .height(58.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        if (showSearch) {
                            LabeledMediaAction(
                                icon = Icons.Filled.Search,
                                label = "Search",
                                onClick = onToggleSearch,
                                active = isSearchActive,
                                contentColor = contentTint,
                                activeColor = MaterialTheme.colorScheme.primary,
                                testTag = "viewer_bar_search"
                            )
                        }
                        if (onToggleFavorite != null) {
                            LabeledMediaAction(
                                icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                label = "Favorite",
                                onClick = onToggleFavorite,
                                active = isFavorite,
                                contentColor = contentTint,
                                activeColor = FolderAmber,
                                testTag = "viewer_bar_favorite"
                            )
                        }
                        if (onShare != null) {
                            LabeledMediaAction(
                                icon = Icons.Filled.Share,
                                label = "Share",
                                onClick = onShare,
                                contentColor = contentTint,
                                testTag = "viewer_bar_share"
                            )
                        }
                        LabeledMediaAction(
                            icon = Icons.Filled.MoreHoriz,
                            label = "More",
                            onClick = onOpenMore,
                            contentColor = contentTint,
                            testTag = "viewer_bar_more"
                        )
                    }

                    if (showEdit) {
                        Box(
                            modifier = Modifier
                                .shadow(elevation = 10.dp, shape = circle, clip = false)
                                .size(50.dp)
                                .clip(circle)
                                .background(accentOrbBg)
                                .clickable(onClick = onStartEdit)
                                .testTag("viewer_bar_edit"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit file",
                                tint = accentOrbTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaMoreActionsSheet(
    file: FileReference,
    isFavorite: Boolean,
    isReadingItem: Boolean = false,
    onDismiss: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onToggleReading: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onOpenWith: () -> Unit,
    onOpenAs: (() -> Unit)? = null,
    onContainingFolder: (() -> Unit)?,
    onSetWallpaper: (() -> Unit)?,
    onLockFile: (() -> Unit)?,
    onProperties: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    pageWiseZoomEnabled: Boolean? = null,
    onTogglePageWiseZoom: (() -> Unit)? = null,
    onSelectText: (() -> Unit)? = null,
    onOcr: (() -> Unit)? = null,
    onRemoveBackground: (() -> Unit)? = null,
    onMakeCollage: (() -> Unit)? = null,
    onImageOcr: (() -> Unit)? = null,
    onDictionary: (() -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        com.example.ui.theme.ForceSheetLightStatusBarIcons()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                FileIconBadge(
                    file = file,
                    showThumbnails = true,
                    isSelected = false,
                    modifier = Modifier.size(52.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val mpLabel = ImageMetadataCache.get(file)?.let {
                        ImageMetadataCache.megapixelLabel(it.width, it.height)?.replace("MP", " MP")
                    }
                    Text(
                        text = listOfNotNull(
                            file.extension.uppercase().takeIf { it.isNotBlank() },
                            file.formattedSize,
                            mpLabel
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onToggleFavorite != null) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.testTag("more_sheet_favorite")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Toggle favorite",
                            tint = if (isFavorite) FolderAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val readingTeal = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF4DB6AC) else Color(0xFF00695C)
            if (onToggleReading != null && isReadingListEligible(file.extension, file.isDirectory)) {
                Surface(
                    onClick = onToggleReading,
                    shape = RoundedCornerShape(12.dp),
                    color = if (isReadingItem) readingTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("more_sheet_toggle_reading")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = if (isReadingItem) readingTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isReadingItem) "Remove from Reading List" else "Add to Reading",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isReadingItem) readingTeal else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (onShare != null || onRename != null || onCopy != null || onMove != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onShare != null) MorePrimaryTile(Icons.Filled.Share, "Share", Modifier.weight(1f), "more_sheet_share", onShare)
                    if (onRename != null) MorePrimaryTile(Icons.Filled.Edit, "Rename", Modifier.weight(1f), "more_sheet_rename", onRename)
                    if (onCopy != null) MorePrimaryTile(Icons.Filled.ContentCopy, "Copy", Modifier.weight(1f), "more_sheet_copy", onCopy)
                    if (onMove != null) MorePrimaryTile(Icons.AutoMirrored.Filled.DriveFileMove, "Move", Modifier.weight(1f), "more_sheet_move", onMove)
                }
            }

            // Secondary actions laid out two per row; a lone last action spans full width.
            // Image reference: [Open With | Containing], [Remove BG | Make Collage], [OCR | Wallpaper], [Lock | Properties]
            // Document reference: [Open With | Containing], [Page Zoom | Select Text], [OCR | Dictionary], [Lock | Properties]
            val secondaryActions = buildList {
                add(Pair(Icons.AutoMirrored.Filled.OpenInNew, "Open With...") to onOpenWith)
                if (onOpenAs != null) {
                    add(Pair(Icons.Filled.Category, "Open as...") to onOpenAs)
                }
                if (onContainingFolder != null) {
                    add(Pair(Icons.Filled.Folder, "Containing Folder") to onContainingFolder)
                }
                if (onTogglePageWiseZoom != null && pageWiseZoomEnabled != null) {
                    add(
                        Pair(
                            if (pageWiseZoomEnabled) Icons.Filled.Check else Icons.Filled.ZoomIn,
                            "Page Zoom: ${if (pageWiseZoomEnabled) "On" else "Off"}"
                        ) to onTogglePageWiseZoom
                    )
                }
                if (onSelectText != null) {
                    add(Pair(Icons.AutoMirrored.Filled.TextSnippet, "Select Text") to onSelectText)
                }
                if (onOcr != null) {
                    add(Pair(Icons.Filled.DocumentScanner, "OCR Page Text") to onOcr)
                }
                if (onRemoveBackground != null) {
                    add(Pair(Icons.Filled.AutoFixHigh, "Remove BG") to onRemoveBackground)
                }
                if (onMakeCollage != null) {
                    add(Pair(Icons.Filled.GridView, "Make Collage") to onMakeCollage)
                }
                if (onImageOcr != null) {
                    add(Pair(Icons.Filled.DocumentScanner, "Extract Text") to onImageOcr)
                }
                if (onDictionary != null) {
                    add(Pair(Icons.AutoMirrored.Filled.MenuBook, "Dictionary") to onDictionary)
                }
                if (onSetWallpaper != null) {
                    add(Pair(Icons.Filled.Wallpaper, "Set Wallpaper") to onSetWallpaper)
                }
                if (onLockFile != null) {
                    add(Pair(Icons.Filled.Lock, "Lock File") to onLockFile)
                }
                if (onProperties != null) {
                    add(Pair(Icons.Filled.Info, if (onSetWallpaper != null) "Properties & Hashes" else "Properties") to onProperties)
                }
            }
            secondaryActions.chunked(2).forEach { rowActions ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowActions.forEach { (meta, action) ->
                        val (icon, label) = meta
                        MoreSecondaryAction(
                            icon = icon,
                            label = label,
                            modifier = Modifier.weight(1f),
                            testTag = "more_sheet_" + label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_'),
                            onClick = action
                        )
                    }
                }
            }

            if (onDelete != null) {
                Button(
                    onClick = onDelete,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("more_sheet_delete")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Delete")
                }
            }
        }
    }
}

@Composable
private fun MorePrimaryTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MoreSecondaryAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                RoundedCornerShape(14.dp)
            )
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ZoomableImagePreview(
    imageModel: Any,
    title: String,
    reloadNonce: Int = 0,
    onZoomChanged: ((Boolean) -> Unit)? = null,
    onSingleTap: (() -> Unit)? = null,
    onSwipeDownDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dismissThresholdPx = with(density) { 140.dp.toPx() }
    val currentOnDismiss by rememberUpdatedState(onSwipeDownDismiss)
    val dismissOffsetY = remember(imageModel) { androidx.compose.animation.core.Animatable(0f) }
    val requestModel = remember(imageModel, reloadNonce) {
        if (reloadNonce == 0) {
            imageModel
        } else {
            ImageRequest.Builder(context)
                .data(imageModel)
                .memoryCacheKey("${imageModel}_$reloadNonce")
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
        }
    }
    var scale by remember(imageModel) { mutableFloatStateOf(1f) }
    var offsetX by remember(imageModel) { mutableFloatStateOf(0f) }
    var offsetY by remember(imageModel) { mutableFloatStateOf(0f) }
    var imageFailed by remember(requestModel) { mutableStateOf(false) }

    val backdropAlpha = (1f - (dismissOffsetY.value / (dismissThresholdPx * 3f)).coerceIn(0f, 0.55f))
    val dismissScale = (1f - (dismissOffsetY.value / (dismissThresholdPx * 6f)).coerceIn(0f, 0.18f))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha))
            .pointerInput(imageModel, onSingleTap) {
                detectTapGestures(
                    onTap = { onSingleTap?.invoke() },
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.05f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                            onZoomChanged?.invoke(false)
                        } else {
                            val newScale = 2.5f
                            val cx = tapOffset.x - size.width / 2f
                            val cy = tapOffset.y - size.height / 2f
                            val maxOffsetX = (size.width.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                            val maxOffsetY = (size.height.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                            scale = newScale
                            offsetX = (cx * (1f - newScale)).coerceIn(-maxOffsetX, maxOffsetX)
                            offsetY = (cy * (1f - newScale)).coerceIn(-maxOffsetY, maxOffsetY)
                            onZoomChanged?.invoke(true)
                        }
                    }
                )
            }
            .pointerInput(imageModel, dismissThresholdPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var verticalDragActive = false
                    var dragDecided = false
                    var totalDx = 0f
                    var totalDy = 0f
                    val slop = viewConfiguration.touchSlop
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }

                        if (scale > 1.05f) {
                            verticalDragActive = false
                            dragDecided = true
                            val oldScale = scale
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                            scale = newScale
                            if (newScale > 1.05f) {
                                val scaleRatio = newScale / oldScale
                                val cx = if (centroid != Offset.Unspecified) centroid.x - size.width / 2f else 0f
                                val cy = if (centroid != Offset.Unspecified) centroid.y - size.height / 2f else 0f
                                val maxOffsetX = (size.width.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                val maxOffsetY = (size.height.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                offsetX = (offsetX * scaleRatio + cx * (1f - scaleRatio) + panChange.x)
                                    .coerceIn(-maxOffsetX, maxOffsetX)
                                offsetY = (offsetY * scaleRatio + cy * (1f - scaleRatio) + panChange.y)
                                    .coerceIn(-maxOffsetY, maxOffsetY)
                                onZoomChanged?.invoke(true)
                            } else {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                                onZoomChanged?.invoke(false)
                            }

                            event.changes.forEach { change ->
                                if (change.positionChanged()) {
                                    change.consume()
                                }
                            }
                        } else if (pointerCount >= 2) {
                            if (verticalDragActive && dismissOffsetY.value > 0f) {
                                scope.launch { dismissOffsetY.snapTo(0f) }
                            }
                            verticalDragActive = false
                            dragDecided = true
                            val oldScale = scale
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                            if (newScale > 1.05f) {
                                scale = newScale
                                val scaleRatio = newScale / oldScale
                                val cx = if (centroid != Offset.Unspecified) centroid.x - size.width / 2f else 0f
                                val cy = if (centroid != Offset.Unspecified) centroid.y - size.height / 2f else 0f
                                val maxOffsetX = (size.width.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                val maxOffsetY = (size.height.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                offsetX = (offsetX * scaleRatio + cx * (1f - scaleRatio) + panChange.x)
                                    .coerceIn(-maxOffsetX, maxOffsetX)
                                offsetY = (offsetY * scaleRatio + cy * (1f - scaleRatio) + panChange.y)
                                    .coerceIn(-maxOffsetY, maxOffsetY)
                                onZoomChanged?.invoke(true)

                                event.changes.forEach { change ->
                                    if (change.positionChanged()) {
                                        change.consume()
                                    }
                                }
                            }
                        } else if (currentOnDismiss != null && pointerCount == 1) {
                            val ch = event.changes.firstOrNull { it.id == down.id }
                            if (ch != null) {
                                val delta = ch.position - ch.previousPosition
                                totalDx += delta.x
                                totalDy += delta.y
                                if (!dragDecided) {
                                    if (kotlin.math.abs(totalDx) > slop || kotlin.math.abs(totalDy) > slop) {
                                        if (totalDy > 0f && kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx) * 1.25f) {
                                            verticalDragActive = true
                                        }
                                        dragDecided = true
                                    }
                                }
                                if (verticalDragActive) {
                                    val targetY = (dismissOffsetY.value + delta.y).coerceAtLeast(0f)
                                    scope.launch { dismissOffsetY.snapTo(targetY) }
                                    ch.consume()
                                }
                            }
                            // Horizontal single-pointer drag stays unconsumed so HorizontalPager pages smoothly!
                        }
                    } while (event.changes.any { it.pressed })

                    if (verticalDragActive) {
                        if (dismissOffsetY.value >= dismissThresholdPx && currentOnDismiss != null) {
                            currentOnDismiss?.invoke()
                        } else {
                            scope.launch {
                                dismissOffsetY.animateTo(
                                    0f,
                                    androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = requestModel,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            onLoading = { imageFailed = false },
            onSuccess = { imageFailed = false },
            onError = { imageFailed = true },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale * dismissScale
                    scaleY = scale * dismissScale
                    translationX = offsetX
                    translationY = offsetY + dismissOffsetY.value
                }
        )
        if (imageFailed) {
            Column(
                modifier = Modifier.padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.BrokenImage,
                    contentDescription = null,
                    tint = Color.LightGray,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "Unable to preview image",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.LightGray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun TextAndCodePreview(
    file: FileReference,
    onSaveTextContent: ((FileReference, String) -> Unit)? = null,
    dictionaryEngine: DictionaryEngine? = null,
    showSearchBar: Boolean = false,
    onShowSearchBarChange: (Boolean) -> Unit = {},
    isEditing: Boolean = false,
    onEditingChange: (Boolean) -> Unit = {},
    onCanEditChange: (Boolean) -> Unit = {},
    saveTriggerNonce: Int = 0,
    cancelTriggerNonce: Int = 0,
    onSelectionActiveChange: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    var contentLines by remember(file) { mutableStateOf<List<String>>(emptyList()) }
    var savedText by remember(file) { mutableStateOf("") }
    var editableText by remember(file) { mutableStateOf("") }
    var canEditFile by remember(file) { mutableStateOf(false) }
    var isLoading by remember(file) { mutableStateOf(true) }
    var searchQuery by remember(file) { mutableStateOf("") }
    var lookupWordText by remember(file) { mutableStateOf<String?>(null) }

    LaunchedEffect(canEditFile, onSaveTextContent) {
        onCanEditChange(canEditFile && onSaveTextContent != null)
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            editableText = savedText
        }
    }

    LaunchedEffect(saveTriggerNonce) {
        if (saveTriggerNonce > 0 && canEditFile && onSaveTextContent != null) {
            onSaveTextContent(file, editableText)
            savedText = editableText
            contentLines = editableText.lines().ifEmpty { listOf("(Empty file)") }
            onEditingChange(false)
        }
    }

    LaunchedEffect(cancelTriggerNonce) {
        if (cancelTriggerNonce > 0) {
            editableText = savedText
        }
    }

    LaunchedEffect(file) {
        withContext(Dispatchers.IO) {
            runCatching {
                val targetFile = resolveLocalBackingFile(file) ?: resolveOrCacheLocalFile(file, context)
                if (targetFile != null && targetFile.exists()) {
                    val sampleBuffer = ByteArray(4096)
                    val bytesRead = targetFile.inputStream().use { it.read(sampleBuffer) }
                    val isBinary = bytesRead > 0 && sampleBuffer.take(bytesRead).any { it == 0.toByte() }
                    if (isBinary) {
                        canEditFile = false
                        contentLines = listOf("Binary file: Cannot preview as text. Tap More below and choose 'Open With...' to open with an external application.")
                    } else {
                        val raw = targetFile.inputStream().bufferedReader().use { reader ->
                            val maxTotalChars = 1_048_576
                            val buf = CharArray(8192)
                            val sb = StringBuilder()
                            var totalRead = 0
                            while (totalRead < maxTotalChars) {
                                val n = reader.read(buf, 0, minOf(buf.size, maxTotalChars - totalRead))
                                if (n <= 0) break
                                sb.append(buf, 0, n)
                                totalRead += n
                            }
                            sb.toString().lineSequence().take(1200).toList()
                        }
                        val joined = raw.joinToString("\n")
                        savedText = joined
                        editableText = joined
                        canEditFile = resolveLocalBackingFile(file) != null
                        contentLines = raw.ifEmpty { listOf("(Empty file)") }
                    }
                } else {
                    canEditFile = false
                    contentLines = listOf("Remote file preview: Download to local storage to inspect full contents.")
                }
            }.onFailure {
                canEditFile = false
                contentLines = listOf("Unable to preview file as text: ${it.message}")
            }
            isLoading = false
        }
    }

    val filteredIndexedLines = remember(contentLines, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            contentLines.mapIndexed { idx, line -> idx to line }
        } else {
            contentLines.mapIndexedNotNull { idx, line ->
                if (line.contains(q, ignoreCase = true)) idx to line else null
            }
        }
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            if (showSearchBar && !isEditing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search text...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (searchQuery.isNotBlank()) {
                        Text(
                            text = "${filteredIndexedLines.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = {
                        searchQuery = ""
                        onShowSearchBarChange(false)
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close search")
                    }
                }
            }

            if (isEditing) {
                OutlinedTextField(
                    value = editableText,
                    onValueChange = { editableText = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("text_editor_field")
                )
            } else {
                val highlightStyle = SpanStyle(
                    background = MaterialTheme.colorScheme.tertiaryContainer,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    fontWeight = FontWeight.Bold
                )
                var selectionResetNonce by remember(file.uriOrPath) { mutableIntStateOf(0) }
                WordLookupTextToolbarProvider(
                    onLookupSelectedText = { text -> lookupWordText = text },
                    onSearchInDocument = { q ->
                        searchQuery = q
                        onShowSearchBarChange(true)
                    },
                    onSelectionActiveChange = onSelectionActiveChange,
                    modifier = Modifier.weight(1f)
                ) {
                    androidx.compose.runtime.key(selectionResetNonce) {
                        SelectionContainer {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainerLowest,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp)
                            ) {
                                items(
                                    count = filteredIndexedLines.size,
                                    key = { filteredIndexedLines[it].first },
                                    contentType = { "code_line" }
                                ) { itemIdx ->
                                    val (lineIndex, lineText) = filteredIndexedLines[itemIdx]
                                    val displayLine = remember(lineText, searchQuery, highlightStyle) {
                                        buildSearchHighlightedText(lineText, searchQuery, highlightStyle)
                                    }
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "%4d  ".format(lineIndex + 1),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                    Text(
                                        text = displayLine,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFamily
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

    if (lookupWordText != null && dictionaryEngine != null) {
        WordActionPopupSheet(
            selectedText = lookupWordText!!,
            dictionaryEngine = dictionaryEngine,
            onDismiss = { lookupWordText = null },
            onSearchInDocument = { q ->
                lookupWordText = null
                searchQuery = q
                onShowSearchBarChange(true)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferQueueBottomSheet(
    jobs: List<TransferJobEntity>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onClearFinished: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Unified Transfer Queue", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onClearFinished) {
                    Text("Clear Finished")
                }
            }
            if (jobs.isEmpty()) {
                Text(
                    text = "No active or recent file transfers.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                items = jobs,
                key = { it.jobId },
                contentType = { "job" }
            ) { job ->
                        val fraction = if (job.totalBytes > 0L) {
                            (job.transferredBytes.toFloat() / job.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = job.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = job.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (job.status) {
                                            "COMPLETED" -> ApkGreen
                                            "FAILED", "INTERRUPTED" -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                                if (job.status == "RUNNING" && job.totalBytes <= 0L) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(
                                        progress = { fraction },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val percentText = if (job.totalBytes > 0L) " (${(fraction * 100).toInt()}%)" else ""
                                    val sizeText = "${formatByteSize(job.transferredBytes)}" +
                                        (if (job.totalBytes > 0L) " / ${formatByteSize(job.totalBytes)}" else "")
                                    Text(
                                        text = "$sizeText$percentText • ${job.processedFiles}/${job.totalFiles} files",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    if (job.status == "RUNNING" || job.status == "PAUSED") {
                                        Row {
                                            if (job.operationType == "COPY" || job.operationType == "MOVE") {
                                                TextButton(
                                                    onClick = {
                                                        if (job.status == "PAUSED") onResume(job.jobId)
                                                        else onPause(job.jobId)
                                                    }
                                                ) {
                                                    Text(if (job.status == "PAUSED") "Resume" else "Pause")
                                                }
                                            }
                                            TextButton(onClick = { onCancel(job.jobId) }) {
                                                Text("Cancel", color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                                if (job.checksumResult != null) {
                                    Text(
                                        text = job.checksumResult,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ApkGreen
                                    )
                                }
                                if (job.errorMessage != null) {
                                    Text(
                                        text = job.errorMessage,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Category picker dialog for the "Open as" context menu action (#50).
 * Forces a chosen MIME category when launching external apps instead of relying on file extension.
 */
@Composable
fun OpenAsCategoryDialog(
    file: FileReference,
    onSelectCategory: (com.example.core.model.OpenAsCategory) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Open as",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                com.example.core.model.OpenAsCategory.entries.forEach { category ->
                    val icon = when (category) {
                        com.example.core.model.OpenAsCategory.TEXT -> Icons.AutoMirrored.Filled.TextSnippet
                        com.example.core.model.OpenAsCategory.AUDIO -> Icons.Filled.AudioFile
                        com.example.core.model.OpenAsCategory.VIDEO -> Icons.Filled.VideoFile
                        com.example.core.model.OpenAsCategory.IMAGE -> Icons.Filled.Image
                        com.example.core.model.OpenAsCategory.ARCHIVE -> Icons.Filled.FolderZip
                        com.example.core.model.OpenAsCategory.DOCUMENT -> Icons.Filled.Description
                        com.example.core.model.OpenAsCategory.OTHER -> Icons.AutoMirrored.Filled.OpenInNew
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectCategory(category) }
                            .testTag("open_as_${category.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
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
