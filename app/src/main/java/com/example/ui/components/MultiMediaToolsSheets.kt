package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.media.AudioTagEditor
import com.example.core.media.AudioTagPatch
import com.example.core.media.MediaSummaryKind
import com.example.core.media.MultiItemSummary
import com.example.core.media.MultiMediaSummaryEngine
import com.example.core.media.VideoAudioExtractor
import com.example.core.model.FileReference
import com.example.ui.theme.AudioPurple
import com.example.ui.theme.VideoCoral
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun MediaStudioActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SelectedItemsPreviewStrip(items: List<FileReference>) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(items.take(12), key = { it.uriOrPath }) { ref ->
            FileIconBadge(
                file = ref,
                showThumbnails = true,
                isSelected = false,
                badgeSize = 52.dp
            )
        }
        if (items.size > 12) {
            item {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+${items.size - 12}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun SavePlaylistDialog(
    defaultTitle: String,
    defaultOutputDirectory: File? = null,
    itemCount: Int,
    onConfirm: (String, File?, com.example.core.model.ConflictResolution) -> Unit,
    onDismiss: () -> Unit
) {
    var playlistName by remember(defaultTitle) { mutableStateOf(defaultTitle) }
    var destDir by remember(defaultOutputDirectory) { mutableStateOf(defaultOutputDirectory) }
    var conflictPolicy by remember { mutableStateOf(com.example.core.model.ConflictResolution.KEEP_BOTH) }
    var showFolderPicker by remember { mutableStateOf(false) }

    if (showFolderPicker) {
        LocalFolderPickerDialog(
            title = "Playlist Destination",
            initialDirectory = destDir,
            onSelect = {
                destDir = it
                showFolderPicker = false
            },
            onDismiss = { showFolderPicker = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save as .m3u Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Exports ${com.example.core.model.formatPlural(itemCount, "selected item")} to a standard .m3u playlist file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Folder: ${destDir?.absolutePath ?: "Same as first file"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showFolderPicker = true }) { Text("Browse") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = conflictPolicy == com.example.core.model.ConflictResolution.KEEP_BOTH,
                        onClick = { conflictPolicy = com.example.core.model.ConflictResolution.KEEP_BOTH },
                        label = { Text("Rename") }
                    )
                    FilterChip(
                        selected = conflictPolicy == com.example.core.model.ConflictResolution.SKIP,
                        onClick = { conflictPolicy = com.example.core.model.ConflictResolution.SKIP },
                        label = { Text("Skip") }
                    )
                    FilterChip(
                        selected = conflictPolicy == com.example.core.model.ConflictResolution.OVERWRITE,
                        onClick = { conflictPolicy = com.example.core.model.ConflictResolution.OVERWRITE },
                        label = { Text("Overwrite") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = playlistName.isNotBlank(),
                onClick = { onConfirm(playlistName, destDir, conflictPolicy) }
            ) {
                Text("Save Playlist")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun writeM3uPlaylistFile(
    outputDirectory: File?,
    items: List<FileReference>,
    rawName: String,
    conflictResolution: com.example.core.model.ConflictResolution = com.example.core.model.ConflictResolution.KEEP_BOTH
): Result<File?> = runCatching {
    val fallbackDir = items.firstOrNull()?.parentUriOrPath?.let { File(it) }
        ?.takeIf { it.exists() && it.isDirectory && it.canWrite() }
    val targetDir = outputDirectory?.takeIf { it.exists() && it.isDirectory && it.canWrite() }
        ?: if (outputDirectory == null) fallbackDir else null
        ?: error("No writable local folder available for playlist export.")
    val fileName = MultiMediaSummaryEngine.sanitizePlaylistFileName(rawName)
    val primary = File(targetDir, fileName)
    val candidate = when {
        !primary.exists() -> primary
        conflictResolution == com.example.core.model.ConflictResolution.SKIP -> return@runCatching null
        conflictResolution == com.example.core.model.ConflictResolution.OVERWRITE -> primary
        else -> {
            var next = primary
            val base = fileName.substringBeforeLast('.')
            val ext = fileName.substringAfterLast('.', "m3u")
            var idx = 1
            while (next.exists() && idx < 500) {
                next = File(targetDir, "${base}_$idx.$ext")
                idx++
            }
            next
        }
    }
    val content = MultiMediaSummaryEngine.buildM3uPlaylistContent(items, rawName.substringBeforeLast('.'))
    val tmp = File(targetDir, ".${candidate.name}.${System.nanoTime()}.tmp")
    tmp.writeText(content, Charsets.UTF_8)
    if (!tmp.renameTo(candidate)) {
        tmp.copyTo(candidate, overwrite = true)
        tmp.delete()
    }
    candidate
}

/**
 * Context-aware Audio Tools bottom sheet shown when 2+ audio files are selected (#38).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioToolsBottomSheet(
    selectedAudio: List<FileReference>,
    outputDirectory: File?,
    onPlaySelected: (List<FileReference>) -> Unit,
    onAddToQueue: (List<FileReference>) -> Unit,
    onOpenSummary: (List<FileReference>) -> Unit,
    onOpenExternal: (List<FileReference>) -> Unit,
    onPlaylistSaved: (File) -> Unit,
    onTagsUpdated: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showBatchTagDialog by remember { mutableStateOf(false) }

    if (showBatchTagDialog) {
        var tagProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
        var tagCancelFlag by remember { mutableStateOf(false) }
        var tagBusy by remember { mutableStateOf(false) }
        var tagStatusText by remember { mutableStateOf<String?>(null) }
        BatchEditAudioTagsDialog(
            selectedAudio = selectedAudio,
            isBusy = tagBusy,
            progress = tagProgress,
            activeName = tagStatusText,
            onCancel = { tagCancelFlag = true },
            onDismiss = {
                if (tagBusy) tagCancelFlag = true else showBatchTagDialog = false
            },
            onApply = { patch ->
                tagBusy = true
                tagCancelFlag = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        val localFiles = selectedAudio.mapNotNull { ref ->
                            val path = ref.metadata["localBackingPath"]?.takeIf { it.isNotBlank() } ?: ref.uriOrPath
                            File(path).takeIf { it.exists() && it.isFile }
                        }
                        AudioTagEditor.applyBatchPatch(
                            files = localFiles,
                            patch = patch,
                            onProgress = { done, total, name ->
                                tagProgress = done to total
                                tagStatusText = name
                            },
                            isCancelled = { tagCancelFlag }
                        )
                    }
                    tagBusy = false
                    showBatchTagDialog = false
                    val parts = buildList {
                        if (tagCancelFlag) add("Cancelled")
                        if (result.updatedCount > 0) add("Updated ${com.example.core.model.formatPlural(result.updatedCount, "MP3 file")}")
                        if (result.skippedUnsupported > 0) add("skipped ${result.skippedUnsupported} non-MP3")
                        if (result.failedFiles.isNotEmpty()) {
                            add("failed ${result.failedFiles.size} (${result.failedFiles.take(2).joinToString(", ")})")
                        }
                    }
                    onDismiss()
                    onTagsUpdated(parts.joinToString(", ").ifBlank { "No tags updated" })
                }
            }
        )
        return
    }

    if (showPlaylistDialog) {
        val defaultName = remember {
            "Audio_Playlist_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}"
        }
        SavePlaylistDialog(
            defaultTitle = defaultName,
            defaultOutputDirectory = outputDirectory,
            itemCount = selectedAudio.size,
            onDismiss = { showPlaylistDialog = false },
            onConfirm = { name, chosenDir, conflict ->
                showPlaylistDialog = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        writeM3uPlaylistFile(chosenDir, selectedAudio, name, conflict)
                    }
                    result.onSuccess { file ->
                        onDismiss()
                        if (file != null) {
                            onPlaylistSaved(file)
                        } else {
                            Toast.makeText(context, "Playlist already exists (skipped)", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { err ->
                        Toast.makeText(context, "Playlist export failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
        return
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("audio_tools_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Audio Tools",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${selectedAudio.size} audio files selected • Batch playback & utilities",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SelectedItemsPreviewStrip(selectedAudio)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MediaStudioActionCard(
                    icon = Icons.Filled.PlayArrow,
                    title = "Play Selected",
                    subtitle = "Start in sequence",
                    accentColor = AudioPurple,
                    testTag = "audio_tool_play_selected",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onPlaySelected(selectedAudio)
                    }
                )
                MediaStudioActionCard(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    title = "Add to Queue",
                    subtitle = "Append to playback",
                    accentColor = MaterialTheme.colorScheme.primary,
                    testTag = "audio_tool_add_to_queue",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onAddToQueue(selectedAudio)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MediaStudioActionCard(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    title = "Save as Playlist",
                    subtitle = "Export .m3u file",
                    accentColor = Color(0xFF00897B),
                    testTag = "audio_tool_save_playlist",
                    modifier = Modifier.weight(1f),
                    onClick = { showPlaylistDialog = true }
                )
                MediaStudioActionCard(
                    icon = Icons.Filled.Info,
                    title = "Audio Summary",
                    subtitle = "Duration, size & bitrate",
                    accentColor = Color(0xFFFB8C00),
                    testTag = "audio_tool_summary",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenSummary(selectedAudio)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MediaStudioActionCard(
                    icon = Icons.Filled.Edit,
                    title = "Batch Edit Tags",
                    subtitle = "Artist, album, genre, year",
                    accentColor = Color(0xFF5C6BC0),
                    testTag = "audio_tool_edit_tags",
                    modifier = Modifier.weight(1f),
                    onClick = { showBatchTagDialog = true }
                )
                MediaStudioActionCard(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    title = "External Player",
                    subtitle = "Open via system chooser",
                    accentColor = MaterialTheme.colorScheme.secondary,
                    testTag = "audio_tool_external",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenExternal(selectedAudio)
                    }
                )
            }
        }
    }
}

@Composable
private fun BatchEditAudioTagsDialog(
    selectedAudio: List<FileReference>,
    isBusy: Boolean = false,
    progress: Pair<Int, Int>? = null,
    activeName: String? = null,
    onCancel: () -> Unit = {},
    onApply: (AudioTagPatch) -> Unit,
    onDismiss: () -> Unit
) {
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    val mp3Count = remember(selectedAudio) {
        selectedAudio.count { it.extension.equals("mp3", ignoreCase = true) }
    }
    val hasInput = listOf(artist, album, genre, year).any { it.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Batch Edit Audio Tags") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isBusy && progress != null) {
                    val (done, total) = progress
                    Text(
                        text = "Updating $done/$total${activeName?.let { ": $it" }.orEmpty()}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { if (total > 0) done.toFloat() / total.toFloat() else 0f },
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = if (mp3Count == selectedAudio.size) {
                        "Updates ${com.example.core.model.formatPlural(mp3Count, "MP3 file")}. Leave a field blank to keep each file's existing value. Cover art & titles are preserved."
                    } else {
                        "Supports ID3v2.3 tags on MP3 ($mp3Count of ${selectedAudio.size} selected). Non-MP3 files are skipped safely."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    enabled = !isBusy,
                    label = { Text("Artist (keep existing if blank)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("batch_tag_artist")
                )
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    enabled = !isBusy,
                    label = { Text("Album") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("batch_tag_album")
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    enabled = !isBusy,
                    label = { Text("Genre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("batch_tag_genre")
                )
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it.filter { ch -> ch.isDigit() }.take(4) },
                    enabled = !isBusy,
                    label = { Text("Year") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("batch_tag_year")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = hasInput && mp3Count > 0 && !isBusy,
                onClick = {
                    onApply(
                        AudioTagPatch(
                            artist = artist.takeIf { it.isNotBlank() },
                            album = album.takeIf { it.isNotBlank() },
                            genre = genre.takeIf { it.isNotBlank() },
                            year = year.takeIf { it.isNotBlank() }
                        )
                    )
                },
                modifier = Modifier.testTag("batch_tag_save_button")
            ) {
                Text(if (isBusy) "Applying…" else "Apply Tags")
            }
        },
        dismissButton = {
            TextButton(onClick = if (isBusy) onCancel else onDismiss) {
                Text(if (isBusy) "Stop" else "Cancel")
            }
        }
    )
}

/**
 * Context-aware Video Tools bottom sheet shown when 2+ video files are selected (#38).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoToolsBottomSheet(
    selectedVideos: List<FileReference>,
    outputDirectory: File?,
    lastExportDirPath: String = "",
    onPlayInSequence: (List<FileReference>) -> Unit,
    onAddToQueue: (List<FileReference>) -> Unit = {},
    onStartAudioExtraction: ((videos: List<FileReference>, outputDir: File?, conflict: com.example.core.model.ConflictResolution) -> Unit)? = null,
    onAudioExtracted: (List<File>, String) -> Unit = { _, _ -> },
    onOpenSummary: (List<FileReference>) -> Unit,
    onHideWithNoMedia: (List<FileReference>) -> Unit,
    onOpenExternal: (List<FileReference>) -> Unit,
    onPlaylistSaved: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showExtractOptionsDialog by remember { mutableStateOf(false) }
    var isExtractingAudio by remember { mutableStateOf(false) }

    if (showExtractOptionsDialog) {
        var useCustomFolder by remember { mutableStateOf(false) }
        var customPath by remember { mutableStateOf(lastExportDirPath.ifBlank { outputDirectory?.absolutePath.orEmpty() }) }
        var conflictPolicy by remember { mutableStateOf(com.example.core.model.ConflictResolution.KEEP_BOTH) }
        var showFolderPicker by remember { mutableStateOf(false) }
        val customPathError = if (useCustomFolder) validateWritableDestinationDir(customPath) else null

        if (showFolderPicker) {
            LocalFolderPickerDialog(
                title = "Audio Output Folder",
                initialDirectory = File(customPath.trim()).takeIf { customPath.isNotBlank() } ?: outputDirectory,
                onSelect = { dir ->
                    customPath = dir.absolutePath
                    useCustomFolder = true
                    showFolderPicker = false
                },
                onDismiss = { showFolderPicker = false }
            )
        }

        AlertDialog(
            onDismissRequest = { showExtractOptionsDialog = false },
            title = { Text("Extract Audio (${selectedVideos.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Destination folder",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useCustomFolder,
                            onClick = { useCustomFolder = false },
                            label = { Text("Same folder") }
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
                                value = customPath,
                                onValueChange = { customPath = it },
                                label = { Text("Output folder path") },
                                isError = customPathError != null,
                                supportingText = customPathError?.let { { Text(it) } },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("extract_audio_custom_dir")
                            )
                            TextButton(onClick = { showFolderPicker = true }) {
                                Text("Browse")
                            }
                        }
                    }
                    Text(
                        text = "If output file exists",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = conflictPolicy == com.example.core.model.ConflictResolution.KEEP_BOTH,
                            onClick = { conflictPolicy = com.example.core.model.ConflictResolution.KEEP_BOTH },
                            label = { Text("Rename") }
                        )
                        FilterChip(
                            selected = conflictPolicy == com.example.core.model.ConflictResolution.SKIP,
                            onClick = { conflictPolicy = com.example.core.model.ConflictResolution.SKIP },
                            label = { Text("Skip") }
                        )
                        FilterChip(
                            selected = conflictPolicy == com.example.core.model.ConflictResolution.OVERWRITE,
                            onClick = { conflictPolicy = com.example.core.model.ConflictResolution.OVERWRITE },
                            label = { Text("Overwrite") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = customPathError == null,
                    modifier = Modifier.testTag("extract_audio_start_button"),
                    onClick = {
                        val targetDir = if (useCustomFolder) File(customPath.trim()) else outputDirectory
                        showExtractOptionsDialog = false
                        onDismiss()
                        onStartAudioExtraction?.invoke(selectedVideos, targetDir, conflictPolicy)
                    }
                ) {
                    Text("Start")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExtractOptionsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
        return
    }

    if (showPlaylistDialog) {
        val defaultName = remember {
            "Video_Playlist_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}"
        }
        SavePlaylistDialog(
            defaultTitle = defaultName,
            defaultOutputDirectory = outputDirectory,
            itemCount = selectedVideos.size,
            onDismiss = { showPlaylistDialog = false },
            onConfirm = { name, chosenDir, conflict ->
                showPlaylistDialog = false
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        writeM3uPlaylistFile(chosenDir, selectedVideos, name, conflict)
                    }
                    result.onSuccess { file ->
                        onDismiss()
                        if (file != null) {
                            onPlaylistSaved(file)
                        } else {
                            Toast.makeText(context, "Playlist already exists (skipped)", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure { err ->
                        Toast.makeText(context, "Playlist export failed: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
        return
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("video_tools_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Video Tools",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${selectedVideos.size} videos selected • Batch playback & utilities",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SelectedItemsPreviewStrip(selectedVideos)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MediaStudioActionCard(
                    icon = Icons.Filled.PlayArrow,
                    title = "Play in Sequence",
                    subtitle = "Built-in video queue",
                    accentColor = VideoCoral,
                    testTag = "video_tool_play_sequence",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onPlayInSequence(selectedVideos)
                    }
                )
                MediaStudioActionCard(
                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                    title = "Add to Queue",
                    subtitle = "Append to video queue",
                    accentColor = MaterialTheme.colorScheme.primary,
                    testTag = "video_tool_add_to_queue",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onAddToQueue(selectedVideos)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MediaStudioActionCard(
                    icon = Icons.Filled.AudioFile,
                    title = if (isExtractingAudio) "Extracting…" else "Extract Audio",
                    subtitle = "Lossless .m4a / .ogg copy",
                    accentColor = AudioPurple,
                    testTag = "video_tool_extract_audio",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (onStartAudioExtraction != null) {
                            showExtractOptionsDialog = true
                            return@MediaStudioActionCard
                        }
                        if (isExtractingAudio) return@MediaStudioActionCard
                        isExtractingAudio = true
                        scope.launch {
                            val res = VideoAudioExtractor.extractBatch(
                                context = context,
                                videos = selectedVideos,
                                outputDirectory = outputDirectory
                            )
                            isExtractingAudio = false
                            val summaryParts = buildList {
                                if (res.createdFiles.isNotEmpty()) {
                                    add("Extracted ${res.createdFiles.size} audio track(s)")
                                }
                                if (res.skippedNames.isNotEmpty()) {
                                    add("skipped ${res.skippedNames.size} unsupported")
                                }
                                if (res.errors.isNotEmpty()) {
                                    add("failed ${res.errors.size}")
                                }
                            }
                            val message = summaryParts.joinToString(", ").ifBlank { "No audio extracted" }
                            onDismiss()
                            onAudioExtracted(res.createdFiles, message)
                        }
                    }
                )
                MediaStudioActionCard(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    title = "Save as Playlist",
                    subtitle = "Export .m3u file",
                    accentColor = Color(0xFF00897B),
                    testTag = "video_tool_save_playlist",
                    modifier = Modifier.weight(1f),
                    onClick = { showPlaylistDialog = true }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MediaStudioActionCard(
                    icon = Icons.Filled.Info,
                    title = "Video Summary",
                    subtitle = "Runtime, size & resolution",
                    accentColor = Color(0xFFFB8C00),
                    testTag = "video_tool_summary",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenSummary(selectedVideos)
                    }
                )
                MediaStudioActionCard(
                    icon = Icons.Filled.VisibilityOff,
                    title = "Hide (.nomedia)",
                    subtitle = "Exclude folder from gallery",
                    accentColor = MaterialTheme.colorScheme.secondary,
                    testTag = "video_tool_nomedia",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onHideWithNoMedia(selectedVideos)
                    }
                )
            }

            MediaStudioActionCard(
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                title = "Open in External Player",
                subtitle = "Send first video via system chooser",
                accentColor = MaterialTheme.colorScheme.primary,
                testTag = "video_tool_external",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onDismiss()
                    onOpenExternal(selectedVideos)
                }
            )
        }
    }
}

/**
 * Live progress dialog for batch lossless Extract Audio operations (#51).
 */
@Composable
fun AudioExtractionProgressDialog(
    snapshot: com.example.core.media.AudioExtractionProgressSnapshot,
    onCancel: () -> Unit,
    onMinimize: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (snapshot.isRunning) onMinimize() else onDismiss() },
        title = {
            Text(
                when {
                    snapshot.isCancelled -> "Extraction Cancelled"
                    snapshot.isFinished && snapshot.succeededCount == 0 && snapshot.failedCount > 0 ->
                        "Extraction Failed"
                    snapshot.isFinished && snapshot.failedCount > 0 ->
                        "Extraction Completed with Errors"
                    snapshot.isFinished -> "Audio Extraction Complete"
                    else -> "Extracting ${snapshot.currentIndex.coerceAtLeast(1)} of ${snapshot.totalCount}"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (snapshot.isRunning && snapshot.activeFileName.isNotBlank()) {
                    Text(
                        text = snapshot.activeFileName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (snapshot.activeOutputName.isNotBlank()) {
                        Text(
                            text = "→ ${snapshot.activeOutputName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { snapshot.overallFraction.coerceIn(0f, 1f) },
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth().testTag("extract_audio_progress_bar")
                )
                val pct = (snapshot.overallFraction * 100f).toInt().coerceIn(0, 100)
                val etaText = snapshot.etaSeconds?.let { " • ETA ${com.example.core.security.FilePasswordEngine.formatEtaDuration(it)}" }.orEmpty()
                Text(
                    text = "$pct% • Elapsed ${com.example.core.security.FilePasswordEngine.formatEtaDuration(snapshot.elapsedSeconds)}$etaText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Destination: ${snapshot.outputDirLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (snapshot.isFinished || snapshot.issues.isNotEmpty()) {
                    Text(
                        text = "Succeeded: ${snapshot.succeededCount} • Skipped: ${snapshot.skippedCount} • Failed: ${snapshot.failedCount}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    if (snapshot.issues.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            snapshot.issues.forEach { issue ->
                                Text(
                                    text = "${issue.status}: ${issue.displayName} — ${issue.detail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (issue.status == "Failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (snapshot.isRunning) {
                Button(onClick = onMinimize, modifier = Modifier.testTag("extract_audio_minimize_btn")) {
                    Text("Run in Background")
                }
            } else {
                Button(onClick = onDismiss) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (snapshot.isRunning) {
                TextButton(onClick = onCancel, modifier = Modifier.testTag("extract_audio_cancel_btn")) {
                    Text("Cancel", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}

/**
 * Compact minimized progress banner shown in the app scaffold while Extract Audio runs in background (#51).
 */
@Composable
fun AudioExtractionProgressBanner(
    snapshot: com.example.core.media.AudioExtractionProgressSnapshot,
    onExpand: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        tonalElevation = 4.dp,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(onClick = onExpand)
            .testTag("extract_audio_progress_banner")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val pct = (snapshot.overallFraction * 100f).toInt().coerceIn(0, 100)
            val etaPart = snapshot.etaSeconds?.let {
                " • ETA ${com.example.core.security.FilePasswordEngine.formatEtaDuration(it)}"
            }.orEmpty()
            val headerText = when {
                snapshot.isRunning -> "Extracting audio ${snapshot.currentIndex}/${snapshot.totalCount} ($pct%)$etaPart"
                snapshot.isCancelled -> "Audio extraction cancelled (${snapshot.succeededCount} ok)"
                snapshot.succeededCount == 0 && snapshot.failedCount > 0 ->
                    "Audio extraction failed (${snapshot.failedCount} failed)"
                snapshot.failedCount > 0 ->
                    "Extracted ${snapshot.succeededCount} • ${snapshot.failedCount} failed"
                else -> "Extracted ${snapshot.succeededCount}" +
                    if (snapshot.skippedCount > 0) " • ${snapshot.skippedCount} skipped" else ""
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (snapshot.isRunning && snapshot.activeFileName.isNotBlank()) {
                        Text(
                            text = snapshot.activeFileName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (snapshot.isRunning) {
                    TextButton(onClick = onCancel) {
                        Text("Cancel", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
            androidx.compose.material3.LinearProgressIndicator(
                progress = { snapshot.overallFraction.coerceIn(0f, 1f) },
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Aggregated multi-file Properties & Media Summary sheet used for both #39 (bottom bar Properties)
 * and #38 (Audio Summary / Video Summary).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionSummaryBottomSheet(
    selectedItems: List<FileReference>,
    onInspectItem: (FileReference) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val baseSummary = remember(selectedItems) { MultiMediaSummaryEngine.buildBaseSummary(selectedItems) }
    var summary by remember(selectedItems) { mutableStateOf(baseSummary) }
    var isLoadingMeta by remember(selectedItems) {
        mutableStateOf(baseSummary.mediaKind != MediaSummaryKind.MIXED || baseSummary.folderCount > 0)
    }
    var showPerFileDetails by remember { mutableStateOf(false) }

    LaunchedEffect(selectedItems) {
        if (baseSummary.mediaKind != MediaSummaryKind.MIXED || baseSummary.folderCount > 0) {
            isLoadingMeta = true
            summary = MultiMediaSummaryEngine.loadEnrichedSummary(context, selectedItems)
            isLoadingMeta = false
        }
    }

    val sheetTitle = when (summary.mediaKind) {
        MediaSummaryKind.AUDIO -> "Audio Summary"
        MediaSummaryKind.VIDEO -> "Video Summary"
        MediaSummaryKind.MIXED -> "Selection Summary"
    }
    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("selection_summary_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = sheetTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (isLoadingMeta) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }

            SelectedItemsPreviewStrip(selectedItems)

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            val countBreakdown = buildString {
                append(com.example.core.model.formatPlural(summary.totalCount, "item"))
                val parts = buildList {
                    if (summary.fileCount > 0) add("${summary.fileCount} ${if (summary.fileCount == 1) "file" else "files"}")
                    if (summary.folderCount > 0) add("${summary.folderCount} ${if (summary.folderCount == 1) "folder" else "folders"}")
                }
                if (parts.isNotEmpty()) append(" (${parts.joinToString(", ")})")
            }
            SummaryRow("Total Items", countBreakdown)

            if (summary.mediaKind != MediaSummaryKind.MIXED) {
                val durText = when {
                    isLoadingMeta && summary.combinedDurationMs == 0L -> "Calculating…"
                    summary.combinedDurationMs > 0L -> {
                        val baseText = MultiMediaSummaryEngine.formatDurationHuman(summary.combinedDurationMs)
                        if (summary.unreadableMediaCount > 0) "$baseText (${summary.unreadableMediaCount} unreadable)"
                        else baseText
                    }
                    else -> "Unavailable"
                }
                SummaryRow("Combined Duration", durText)
            }

            when {
                summary.folderCount == 0 -> {
                    SummaryRow(
                        label = "Total Size",
                        value = MultiMediaSummaryEngine.formatExactBytes(summary.totalBytes)
                    )
                }
                summary.fileCount == 0 -> {
                    val folderTotalText = when {
                        isLoadingMeta && !summary.folderScanComplete -> "Calculating…"
                        !summary.folderScanComplete -> "Unavailable"
                        summary.recursiveFolderBytes > 0L || summary.recursiveFileCount > 0 ->
                            MultiMediaSummaryEngine.formatExactBytes(summary.recursiveFolderBytes) +
                                if (summary.folderScanTruncated) " (partial)" else ""
                        else -> "0 B (0 bytes)"
                    }
                    SummaryRow("Total Size", folderTotalText)
                    if (summary.folderScanComplete && (summary.recursiveFileCount > 0 || summary.recursiveSubfolderCount > 0)) {
                        val contents = buildList {
                            add(com.example.core.model.formatPlural(summary.recursiveFileCount, "file"))
                            if (summary.recursiveSubfolderCount > 0) {
                                add(com.example.core.model.formatPlural(summary.recursiveSubfolderCount, "subfolder"))
                            }
                        }.joinToString(" • ") + if (summary.folderScanTruncated) " (capped)" else ""
                        SummaryRow("Folder Contents", contents)
                    }
                }
                else -> {
                    val combinedText = when {
                        isLoadingMeta && !summary.folderScanComplete -> "Calculating…"
                        !summary.folderScanComplete ->
                            "${MultiMediaSummaryEngine.formatExactBytes(summary.totalBytes)} (files only)"
                        else -> MultiMediaSummaryEngine.formatExactBytes(
                            summary.totalBytes + summary.recursiveFolderBytes
                        ) + if (summary.folderScanTruncated) " (partial)" else ""
                    }
                    SummaryRow("Total Size", combinedText)
                    SummaryRow(
                        label = "Loose Files Size",
                        value = MultiMediaSummaryEngine.formatExactBytes(summary.totalBytes)
                    )
                    if (summary.folderScanComplete && (summary.recursiveFileCount > 0 || summary.recursiveSubfolderCount > 0)) {
                        val folderDetail = buildList {
                            add(com.example.core.model.formatPlural(summary.recursiveFileCount, "file"))
                            if (summary.recursiveSubfolderCount > 0) {
                                add(com.example.core.model.formatPlural(summary.recursiveSubfolderCount, "subfolder"))
                            }
                        }.joinToString(" • ") +
                            " (${com.example.core.model.formatByteSize(summary.recursiveFolderBytes)})" +
                            if (summary.folderScanTruncated) " (capped)" else ""
                        SummaryRow(
                            label = "Folder Contents",
                            value = folderDetail
                        )
                    }
                }
            }
            SummaryRow("Location", summary.locationLabel)

            val formatText = summary.formatsDetail.ifBlank { summary.extensionsSummary }
            if (formatText.isNotBlank()) {
                val label = when (summary.mediaKind) {
                    MediaSummaryKind.AUDIO -> "Formats & Bitrate"
                    MediaSummaryKind.VIDEO -> "Format & Resolution"
                    MediaSummaryKind.MIXED -> "Types"
                }
                SummaryRow(label, formatText)
            }

            if (summary.latestModifiedMs > 0L) {
                SummaryRow("Latest Modified", dateFormatter.format(Date(summary.latestModifiedMs)))
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = { showPerFileDetails = !showPerFileDetails },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selection_summary_toggle_files")
            ) {
                Text(if (showPerFileDetails) "Hide individual files" else "View full file details")
            }

            if (showPerFileDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    selectedItems.take(30).forEach { ref ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    onInspectItem(ref)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FileIconBadge(
                                    file = ref,
                                    showThumbnails = true,
                                    isSelected = false,
                                    badgeSize = 36.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ref.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ref.formattedSize,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = "Inspect ${ref.displayName}",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    if (selectedItems.size > 30) {
                        Text(
                            text = "Showing first 30 of ${selectedItems.size} items.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}
