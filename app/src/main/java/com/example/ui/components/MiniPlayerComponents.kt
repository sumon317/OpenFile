package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import com.example.core.datastore.PlayerUiTuning
import kotlinx.coroutines.launch
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.datastore.MusicPlayerCustomSettings
import com.example.core.datastore.MusicSwipeDirection
import com.example.core.datastore.MusicSwipePhysics
import com.example.core.media.MediaPlaybackController
import com.example.core.model.FileReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun MiniPlayer(
    controller: MediaPlaybackController,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    musicSettings: MusicPlayerCustomSettings = MusicPlayerCustomSettings(),
    animationSpeed: Float = PlayerUiTuning.DEFAULT_ANIMATION_SPEED
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isPlaying by controller.isPlayingState.collectAsStateWithLifecycle()
    val currentPosition by controller.currentPositionState.collectAsStateWithLifecycle()
    val duration by controller.durationState.collectAsStateWithLifecycle()
    val currentFile by controller.currentFileState.collectAsStateWithLifecycle()
    val playbackError by controller.playbackErrorState.collectAsStateWithLifecycle()
    val metadataRevision by controller.metadataRevisionState.collectAsStateWithLifecycle()

    var artworkBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var trackTitle by remember { mutableStateOf<String?>(null) }
    var artistName by remember { mutableStateOf<String?>("Unknown Artist") }
    val showMiniPlayer = currentFile != null

    val progress = if (duration > 0) (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f

    // Load artwork, title, and artist metadata asynchronously (refreshes when tags change #59)
    LaunchedEffect(currentFile?.uriOrPath, metadataRevision) {
        val file = currentFile
        if (file != null) {
            val (bitmap, title, artist) = withContext(Dispatchers.IO) {
                extractMiniPlayerMetadata(context, file)
            }
            artworkBitmap = bitmap
            trackTitle = title
            artistName = artist ?: "Unknown Artist"
        } else {
            artworkBitmap = null
            trackTitle = null
            artistName = "Unknown Artist"
        }
    }

    val currentOnExpand by rememberUpdatedState(onExpand)
    val currentSettings by rememberUpdatedState(musicSettings)
    val verticalThresholdPx = with(density) {
        MusicSwipePhysics.verticalThresholdDp(musicSettings.verticalSwipeSensitivity).dp.toPx()
    }
    val horizontalThresholdPx = with(density) {
        MusicSwipePhysics.horizontalThresholdDp(musicSettings.horizontalSwipeSensitivity).dp.toPx()
    }

    val coroutineScope = rememberCoroutineScope()
    val dragOffsetY = remember { Animatable(0f) }
    val dragOffsetX = remember { Animatable(0f) }
    val animDurationMs = PlayerUiTuning.scaledDurationMs(260, animationSpeed)

    val swipeModifier = if (musicSettings.swipeGesturesEnabled &&
        (musicSettings.swipeVerticalEnabled || musicSettings.swipeHorizontalEnabled)
    ) {
        Modifier.pointerInput(
            musicSettings.swipeGesturesEnabled,
            musicSettings.swipeVerticalEnabled,
            musicSettings.swipeHorizontalEnabled,
            verticalThresholdPx,
            horizontalThresholdPx,
            animDurationMs
        ) {
            var totalDragX = 0f
            var totalDragY = 0f
            detectDragGestures(
                onDragStart = {
                    totalDragX = 0f
                    totalDragY = 0f
                },
                onDragCancel = {
                    totalDragX = 0f
                    totalDragY = 0f
                    coroutineScope.launch {
                        dragOffsetY.animateTo(0f, tween(animDurationMs.coerceAtLeast(16), easing = FastOutSlowInEasing))
                    }
                    coroutineScope.launch {
                        dragOffsetX.animateTo(0f, tween(animDurationMs.coerceAtLeast(16), easing = FastOutSlowInEasing))
                    }
                },
                onDragEnd = {
                    val s = currentSettings
                    val dir = MusicSwipePhysics.classifySwipe(
                        totalDxPx = totalDragX,
                        totalDyPx = totalDragY,
                        horizontalThresholdPx = horizontalThresholdPx,
                        verticalThresholdPx = verticalThresholdPx,
                        allowHorizontal = s.swipeHorizontalEnabled,
                        allowVertical = s.swipeVerticalEnabled
                    )
                    when (dir) {
                        MusicSwipeDirection.UP, MusicSwipeDirection.DOWN -> currentOnExpand()
                        MusicSwipeDirection.LEFT -> controller.next()
                        MusicSwipeDirection.RIGHT -> controller.previous()
                        null -> {}
                    }
                    totalDragX = 0f
                    totalDragY = 0f
                    coroutineScope.launch {
                        dragOffsetY.animateTo(
                            0f,
                            if (animDurationMs == 0) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                    coroutineScope.launch {
                        dragOffsetX.animateTo(
                            0f,
                            if (animDurationMs == 0) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    totalDragX += dragAmount.x
                    totalDragY += dragAmount.y
                    val s = currentSettings
                    if (s.swipeVerticalEnabled && kotlin.math.abs(totalDragY) >= kotlin.math.abs(totalDragX)) {
                        val dampedY = (totalDragY * 0.45f).coerceIn(-96f, 48f)
                        coroutineScope.launch { dragOffsetY.snapTo(dampedY) }
                    } else if (s.swipeHorizontalEnabled) {
                        val dampedX = (totalDragX * 0.35f).coerceIn(-72f, 72f)
                        coroutineScope.launch { dragOffsetX.snapTo(dampedX) }
                    }
                }
            )
        }
    } else {
        Modifier
    }

    AnimatedVisibility(
        visible = showMiniPlayer,
        enter = expandVertically(
            animationSpec = tween(durationMillis = animDurationMs, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = animDurationMs)),
        exit = shrinkVertically(
            animationSpec = tween(durationMillis = animDurationMs, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(durationMillis = animDurationMs)),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(durationMillis = animDurationMs, easing = FastOutSlowInEasing))
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .graphicsLayer {
                    translationY = dragOffsetY.value
                    translationX = dragOffsetX.value
                    val liftProgress = (-dragOffsetY.value / 96f).coerceIn(0f, 1f)
                    val s = 1f + (liftProgress * 0.03f)
                    scaleX = s
                    scaleY = s
                }
                .then(swipeModifier)
                .clickable(onClick = onExpand)
                .height(72.dp)
                .testTag("mini_player_card"),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                // Progress bar at top
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Artwork
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        if (artworkBitmap != null) {
                            Image(
                                bitmap = artworkBitmap!!,
                                contentDescription = "Album Art",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Image(
                                painter = painterResource(id = com.example.R.drawable.ic_audio_placeholder),
                                contentDescription = "Audio Placeholder",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                    }

                    // Title and Artist
                    val currentFileVal = currentFile
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = trackTitle ?: currentFileVal?.displayName?.substringBeforeLast('.') ?: "Unknown",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = playbackError ?: artistName ?: "Unknown Artist",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (playbackError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Controls
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { controller.previous() }) {
                            Icon(
                                imageVector = Icons.Filled.SkipPrevious,
                                contentDescription = "Previous",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        IconButton(onClick = { controller.playPause() }) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(onClick = { controller.next() }) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = "Next",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun decodeBoundedMiniBitmap(data: ByteArray, maxDimPx: Int): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(data, 0, data.size, options)
        val srcW = options.outWidth
        val srcH = options.outHeight
        if (srcW <= 0 || srcH <= 0) return null
        var inSampleSize = 1
        while ((srcW / inSampleSize) > maxDimPx * 2 || (srcH / inSampleSize) > maxDimPx * 2) {
            inSampleSize *= 2
        }
        options.inSampleSize = inSampleSize
        options.inJustDecodeBounds = false
        options.inPreferredConfig = Bitmap.Config.RGB_565
        val decoded = BitmapFactory.decodeByteArray(data, 0, data.size, options) ?: return null
        val longest = max(decoded.width, decoded.height)
        if (longest <= maxDimPx) {
            decoded
        } else {
            val scale = maxDimPx.toFloat() / longest.toFloat()
            val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            if (scaled !== decoded) decoded.recycle()
            scaled
        }
    } catch (_: Throwable) {
        null
    }
}

private data class MiniPlayerTrackMeta(
    val artwork: ImageBitmap?,
    val title: String?,
    val artist: String?
)

private fun extractMiniPlayerMetadata(context: Context, file: FileReference): MiniPlayerTrackMeta {
    var retriever: MediaMetadataRetriever? = null
    return try {
        retriever = MediaMetadataRetriever()
        val rawPath = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() } ?: file.uriOrPath
        val cleanPath = if (rawPath.startsWith("file://", ignoreCase = true)) {
            Uri.parse(rawPath).path ?: rawPath.removePrefix("file://")
        } else rawPath
        val localBacking = File(cleanPath)
        if (localBacking.exists() && localBacking.isFile) {
            retriever.setDataSource(localBacking.absolutePath)
        } else {
            retriever.setDataSource(context, Uri.parse(file.uriOrPath))
        }
        val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
        val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
        val picture = retriever.embeddedPicture
        val bitmap = if (picture != null) {
            decodeBoundedMiniBitmap(picture, 192)?.asImageBitmap()
        } else null
        MiniPlayerTrackMeta(bitmap, title, artist)
    } catch (_: Throwable) {
        MiniPlayerTrackMeta(null, null, null)
    } finally {
        try {
            retriever?.release()
        } catch (_: Throwable) {}
    }
}
