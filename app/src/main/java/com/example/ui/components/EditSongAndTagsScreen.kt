package com.example.ui.components

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.core.media.AudioTagEditor
import com.example.core.media.SingleAudioTagEdit
import com.example.core.model.FileReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dedicated `Edit Song & Tags` screen (#59).
 * Matches the Audio Player's warm dark/bronze aesthetic while keeping fields focused on
 * Title, Artist, Album, and full cover-art actions (fullscreen preview, PNG-preferred picker
 * with 1:1 square crop, export to storage, and delete with confirmation).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSongAndTagsScreen(
    file: FileReference,
    initialTitle: String,
    initialArtist: String,
    initialAlbum: String,
    accentColor: Color = Color(0xFFD69F63),
    onDismiss: () -> Unit,
    onSaved: (message: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val backingFile = remember(file.uriOrPath, file.metadata) {
        val raw = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() } ?: file.uriOrPath
        val path = if (raw.startsWith("file://", ignoreCase = true)) {
            Uri.parse(raw).path ?: raw.removePrefix("file://")
        } else raw
        if (path.startsWith("/")) File(path) else null
    }
    val isWritableMp3 = remember(backingFile) {
        backingFile != null &&
            backingFile.exists() &&
            backingFile.extension.equals("mp3", ignoreCase = true) &&
            backingFile.canWrite()
    }
    val unsupportedReason = remember(backingFile, file.extension) {
        when {
            backingFile == null || !backingFile.exists() ->
                "This audio stream is not stored locally as a writable file. You can view and export its artwork, but tag editing is unavailable."
            !backingFile.extension.equals("mp3", ignoreCase = true) -> {
                val ext = backingFile.extension.uppercase().ifBlank { file.extension.uppercase().ifBlank { "This format" } }
                "$ext metadata editing is not supported yet without re-encoding. You can inspect and export cover art; MP3 (ID3v2) files support full tag & cover editing."
            }
            !backingFile.canWrite() ->
                "This MP3 file is read-only or lacks write permission."
            else -> null
        }
    }

    var title by remember(file.uriOrPath) { mutableStateOf(initialTitle) }
    var artist by remember(file.uriOrPath) { mutableStateOf(initialArtist) }
    var album by remember(file.uriOrPath) { mutableStateOf(initialAlbum) }

    var origTitle by remember(file.uriOrPath) { mutableStateOf(initialTitle) }
    var origArtist by remember(file.uriOrPath) { mutableStateOf(initialArtist) }
    var origAlbum by remember(file.uriOrPath) { mutableStateOf(initialAlbum) }

    var originalCoverBytes by remember(file.uriOrPath) { mutableStateOf<ByteArray?>(null) }
    var originalCoverMime by remember(file.uriOrPath) { mutableStateOf("image/jpeg") }

    var pendingCoverBytes by remember(file.uriOrPath) { mutableStateOf<ByteArray?>(null) }
    var pendingCoverMime by remember(file.uriOrPath) { mutableStateOf("image/png") }
    var coverMarkedForDelete by remember(file.uriOrPath) { mutableStateOf(false) }

    var cropSourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showFullscreenCover by remember { mutableStateOf(false) }
    var showDeleteCoverConfirm by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }

    // Load exact embedded ID3 tags + cover bytes on IO thread
    LaunchedEffect(file.uriOrPath) {
        withContext(Dispatchers.IO) {
            var loadedTitle = initialTitle
            var loadedArtist = initialArtist
            var loadedAlbum = initialAlbum
            var artBytes: ByteArray? = null
            var artMime = "image/jpeg"

            if (backingFile != null && backingFile.extension.equals("mp3", ignoreCase = true)) {
                val id3 = AudioTagEditor.readMp3Tags(backingFile)
                id3.title?.let { loadedTitle = it }
                id3.artist?.let { loadedArtist = it }
                id3.album?.let { loadedAlbum = it }
                if (id3.coverArtBytes != null && id3.coverArtBytes.isNotEmpty()) {
                    artBytes = id3.coverArtBytes
                    artMime = id3.coverArtMimeType ?: "image/jpeg"
                }
            }

            if (artBytes == null) {
                var retriever: MediaMetadataRetriever? = null
                try {
                    retriever = MediaMetadataRetriever()
                    when {
                        backingFile != null && backingFile.exists() -> retriever.setDataSource(backingFile.absolutePath)
                        file.uriOrPath.startsWith("content://") -> retriever.setDataSource(context, Uri.parse(file.uriOrPath))
                    }
                    retriever.embeddedPicture?.takeIf { it.isNotEmpty() }?.let { pic ->
                        artBytes = pic
                        artMime = sniffImageMimeType(pic)
                    }
                } catch (_: Throwable) {
                } finally {
                    runCatching { retriever?.release() }
                }
            }

            withContext(Dispatchers.Main) {
                origTitle = loadedTitle
                origArtist = loadedArtist
                origAlbum = loadedAlbum
                title = loadedTitle
                artist = loadedArtist
                album = loadedAlbum
                originalCoverBytes = artBytes
                originalCoverMime = artMime
            }
        }
    }

    val effectiveCoverBytes = when {
        coverMarkedForDelete -> null
        pendingCoverBytes != null -> pendingCoverBytes
        else -> originalCoverBytes
    }
    val effectiveCoverBitmap = remember(effectiveCoverBytes) {
        effectiveCoverBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }

    val isDirty = remember(title, artist, album, origTitle, origArtist, origAlbum, pendingCoverBytes, coverMarkedForDelete) {
        title != origTitle ||
            artist != origArtist ||
            album != origAlbum ||
            pendingCoverBytes != null ||
            coverMarkedForDelete
    }

    val requestExit = {
        if (isDirty && !isSaving) {
            showDiscardConfirm = true
        } else if (!isSaving) {
            onDismiss()
        }
    }

    BackHandler(enabled = !isSaving) { requestExit() }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                decodeBitmapSafely(context, uri, maxDim = 2048)
            }
            if (loaded != null) {
                cropSourceBitmap = loaded
                feedbackMessage = null
            } else {
                feedbackIsError = true
                feedbackMessage = "Could not open the selected image file."
            }
        }
    }

    val surfaceBg = Color(0xFF14110E)
    val cardBg = Color(0xFF1E1915)
    val borderColor = accentColor.copy(alpha = 0.24f)
    val fgPrimary = Color(0xFFF6F1EA)
    val fgMuted = Color(0xFFB5ABA0)

    Surface(
        color = surfaceBg,
        contentColor = fgPrimary,
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .testTag("edit_song_tags_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.14f), surfaceBg, surfaceBg)
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = requestExit, enabled = !isSaving) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = fgPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Edit Song & Tags",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = fgPrimary
                        )
                        Text(
                            text = file.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = fgMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (unsupportedReason != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF332318),
                            border = BorderStroke(1.dp, Color(0xFFE09145).copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = Color(0xFFE09145),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = unsupportedReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = fgPrimary.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }

                    if (feedbackMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (feedbackIsError) Color(0xFF3C1D1D) else Color(0xFF1D3326),
                            border = BorderStroke(
                                1.dp,
                                if (feedbackIsError) Color(0xFFEF5350).copy(alpha = 0.45f) else Color(0xFF66BB6A).copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = feedbackMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = fgPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Cover Art Card
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(172.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFF28221D))
                                    .border(1.dp, accentColor.copy(alpha = 0.2f), RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (effectiveCoverBitmap != null) {
                                    Image(
                                        bitmap = effectiveCoverBitmap.asImageBitmap(),
                                        contentDescription = "Cover artwork",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    IconButton(
                                        onClick = { showFullscreenCover = true },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .background(Color.Black.copy(alpha = 0.56f), CircleShape)
                                            .size(34.dp)
                                            .testTag("edit_tags_expand_cover")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Fullscreen,
                                            contentDescription = "View cover art fullscreen",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Album,
                                            contentDescription = null,
                                            tint = accentColor.copy(alpha = 0.65f),
                                            modifier = Modifier.size(56.dp)
                                        )
                                        Text(
                                            text = if (coverMarkedForDelete) "Cover will be removed" else "No embedded cover",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fgMuted
                                        )
                                    }
                                }
                            }

                            val canChangeCover = isWritableMp3 && !isSaving
                            val canExportCover = effectiveCoverBytes != null && !isSaving
                            val canDeleteCover = isWritableMp3 && effectiveCoverBytes != null && !isSaving
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        imagePicker.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
                                    },
                                    enabled = canChangeCover,
                                    border = BorderStroke(1.dp, if (canChangeCover) borderColor else borderColor.copy(alpha = 0.4f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("edit_tags_change_cover")
                                ) {
                                    Icon(
                                        Icons.Filled.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (canChangeCover) accentColor else fgMuted.copy(alpha = 0.38f)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Change",
                                        color = if (canChangeCover) fgPrimary else fgMuted.copy(alpha = 0.42f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val bytes = effectiveCoverBytes ?: return@OutlinedButton
                                        val mime = if (pendingCoverBytes != null) pendingCoverMime else originalCoverMime
                                        scope.launch {
                                            val exported = withContext(Dispatchers.IO) {
                                                exportCoverArtToDevice(
                                                    context = context,
                                                    imageBytes = bytes,
                                                    mimeType = mime,
                                                    baseName = file.displayName.substringBeforeLast('.')
                                                )
                                            }
                                            exported.onSuccess { location ->
                                                feedbackIsError = false
                                                feedbackMessage = "Exported cover art to $location"
                                            }.onFailure { err ->
                                                feedbackIsError = true
                                                feedbackMessage = err.message ?: "Failed to export cover art."
                                            }
                                        }
                                    },
                                    enabled = canExportCover,
                                    border = BorderStroke(1.dp, if (canExportCover) borderColor else borderColor.copy(alpha = 0.4f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("edit_tags_export_cover")
                                ) {
                                    Icon(
                                        Icons.Filled.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (canExportCover) accentColor else fgMuted.copy(alpha = 0.38f)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Export",
                                        color = if (canExportCover) fgPrimary else fgMuted.copy(alpha = 0.42f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showDeleteCoverConfirm = true },
                                    enabled = canDeleteCover,
                                    border = BorderStroke(
                                        1.dp,
                                        if (canDeleteCover) Color(0xFFEF5350).copy(alpha = 0.45f)
                                        else fgMuted.copy(alpha = 0.22f)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f).testTag("edit_tags_delete_cover")
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (canDeleteCover) Color(0xFFEF5350) else fgMuted.copy(alpha = 0.38f)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Delete",
                                        color = if (canDeleteCover) Color(0xFFEF5350) else fgMuted.copy(alpha = 0.42f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Text(
                                text = if (isWritableMp3) {
                                    "PNG preferred (JPEG/WebP supported) • Square crop applied before saving"
                                } else if (effectiveCoverBytes != null) {
                                    "Read-only format — you can inspect or export the embedded cover art"
                                } else {
                                    "Read-only format — no embedded cover art available to export"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = fgMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Metadata Fields Card
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = fgMuted.copy(alpha = 0.28f),
                            focusedLabelColor = accentColor,
                            unfocusedLabelColor = fgMuted,
                            focusedTextColor = fgPrimary,
                            unfocusedTextColor = fgPrimary,
                            disabledTextColor = fgMuted,
                            disabledBorderColor = fgMuted.copy(alpha = 0.16f),
                            cursorColor = accentColor
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it },
                                label = { Text("Title") },
                                singleLine = true,
                                enabled = isWritableMp3 && !isSaving,
                                colors = fieldColors,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("edit_tags_title_field")
                            )
                            OutlinedTextField(
                                value = artist,
                                onValueChange = { artist = it },
                                label = { Text("Artist") },
                                singleLine = true,
                                enabled = isWritableMp3 && !isSaving,
                                colors = fieldColors,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("edit_tags_artist_field")
                            )
                            OutlinedTextField(
                                value = album,
                                onValueChange = { album = it },
                                label = { Text("Album") },
                                singleLine = true,
                                enabled = isWritableMp3 && !isSaving,
                                colors = fieldColors,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("edit_tags_album_field")
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }

                // Bottom Cancel / Save Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = requestExit,
                        enabled = !isSaving,
                        border = BorderStroke(1.dp, borderColor),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Cancel", color = fgPrimary)
                    }
                    Button(
                        onClick = {
                            val target = backingFile ?: return@Button
                            isSaving = true
                            feedbackMessage = null
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    AudioTagEditor.applySingleTagEdit(
                                        file = target,
                                        edit = SingleAudioTagEdit(
                                            title = title,
                                            artist = artist,
                                            album = album,
                                            newCoverArtBytes = pendingCoverBytes,
                                            newCoverArtMimeType = pendingCoverMime,
                                            removeCoverArt = coverMarkedForDelete
                                        )
                                    )
                                }
                                isSaving = false
                                result.onSuccess {
                                    withContext(Dispatchers.IO) {
                                        runCatching {
                                            MediaScannerConnection.scanFile(
                                                context,
                                                arrayOf(target.absolutePath),
                                                null,
                                                null
                                            )
                                        }
                                    }
                                    onSaved("Tags saved for ${target.name}")
                                }.onFailure { err ->
                                    feedbackIsError = true
                                    feedbackMessage = err.message ?: "Failed to save audio tags."
                                }
                            }
                        },
                        enabled = isWritableMp3 && isDirty && !isSaving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color(0xFF1A120A),
                            disabledContainerColor = accentColor.copy(alpha = 0.28f),
                            disabledContentColor = fgPrimary.copy(alpha = 0.68f)
                        ),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("edit_tags_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF1A120A)
                            )
                        } else {
                            Text("Save", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

    if (showFullscreenCover && effectiveCoverBitmap != null) {
        FullscreenCoverPreviewDialog(
            bitmap = effectiveCoverBitmap,
            onDismiss = { showFullscreenCover = false }
        )
    }

    cropSourceBitmap?.let { src ->
        SquareCoverCropDialog(
            source = src,
            accentColor = accentColor,
            onCancel = { cropSourceBitmap = null },
            onConfirm = { pngBytes ->
                pendingCoverBytes = pngBytes
                pendingCoverMime = "image/png"
                coverMarkedForDelete = false
                cropSourceBitmap = null
                feedbackIsError = false
                feedbackMessage = "Cover artwork cropped & staged (PNG). Tap Save to embed."
            }
        )
    }

    if (showDeleteCoverConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteCoverConfirm = false },
            containerColor = cardBg,
            titleContentColor = fgPrimary,
            textContentColor = fgMuted,
            title = { Text("Remove Cover Art?") },
            text = { Text("The embedded cover art will be removed when you tap Save.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteCoverConfirm = false
                        pendingCoverBytes = null
                        coverMarkedForDelete = true
                        feedbackIsError = false
                        feedbackMessage = "Cover art marked for removal. Tap Save to apply."
                    }
                ) {
                    Text("Remove", color = Color(0xFFEF5350), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCoverConfirm = false }) {
                    Text("Cancel", color = fgPrimary)
                }
            }
        )
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            containerColor = cardBg,
            titleContentColor = fgPrimary,
            textContentColor = fgMuted,
            title = { Text("Discard Changes?") },
            text = { Text("You have unsaved tag or cover art edits. Leave without saving?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirm = false
                        onDismiss()
                    }
                ) {
                    Text("Discard", color = Color(0xFFEF5350), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text("Keep Editing", color = accentColor)
                }
            }
        )
    }
}

@Composable
private fun FullscreenCoverPreviewDialog(
    bitmap: Bitmap,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = newScale
                        offset = if (newScale <= 1.01f) Offset.Zero else offset + pan
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Fullscreen cover preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

@Composable
private fun SquareCoverCropDialog(
    source: Bitmap,
    accentColor: Color,
    onCancel: () -> Unit,
    onConfirm: (ByteArray) -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var isProcessing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onCancel() },
        containerColor = Color(0xFF1E1915),
        titleContentColor = Color(0xFFF6F1EA),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Crop, contentDescription = null, tint = accentColor)
                Text("Square Crop Cover")
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                        .border(2.dp, accentColor, RoundedCornerShape(14.dp))
                        .onSizeChanged { boxSize = it }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale <= 1.01f) Offset.Zero else offset + pan
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = source.asImageBitmap(),
                        contentDescription = "Crop preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                    )
                }
                Text(
                    text = "Pinch to zoom and drag to frame the 1:1 square cover.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB5ABA0)
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isProcessing,
                onClick = {
                    isProcessing = true
                    scope.launch {
                        val bytes = withContext(Dispatchers.Default) {
                            renderSquareCroppedPng(source, scale, offset, boxSize)
                        }
                        isProcessing = false
                        onConfirm(bytes)
                    }
                }
            ) {
                Text(if (isProcessing) "Cropping…" else "Use Cover", color = accentColor, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(enabled = !isProcessing, onClick = onCancel) {
                Text("Cancel", color = Color(0xFFF6F1EA))
            }
        }
    )
}

private fun renderSquareCroppedPng(
    source: Bitmap,
    scale: Float,
    offset: Offset,
    viewport: IntSize
): ByteArray {
    val srcW = source.width.toFloat()
    val srcH = source.height.toFloat()
    val baseCropSize = min(srcW, srcH)
    val visibleSize = (baseCropSize / scale.coerceAtLeast(1f)).coerceAtLeast(1f)
    val vpPx = viewport.width.coerceAtLeast(1).toFloat()
    val srcPerVpPx = visibleSize / vpPx

    val centerX = srcW / 2f - offset.x * srcPerVpPx
    val centerY = srcH / 2f - offset.y * srcPerVpPx
    val left = (centerX - visibleSize / 2f).coerceIn(0f, (srcW - visibleSize).coerceAtLeast(0f))
    val top = (centerY - visibleSize / 2f).coerceIn(0f, (srcH - visibleSize).coerceAtLeast(0f))

    val cropped = Bitmap.createBitmap(
        source,
        left.roundToInt().coerceIn(0, (source.width - 1).coerceAtLeast(0)),
        top.roundToInt().coerceIn(0, (source.height - 1).coerceAtLeast(0)),
        visibleSize.roundToInt().coerceIn(1, source.width),
        visibleSize.roundToInt().coerceIn(1, source.height)
    )
    val targetDim = min(cropped.width, 1024).coerceAtLeast(1)
    val scaled = if (cropped.width != targetDim || cropped.height != targetDim) {
        Bitmap.createScaledBitmap(cropped, targetDim, targetDim, true)
    } else {
        cropped
    }
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
    if (scaled !== cropped) scaled.recycle()
    if (cropped !== source) cropped.recycle()
    return out.toByteArray()
}

private fun decodeBitmapSafely(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()
}

private fun sniffImageMimeType(bytes: ByteArray): String {
    if (bytes.size >= 8 &&
        bytes[0] == 0x89.toByte() &&
        bytes[1] == 0x50.toByte() &&
        bytes[2] == 0x4E.toByte() &&
        bytes[3] == 0x47.toByte()
    ) return "image/png"
    if (bytes.size >= 12 &&
        String(bytes, 0, 4) == "RIFF" &&
        String(bytes, 8, 4) == "WEBP"
    ) return "image/webp"
    return "image/jpeg"
}

private fun exportCoverArtToDevice(
    context: Context,
    imageBytes: ByteArray,
    mimeType: String,
    baseName: String
): Result<String> {
    val ext = when (mimeType.lowercase()) {
        "image/jpeg", "image/jpg" -> "jpg"
        "image/webp" -> "webp"
        else -> "png"
    }
    val safeBase = baseName
        .replace(Regex("[^A-Za-z0-9._ -]"), "_")
        .trim()
        .ifBlank { "cover_art" }

    // Try direct file export into Pictures/OpenFile Covers first (fast path with All Files access)
    val directDir = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
        "OpenFile Covers"
    )
    val directResult = AudioTagEditor.exportCoverArt(imageBytes, mimeType, directDir, safeBase)
    if (directResult.isSuccess) {
        val saved = directResult.getOrThrow()
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(saved.absolutePath), arrayOf(mimeType), null)
        }
        return Result.success(saved.absolutePath)
    }

    // Fallback to MediaStore for scoped storage
    return runCatching {
        val fileName = "${safeBase}_cover_${System.currentTimeMillis()}.$ext"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/OpenFile Covers")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create MediaStore entry for cover art.")
        context.contentResolver.openOutputStream(uri)?.use { it.write(imageBytes) }
            ?: error("Could not write cover art bytes.")
        "Pictures/OpenFile Covers/$fileName"
    }
}
