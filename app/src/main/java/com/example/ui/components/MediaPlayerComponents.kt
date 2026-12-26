@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class
)

package com.example.ui.components

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.LruCache
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import com.example.core.media.CoverArtPalette
import com.example.core.media.CoverArtThemeEngine
import com.example.core.media.VideoResumeStore
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.datastore.PlayerUiTuning
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOn
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ShuffleOn
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.datasource.DefaultDataSource
import com.example.core.security.LockedContainerAwareDataSourceFactory
import com.example.core.security.LockedContainerDataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderManager
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderMode as NextDecoderMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.rememberAsyncImagePainter
import androidx.compose.ui.text.font.FontFamily
import com.example.core.datastore.MusicPlayerCustomSettings
import com.example.core.datastore.MusicSwipeDirection
import com.example.core.datastore.MusicSwipePhysics
import com.example.core.datastore.ProgressBarPreset
import com.example.core.datastore.PlayButtonShape
import com.example.core.datastore.PlayerThemePreset
import com.example.core.datastore.PlayerFontStyle
import com.example.core.datastore.PlayerFontSize
import com.example.core.media.EqualizerEngine
import com.example.core.media.LrcLine
import com.example.core.media.LrcParser
import com.example.core.media.MediaPlaybackForegroundService
import com.example.core.media.MediaPlaybackStateHolder
import com.example.core.model.FileCategory
import com.example.core.media.MediaContainerSupport
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.theme.OpenFileDarkroomTheme
import com.example.ui.theme.PlayerOnDarkPrimary
import com.example.ui.theme.AudioPurple
import com.example.ui.theme.VideoCoral
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs

/**
 * Formats duration in milliseconds to mm:ss or hh:mm:ss.
 */
fun formatMediaDuration(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}

data class AudioTrackInfo(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artwork: ImageBitmap? = null,
    val mimeType: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val year: String = "",
    val genre: String = "",
    val composer: String = ""
)

enum class AudioRepeatMode {
    OFF, ALL, ONE
}

internal fun resolveMediaUri(file: FileReference): Uri {
    if (file.uriOrPath.startsWith("${LockedContainerDataSource.SCHEME}://", ignoreCase = true)) {
        return Uri.parse(file.uriOrPath)
    }
    val rawPath = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() } ?: file.uriOrPath
    val cleanPath = if (rawPath.startsWith("file://", ignoreCase = true)) {
        Uri.parse(rawPath).path ?: rawPath.removePrefix("file://")
    } else {
        rawPath
    }
    val localBacking = File(cleanPath)

    return when {
        localBacking.exists() && localBacking.isFile -> Uri.fromFile(localBacking)
        cleanPath.startsWith("/") -> Uri.fromFile(localBacking)
        else -> Uri.parse(file.uriOrPath)
    }
}

internal fun isUnplayableRemoteMedia(file: FileReference): Boolean {
    if (!file.providerType.isRemote) return false
    val localBacking = file.metadata["localBackingPath"]
    if (!localBacking.isNullOrBlank() && File(localBacking).exists()) return false
    val scheme = Uri.parse(file.uriOrPath).scheme?.lowercase()
    return scheme !in setOf("http", "https", "rtsp", "content", "file")
}

private fun decodeSampledBitmap(data: ByteArray, reqWidth: Int, reqHeight: Int): android.graphics.Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(data, 0, data.size, options)
        var inSampleSize = 1
        if (options.outHeight > reqHeight || options.outWidth > reqWidth) {
            val halfHeight = options.outHeight / 2
            val halfWidth = options.outWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        options.inSampleSize = inSampleSize
        options.inJustDecodeBounds = false
        options.inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        BitmapFactory.decodeByteArray(data, 0, data.size, options)
    } catch (_: Throwable) {
        null
    }
}

private object AudioTrackInfoCache {
    private val cache = object : LruCache<String, AudioTrackInfo>(40) {}

    fun key(file: FileReference): String = "${file.uriOrPath}|${file.lastModifiedEpochMs}|${file.sizeBytes}"

    fun get(file: FileReference): AudioTrackInfo? = synchronized(this) { cache.get(key(file)) }

    fun put(file: FileReference, info: AudioTrackInfo) = synchronized(this) { cache.put(key(file), info) }
}

private fun extractAudioTrackInfo(context: Context, file: FileReference): AudioTrackInfo {
    AudioTrackInfoCache.get(file)?.let { return it }
    var title = file.displayName.substringBeforeLast('.')
    var artist = "Unknown Artist"
    var album = ""
    var duration = 0L
    var artwork: ImageBitmap? = null
    var mimeType = file.mimeType
    var bitrateKbps = 0
    var sampleRateHz = 0
    val channelCount = 0
    var year = ""
    var genre = ""
    var composer = ""

    var retriever: MediaMetadataRetriever? = null
    try {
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
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { if (it.isNotBlank()) title = it }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { if (it.isNotBlank()) artist = it }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { if (it.isNotBlank()) album = it }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { duration = it }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let { if (it.isNotBlank()) mimeType = it }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let { bitrateKbps = it / 1000 }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let { if (it.isNotBlank()) year = it }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.let { if (it.isNotBlank()) genre = it }
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER)?.let { if (it.isNotBlank()) composer = it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()?.let { sampleRateHz = it }
        }

        val picture = retriever.embeddedPicture
        if (picture != null) {
            val bmp = decodeSampledBitmap(picture, 512, 512)
            if (bmp != null) {
                artwork = bmp.asImageBitmap()
            }
        }
    } catch (_: Exception) {
    } finally {
        try {
            retriever?.release()
        } catch (_: Exception) {}
    }
    val info = AudioTrackInfo(
        title = title,
        artist = artist,
        album = album,
        durationMs = duration,
        artwork = artwork,
        mimeType = mimeType,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        channelCount = channelCount,
        year = year,
        genre = genre,
        composer = composer
    )
    AudioTrackInfoCache.put(file, info)
    return info
}

private fun sendAudioServiceCommand(
    context: Context,
    action: String,
    configure: Intent.() -> Unit = {}
) {
    if (!MediaPlaybackStateHolder.isServiceRunning.value) return
    runCatching {
        val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
            this.action = action
            configure()
        }
        // Service is already running, so use startService to avoid unnecessary foreground starts on pause/seek.
        context.startService(intent)
    }
}

/**
 * Formats audiophile tech specs matching modern music players:
 * e.g. "MPEG-1 Layer 3 • 271 kbps • 48.0 kHz"
 */
private fun formatAudioTechSpecs(
    mimeType: String?,
    codec: String?,
    bitrate: Int,
    sampleRate: Int,
    channelCount: Int,
    fileExt: String
): String {
    val parts = mutableListOf<String>()

    val codecName = when {
        mimeType?.contains("mpeg", ignoreCase = true) == true || fileExt.equals("mp3", ignoreCase = true) -> "MPEG-1 Layer 3"
        mimeType?.contains("flac", ignoreCase = true) == true || fileExt.equals("flac", ignoreCase = true) -> "FLAC"
        mimeType?.contains("aac", ignoreCase = true) == true || fileExt.equals("m4a", ignoreCase = true) || fileExt.equals("aac", ignoreCase = true) -> "AAC"
        mimeType?.contains("ogg", ignoreCase = true) == true || mimeType?.contains("vorbis", ignoreCase = true) == true || fileExt.equals("ogg", ignoreCase = true) -> "Ogg Vorbis"
        mimeType?.contains("opus", ignoreCase = true) == true || fileExt.equals("opus", ignoreCase = true) -> "Opus"
        mimeType?.contains("wav", ignoreCase = true) == true || fileExt.equals("wav", ignoreCase = true) -> "PCM WAV"
        mimeType?.contains("alac", ignoreCase = true) == true -> "ALAC"
        !codec.isNullOrBlank() -> codec.substringAfterLast('.').uppercase()
        else -> fileExt.uppercase().ifBlank { "AUDIO" }
    }
    parts.add(codecName)

    val kbps = if (bitrate > 1000) bitrate / 1000 else bitrate
    if (kbps in 16..9999) {
        parts.add("$kbps kbps")
    }

    if (sampleRate in 4000..384000) {
        val kHz = sampleRate / 1000.0
        val formatted = if (sampleRate % 1000 == 0) "${sampleRate / 1000}.0 kHz" else String.format(Locale.ROOT, "%.1f kHz", kHz)
        parts.add(formatted)
    }

    if (channelCount > 0) {
        val ch = when (channelCount) {
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> "$channelCount Ch"
        }
        if (parts.size <= 3) {
            parts.add(ch)
        }
    }

    return parts.joinToString(" • ")
}

/**
 * Built-in Modern, Beautiful & Feature-Rich Audio Player.
 * Features:
 * - Fluid Album Art Carousel (HorizontalPager) with adjacent cards peeking
 * - Precision Scrubber with capsule thumb & elapsed/remaining time
 * - Rich Audiophile Tech Specs (Codec, Bitrate, Sample Rate, Channels)
 * - Interactive Playback Controls with high-contrast squircle Play/Pause button
 * - Repeat (Off / All / One) and Shuffle queue modes
 * - Interactive Now Playing & Queue ModalBottomSheet
 * - Sleep Timer with live countdown (15m, 30m, 45m, 60m, End of Song)
 * - Media Volume Slider Dialog with quick mute
 * - Playback Speed Selector (0.5x - 2.0x)
 * - Audio Details & ID3 Tag Inspector
 * - Favorite heart toggle
 * - Responsive portrait & landscape layouts
 */
@Composable
fun AudioPlayerPreview(
    file: FileReference,
    playlist: List<FileReference> = emptyList(),
    musicSettings: MusicPlayerCustomSettings = MusicPlayerCustomSettings(),
    translucentQueueSheets: Boolean = true,
    playerSheetTransparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY,
    onPlayerSheetTransparencyChange: ((Float) -> Unit)? = null,
    animationSpeed: Float = PlayerUiTuning.DEFAULT_ANIMATION_SPEED,
    keepSystemStatusBarUntouched: Boolean = true,
    onSelectMedia: ((FileReference) -> Unit)? = null,
    onOpenExternal: (() -> Unit)? = null,
    onOpenAs: ((FileReference) -> Unit)? = null,
    onOpenProperties: ((FileReference) -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    hasPrevious: Boolean = false,
    hasNext: Boolean = false,
    isFavoriteInitial: Boolean = false,
    onToggleFavorite: ((FileReference) -> Unit)? = null,
    onMusicPlayerSettingsChange: (((MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) -> Unit)? = null,
    onNavigateToSettings: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current

    // When edge-to-edge player backdrop is allowed (keepSystemStatusBarUntouched == false),
    // force crisp light/white status bar icons over the dark player backdrop and restore cleanly on exit.
    // When keepSystemStatusBarUntouched == true (default), never touch the device's system status bar.
    DisposableEffect(keepSystemStatusBarUntouched) {
        val window = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>()
            .firstOrNull()
            ?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previousLightStatusBars = controller?.isAppearanceLightStatusBars
        if (!keepSystemStatusBarUntouched && controller != null) {
            runCatching { controller.isAppearanceLightStatusBars = false }
        }
        onDispose {
            if (!keepSystemStatusBarUntouched && controller != null && previousLightStatusBars != null) {
                runCatching { controller.isAppearanceLightStatusBars = previousLightStatusBars }
            }
        }
    }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val audioSurfaceAlpha = PlayerUiTuning.surfaceAlpha(translucentQueueSheets, playerSheetTransparency)
    val audioScrimAlpha = PlayerUiTuning.scrimAlpha(translucentQueueSheets, playerSheetTransparency)
    val audioAnimDurationMs = PlayerUiTuning.scaledDurationMs(260, animationSpeed)
    val persistedShuffleOrder by MediaPlaybackStateHolder.shuffleOrder.collectAsStateWithLifecycle()

    val themePreset = musicSettings.playerTheme
    val baseThemeAccent = Color(themePreset.accentColor)
    val themeBgStart = Color(themePreset.backgroundStart)
    val themeBgEnd = Color(themePreset.backgroundEnd)
    val baseThemeSurface = Color(themePreset.cardSurface)

    val playerFontFamily = when (musicSettings.fontStyle) {
        PlayerFontStyle.DEFAULT -> FontFamily.Default
        PlayerFontStyle.MONOSPACE -> FontFamily.Monospace
        PlayerFontStyle.SERIF -> FontFamily.Serif
        PlayerFontStyle.CURSIVE -> FontFamily.Cursive
    }
    val fontScale = musicSettings.fontSize.scaleFactor

    val isCircleShape = musicSettings.isAlbumArtCircle
    val artCornerRadius = musicSettings.albumArtCornerRadiusDp.dp
    val effectiveArtShape = if (isCircleShape) CircleShape else RoundedCornerShape(artCornerRadius)

    val heroPlayButtonShape = if (musicSettings.playButtonShape == PlayButtonShape.CIRCLE) {
        CircleShape
    } else {
        RoundedCornerShape(musicSettings.playButtonCornerRadiusDp.dp)
    }

    val vinylTransition = rememberInfiniteTransition(label = "vinyl_rot")
    val vinylAngle by vinylTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinyl_angle"
    )

    // Filter audio files for playlist queue using full FileCategory.AUDIO.extensions
    val effectivePlaylist = remember(playlist, file) {
        val audioOnly = playlist.filter {
            it.extension.lowercase() in FileCategory.AUDIO.extensions ||
                it.mimeType.startsWith("audio/")
        }
        if (audioOnly.isNotEmpty()) {
            if (audioOnly.none { it.matchesMedia(file) }) {
                listOf(file) + audioOnly
            } else {
                audioOnly
            }
        } else {
            listOf(file)
        }
    }
    val currentIdx = effectivePlaylist.indexOfFirst { it.matchesMedia(file) }.coerceAtLeast(0)
    val canGoPrevious = currentIdx > 0 || hasPrevious
    val canGoNext = currentIdx < effectivePlaylist.size - 1 || hasNext

    // Shared ExoPlayer retrieved synchronously up front so Mini -> Big Player handoff
    // reads live playback state without ever pausing or interrupting audio.
    val exoPlayer = remember {
        MediaPlaybackStateHolder.getOrCreatePlayer(context)
    }

    // Album Art Carousel HorizontalPager State
    val pagerState = rememberPagerState(
        initialPage = currentIdx.coerceIn(0, (effectivePlaylist.size - 1).coerceAtLeast(0)),
        pageCount = { effectivePlaylist.size.coerceAtLeast(1) }
    )

    // Sync pager scroll to current track
    var isProgrammaticPagerScroll by remember { mutableStateOf(false) }
    var hasUserInteractedWithPager by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress && !isProgrammaticPagerScroll) {
            hasUserInteractedWithPager = true
        }
    }
    LaunchedEffect(currentIdx) {
        if (pagerState.currentPage != currentIdx && currentIdx in 0 until pagerState.pageCount) {
            isProgrammaticPagerScroll = true
            try {
                if (kotlin.math.abs(pagerState.currentPage - currentIdx) > 1) {
                    pagerState.scrollToPage(currentIdx)
                } else {
                    pagerState.animateScrollToPage(currentIdx)
                }
            } finally {
                isProgrammaticPagerScroll = false
                hasUserInteractedWithPager = false
            }
        }
    }

    // Pager user-swipe to change track (only fires on genuine user drag, never on initial mount)
    LaunchedEffect(pagerState.settledPage, pagerState.isScrollInProgress) {
        if (hasUserInteractedWithPager && !isProgrammaticPagerScroll && !pagerState.isScrollInProgress) {
            hasUserInteractedWithPager = false
            val settled = pagerState.settledPage
            if (settled != currentIdx && settled in effectivePlaylist.indices) {
                val target = effectivePlaylist[settled]
                onSelectMedia?.invoke(target)
            }
        }
    }

    val initialSameTrackLoaded = remember(file.uriOrPath) { MediaPlaybackStateHolder.isSameTrackLoaded(file) }
    var trackInfo by remember(file.uriOrPath) { mutableStateOf<AudioTrackInfo?>(AudioTrackInfoCache.get(file)) }

    // Issue #15: Optional blurred cover-art backdrop & dynamic accent colors derived from artwork
    val coverEffectKey = remember(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes) {
        "cover_fx:${file.uriOrPath}:${file.lastModifiedEpochMs}:${file.sizeBytes}"
    }
    var dynamicCoverPalette by remember(coverEffectKey, musicSettings.blurredCoverBackdrop) {
        mutableStateOf<CoverArtPalette?>(null)
    }
    var blurredCoverBitmap by remember(coverEffectKey, musicSettings.blurredCoverBackdrop) {
        mutableStateOf<ImageBitmap?>(null)
    }
    LaunchedEffect(coverEffectKey, trackInfo?.artwork, musicSettings.blurredCoverBackdrop) {
        val art = trackInfo?.artwork
        if (!musicSettings.blurredCoverBackdrop || art == null) {
            dynamicCoverPalette = null
            blurredCoverBitmap = null
        } else {
            val (pal, blur) = withContext(Dispatchers.Default) {
                CoverArtThemeEngine.getOrExtractPalette(coverEffectKey, art) to
                    CoverArtThemeEngine.getOrCreateBlurredBackdrop(coverEffectKey, art)
            }
            dynamicCoverPalette = pal
            blurredCoverBitmap = blur
        }
    }
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val hasBlurredBackdrop = musicSettings.blurredCoverBackdrop && blurredCoverBitmap != null
    val isDarkBackdrop = !followGlobal || hasBlurredBackdrop
    val apSheetAlpha = if (followGlobal) maxOf(audioSurfaceAlpha, 0.94f) else audioSurfaceAlpha
    val apDialogAlpha = if (followGlobal) 1f else audioSurfaceAlpha
    val apFg = if (isDarkBackdrop) PlayerOnDarkPrimary else MaterialTheme.colorScheme.onSurface
    val apMuted = if (isDarkBackdrop) Color(0xFFA0A5B5) else MaterialTheme.colorScheme.onSurfaceVariant
    val apMutedSub = if (isDarkBackdrop) Color(0xFF9E9E9E) else MaterialTheme.colorScheme.onSurfaceVariant
    val apIconInactive = if (isDarkBackdrop) Color(0xFF7A7D8A) else MaterialTheme.colorScheme.onSurfaceVariant
    val apDisabled = if (isDarkBackdrop) Color(0xFF4A4A4F) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)
    val apPillBg = if (isDarkBackdrop) Color(0xFF1B1D26) else MaterialTheme.colorScheme.surfaceContainerHigh
    val apPillBorder = if (isDarkBackdrop) Color(0xFF2B2E3D) else MaterialTheme.colorScheme.outlineVariant
    val apPillFg = if (isDarkBackdrop) Color(0xFF8E92A4) else MaterialTheme.colorScheme.onSurfaceVariant
    val apCastBg = if (isDarkBackdrop) Color(0xFF1E1F28).copy(alpha = audioSurfaceAlpha) else MaterialTheme.colorScheme.surfaceContainerHigh
    val apCueBg = if (isDarkBackdrop) Color.White.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val apCueBorder = if (isDarkBackdrop) Color.White.copy(alpha = 0.10f) else MaterialTheme.colorScheme.outlineVariant
    val apCueFg = if (isDarkBackdrop) Color(0xFFC0C4D6) else MaterialTheme.colorScheme.onSurface
    val apOverlayFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else PlayerOnDarkPrimary
    val apOverlayMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFB4B8C8)
    val apOverlayDivider = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color(0xFF333645)
    val apDialogBg = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF222228)).copy(alpha = apDialogAlpha)

    val themeAccent by animateColorAsState(
        targetValue = when {
            hasBlurredBackdrop -> dynamicCoverPalette?.accent ?: baseThemeAccent
            followGlobal -> MaterialTheme.colorScheme.primary
            else -> baseThemeAccent
        },
        label = "now_playing_accent"
    )
    val apDialogAccent = if (followGlobal) MaterialTheme.colorScheme.primary else AudioPurple
    val apMenuAccent = if (followGlobal) MaterialTheme.colorScheme.primary else themeAccent
    val themeSurface by animateColorAsState(
        targetValue = when {
            hasBlurredBackdrop -> dynamicCoverPalette?.surfaceTint ?: baseThemeSurface
            followGlobal -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> baseThemeSurface
        },
        label = "now_playing_surface"
    )
    val heroPlayButtonBg by animateColorAsState(
        targetValue = when {
            hasBlurredBackdrop && dynamicCoverPalette != null -> dynamicCoverPalette!!.accent
            followGlobal -> MaterialTheme.colorScheme.primary
            else -> Color.White
        },
        label = "hero_play_bg"
    )
    val heroPlayButtonFg by animateColorAsState(
        targetValue = when {
            hasBlurredBackdrop && dynamicCoverPalette != null -> dynamicCoverPalette!!.onAccent
            followGlobal -> MaterialTheme.colorScheme.onPrimary
            else -> Color(0xFF0F172A)
        },
        label = "hero_play_fg"
    )
    // Keep stable MutableState delegates across track transitions so LaunchedEffects and Player.Listeners
    // NEVER mutate orphaned state instances when auto-next or manual skip advances to the next song.
    var currentPositionMs by remember {
        mutableLongStateOf(
            if (initialSameTrackLoaded) {
                exoPlayer.currentPosition.coerceAtLeast(MediaPlaybackStateHolder.currentPosition.value).coerceAtLeast(0L)
            } else 0L
        )
    }
    var durationMs by remember {
        mutableLongStateOf(
            if (initialSameTrackLoaded) {
                exoPlayer.duration.takeIf { it > 0L } ?: MediaPlaybackStateHolder.duration.value.coerceAtLeast(0L)
            } else 0L
        )
    }
    var wasPlaying by remember {
        mutableStateOf(
            if (initialSameTrackLoaded) (exoPlayer.isPlaying || exoPlayer.playWhenReady || MediaPlaybackStateHolder.isPlaying.value) else true
        )
    }

    val holderIsPlaying by MediaPlaybackStateHolder.isPlaying.collectAsState()
    val holderPosition by MediaPlaybackStateHolder.currentPosition.collectAsState()
    val holderDuration by MediaPlaybackStateHolder.duration.collectAsState()
    val holderCurrentFile by MediaPlaybackStateHolder.currentFile.collectAsState()
    val holderRepeat by MediaPlaybackStateHolder.repeatMode.collectAsState()
    val holderShuffle by MediaPlaybackStateHolder.shuffleMode.collectAsState()
    val holderSpeed by MediaPlaybackStateHolder.playbackSpeed.collectAsState()
    val holderSleepMinutes by MediaPlaybackStateHolder.sleepTimerMinutes.collectAsState()
    val holderSleepRemSec by MediaPlaybackStateHolder.sleepTimerRemainingSeconds.collectAsState()
    val isServiceRunning by MediaPlaybackStateHolder.isServiceRunning.collectAsState()
    val servicePlaybackError by MediaPlaybackStateHolder.playbackError.collectAsState()

    var playbackSpeed by rememberSaveable { mutableFloatStateOf(holderSpeed) }
    var audioRepeatMode by rememberSaveable {
        mutableStateOf(
            when (holderRepeat) {
                Player.REPEAT_MODE_ONE -> AudioRepeatMode.ONE
                Player.REPEAT_MODE_ALL -> AudioRepeatMode.ALL
                else -> AudioRepeatMode.OFF
            }
        )
    }
    var isShuffleEnabled by rememberSaveable { mutableStateOf(holderShuffle == 1) }
    var isFavorite by rememberSaveable(file.uriOrPath) { mutableStateOf(isFavoriteInitial) }
    LaunchedEffect(file.uriOrPath, isFavoriteInitial) {
        isFavorite = isFavoriteInitial
    }

    LaunchedEffect(holderRepeat) {
        audioRepeatMode = when (holderRepeat) {
            Player.REPEAT_MODE_ONE -> AudioRepeatMode.ONE
            Player.REPEAT_MODE_ALL -> AudioRepeatMode.ALL
            else -> AudioRepeatMode.OFF
        }
    }
    LaunchedEffect(holderShuffle) {
        isShuffleEnabled = holderShuffle == 1
    }
    LaunchedEffect(holderSpeed) {
        playbackSpeed = holderSpeed
    }

    var isPrepared by remember {
        mutableStateOf(
            initialSameTrackLoaded && (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING)
        )
    }
    var isPlaying by remember {
        mutableStateOf(
            if (initialSameTrackLoaded) (exoPlayer.isPlaying || exoPlayer.playWhenReady || MediaPlaybackStateHolder.isPlaying.value) else false
        )
    }
    var errorMessage by remember(file.uriOrPath) { mutableStateOf<String?>(null) }
    var hasRetriedAudioWithFfmpeg by remember(file.uriOrPath) { mutableStateOf(false) }
    var isUserSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(file.uriOrPath) {
        isUserSeeking = false
        seekFraction = 0f
    }
    LaunchedEffect(holderIsPlaying, holderCurrentFile?.uriOrPath, file.uriOrPath) {
        if (holderCurrentFile?.matchesMedia(file) == true) {
            isPlaying = holderIsPlaying
        }
    }
    // Live secondary sync from authoritative MediaPlaybackStateHolder so auto-next and background skips
    // always keep the progress bar and duration immediately alive on the new track.
    LaunchedEffect(holderPosition, holderDuration, holderCurrentFile?.uriOrPath, file.uriOrPath, isUserSeeking) {
        if (holderCurrentFile?.matchesMedia(file) == true) {
            if (!isUserSeeking) {
                currentPositionMs = holderPosition.coerceAtLeast(0L)
            }
            if (holderDuration > 0L) {
                durationMs = holderDuration
                isPrepared = true
            }
        }
    }

    LaunchedEffect(servicePlaybackError, file.uriOrPath) {
        val currentHolderFile = MediaPlaybackStateHolder.currentFile.value
        if (servicePlaybackError != null && (currentHolderFile == null || currentHolderFile.matchesMedia(file))) {
            errorMessage = servicePlaybackError
            isPlaying = false
        }
    }

    // Live Technical Stream Info
    var liveSampleRate by remember(file.uriOrPath) { mutableIntStateOf(0) }
    var liveBitrate by remember(file.uriOrPath) { mutableIntStateOf(0) }
    var liveChannelCount by remember(file.uriOrPath) { mutableIntStateOf(0) }
    var liveMimeType by remember(file.uriOrPath) { mutableStateOf("") }

    // Dialogs & Sheets
    var showQueueSheet by remember { mutableStateOf(false) }
    var showVolumeDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showAudioDetailsDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    // God-Level Audio Studio: Equalizer, Synchronized Lyrics & A-B Repeat Loop
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var parsedLyrics by remember(file.uriOrPath) { mutableStateOf<List<LrcLine>>(emptyList()) }
    var isAbLoopActive by rememberSaveable(file.uriOrPath) { mutableStateOf(false) }
    var abPointA by rememberSaveable(file.uriOrPath) { mutableStateOf<Long?>(null) }
    var abPointB by rememberSaveable(file.uriOrPath) { mutableStateOf<Long?>(null) }
    var isVinylMode by rememberSaveable(musicSettings.isVinylMode) { mutableStateOf(musicSettings.isVinylMode) }
    LaunchedEffect(musicSettings.isVinylMode) {
        isVinylMode = musicSettings.isVinylMode
    }
    var showPlayerSettingsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { EqualizerEngine.initialize(context) }
    }

    LaunchedEffect(file.uriOrPath) {
        val lrcFile = withContext(Dispatchers.IO) { LrcParser.findMatchingLrcFile(file) }
        if (lrcFile != null && lrcFile.exists()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    if (lrcFile.length() <= LrcParser.MAX_LRC_FILE_BYTES) {
                        val content = lrcFile.readText()
                        val lines = LrcParser.parse(content)
                        withContext(Dispatchers.Main) {
                            parsedLyrics = lines
                        }
                    }
                }
            }
        } else {
            parsedLyrics = emptyList()
        }
    }


    // Sleep Timer (0 = off, -1 = end of current track, >0 = minutes) synced with MediaPlaybackStateHolder
    var sleepTimerMinutes by rememberSaveable { mutableIntStateOf(holderSleepMinutes) }
    var sleepTimerRemainingSeconds by rememberSaveable { mutableIntStateOf(holderSleepRemSec) }
    LaunchedEffect(holderSleepMinutes, holderSleepRemSec) {
        sleepTimerMinutes = holderSleepMinutes
        sleepTimerRemainingSeconds = holderSleepRemSec
    }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2400)
            toastMessage = null
        }
    }

    var reloadNonce by remember(file.uriOrPath) { mutableIntStateOf(0) }

    LaunchedEffect(file.uriOrPath, reloadNonce) {
        errorMessage = null
        isUserSeeking = false
        seekFraction = 0f

        if (isUnplayableRemoteMedia(file)) {
            errorMessage = "Remote audio must be downloaded first or opened with an external player."
            isPlaying = false
            return@LaunchedEffect
        }

        // Keep authoritative queue synced whenever AudioPlayerPreview is opened or switched
        if (effectivePlaylist.size > MediaPlaybackStateHolder.playlist.value.size ||
            MediaPlaybackStateHolder.playlist.value.none { it.matchesMedia(file) }
        ) {
            MediaPlaybackStateHolder.updatePlaylist(effectivePlaylist, currentIdx)
        }

        if (reloadNonce == 0 && MediaPlaybackStateHolder.isSameTrackLoaded(file)) {
            // Seamless Mini Player -> Full Player expansion OR auto-next track already prepared by holder:
            // never re-prepare or interrupt playback, and immediately sync live position & duration.
            withContext(Dispatchers.Main.immediate) {
                isPrepared = exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING
                if (MediaPlaybackStateHolder.isPlaying.value || exoPlayer.playWhenReady) {
                    exoPlayer.playWhenReady = true
                    if (!exoPlayer.isPlaying && exoPlayer.playbackState != Player.STATE_ENDED) {
                        exoPlayer.play()
                    }
                }
                isPlaying = exoPlayer.isPlaying || exoPlayer.playWhenReady || MediaPlaybackStateHolder.isPlaying.value
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val d = exoPlayer.duration.takeIf { it > 0L }
                    ?: MediaPlaybackStateHolder.duration.value.takeIf { it > 0L }
                    ?: trackInfo?.durationMs?.takeIf { it > 0L }
                    ?: 0L
                durationMs = d
            }
            return@LaunchedEffect
        }

        val targetUri = withContext(Dispatchers.IO) { MediaPlaybackStateHolder.resolvePlayableUri(file) }
        val savedResumePos = if (reloadNonce > 0 && currentPositionMs > 0L) {
            currentPositionMs
        } else {
            withContext(Dispatchers.IO) {
                if (com.example.core.media.AudioResumeStore.resumeEnabled &&
                    !file.uriOrPath.startsWith("${LockedContainerDataSource.SCHEME}://", ignoreCase = true)
                ) {
                    com.example.core.media.AudioResumeStore.getProgress(context, file.uriOrPath)?.positionMs ?: 0L
                } else 0L
            }
        }
        withContext(Dispatchers.Main.immediate) {
            currentPositionMs = savedResumePos
            durationMs = trackInfo?.durationMs?.takeIf { it > 0L } ?: 0L
            isPrepared = false
            val mediaItem = MediaItem.fromUri(targetUri)
            if (savedResumePos > 0L) {
                exoPlayer.setMediaItem(mediaItem, savedResumePos)
            } else {
                exoPlayer.setMediaItem(mediaItem, true)
            }
            if (playbackSpeed != 1.0f) {
                exoPlayer.setPlaybackSpeed(playbackSpeed)
            }
            exoPlayer.repeatMode = if (audioRepeatMode == AudioRepeatMode.ONE && sleepTimerMinutes != -1) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            exoPlayer.play()
            isPlaying = true
            wasPlaying = true
            MediaPlaybackStateHolder.updatePlaylist(effectivePlaylist, currentIdx)
            MediaPlaybackStateHolder.updateCurrentFile(file)
            MediaPlaybackStateHolder.updateIsPlaying(true)
            MediaPlaybackStateHolder.updateCurrentPosition(savedResumePos)
            MediaPlaybackStateHolder.updatePlaybackError(null)
        }
    }

    // Skip Navigation Handlers (uses persisted shuffle sequence so Next -> Prev returns to the exact previous song)
    val handleSkipNext: () -> Unit = {
        currentPositionMs = 0L
        val repeatVal = when (audioRepeatMode) {
            AudioRepeatMode.ALL -> Player.REPEAT_MODE_ALL
            AudioRepeatMode.ONE -> Player.REPEAT_MODE_ONE
            AudioRepeatMode.OFF -> Player.REPEAT_MODE_OFF
        }
        val nextIdx = MediaPlaybackStateHolder.computeNextIndexInSession(
            playlist = effectivePlaylist,
            currentIndex = currentIdx,
            repeatModeVal = repeatVal,
            shuffleModeVal = if (isShuffleEnabled) 1 else 0
        )
        if (nextIdx in effectivePlaylist.indices && onSelectMedia != null) {
            onSelectMedia.invoke(effectivePlaylist[nextIdx])
        } else if (!isShuffleEnabled && currentIdx < effectivePlaylist.size - 1 && onNext != null) {
            onNext()
        } else {
            exoPlayer.seekTo(0L)
            currentPositionMs = 0L
            MediaPlaybackStateHolder.updateCurrentPosition(0L)
            exoPlayer.play()
        }
    }

    val handleSkipPrevious: () -> Unit = {
        val curPos = exoPlayer.currentPosition
        val repeatVal = when (audioRepeatMode) {
            AudioRepeatMode.ALL -> Player.REPEAT_MODE_ALL
            AudioRepeatMode.ONE -> Player.REPEAT_MODE_ONE
            AudioRepeatMode.OFF -> Player.REPEAT_MODE_OFF
        }
        val prevIdx = MediaPlaybackStateHolder.computePreviousIndexInSession(
            playlist = effectivePlaylist,
            currentIndex = currentIdx,
            repeatModeVal = repeatVal,
            shuffleModeVal = if (isShuffleEnabled) 1 else 0
        )
        if (curPos > 3000L) {
            exoPlayer.seekTo(0L)
            currentPositionMs = 0L
            MediaPlaybackStateHolder.updateCurrentPosition(0L)
            exoPlayer.play()
        } else if (prevIdx in effectivePlaylist.indices && onSelectMedia != null) {
            currentPositionMs = 0L
            onSelectMedia.invoke(effectivePlaylist[prevIdx])
        } else if (!isShuffleEnabled && hasPrevious && onPrevious != null) {
            currentPositionMs = 0L
            onPrevious()
        } else {
            exoPlayer.seekTo(0L)
            currentPositionMs = 0L
            MediaPlaybackStateHolder.updateCurrentPosition(0L)
            exoPlayer.play()
        }
    }

    // Standalone Sleep Timer Countdown Loop (when foreground service is NOT running)
    LaunchedEffect(sleepTimerMinutes, isPlaying, isServiceRunning) {
        if (!isServiceRunning && sleepTimerMinutes > 0 && isPlaying) {
            while (isActive && sleepTimerRemainingSeconds > 0 && isPlaying) {
                delay(1000)
                val next = (sleepTimerRemainingSeconds - 1).coerceAtLeast(0)
                sleepTimerRemainingSeconds = next
                MediaPlaybackStateHolder.updateSleepTimerRemainingSeconds(next)
                if (next <= 0) {
                    exoPlayer.pause()
                    sleepTimerMinutes = 0
                    MediaPlaybackStateHolder.setSleepTimer(0)
                    toastMessage = "Sleep timer paused playback"
                    break
                }
            }
        }
    }

    val currentHandleSkipNext by rememberUpdatedState(handleSkipNext)
    val currentTrackIdx by rememberUpdatedState(currentIdx)
    val currentPlaylistSize by rememberUpdatedState(effectivePlaylist.size)

    // Attach ExoPlayer Listener (re-bound when active track changes so track-scoped states stay fresh)
    DisposableEffect(exoPlayer, file.uriOrPath) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        isPrepared = true
                        errorMessage = null
                        val d = exoPlayer.duration
                        if (d > 0L) durationMs = d
                    }
                    Player.STATE_ENDED -> {
                        // Queue advancement & sleep-timer end-of-track are handled authoritatively by
                        // MediaPlaybackStateHolder's singleton listener so auto-next works identically in
                        // Mini Player, Big Player, and Background without double-skipping.
                        if (sleepTimerMinutes == -1) {
                            toastMessage = "Sleep timer finished track"
                        } else if (audioRepeatMode == AudioRepeatMode.OFF &&
                            !isShuffleEnabled &&
                            currentTrackIdx >= currentPlaylistSize - 1
                        ) {
                            isPlaying = false
                            wasPlaying = false
                            if (durationMs > 0L) currentPositionMs = durationMs
                        }
                    }
                    Player.STATE_BUFFERING -> {}
                    Player.STATE_IDLE -> {}
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                    EqualizerEngine.attachAudioSession(audioSessionId)
                }
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val format = exoPlayer.audioFormat
                if (format != null) {
                    if (format.sampleRate > 0) liveSampleRate = format.sampleRate
                    if (format.channelCount > 0) liveChannelCount = format.channelCount
                    if (format.bitrate > 0) liveBitrate = format.bitrate
                    if (!format.sampleMimeType.isNullOrBlank()) liveMimeType = format.sampleMimeType!!
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                wasPlaying = playing
                MediaPlaybackStateHolder.updateIsPlaying(playing)
            }

            override fun onPlayerError(error: PlaybackException) {
                val decoderMgr = MediaPlaybackStateHolder.audioDecoderManager
                if (!hasRetriedAudioWithFfmpeg && decoderMgr != null && isDecoderPlaybackError(error)) {
                    hasRetriedAudioWithFfmpeg = true
                    runCatching {
                        decoderMgr.selectAudioDecoder(NextDecoderMode.FFMPEG)
                        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val targetUri = MediaPlaybackStateHolder.resolvePlayableUri(file)
                        exoPlayer.stop()
                        if (resumePos > 0L) {
                            exoPlayer.setMediaItem(MediaItem.fromUri(targetUri), resumePos)
                        } else {
                            exoPlayer.setMediaItem(MediaItem.fromUri(targetUri), true)
                        }
                        exoPlayer.playWhenReady = true
                        exoPlayer.prepare()
                        exoPlayer.play()
                        errorMessage = null
                        toastMessage = "Switched to FFmpeg audio decoder"
                        return
                    }
                }
                errorMessage = buildReadablePlaybackError(error)
                isPlaying = false
                wasPlaying = false
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    // Attach Equalizer on audio session ready
    LaunchedEffect(isPrepared) {
        if (isPrepared) {
            val sid = exoPlayer.audioSessionId
            if (sid != C.AUDIO_SESSION_ID_UNSET && sid > 0) {
                EqualizerEngine.attachAudioSession(sid)
            }
        }
    }

    // Load track metadata off main thread
    LaunchedEffect(file.uriOrPath) {
        val info = withContext(Dispatchers.IO) {
            extractAudioTrackInfo(context, file)
        }
        trackInfo = info
        if (info.durationMs > 0 && durationMs == 0L) {
            durationMs = info.durationMs
        }
    }

    // High-frequency position updater & A-B Loop handler (keyed on file.uriOrPath so it ALWAYS
    // restarts cleanly and stays alive across auto-next, manual skips, and brief track-switch buffering)
    LaunchedEffect(file.uriOrPath, isPlaying, isPrepared, isUserSeeking, isAbLoopActive, abPointA, abPointB) {
        while (isActive && !isUserSeeking) {
            val state = exoPlayer.playbackState
            val activelyPlaying = exoPlayer.isPlaying ||
                (exoPlayer.playWhenReady && (state == Player.STATE_BUFFERING || state == Player.STATE_READY))
            if (!isPlaying && !activelyPlaying) break
            if (exoPlayer.isPlaying && !isPlaying) {
                isPlaying = true
            }
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            currentPositionMs = pos
            val dur = exoPlayer.duration
            if (dur > 0L) {
                durationMs = dur
                if (!isPrepared) isPrepared = true
                MediaPlaybackStateHolder.updateDuration(dur)
            }
            if (isAbLoopActive && abPointA != null && abPointB != null && abPointB!! > abPointA!!) {
                if (pos >= abPointB!!) {
                    val loopStart = abPointA!!
                    exoPlayer.seekTo(loopStart)
                    currentPositionMs = loopStart
                    MediaPlaybackStateHolder.updateCurrentPosition(loopStart)
                    sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_SEEK) {
                        putExtra(MediaPlaybackForegroundService.EXTRA_POSITION, loopStart)
                    }
                }
            }
            delay(120)
        }
    }

    // Tech specs text
    val techSpecsText = remember(trackInfo, liveBitrate, liveSampleRate, liveChannelCount, liveMimeType, file) {
        formatAudioTechSpecs(
            mimeType = liveMimeType.ifBlank { trackInfo?.mimeType ?: file.mimeType },
            codec = liveMimeType,
            bitrate = if (liveBitrate > 0) liveBitrate else (trackInfo?.bitrateKbps ?: 0) * 1000,
            sampleRate = if (liveSampleRate > 0) liveSampleRate else trackInfo?.sampleRateHz ?: 0,
            channelCount = if (liveChannelCount > 0) liveChannelCount else trackInfo?.channelCount ?: 0,
            fileExt = file.extension
        )
    }

    // Next Track label text (reflects persisted shuffle order when Shuffle is ON)
    val nextTrackTitle = remember(effectivePlaylist, currentIdx, isShuffleEnabled, audioRepeatMode, persistedShuffleOrder) {
        val repeatVal = when (audioRepeatMode) {
            AudioRepeatMode.ALL -> Player.REPEAT_MODE_ALL
            AudioRepeatMode.ONE -> Player.REPEAT_MODE_ONE
            AudioRepeatMode.OFF -> Player.REPEAT_MODE_OFF
        }
        val nextIdx = MediaPlaybackStateHolder.computeNextIndexInSession(
            playlist = effectivePlaylist,
            currentIndex = currentIdx,
            repeatModeVal = repeatVal,
            shuffleModeVal = if (isShuffleEnabled) 1 else 0
        )
        if (nextIdx in effectivePlaylist.indices) {
            "Next • " + effectivePlaylist[nextIdx].displayName.substringBeforeLast('.')
        } else {
            null
        }
    }

    // Seek Bar Progress
    val progress = if (durationMs > 0L) {
        if (isUserSeeking) seekFraction.coerceIn(0f, 1f)
        else (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val displayedPositionMs = if (isUserSeeking && durationMs > 0L) {
        (seekFraction.coerceIn(0f, 1f) * durationMs).toLong()
    } else {
        currentPositionMs
    }

    // Top Navigation Bar
    val playerTopBar = @Composable {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Collapse",
                        tint = apFg
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(48.dp))
            }

            val headerTextShadow = remember(isDarkBackdrop) {
                if (isDarkBackdrop) {
                    Shadow(
                        color = Color.Black.copy(alpha = 0.72f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 5f
                    )
                } else {
                    Shadow.None
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (hasBlurredBackdrop) {
                        Color.Black.copy(alpha = 0.34f)
                    } else {
                        Color.Transparent
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = if (hasBlurredBackdrop) 12.dp else 4.dp,
                            vertical = if (hasBlurredBackdrop) 4.dp else 0.dp
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "PLAYING FROM",
                            style = MaterialTheme.typography.labelSmall.copy(shadow = headerTextShadow),
                            color = if (isDarkBackdrop) Color.White.copy(alpha = 0.82f) else apMuted,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp,
                            maxLines = 1
                        )
                        Text(
                            text = file.uriOrPath.substringBeforeLast('/').substringAfterLast('/').ifBlank { "Music" },
                            style = MaterialTheme.typography.labelMedium.copy(shadow = headerTextShadow),
                            color = apFg,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (sleepTimerMinutes != 0) {
                    val timerText = when {
                        sleepTimerMinutes == -1 -> "⏱ Track"
                        sleepTimerRemainingSeconds < 60 -> "⏱ ${sleepTimerRemainingSeconds}s"
                        else -> "⏱ ${(sleepTimerRemainingSeconds + 59) / 60}m"
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = themeAccent.copy(alpha = 0.25f),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Text(
                            text = timerText,
                            style = MaterialTheme.typography.labelSmall,
                            color = themeAccent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                CastToTvButton(
                    file = file,
                    tint = apFg,
                    containerColor = apCastBg,
                    onCastStarted = {
                        // Hand off playback cleanly to the TV receiver instead of playing on both phone and TV (#35).
                        exoPlayer.pause()
                        exoPlayer.playWhenReady = false
                        isPlaying = false
                        wasPlaying = false
                        sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_PAUSE)
                    }
                )
                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.testTag("audio_more_options_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "More Options",
                            tint = apFg
                        )
                    }

                    val apMenuBg = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else themeSurface).copy(alpha = apSheetAlpha)
                    val apMenuIconMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFB0B0B0)
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        containerColor = apMenuBg
                    ) {
                        DropdownMenuItem(
                            text = { Text("Volume", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = apMenuAccent) },
                            onClick = {
                                showMoreMenu = false
                                showVolumeDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Playback Speed (${playbackSpeed}x)", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = null, tint = apMenuAccent) },
                            onClick = {
                                showMoreMenu = false
                                showSpeedDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Studio Equalizer & DSP", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = apMenuAccent) },
                            onClick = {
                                showMoreMenu = false
                                showEqualizerSheet = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Synchronized Lyrics (.lrc)", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.Filled.Lyrics, contentDescription = null, tint = apMenuAccent) },
                            onClick = {
                                showMoreMenu = false
                                showLyricsSheet = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Playlist Queue", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = apMenuAccent) },
                            onClick = {
                                showMoreMenu = false
                                showQueueSheet = true
                            }
                        )
                        HorizontalDivider(color = apOverlayDivider)
                        DropdownMenuItem(
                            text = {
                                val sleepLabel = when {
                                    sleepTimerMinutes > 0 && sleepTimerRemainingSeconds in 1..59 ->
                                        "Sleep Timer (${sleepTimerRemainingSeconds}s)"
                                    sleepTimerMinutes > 0 ->
                                        "Sleep Timer (${((sleepTimerRemainingSeconds + 59) / 60).coerceAtLeast(1)}m)"
                                    sleepTimerMinutes == -1 -> "Sleep Timer (End of song)"
                                    else -> "Sleep Timer"
                                }
                                Text(sleepLabel, color = apOverlayFg)
                            },
                            leadingIcon = { Icon(Icons.Filled.Timer, contentDescription = null, tint = apMenuIconMuted) },
                            onClick = {
                                showMoreMenu = false
                                showSleepTimerDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Audio Details & Tags", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = apMenuIconMuted) },
                            onClick = {
                                showMoreMenu = false
                                showAudioDetailsDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isAbLoopActive || abPointA != null || abPointB != null) "Disable A-B Loop" else "Enable A-B Repeat Loop", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.Filled.Replay, contentDescription = null, tint = apMenuIconMuted) },
                            onClick = {
                                showMoreMenu = false
                                val isCurrentlyVisible = isAbLoopActive || abPointA != null || abPointB != null
                                if (isCurrentlyVisible) {
                                    isAbLoopActive = false
                                    abPointA = null
                                    abPointB = null
                                    toastMessage = "A-B Loop Disabled"
                                } else {
                                    isAbLoopActive = true
                                    toastMessage = "A-B Loop Enabled"
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isVinylMode) "Switch to Artwork Card" else "Switch to Spinning Vinyl", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.Filled.Album, contentDescription = null, tint = apMenuAccent) },
                            onClick = {
                                showMoreMenu = false
                                val nextMode = !isVinylMode
                                isVinylMode = nextMode
                                onMusicPlayerSettingsChange?.invoke { it.copy(isVinylMode = nextMode) }
                                toastMessage = if (nextMode) "Spinning Vinyl Mode" else "Artwork Card View"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Player Studio", color = apOverlayFg) },
                            leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = apMenuAccent) },
                            onClick = {
                                showMoreMenu = false
                                showPlayerSettingsSheet = true
                            }
                        )
                        if (onNavigateToSettings != null) {
                            DropdownMenuItem(
                                text = { Text("Settings", color = apOverlayFg) },
                                leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null, tint = apMenuAccent) },
                                onClick = {
                                    showMoreMenu = false
                                    onNavigateToSettings()
                                },
                                modifier = Modifier.testTag("audio_menu_settings")
                            )
                        }
                        if (onOpenAs != null) {
                            DropdownMenuItem(
                                text = { Text("Open as...", color = apOverlayFg) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = apMenuIconMuted) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenAs(file)
                                }
                            )
                        }
                        if (onOpenProperties != null) {
                            DropdownMenuItem(
                                text = { Text("Properties", color = apOverlayFg) },
                                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = apMenuIconMuted) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenProperties(file)
                                }
                            )
                        }
                        if (onOpenExternal != null) {
                            HorizontalDivider(color = apOverlayDivider)
                            DropdownMenuItem(
                                text = { Text("Open With...", color = apOverlayFg) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = apMenuIconMuted) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenExternal()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // Metadata (Title, Artist/Album, Tech Specs badge, Favorite Heart)
    val metadataSection = @Composable {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start
            ) {
                val titleModifier = if (musicSettings.songTitleMarquee) {
                    Modifier.fillMaxWidth().basicMarquee(iterations = Int.MAX_VALUE).testTag("audio_track_title")
                } else {
                    Modifier.fillMaxWidth().testTag("audio_track_title")
                }

                Text(
                    text = trackInfo?.title ?: file.displayName.substringBeforeLast('.'),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = playerFontFamily,
                        fontSize = (22 * fontScale).sp
                    ),
                    color = apFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = titleModifier
                )
                Spacer(modifier = Modifier.height(3.dp))
                val artistAlbum = listOfNotNull(
                    trackInfo?.artist?.takeIf { it.isNotBlank() && it != "Unknown Artist" },
                    trackInfo?.album?.takeIf { it.isNotBlank() }
                ).joinToString(" • ").ifBlank {
                    trackInfo?.artist?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
                }
                Text(
                    text = artistAlbum,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = playerFontFamily,
                        fontSize = (15 * fontScale).sp
                    ),
                    color = apMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (techSpecsText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = apPillBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, apPillBorder)
                    ) {
                        Text(
                            text = techSpecsText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = apPillFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Favorite Button (Heart) right aligned with Title & Artist
            IconButton(
                onClick = {
                    val nextFav = !isFavorite
                    isFavorite = nextFav
                    onToggleFavorite?.invoke(file)
                    toastMessage = if (nextFav) "Added to Favorites" else "Removed from Favorites"
                },
                modifier = Modifier.padding(start = 12.dp)
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) Color(0xFFFF4081) else apIconInactive,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }

    // Scrubber Row: Full-width slider with elapsed and duration times below
    val onSeekValueChange: (Float) -> Unit = { frac ->
        isUserSeeking = true
        seekFraction = frac.coerceIn(0f, 1f)
    }
    val onSeekValueFinish: () -> Unit = {
        val targetMs = (seekFraction.coerceIn(0f, 1f) * durationMs).toLong().coerceIn(0L, durationMs)
        exoPlayer.seekTo(targetMs)
        currentPositionMs = targetMs
        MediaPlaybackStateHolder.updateCurrentPosition(targetMs)
        sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_SEEK) {
            putExtra(MediaPlaybackForegroundService.EXTRA_POSITION, targetMs)
        }
        isUserSeeking = false
    }

    val scrubberRow = @Composable {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            StyledAudioProgressBar(
                progress = progress.coerceIn(0f, 1f),
                preset = musicSettings.progressBarStyle,
                accentColor = themeAccent,
                enabled = (isPrepared || durationMs > 0L) && durationMs > 0L,
                isPlaying = isPlaying,
                onValueChange = onSeekValueChange,
                onValueChangeFinished = onSeekValueFinish,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_seek_slider")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatMediaDuration(
                        if (durationMs > 0L) displayedPositionMs.coerceAtMost(durationMs) else displayedPositionMs
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontFamily = playerFontFamily
                    ),
                    color = if (isUserSeeking) themeAccent else apMutedSub
                )
                Text(
                    text = formatMediaDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontFamily = playerFontFamily
                    ),
                    color = apMutedSub
                )
            }
        }
    }

    // Main Playback Controls: Generously spaced transport layout with centered triad and wide-spaced Shuffle/Repeat anchors
    val controlsRow = @Composable {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Shuffle Toggle (Far Left)
            IconButton(
                onClick = {
                    val nextShuffle = !isShuffleEnabled
                    isShuffleEnabled = nextShuffle
                    MediaPlaybackStateHolder.updateShuffleMode(if (nextShuffle) 1 else 0)
                    sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_SET_SHUFFLE) {
                        putExtra(MediaPlaybackForegroundService.EXTRA_SHUFFLE, nextShuffle)
                    }
                    toastMessage = if (nextShuffle) "Shuffle On" else "Shuffle Off"
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isShuffleEnabled) Icons.Filled.ShuffleOn else Icons.Filled.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (isShuffleEnabled) themeAccent else apIconInactive,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Previous Button
            IconButton(
                onClick = handleSkipPrevious,
                enabled = isPrepared || canGoPrevious,
                modifier = Modifier.size(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = "Previous Track",
                    tint = if (canGoPrevious || currentPositionMs > 3000L) apFg else apDisabled,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Center Hero Play / Pause Button (72.dp)
            Surface(
                shape = heroPlayButtonShape,
                color = heroPlayButtonBg,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .size(72.dp)
                    .clickable {
                        if (isPlaying) {
                            exoPlayer.pause()
                            sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_PAUSE)
                        } else {
                            if (currentPositionMs >= durationMs && durationMs > 0L) {
                                exoPlayer.seekTo(0L)
                                currentPositionMs = 0L
                                MediaPlaybackStateHolder.updateCurrentPosition(0L)
                            }
                            exoPlayer.play()
                            sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_PLAY)
                        }
                    }
                    .testTag("audio_play_pause_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!isPrepared) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(30.dp),
                            color = heroPlayButtonFg,
                            strokeWidth = 3.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = heroPlayButtonFg,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Next Button
            IconButton(
                onClick = handleSkipNext,
                enabled = isPrepared || canGoNext,
                modifier = Modifier.size(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = "Next Track",
                    tint = if (canGoNext) apFg else apDisabled,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Repeat Mode Toggle (Far Right)
            IconButton(
                onClick = {
                    val nextMode = when (audioRepeatMode) {
                        AudioRepeatMode.OFF -> AudioRepeatMode.ALL
                        AudioRepeatMode.ALL -> AudioRepeatMode.ONE
                        AudioRepeatMode.ONE -> AudioRepeatMode.OFF
                    }
                    audioRepeatMode = nextMode
                    val media3RepeatMode = when (nextMode) {
                        AudioRepeatMode.OFF -> Player.REPEAT_MODE_OFF
                        AudioRepeatMode.ALL -> Player.REPEAT_MODE_ALL
                        AudioRepeatMode.ONE -> Player.REPEAT_MODE_ONE
                    }
                    MediaPlaybackStateHolder.updateRepeatMode(media3RepeatMode)
                    exoPlayer.repeatMode = if (nextMode == AudioRepeatMode.ONE && sleepTimerMinutes != -1) {
                        Player.REPEAT_MODE_ONE
                    } else {
                        Player.REPEAT_MODE_OFF
                    }
                    sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_SET_REPEAT_MODE) {
                        putExtra(MediaPlaybackForegroundService.EXTRA_REPEAT_MODE, media3RepeatMode)
                    }
                    toastMessage = when (nextMode) {
                        AudioRepeatMode.ALL -> "Repeat All"
                        AudioRepeatMode.ONE -> "Repeat Current"
                        AudioRepeatMode.OFF -> "Repeat Off"
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = when (audioRepeatMode) {
                        AudioRepeatMode.ONE -> Icons.Filled.RepeatOne
                        AudioRepeatMode.ALL -> Icons.Filled.RepeatOn
                        AudioRepeatMode.OFF -> Icons.Filled.Repeat
                    },
                    contentDescription = "Repeat Mode",
                    tint = if (audioRepeatMode != AudioRepeatMode.OFF) themeAccent else apIconInactive,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }



    if (errorMessage != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (followGlobal) MaterialTheme.colorScheme.background else Color(0xFF090A0C))
                .padding(24.dp)
                .testTag("audio_player_preview"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (onDismiss != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = apOverlayFg)
                    }
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage ?: "Failed to play audio",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                errorMessage = null
                                MediaPlaybackStateHolder.updatePlaybackError(null)
                                reloadNonce++
                            }
                        ) {
                            Text("Retry")
                        }
                        if (onOpenExternal != null) {
                            OutlinedButton(onClick = onOpenExternal) {
                                Text("Open External")
                            }
                        }
                    }
                    if (canGoPrevious || canGoNext) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (canGoPrevious) {
                                TextButton(onClick = handleSkipPrevious) {
                                    Text("Previous Track")
                                }
                            }
                            if (canGoNext) {
                                TextButton(onClick = handleSkipNext) {
                                    Text("Next Track")
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val swipeDensity = LocalDensity.current
    val verticalSwipeThresholdPx = with(swipeDensity) {
        MusicSwipePhysics.verticalThresholdDp(musicSettings.verticalSwipeSensitivity).dp.toPx()
    }
    val horizontalSwipeThresholdPx = with(swipeDensity) {
        MusicSwipePhysics.horizontalThresholdDp(musicSettings.horizontalSwipeSensitivity).dp.toPx()
    }
    val currentHandleSkipPrevious by rememberUpdatedState(handleSkipPrevious)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    val playerSwipeScope = rememberCoroutineScope()
    val dragDismissOffsetY = remember { Animatable(0f) }

    val verticalPlayerSwipeModifier = if (musicSettings.swipeGesturesEnabled && musicSettings.swipeVerticalEnabled) {
        Modifier.pointerInput(verticalSwipeThresholdPx, audioAnimDurationMs) {
            var totalDragY = 0f
            var handled = false
            detectVerticalDragGestures(
                onDragStart = {
                    totalDragY = 0f
                    handled = false
                },
                onDragEnd = {
                    if (!handled && kotlin.math.abs(totalDragY) >= verticalSwipeThresholdPx) {
                        if (totalDragY < 0f) {
                            showQueueSheet = true
                        } else {
                            currentOnDismiss?.invoke()
                        }
                    }
                    totalDragY = 0f
                    handled = false
                    playerSwipeScope.launch {
                        dragDismissOffsetY.animateTo(
                            0f,
                            if (audioAnimDurationMs == 0) tween(0) else spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    }
                },
                onDragCancel = {
                    totalDragY = 0f
                    handled = false
                    playerSwipeScope.launch {
                        dragDismissOffsetY.animateTo(
                            0f,
                            tween(audioAnimDurationMs.coerceAtLeast(16), easing = FastOutSlowInEasing)
                        )
                    }
                },
                onVerticalDrag = { _, dragAmount ->
                    totalDragY += dragAmount
                    if (totalDragY > 0f && !handled) {
                        val damped = (totalDragY * 0.65f).coerceIn(0f, 420f)
                        playerSwipeScope.launch { dragDismissOffsetY.snapTo(damped) }
                    }
                    if (!handled && kotlin.math.abs(totalDragY) >= verticalSwipeThresholdPx * 1.35f) {
                        handled = true
                        if (totalDragY < 0f) {
                            showQueueSheet = true
                        } else {
                            currentOnDismiss?.invoke()
                        }
                    }
                }
            )
        }
    } else {
        Modifier
    }

    val horizontalTrackSwipeModifier = if (musicSettings.swipeGesturesEnabled && musicSettings.swipeHorizontalEnabled) {
        Modifier.pointerInput(horizontalSwipeThresholdPx) {
            var totalDragX = 0f
            detectHorizontalDragGestures(
                onDragStart = { totalDragX = 0f },
                onDragEnd = {
                    if (totalDragX <= -horizontalSwipeThresholdPx) {
                        currentHandleSkipNext()
                    } else if (totalDragX >= horizontalSwipeThresholdPx) {
                        currentHandleSkipPrevious()
                    }
                    totalDragX = 0f
                },
                onDragCancel = { totalDragX = 0f },
                onHorizontalDrag = { _, dragAmount ->
                    totalDragX += dragAmount
                }
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val offsetY = dragDismissOffsetY.value.coerceAtLeast(0f)
                translationY = offsetY
                val dismissProgress = (offsetY / 680f).coerceIn(0f, 1f)
                val s = 1f - (dismissProgress * 0.06f)
                scaleX = s
                scaleY = s
                alpha = 1f - (dismissProgress * 0.22f)
            }
            .background(
                if (isDarkBackdrop) {
                    Brush.verticalGradient(
                        colors = listOf(
                            themeBgStart,
                            themeBgStart.copy(alpha = 0.85f),
                            themeBgEnd
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.surfaceContainerLow,
                            MaterialTheme.colorScheme.background
                        )
                    )
                }
            )
            .then(verticalPlayerSwipeModifier)
            .testTag("audio_player_preview")
    ) {
        if (musicSettings.blurredCoverBackdrop && blurredCoverBitmap != null) {
            Image(
                bitmap = blurredCoverBitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            val scrimTint = dynamicCoverPalette?.backdropTint ?: Color.Black
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.68f),
                                0.18f to Color.Black.copy(alpha = 0.46f),
                                0.55f to scrimTint.copy(alpha = 0.58f),
                                1.0f to Color.Black.copy(alpha = 0.84f)
                            )
                        )
                    )
            )
        }
        if (keepSystemStatusBarUntouched) {
            // Keep the device's top status bar untouched in the app's native surface color
            // so dynamic cover art & blur never wash out or black out system clock/battery icons.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.surface)
                    .align(Alignment.TopCenter)
            )
        } else {
            // Edge-to-edge mode: subtle dark vignette under status bar so white system icons stay readable
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.62f),
                                Color.Black.copy(alpha = 0.25f)
                            )
                        )
                    )
                    .align(Alignment.TopCenter)
            )
        }
        if (isLandscape) {
            // Landscape Mode: Side-by-side
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Album Art Card / CoverFlow + Optional Non-Rotating Visualizer Below Artwork
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.45f)
                        .then(if (!musicSettings.coverFlowEnabled) horizontalTrackSwipeModifier else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (musicSettings.coverFlowEnabled) {
                        Box(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CoverFlowArtworkDeck(
                                playlist = effectivePlaylist,
                                currentIndex = currentIdx,
                                currentArtwork = trackInfo?.artwork,
                                effectiveArtShape = if (isVinylMode) CircleShape else effectiveArtShape,
                                isVinylMode = isVinylMode,
                                isPlaying = isPlaying,
                                vinylAngle = vinylAngle,
                                rotateIfCircle = isCircleShape && musicSettings.rotateIfCircle,
                                themeAccent = themeAccent,
                                themeSurface = themeSurface,
                                isDarkBackdrop = isDarkBackdrop,
                                swipeEnabled = musicSettings.swipeGesturesEnabled && musicSettings.swipeHorizontalEnabled,
                                onTapCenter = { showLyricsSheet = true },
                                onDoubleTapCenter = {
                                    val nextFav = !isFavorite
                                    isFavorite = nextFav
                                    onToggleFavorite?.invoke(file)
                                    toastMessage = if (nextFav) "Added to Favorites" else "Removed from Favorites"
                                },
                                onSelectPrevious = { handleSkipPrevious() },
                                onSelectNext = { handleSkipNext() }
                            )
                        }
                    } else {
                    Card(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .aspectRatio(1f)
                            .sizeIn(maxWidth = 230.dp, maxHeight = 230.dp)
                            .pointerInput(file.uriOrPath) {
                                detectTapGestures(
                                    onTap = { showLyricsSheet = true },
                                    onDoubleTap = {
                                        val nextFav = !isFavorite
                                        isFavorite = nextFav
                                        onToggleFavorite?.invoke(file)
                                        toastMessage = if (nextFav) "Added to Favorites" else "Removed from Favorites"
                                    }
                                )
                            }
                            .testTag("audio_album_card"),
                        shape = if (isVinylMode) CircleShape else effectiveArtShape,
                        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            if (isVinylMode || isCircleShape) 2.dp else 1.dp,
                            when {
                                isVinylMode || isCircleShape -> themeAccent.copy(alpha = 0.4f)
                                isDarkBackdrop -> Color.White.copy(alpha = 0.08f)
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        colors = CardDefaults.cardColors(containerColor = if (isVinylMode) Color(0xFF14151B) else themeSurface)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            val shouldSpin = isPlaying && (isVinylMode || (isCircleShape && musicSettings.rotateIfCircle))
                            val rotationModifier = if (shouldSpin) Modifier.graphicsLayer(rotationZ = vinylAngle) else Modifier

                            // Rotating Disc / Artwork Container (Only this rotates)
                            Box(modifier = Modifier.fillMaxSize().then(rotationModifier), contentAlignment = Alignment.Center) {
                                if (isVinylMode) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF14151B),
                                        border = androidx.compose.foundation.BorderStroke(3.dp, Color(0xFF282A36)),
                                        modifier = Modifier.fillMaxSize().padding(8.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Box(modifier = Modifier.fillMaxSize(0.88f).border(1.dp, Color(0xFF22242E), CircleShape))
                                            Box(modifier = Modifier.fillMaxSize(0.72f).border(1.dp, Color(0xFF262834), CircleShape))
                                            Box(modifier = Modifier.fillMaxSize(0.56f).border(1.dp, Color(0xFF22242E), CircleShape))
                                            Surface(
                                                shape = CircleShape,
                                                color = themeAccent,
                                                modifier = Modifier.fillMaxSize(0.42f)
                                            ) {
                                                val art = trackInfo?.artwork
                                                if (art != null) {
                                                    Image(
                                                        bitmap = art,
                                                        contentDescription = null,
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Filled.Album, contentDescription = null, tint = PlayerOnDarkPrimary, modifier = Modifier.size(32.dp))
                                                    }
                                                }
                                            }
                                            Surface(shape = CircleShape, color = Color.Black, modifier = Modifier.size(12.dp)) {}
                                        }
                                    }
                                } else {
                                    val art = trackInfo?.artwork
                                    if (art != null) {
                                        Image(
                                            bitmap = art,
                                            contentDescription = "Album Art",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(themeAccent.copy(alpha = 0.5f), themeSurface)
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Audiotrack,
                                                contentDescription = null,
                                                tint = if (isDarkBackdrop) Color.White.copy(alpha = 0.6f)
                                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                modifier = Modifier.size(72.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }

                    // Optional non-rotating Visualizer Pill strictly beneath the album art (never on disc & never spinning)
                    if (musicSettings.showVisualizerPill && isPlaying) {
                        Spacer(modifier = Modifier.height(10.dp))
                        AudioWaveformIndicator(
                            modifier = Modifier.testTag("audio_visualizer_pill")
                        )
                    }
                }

                // Right: Controls & Details
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.55f)
                        .verticalScroll(rememberScrollState())
                        .then(horizontalTrackSwipeModifier),
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    playerTopBar()
                    metadataSection()
                    if (isAbLoopActive || abPointA != null || abPointB != null) {
                        ABRepeatBar(
                            pointA = abPointA,
                            pointB = abPointB,
                            currentPositionMs = currentPositionMs,
                            onSetPointA = {
                                abPointA = currentPositionMs
                                if (abPointB != null && abPointB!! <= abPointA!!) {
                                    abPointB = null
                                }
                            },
                            onSetPointB = {
                                val cur = currentPositionMs
                                if (abPointA != null && cur > abPointA!!) {
                                    abPointB = cur
                                    isAbLoopActive = true
                                }
                            },
                            onClearLoop = {
                                abPointA = null
                                abPointB = null
                                isAbLoopActive = false
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    scrubberRow()
                    controlsRow()
                    // Sleek Queue cue handle
                    val queueCueText = nextTrackTitle ?: "Queue"
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = apCueBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, apCueBorder),
                        modifier = Modifier
                            .testTag("audio_queue_swipe_handle_land")
                            .clickable { showQueueSheet = true }
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowUp,
                                contentDescription = "Queue",
                                tint = themeAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = queueCueText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                ),
                                color = apCueFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else {
            // Portrait Mode: Spacious, un-cramped modern audio player
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                playerTopBar()

                // Album Art Carousel / Turntable + Optional Non-Rotating Visualizer Below Artwork
                Column(
                    modifier = Modifier
                        .weight(0.8f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .heightIn(max = if (musicSettings.coverFlowEnabled) 270.dp else 240.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (musicSettings.coverFlowEnabled) {
                            CoverFlowArtworkDeck(
                                playlist = effectivePlaylist,
                                currentIndex = currentIdx,
                                currentArtwork = trackInfo?.artwork,
                                effectiveArtShape = if (isVinylMode) CircleShape else effectiveArtShape,
                                isVinylMode = isVinylMode,
                                isPlaying = isPlaying,
                                vinylAngle = vinylAngle,
                                rotateIfCircle = isCircleShape && musicSettings.rotateIfCircle,
                                themeAccent = themeAccent,
                                themeSurface = themeSurface,
                                isDarkBackdrop = isDarkBackdrop,
                                swipeEnabled = musicSettings.swipeGesturesEnabled && musicSettings.swipeHorizontalEnabled,
                                onTapCenter = { showLyricsSheet = true },
                                onDoubleTapCenter = {
                                    val nextFav = !isFavorite
                                    isFavorite = nextFav
                                    onToggleFavorite?.invoke(file)
                                    toastMessage = if (nextFav) "Added to Favorites" else "Removed from Favorites"
                                },
                                onSelectPrevious = { handleSkipPrevious() },
                                onSelectNext = { handleSkipNext() }
                            )
                        } else {
                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = musicSettings.swipeGesturesEnabled && musicSettings.swipeHorizontalEnabled,
                            contentPadding = PaddingValues(0.dp),
                            pageSpacing = 0.dp,
                            modifier = Modifier.fillMaxSize()
                        ) { page ->
                            val pageFile = effectivePlaylist[page]
                            val isCurrent = page == currentIdx
                            val pageArtwork by produceState<ImageBitmap?>(
                                initialValue = if (isCurrent) trackInfo?.artwork else null,
                                key1 = pageFile.uriOrPath
                            ) {
                                value = withContext(Dispatchers.IO) {
                                    extractAudioTrackInfo(context, pageFile).artwork
                                }
                            }

                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Card(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .aspectRatio(1f)
                                        .sizeIn(maxWidth = 240.dp, maxHeight = 240.dp)
                                        .pointerInput(pageFile.uriOrPath) {
                                            detectTapGestures(
                                                onTap = { showLyricsSheet = true },
                                                onDoubleTap = {
                                                    val nextFav = !isFavorite
                                                    isFavorite = nextFav
                                                    onToggleFavorite?.invoke(file)
                                                    toastMessage = if (nextFav) "Added to Favorites" else "Removed from Favorites"
                                                }
                                            )
                                        }
                                        .testTag(if (isCurrent) "audio_album_card" else "audio_album_card_$page"),
                                    shape = if (isVinylMode) CircleShape else effectiveArtShape,
                                    elevation = CardDefaults.cardElevation(defaultElevation = if (isCurrent) 10.dp else 2.dp),
                                    border = androidx.compose.foundation.BorderStroke(
                                        if (isVinylMode || isCircleShape) 2.dp else 1.dp,
                                        when {
                                            isVinylMode || isCircleShape -> themeAccent.copy(alpha = 0.4f)
                                            isDarkBackdrop -> Color.White.copy(alpha = 0.08f)
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isVinylMode) Color(0xFF14151B) else themeSurface
                                    )
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        val shouldSpin = isCurrent && isPlaying && (isVinylMode || (isCircleShape && musicSettings.rotateIfCircle))
                                        val rotationModifier = if (shouldSpin) {
                                            Modifier.graphicsLayer(rotationZ = vinylAngle)
                                        } else Modifier

                                        // Rotating Disc / Artwork Container (Only this rotates)
                                        Box(modifier = Modifier.fillMaxSize().then(rotationModifier), contentAlignment = Alignment.Center) {
                                            if (isVinylMode) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = Color(0xFF14151B),
                                                    border = androidx.compose.foundation.BorderStroke(3.dp, Color(0xFF282A36)),
                                                    modifier = Modifier.fillMaxSize().padding(8.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Box(modifier = Modifier.fillMaxSize(0.88f).border(1.dp, Color(0xFF22242E), CircleShape))
                                                        Box(modifier = Modifier.fillMaxSize(0.72f).border(1.dp, Color(0xFF262834), CircleShape))
                                                        Box(modifier = Modifier.fillMaxSize(0.56f).border(1.dp, Color(0xFF22242E), CircleShape))
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = themeAccent,
                                                            modifier = Modifier.fillMaxSize(0.42f)
                                                        ) {
                                                            if (pageArtwork != null) {
                                                                Image(
                                                                    bitmap = pageArtwork!!,
                                                                    contentDescription = null,
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentScale = ContentScale.Crop
                                                                )
                                                            } else {
                                                                Box(contentAlignment = Alignment.Center) {
                                                                    Icon(Icons.Filled.Album, contentDescription = null, tint = PlayerOnDarkPrimary, modifier = Modifier.size(36.dp))
                                                                }
                                                            }
                                                        }
                                                        Surface(shape = CircleShape, color = Color.Black, modifier = Modifier.size(16.dp)) {}
                                                    }
                                                }
                                            } else {
                                                if (pageArtwork != null) {
                                                    Image(
                                                        bitmap = pageArtwork!!,
                                                        contentDescription = "Album Art",
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(
                                                                Brush.verticalGradient(
                                                                    listOf(themeAccent.copy(alpha = 0.5f), themeSurface)
                                                                )
                                                            ),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Audiotrack,
                                                            contentDescription = null,
                                                            tint = if (isDarkBackdrop) Color.White.copy(alpha = 0.6f)
                                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                            modifier = Modifier.size(72.dp)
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
                    }

                    // Optional non-rotating Visualizer Pill cleanly below artwork/disc (never overlaid or spinning)
                    if (musicSettings.showVisualizerPill && isPlaying) {
                        Spacer(modifier = Modifier.height(10.dp))
                        AudioWaveformIndicator(
                            modifier = Modifier.testTag("audio_visualizer_pill")
                        )
                    }
                }

                // Controls & Details Column (supports horizontal track swipe anywhere outside seekbar)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .then(horizontalTrackSwipeModifier),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    metadataSection()

                    if (isAbLoopActive || abPointA != null || abPointB != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ABRepeatBar(
                            pointA = abPointA,
                            pointB = abPointB,
                            currentPositionMs = currentPositionMs,
                            onSetPointA = {
                                abPointA = currentPositionMs
                                if (abPointB != null && abPointB!! <= abPointA!!) {
                                    abPointB = null
                                }
                                toastMessage = "Loop point A set at ${formatMediaDuration(currentPositionMs)}"
                            },
                            onSetPointB = {
                                val cur = currentPositionMs
                                val startA = abPointA ?: 0L
                                if (cur > startA) {
                                    if (abPointA == null) abPointA = startA
                                    abPointB = cur
                                    isAbLoopActive = true
                                    toastMessage = "Looping ${formatMediaDuration(startA)} – ${formatMediaDuration(cur)}"
                                } else {
                                    toastMessage = "Point B must be after Point A"
                                }
                            },
                            onClearLoop = {
                                abPointA = null
                                abPointB = null
                                isAbLoopActive = false
                                toastMessage = "A-B Loop Cleared"
                            },
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    scrubberRow()

                    Spacer(modifier = Modifier.height(24.dp))

                    controlsRow()

                    Spacer(modifier = Modifier.height(24.dp))

                    // Sleek Swipe-Up Cue Handle with upward chevron and next track title / "Queue"
                    val queueCueText = nextTrackTitle ?: "Queue"
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = apCueBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, apCueBorder),
                        modifier = Modifier
                            .testTag("audio_queue_swipe_handle")
                            .clickable { showQueueSheet = true }
                            .padding(horizontal = 24.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowUp,
                                contentDescription = "Swipe up for Queue",
                                tint = themeAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = queueCueText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                ),
                                color = apCueFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Toast HUD Overlay
        if (toastMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 90.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.85f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                ) {
                    Text(
                        text = toastMessage!!,
                        color = PlayerOnDarkPrimary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    // --- ModalBottomSheet: Interactive Queue (persisted shuffle order, auto-scroll to active track, configurable transparency) ---
    if (showQueueSheet) {
        val queueContainerColor = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF16171E)).copy(alpha = apSheetAlpha)
        val queueScrimColor = Color.Black.copy(alpha = audioScrimAlpha)
        val queueHandleColor = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.35f)
        val queueChipBg = if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHighest else Color.White.copy(alpha = 0.10f)
        val displayPlaylist = remember(effectivePlaylist, currentIdx, isShuffleEnabled, persistedShuffleOrder) {
            val orderedIndices = MediaPlaybackStateHolder.orderedIndicesForDisplay(effectivePlaylist, currentIdx)
            orderedIndices.mapNotNull { idx -> effectivePlaylist.getOrNull(idx) }
        }
        val activeDisplayIdx = remember(displayPlaylist, file.uriOrPath) {
            displayPlaylist.indexOfFirst { it.matchesMedia(file) }.coerceAtLeast(0)
        }
        val queueListState = rememberLazyListState()
        LaunchedEffect(showQueueSheet, activeDisplayIdx, isShuffleEnabled, displayPlaylist.size) {
            if (showQueueSheet && displayPlaylist.isNotEmpty() && activeDisplayIdx in displayPlaylist.indices) {
                val targetIndex = (activeDisplayIdx - 1).coerceAtLeast(0)
                runCatching { queueListState.scrollToItem(targetIndex) }
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = queueContainerColor,
            scrimColor = queueScrimColor,
            dragHandle = {
                Surface(
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .width(36.dp)
                        .height(4.dp),
                    shape = RoundedCornerShape(2.dp),
                    color = queueHandleColor
                ) {}
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Now Playing & Queue",
                            style = MaterialTheme.typography.titleMedium,
                            color = apOverlayFg,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildString {
                                append(com.example.core.model.formatPlural(displayPlaylist.size, "track"))
                                if (isShuffleEnabled) append(" • Shuffled (#${activeDisplayIdx + 1})")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = apOverlayMuted
                        )
                    }
                    if (onPlayerSheetTransparencyChange != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = queueChipBg,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .clickable {
                                    onPlayerSheetTransparencyChange(
                                        PlayerUiTuning.nextTransparencyPreset(translucentQueueSheets, playerSheetTransparency)
                                    )
                                }
                        ) {
                            Text(
                                text = PlayerUiTuning.transparencyLabel(translucentQueueSheets, playerSheetTransparency),
                                style = MaterialTheme.typography.labelSmall,
                                color = apOverlayFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                    IconButton(onClick = { showQueueSheet = false }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = apOverlayMuted)
                    }
                }

                HorizontalDivider(color = apOverlayDivider)

                LazyColumn(
                    state = queueListState,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)
                ) {
                    itemsIndexed(displayPlaylist, key = { idx, it -> "${idx}_${it.uriOrPath}" }) { index, item ->
                        val isCurrent = item.matchesMedia(file)
                        Surface(
                            color = if (isCurrent) apMenuAccent.copy(alpha = 0.22f) else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectMedia?.invoke(item)
                                    showQueueSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier.size(44.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AudioThumbnailBadge(
                                        file = item,
                                        size = 44.dp,
                                        fallbackTint = if (isCurrent) apMenuAccent else AudioPurple
                                    )
                                    if (isCurrent && isPlaying) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(MediaBadgeShape)
                                                .background(Color.Black.copy(alpha = 0.52f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AudioWaveformIndicator()
                                        }
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = Color.Black.copy(alpha = 0.70f),
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(2.dp)
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = if (isCurrent) apMenuAccent else Color.White,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName.substringBeforeLast('.'),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) apMenuAccent else apOverlayFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.formattedSize,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = apOverlayMuted
                                    )
                                }
                                if (isCurrent) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = apMenuAccent.copy(alpha = 0.24f),
                                        modifier = Modifier.padding(end = 6.dp)
                                    ) {
                                        Text(
                                            text = if (isPlaying) "Playing" else "Paused",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = apMenuAccent,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = apMenuAccent,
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

    // --- Volume Control Dialog ---
    if (showVolumeDialog) {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        var currentVol by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }

        AlertDialog(
            onDismissRequest = { showVolumeDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (currentVol == 0) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = apDialogAccent,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text("Media Volume", color = apOverlayFg, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val volPercent = if (maxVol > 0) ((currentVol.toFloat() / maxVol) * 100).toInt() else 0
                    Text(
                        text = "$volPercent%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = apOverlayFg
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Slider(
                        value = currentVol.toFloat(),
                        onValueChange = {
                            val v = it.toInt()
                            currentVol = v
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                        },
                        valueRange = 0f..maxVol.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = apDialogAccent,
                            activeTrackColor = apDialogAccent,
                            inactiveTrackColor = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showVolumeDialog = false }) {
                    Text("Done", color = apDialogAccent)
                }
            },
            containerColor = apDialogBg
        )
    }

    // --- Sleep Timer Dialog ---
    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("Sleep Timer", color = apOverlayFg, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        0 to "Turn Off",
                        15 to "15 minutes",
                        30 to "30 minutes",
                        45 to "45 minutes",
                        60 to "60 minutes",
                        -1 to "End of current track"
                    ).forEach { (minutes, label) ->
                        val isSelected = sleepTimerMinutes == minutes
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) apDialogAccent.copy(alpha = 0.2f) else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    sleepTimerMinutes = minutes
                                    sleepTimerRemainingSeconds = if (minutes > 0) minutes * 60 else 0
                                    MediaPlaybackStateHolder.setSleepTimer(minutes)
                                    exoPlayer.repeatMode = if (audioRepeatMode == AudioRepeatMode.ONE && minutes != -1) {
                                        Player.REPEAT_MODE_ONE
                                    } else {
                                        Player.REPEAT_MODE_OFF
                                    }
                                    sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_SET_SLEEP_TIMER) {
                                        putExtra(MediaPlaybackForegroundService.EXTRA_SLEEP_TIMER_MINUTES, minutes)
                                    }
                                    if (minutes > 0) {
                                        toastMessage = "Sleep timer set for $minutes min"
                                    } else if (minutes == -1) {
                                        toastMessage = "Sleep timer set for end of song"
                                    } else {
                                        toastMessage = "Sleep timer turned off"
                                    }
                                    showSleepTimerDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, color = if (isSelected) apDialogAccent else apOverlayFg)
                                if (isSelected) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = apDialogAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) {
                    Text("Cancel", color = apDialogAccent)
                }
            },
            containerColor = apDialogBg
        )
    }

    // --- Playback Speed Dialog ---
    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed", color = apOverlayFg, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { speed ->
                        val isSelected = playbackSpeed == speed
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) apDialogAccent.copy(alpha = 0.2f) else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playbackSpeed = speed
                                    exoPlayer.setPlaybackSpeed(speed)
                                    MediaPlaybackStateHolder.updatePlaybackSpeed(speed)
                                    sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_SET_SPEED) {
                                        putExtra(MediaPlaybackForegroundService.EXTRA_SPEED, speed)
                                    }
                                    showSpeedDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${speed}x", color = if (isSelected) apDialogAccent else apOverlayFg)
                                if (isSelected) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = apDialogAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text("Cancel", color = apDialogAccent)
                }
            },
            containerColor = apDialogBg
        )
    }

    // --- Audio Details & ID3 Tag Inspector Dialog ---
    if (showAudioDetailsDialog) {
        AlertDialog(
            onDismissRequest = { showAudioDetailsDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = apDialogAccent, modifier = Modifier.padding(end = 8.dp))
                    Text("Track Information", color = apOverlayFg, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val details = listOfNotNull(
                        "Title" to (trackInfo?.title ?: file.displayName),
                        "Artist" to (trackInfo?.artist ?: "Unknown"),
                        trackInfo?.album?.takeIf { it.isNotBlank() }?.let { "Album" to it },
                        trackInfo?.genre?.takeIf { it.isNotBlank() }?.let { "Genre" to it },
                        trackInfo?.year?.takeIf { it.isNotBlank() }?.let { "Year" to it },
                        trackInfo?.composer?.takeIf { it.isNotBlank() }?.let { "Composer" to it },
                        "Technical Specs" to (techSpecsText.ifBlank { file.extension.uppercase() }),
                        "Duration" to formatMediaDuration(durationMs),
                        "File Size" to file.formattedSize,
                        "File Path" to file.uriOrPath
                    )
                    details.forEach { (label, value) ->
                        Column {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = apOverlayMuted)
                            Text(value, style = MaterialTheme.typography.bodyMedium, color = apOverlayFg)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioDetailsDialog = false }) {
                    Text("Close", color = apDialogAccent)
                }
            },
            containerColor = apDialogBg
        )
    }

    // Studio Equalizer Bottom Sheet
    if (showEqualizerSheet) {
        EqualizerStudioSheet(
            onDismiss = { showEqualizerSheet = false },
            translucent = translucentQueueSheets,
            transparency = playerSheetTransparency
        )
    }

    // Synchronized Lyrics Bottom Sheet
    if (showLyricsSheet) {
        SynchronizedLyricsSheet(
            lyrics = parsedLyrics,
            currentPositionMs = currentPositionMs,
            onSeekTo = { targetMs ->
                exoPlayer.seekTo(targetMs)
                currentPositionMs = targetMs
                MediaPlaybackStateHolder.updateCurrentPosition(targetMs)
                sendAudioServiceCommand(context, MediaPlaybackForegroundService.ACTION_SEEK) {
                    putExtra(MediaPlaybackForegroundService.EXTRA_POSITION, targetMs)
                }
            },
            onDismiss = { showLyricsSheet = false },
            translucent = translucentQueueSheets,
            transparency = playerSheetTransparency
        )
    }

    // In-Player Music Customization Bottom Sheet
    if (showPlayerSettingsSheet) {
        InPlayerMusicSettingsSheet(
            musicSettings = musicSettings.copy(isVinylMode = isVinylMode),
            translucent = translucentQueueSheets,
            transparency = playerSheetTransparency,
            onTransparencyChange = onPlayerSheetTransparencyChange,
            onSettingsChange = { transform ->
                val updated = transform(musicSettings.copy(isVinylMode = isVinylMode))
                isVinylMode = updated.isVinylMode
                onMusicPlayerSettingsChange?.invoke(transform)
            },
            onNavigateToSettings = onNavigateToSettings,
            onDismiss = { showPlayerSettingsSheet = false }
        )
    }
}

@Composable
private fun CoverFlowArtworkDeck(
    playlist: List<FileReference>,
    currentIndex: Int,
    currentArtwork: ImageBitmap?,
    effectiveArtShape: androidx.compose.ui.graphics.Shape,
    isVinylMode: Boolean,
    isPlaying: Boolean,
    vinylAngle: Float,
    rotateIfCircle: Boolean,
    themeAccent: Color,
    themeSurface: Color,
    isDarkBackdrop: Boolean = true,
    swipeEnabled: Boolean,
    onTapCenter: () -> Unit,
    onDoubleTapCenter: () -> Unit,
    onSelectPrevious: () -> Unit,
    onSelectNext: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val switchThresholdPx = with(density) { 80.dp.toPx() }
    val shuffleMode by MediaPlaybackStateHolder.shuffleMode.collectAsState()

    // Strict boundary clamping matching active shuffle/linear playback order (#49).
    val orderedIndices = remember(playlist, currentIndex, shuffleMode) {
        MediaPlaybackStateHolder.orderedIndicesForDisplay(playlist, currentIndex)
    }
    val curPosInOrder = orderedIndices.indexOf(currentIndex).takeIf { it >= 0 } ?: 0
    val prevFile = if (curPosInOrder > 0) orderedIndices.getOrNull(curPosInOrder - 1)?.let { playlist.getOrNull(it) } else null
    val curFile = playlist.getOrNull(currentIndex) ?: return
    val nextFile = if (curPosInOrder < orderedIndices.lastIndex) orderedIndices.getOrNull(curPosInOrder + 1)?.let { playlist.getOrNull(it) } else null

    val dragOffsetX = remember(curFile.uriOrPath) { androidx.compose.animation.core.Animatable(0f) }

    val prevArtwork by produceState<ImageBitmap?>(initialValue = null, key1 = prevFile?.uriOrPath) {
        value = prevFile?.let { withContext(Dispatchers.IO) { extractAudioTrackInfo(context, it).artwork } }
    }
    val centerArtwork by produceState<ImageBitmap?>(initialValue = currentArtwork, key1 = curFile.uriOrPath) {
        value = currentArtwork ?: withContext(Dispatchers.IO) { extractAudioTrackInfo(context, curFile).artwork }
    }
    val nextArtwork by produceState<ImageBitmap?>(initialValue = null, key1 = nextFile?.uriOrPath) {
        value = nextFile?.let { withContext(Dispatchers.IO) { extractAudioTrackInfo(context, it).artwork } }
    }

    val currentPrev by rememberUpdatedState(onSelectPrevious)
    val currentNext by rememberUpdatedState(onSelectNext)
    val hasPrev = prevFile != null
    val hasNext = nextFile != null

    val dragFraction = (dragOffsetX.value / (switchThresholdPx * 2f)).coerceIn(-1f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(curFile.uriOrPath, swipeEnabled, hasPrev, hasNext) {
                if (!swipeEnabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val dx = dragOffsetX.value
                        scope.launch {
                            when {
                                dx <= -switchThresholdPx && hasNext -> currentNext()
                                dx >= switchThresholdPx && hasPrev -> currentPrev()
                                else -> dragOffsetX.animateTo(
                                    0f,
                                    androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch { dragOffsetX.animateTo(0f) }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val rawNext = dragOffsetX.value + dragAmount
                        val clamped = when {
                            rawNext > 0f && !hasPrev -> rawNext * 0.25f
                            rawNext < 0f && !hasNext -> rawNext * 0.25f
                            else -> rawNext
                        }.coerceIn(-switchThresholdPx * 2.2f, switchThresholdPx * 2.2f)
                        scope.launch { dragOffsetX.snapTo(clamped) }
                    }
                )
            }
            .testTag("coverflow_deck"),
        contentAlignment = Alignment.Center
    ) {
        val sideCardSize = 152.dp
        val centerCardSize = 196.dp
        val sideOffsetPx = with(density) { 104.dp.toPx() }

        if (prevFile != null) {
            Card(
                modifier = Modifier
                    .size(sideCardSize)
                    .graphicsLayer {
                        translationX = -sideOffsetPx + dragOffsetX.value * 0.55f
                        rotationY = 26f - (dragFraction * 18f)
                        cameraDistance = 14f * density.density
                        scaleX = 0.86f + dragFraction.coerceAtLeast(0f) * 0.14f
                        scaleY = 0.86f + dragFraction.coerceAtLeast(0f) * 0.14f
                        alpha = (0.72f + dragFraction.coerceAtLeast(0f) * 0.28f).coerceIn(0.4f, 1f)
                    }
                    .clickable(onClick = onSelectPrevious)
                    .testTag("coverflow_prev_card"),
                shape = effectiveArtShape,
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                colors = CardDefaults.cardColors(containerColor = if (isVinylMode) Color(0xFF14151B) else themeSurface)
            ) {
                CoverFlowArtImage(prevArtwork, themeAccent, themeSurface, isDarkBackdrop)
            }
        }

        if (nextFile != null) {
            Card(
                modifier = Modifier
                    .size(sideCardSize)
                    .graphicsLayer {
                        translationX = sideOffsetPx + dragOffsetX.value * 0.55f
                        rotationY = -26f - (dragFraction * 18f)
                        cameraDistance = 14f * density.density
                        scaleX = 0.86f + (-dragFraction).coerceAtLeast(0f) * 0.14f
                        scaleY = 0.86f + (-dragFraction).coerceAtLeast(0f) * 0.14f
                        alpha = (0.72f + (-dragFraction).coerceAtLeast(0f) * 0.28f).coerceIn(0.4f, 1f)
                    }
                    .clickable(onClick = onSelectNext)
                    .testTag("coverflow_next_card"),
                shape = effectiveArtShape,
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                colors = CardDefaults.cardColors(containerColor = if (isVinylMode) Color(0xFF14151B) else themeSurface)
            ) {
                CoverFlowArtImage(nextArtwork, themeAccent, themeSurface, isDarkBackdrop)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                translationX = dragOffsetX.value
                rotationY = -dragFraction * 14f
                cameraDistance = 14f * density.density
                val shrink = 1f - kotlin.math.abs(dragFraction) * 0.12f
                scaleX = shrink
                scaleY = shrink
            }
        ) {
            Card(
                modifier = Modifier
                    .size(centerCardSize)
                    .pointerInput(curFile.uriOrPath) {
                        detectTapGestures(
                            onTap = { onTapCenter() },
                            onDoubleTap = { onDoubleTapCenter() }
                        )
                    }
                    .testTag("audio_album_card"),
                shape = effectiveArtShape,
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                border = androidx.compose.foundation.BorderStroke(
                    if (isVinylMode) 2.dp else 1.dp,
                    when {
                        isVinylMode -> themeAccent.copy(alpha = 0.45f)
                        isDarkBackdrop -> Color.White.copy(alpha = 0.12f)
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                colors = CardDefaults.cardColors(containerColor = if (isVinylMode) Color(0xFF14151B) else themeSurface)
            ) {
                val shouldSpin = isPlaying && (isVinylMode || rotateIfCircle)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (shouldSpin) Modifier.graphicsLayer(rotationZ = vinylAngle) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    if (isVinylMode) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF14151B),
                            border = androidx.compose.foundation.BorderStroke(3.dp, Color(0xFF282A36)),
                            modifier = Modifier.fillMaxSize().padding(8.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(modifier = Modifier.fillMaxSize(0.88f).border(1.dp, Color(0xFF22242E), CircleShape))
                                Box(modifier = Modifier.fillMaxSize(0.72f).border(1.dp, Color(0xFF262834), CircleShape))
                                Box(modifier = Modifier.fillMaxSize(0.56f).border(1.dp, Color(0xFF22242E), CircleShape))
                                Surface(
                                    shape = CircleShape,
                                    color = themeAccent,
                                    modifier = Modifier.fillMaxSize(0.42f)
                                ) {
                                    if (centerArtwork != null) {
                                        Image(
                                            bitmap = centerArtwork!!,
                                            contentDescription = "Album Art",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.Album, contentDescription = null, tint = PlayerOnDarkPrimary, modifier = Modifier.size(30.dp))
                                        }
                                    }
                                }
                                Surface(shape = CircleShape, color = Color.Black, modifier = Modifier.size(12.dp)) {}
                            }
                        }
                    } else {
                        CoverFlowArtImage(centerArtwork, themeAccent, themeSurface, isDarkBackdrop)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .width(centerCardSize * 0.88f)
                    .height(26.dp)
                    .clip(effectiveArtShape)
                    .graphicsLayer {
                        scaleY = -1f
                        alpha = 0.24f
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(listOf(Color.Transparent, Color.White)),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                        )
                    }
                    .testTag("coverflow_center_reflection")
            ) {
                CoverFlowArtImage(centerArtwork, themeAccent, themeSurface, isDarkBackdrop)
            }
        }
    }
}

@Composable
private fun CoverFlowArtImage(
    artwork: ImageBitmap?,
    themeAccent: Color,
    themeSurface: Color,
    isDarkBackdrop: Boolean = true
) {
    if (artwork != null) {
        Image(
            bitmap = artwork,
            contentDescription = "Album Art",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(themeAccent.copy(alpha = 0.5f), themeSurface))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Audiotrack,
                contentDescription = null,
                tint = if (isDarkBackdrop) Color.White.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.size(56.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InPlayerMusicSettingsSheet(
    musicSettings: MusicPlayerCustomSettings,
    translucent: Boolean = true,
    transparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY,
    onTransparencyChange: ((Float) -> Unit)? = null,
    onSettingsChange: ((MusicPlayerCustomSettings) -> MusicPlayerCustomSettings) -> Unit,
    onNavigateToSettings: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetAlpha = PlayerUiTuning.surfaceAlpha(translucent, transparency)
    val sheetScrimAlpha = PlayerUiTuning.scrimAlpha(translucent, transparency)
    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val resolvedSheetAlpha = if (followGlobal) maxOf(sheetAlpha, 0.94f) else sheetAlpha
    val accentColor = if (followGlobal) MaterialTheme.colorScheme.primary else Color(musicSettings.playerTheme.accentColor)
    val sheetBg = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF181A22)).copy(alpha = resolvedSheetAlpha)
    val sheetFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else PlayerOnDarkPrimary
    val sheetMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color.Gray
    val sheetSub = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray
    val sheetDivider = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color(0xFF282A36)
    val tileBg = if (followGlobal) MaterialTheme.colorScheme.surfaceContainer else Color(0xFF1E2130)
    val tileBorder = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color(0xFF313548)
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = if (followGlobal) MaterialTheme.colorScheme.surfaceContainer else Color(0xFF232632),
        labelColor = if (followGlobal) MaterialTheme.colorScheme.onSurface else Color(0xFFD5D8E6),
        iconColor = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFD5D8E6),
        selectedContainerColor = accentColor.copy(alpha = if (followGlobal) 0.18f else 0.25f),
        selectedLabelColor = if (followGlobal) MaterialTheme.colorScheme.primary else Color.White,
        selectedLeadingIconColor = accentColor
    )
    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = if (followGlobal) MaterialTheme.colorScheme.onPrimary else Color.White,
        checkedTrackColor = accentColor,
        uncheckedThumbColor = if (followGlobal) MaterialTheme.colorScheme.outline else Color(0xFF9E9E9E),
        uncheckedTrackColor = if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHighest else Color(0xFF282A36)
    )
    val sliderColors = SliderDefaults.colors(
        thumbColor = if (followGlobal) accentColor else Color.White,
        activeTrackColor = accentColor,
        inactiveTrackColor = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color.White.copy(alpha = 0.18f)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = sheetBg,
        scrimColor = Color.Black.copy(alpha = sheetScrimAlpha),
        contentColor = sheetFg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState())
                .testTag("in_player_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = accentColor)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        "Music Player Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = sheetFg
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = sheetSub)
                }
            }

            if (onTransparencyChange != null) {
                val effectiveT = PlayerUiTuning.effectiveTransparency(translucent, transparency)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Sheet & Menu Transparency",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = sheetFg
                        )
                        Text(
                            PlayerUiTuning.transparencyLabel(translucent, transparency),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                    Slider(
                        value = effectiveT,
                        onValueChange = onTransparencyChange,
                        valueRange = PlayerUiTuning.MIN_TRANSPARENCY..PlayerUiTuning.MAX_TRANSPARENCY,
                        colors = sliderColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 1. Album Artwork Shape & Style (Rounded Card, Normal Circle, Spinning Vinyl)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Album Artwork Style", style = MaterialTheme.typography.titleSmall, color = sheetFg)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !musicSettings.isAlbumArtCircle && !musicSettings.isVinylMode,
                        onClick = { onSettingsChange { it.copy(isAlbumArtCircle = false, isVinylMode = false) } },
                        label = { Text("Rounded Card") },
                        colors = chipColors,
                        leadingIcon = if (!musicSettings.isAlbumArtCircle && !musicSettings.isVinylMode) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                    FilterChip(
                        selected = musicSettings.isAlbumArtCircle && !musicSettings.isVinylMode,
                        onClick = { onSettingsChange { it.copy(isAlbumArtCircle = true, isVinylMode = false) } },
                        label = { Text("Normal Circle") },
                        colors = chipColors,
                        leadingIcon = if (musicSettings.isAlbumArtCircle && !musicSettings.isVinylMode) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                    FilterChip(
                        selected = musicSettings.isVinylMode,
                        onClick = { onSettingsChange { it.copy(isVinylMode = true) } },
                        label = { Text("Spinning Vinyl") },
                        colors = chipColors,
                        leadingIcon = if (musicSettings.isVinylMode) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }

                if (!musicSettings.isAlbumArtCircle && !musicSettings.isVinylMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Corner Radius", style = MaterialTheme.typography.bodySmall, color = sheetSub)
                        Text("${musicSettings.albumArtCornerRadiusDp} dp", style = MaterialTheme.typography.labelSmall, color = accentColor)
                    }
                    Slider(
                        value = musicSettings.albumArtCornerRadiusDp.toFloat(),
                        onValueChange = { onSettingsChange { s -> s.copy(albumArtCornerRadiusDp = it.toInt(), isAlbumArtCircle = false, isVinylMode = false) } },
                        valueRange = 0f..48f,
                        steps = 47,
                        colors = sliderColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (musicSettings.isAlbumArtCircle && !musicSettings.isVinylMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Rotate Circle When Playing", style = MaterialTheme.typography.bodyMedium, color = sheetFg)
                            Text("Slowly spin full circular cover while playing", style = MaterialTheme.typography.bodySmall, color = sheetMuted)
                        }
                        Switch(
                            checked = musicSettings.rotateIfCircle,
                            onCheckedChange = { rot -> onSettingsChange { it.copy(rotateIfCircle = rot) } },
                            colors = switchColors
                        )
                    }
                }
            }

            // 2. Visualizer Pill Below Artwork (never on disc, never rotates)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("3-Deck CoverFlow Carousel", style = MaterialTheme.typography.bodyMedium, color = sheetFg)
                    Text("Angled neighbor covers with center reflection & queue clamping", style = MaterialTheme.typography.bodySmall, color = sheetMuted)
                }
                Switch(
                    checked = musicSettings.coverFlowEnabled,
                    onCheckedChange = { enabled -> onSettingsChange { it.copy(coverFlowEnabled = enabled) } },
                    colors = switchColors
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Audio Visualizer Pill", style = MaterialTheme.typography.bodyMedium, color = sheetFg)
                    Text("Show animated equalizer bars beneath artwork", style = MaterialTheme.typography.bodySmall, color = sheetMuted)
                }
                Switch(
                    checked = musicSettings.showVisualizerPill,
                    onCheckedChange = { show -> onSettingsChange { it.copy(showVisualizerPill = show) } },
                    colors = switchColors
                )
            }

            // 3. Marquee Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Moving Song Title", style = MaterialTheme.typography.bodyMedium, color = sheetFg)
                    Text("Auto-scroll long titles horizontally", style = MaterialTheme.typography.bodySmall, color = sheetMuted)
                }
                Switch(
                    checked = musicSettings.songTitleMarquee,
                    onCheckedChange = { marquee -> onSettingsChange { it.copy(songTitleMarquee = marquee) } },
                    colors = switchColors
                )
            }

            // 3a. Blurred Cover Backdrop & Dynamic Colors (#15)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Blurred Cover Backdrop", style = MaterialTheme.typography.bodyMedium, color = sheetFg)
                    Text("Blur track artwork behind player & tint buttons dynamically", style = MaterialTheme.typography.bodySmall, color = sheetMuted)
                }
                Switch(
                    checked = musicSettings.blurredCoverBackdrop,
                    onCheckedChange = { enabled -> onSettingsChange { it.copy(blurredCoverBackdrop = enabled) } },
                    colors = switchColors
                )
            }

            // 3b. Swipe Controls & Sensitivity
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Swipe Controls", style = MaterialTheme.typography.bodyMedium, color = sheetFg)
                        Text("Swipe up/down for Queue & Mini Player, left/right for tracks", style = MaterialTheme.typography.bodySmall, color = sheetMuted)
                    }
                    Switch(
                        checked = musicSettings.swipeGesturesEnabled,
                        onCheckedChange = { enabled -> onSettingsChange { it.copy(swipeGesturesEnabled = enabled) } },
                        colors = switchColors
                    )
                }
                if (musicSettings.swipeGesturesEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Up / Down Sensitivity", style = MaterialTheme.typography.bodySmall, color = sheetSub)
                        Text("${(musicSettings.verticalSwipeSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = accentColor)
                    }
                    Slider(
                        value = musicSettings.verticalSwipeSensitivity,
                        onValueChange = { v -> onSettingsChange { it.copy(verticalSwipeSensitivity = v.coerceIn(0.1f, 1.0f)) } },
                        valueRange = 0.1f..1.0f,
                        colors = sliderColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Left / Right Sensitivity", style = MaterialTheme.typography.bodySmall, color = sheetSub)
                        Text("${(musicSettings.horizontalSwipeSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = accentColor)
                    }
                    Slider(
                        value = musicSettings.horizontalSwipeSensitivity,
                        onValueChange = { v -> onSettingsChange { it.copy(horizontalSwipeSensitivity = v.coerceIn(0.1f, 1.0f)) } },
                        valueRange = 0.1f..1.0f,
                        colors = sliderColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 4. Progress Bar Style (Live Animated Preview Cards)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Progress Bar Style", style = MaterialTheme.typography.titleSmall, color = sheetFg)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProgressBarPreset.entries.forEach { preset ->
                        val isSelected = musicSettings.progressBarStyle == preset
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) accentColor.copy(alpha = if (followGlobal) 0.16f else 0.22f) else tileBg,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accentColor else tileBorder
                            ),
                            modifier = Modifier
                                .width(156.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSettingsChange { it.copy(progressBarStyle = preset) } }
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MiniProgressBarPreview(preset = preset, accent = accentColor, height = 24.dp)
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) accentColor else sheetFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 5. Play Button Shape
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Play Button Shape", style = MaterialTheme.typography.titleSmall, color = sheetFg)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = musicSettings.playButtonShape == PlayButtonShape.CIRCLE,
                        onClick = { onSettingsChange { it.copy(playButtonShape = PlayButtonShape.CIRCLE) } },
                        label = { Text("Circle") },
                        colors = chipColors
                    )
                    FilterChip(
                        selected = musicSettings.playButtonShape == PlayButtonShape.ROUNDED,
                        onClick = { onSettingsChange { it.copy(playButtonShape = PlayButtonShape.ROUNDED) } },
                        label = { Text("Square / Rounded") },
                        colors = chipColors
                    )
                }
                if (musicSettings.playButtonShape == PlayButtonShape.ROUNDED) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Button Corner Radius", style = MaterialTheme.typography.bodySmall, color = sheetSub)
                        Text("${musicSettings.playButtonCornerRadiusDp} dp", style = MaterialTheme.typography.labelSmall, color = accentColor)
                    }
                    Slider(
                        value = musicSettings.playButtonCornerRadiusDp.toFloat(),
                        onValueChange = { onSettingsChange { s -> s.copy(playButtonCornerRadiusDp = it.toInt()) } },
                        valueRange = 0f..36f,
                        steps = 35,
                        colors = sliderColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 6. In-Player Theme
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("In-Player Theme", style = MaterialTheme.typography.titleSmall, color = sheetFg)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerThemePreset.entries.forEach { theme ->
                        FilterChip(
                            selected = musicSettings.playerTheme == theme,
                            onClick = { onSettingsChange { it.copy(playerTheme = theme) } },
                            colors = chipColors,
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .background(Color(theme.accentColor), CircleShape)
                                )
                            },
                            label = { Text(theme.label) }
                        )
                    }
                }
            }

            // 7. Typography (Font Style & Size)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Font Style & Size", style = MaterialTheme.typography.titleSmall, color = sheetFg)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerFontStyle.entries.forEach { style ->
                        FilterChip(
                            selected = musicSettings.fontStyle == style,
                            onClick = { onSettingsChange { it.copy(fontStyle = style) } },
                            label = { Text(style.label) },
                            colors = chipColors
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerFontSize.entries.forEach { size ->
                        FilterChip(
                            selected = musicSettings.fontSize == size,
                            onClick = { onSettingsChange { it.copy(fontSize = size) } },
                            label = { Text(size.label) },
                            colors = chipColors
                        )
                    }
                }
            }

            // Full Settings Link
            if (onNavigateToSettings != null) {
                HorizontalDivider(color = sheetDivider)
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onNavigateToSettings()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accentColor)
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Full App Settings")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
    }
}

// StyledAudioProgressBar & MiniProgressBarPreview live in AnimatedAudioProgressBars.kt

/**
 * Animated audio waveform indicator showing rhythmic pulsing bars.
 */
@Composable
private fun AudioWaveformIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val heights = (0..5).map { index ->
        transition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(400 + index * 100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar_$index"
        )
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        heights.forEach { anim ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((anim.value * 20).dp.coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White)
            )
        }
    }
}

enum class GestureHudType { VOLUME, BRIGHTNESS, SEEK }
enum class DoubleTapFeedbackType { REWIND, FORWARD }
enum class VideoPlayMode { PLAY_ALL, REPEAT_ONE, REPEAT_OFF }
enum class DecoderMode(val code: String, val title: String, val description: String) {
    HW(
        code = "HW",
        title = "HW (Hardware)",
        description = "Hardware acceleration via device MediaCodec chip with FFmpeg fallback for unsupported audio."
    ),
    HW_PLUS(
        code = "HW+",
        title = "HW+ (Hardware Plus)",
        description = "Hardware video decoding paired with FFmpeg software audio decoding & +200% boost."
    ),
    SW(
        code = "SW",
        title = "SW (Software / FFmpeg)",
        description = "Full FFmpeg & software CPU decoding for both video and audio. Maximum format compatibility."
    )
}

data class OnlineSubtitleItem(
    val title: String,
    val language: String,
    val downloadUrl: String,
    val format: String = "srt"
)

data class SubtitleTrackCandidate(
    val groupIndex: Int,
    val trackIndex: Int,
    val language: String?,
    val label: String?,
    val isDefault: Boolean = false,
    val isForced: Boolean = false
)

/**
 * Pure policy helper for Issue #17:
 * Determines whether embedded subtitles should be enabled on video start and picks
 * the best matching embedded track according to the user's persisted preference.
 */
object SubtitlePreferencePolicy {
    fun shouldEnableSubtitlesOnStart(
        autoEnableDefault: Boolean,
        persistState: Boolean,
        lastEnabled: Boolean?
    ): Boolean {
        if (persistState && lastEnabled != null) return lastEnabled
        return autoEnableDefault
    }

    private fun normalizeLang(raw: String?): String {
        val cleaned = raw?.trim()?.lowercase().orEmpty()
        if (cleaned.isEmpty() || cleaned == "und" || cleaned == "unknown") return ""
        return cleaned.substringBefore('-').substringBefore('_')
    }

    fun selectBestTrackIndex(
        candidates: List<SubtitleTrackCandidate>,
        preferredLanguage: String
    ): Int? {
        if (candidates.isEmpty()) return null
        val prefTrimmed = preferredLanguage.trim()
        val prefNorm = normalizeLang(prefTrimmed)

        if (prefTrimmed.isNotEmpty()) {
            // 1. Exact or primary-subtag language match (e.g. "en-US" matches "en")
            if (prefNorm.isNotEmpty()) {
                val exactLangIdx = candidates.indexOfFirst { cand ->
                    val candNorm = normalizeLang(cand.language)
                    candNorm.isNotEmpty() && candNorm == prefNorm
                }
                if (exactLangIdx >= 0) return exactLangIdx
            }
            // 2. Track label match (case-insensitive)
            val labelIdx = candidates.indexOfFirst { cand ->
                val lbl = cand.label?.trim().orEmpty()
                lbl.isNotEmpty() && lbl.equals(prefTrimmed, ignoreCase = true)
            }
            if (labelIdx >= 0) return labelIdx
        }

        // 3. Default non-forced track
        val defaultNonForced = candidates.indexOfFirst { it.isDefault && !it.isForced }
        if (defaultNonForced >= 0) return defaultNonForced

        // 4. First non-forced track
        val firstNonForced = candidates.indexOfFirst { !it.isForced }
        if (firstNonForced >= 0) return firstNonForced

        // 5. Fallback to first available track
        return 0
    }
}

object SubtitleManager {
    private const val MAX_SUBTITLE_DOWNLOAD_BYTES = 10L * 1024L * 1024L
    private const val MAX_SUBTITLE_DECOMPRESSED_BYTES = 20L * 1024L * 1024L
    private const val MAX_SUBTITLE_ZIP_ENTRIES = 200

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    internal fun isSafeSubtitleUrl(rawUrl: String): Boolean {
        val parsed = runCatching { java.net.URI(rawUrl.trim()) }.getOrNull() ?: return false
        return parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) {
                throw SecurityException("Subtitle payload exceeded safe size limit.")
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun copyBounded(input: java.io.InputStream, output: java.io.OutputStream, maxBytes: Long) {
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) {
                throw SecurityException("Decompressed subtitle exceeded safe size limit.")
            }
            output.write(buf, 0, n)
        }
    }

    suspend fun searchOnlineSubtitles(query: String): List<OnlineSubtitleItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<OnlineSubtitleItem>()
        if (query.isBlank()) return@withContext results

        val cleanQuery = query
            .replace(Regex("""(?i)\b(1080p|720p|480p|2160p|4k|bluray|web-dl|webrip|brrip|x264|x265|hevc|h264|aac|ac3|dts|hdrip|yify|yts)\b"""), "")
            .replace(Regex("""[._\-\[\]()]"""), " ")
            .trim()

        // 1. Query OpenSubtitles REST API
        try {
            val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
            val request = Request.Builder()
                .url("https://rest.opensubtitles.org/search/query-$encodedQuery")
                .header("User-Agent", "TemporaryUserAgent")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val bodyString = response.body?.string()
                    if (!bodyString.isNullOrBlank() && bodyString.startsWith("[")) {
                        val array = JSONArray(bodyString)
                        for (i in 0 until minOf(array.length(), 25)) {
                            val obj = array.getJSONObject(i)
                            val name = obj.optString("SubFileName", "Subtitle")
                            val lang = obj.optString("LanguageName", "English")
                            val dl = obj.optString("SubDownloadLink", "")
                            val format = obj.optString("SubFormat", "srt")
                            if (dl.isNotBlank()) {
                                results.add(OnlineSubtitleItem(title = name, language = lang, downloadUrl = dl, format = format))
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // 2. Query SubDL API if primary source returned no results
        if (results.isEmpty()) {
            try {
                val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
                val request = Request.Builder()
                    .url("https://api.subdl.com/api/v1/subtitles?film_name=$encodedQuery")
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bodyString = response.body?.string()
                        if (!bodyString.isNullOrBlank()) {
                            val json = JSONObject(bodyString)
                            val subs = json.optJSONArray("subtitles")
                            if (subs != null) {
                                for (i in 0 until minOf(subs.length(), 20)) {
                                    val sub = subs.getJSONObject(i)
                                    val releaseName = sub.optString("release_name", cleanQuery)
                                    val lang = sub.optString("language", "English")
                                    val link = sub.optString("url", "")
                                    if (link.isNotBlank()) {
                                        val fullUrl = when {
                                            link.startsWith("https://", ignoreCase = true) -> link
                                            link.startsWith("http://", ignoreCase = true) -> "https://" + link.substring(7)
                                            link.startsWith("/") -> "https://dl.subdl.com$link"
                                            else -> "https://dl.subdl.com/$link"
                                        }
                                        if (isSafeSubtitleUrl(fullUrl)) {
                                            results.add(OnlineSubtitleItem(title = releaseName, language = lang, downloadUrl = fullUrl, format = "srt"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        results
    }

    suspend fun downloadSubtitle(context: Context, downloadUrl: String, suggestedName: String): File? = withContext(Dispatchers.IO) {
        var targetFile: File? = null
        try {
            val normalizedUrl = if (downloadUrl.startsWith("http://", ignoreCase = true)) {
                "https://" + downloadUrl.substring(7)
            } else {
                downloadUrl
            }
            if (!isSafeSubtitleUrl(normalizedUrl)) return@withContext null

            val request = Request.Builder()
                .url(normalizedUrl)
                .header("User-Agent", "TemporaryUserAgent")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                if (!isSafeSubtitleUrl(response.request.url.toString())) return@withContext null
                val body = response.body ?: return@withContext null
                if (body.contentLength() > MAX_SUBTITLE_DOWNLOAD_BYTES) return@withContext null
                val bytes = body.byteStream().use { readBoundedBytes(it, MAX_SUBTITLE_DOWNLOAD_BYTES) }

                val subDir = File(context.cacheDir, "subtitles").apply { mkdirs() }
                val subDirPrefix = subDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
                val cleanBase = suggestedName
                    .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
                    .trimStart('.', '_')
                    .take(80)
                    .ifBlank { "subtitle" }
                val uniqueSuffix = java.util.UUID.randomUUID().toString().take(8)
                val hasKnownSubExt = cleanBase.endsWith(".srt", ignoreCase = true) ||
                    cleanBase.endsWith(".vtt", ignoreCase = true) ||
                    cleanBase.endsWith(".ass", ignoreCase = true) ||
                    cleanBase.endsWith(".ssa", ignoreCase = true)
                val initialName = if (hasKnownSubExt) {
                    val ext = cleanBase.substringAfterLast('.')
                    val stem = cleanBase.substringBeforeLast('.').ifBlank { "subtitle" }
                    "${stem}_${uniqueSuffix}.$ext"
                } else {
                    "${cleanBase}_${uniqueSuffix}.srt"
                }
                var outFile = File(subDir, initialName)
                if (!outFile.canonicalPath.startsWith(subDirPrefix)) return@withContext null
                targetFile = outFile

                if (bytes.size > 2 && (bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte())) {
                    GZIPInputStream(bytes.inputStream()).use { gzipIn ->
                        FileOutputStream(outFile).use { out ->
                            copyBounded(gzipIn, out, MAX_SUBTITLE_DECOMPRESSED_BYTES)
                        }
                    }
                } else if (bytes.size > 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                    ZipInputStream(bytes.inputStream()).use { zipIn ->
                        var entryCount = 0
                        var entry = zipIn.nextEntry
                        while (entry != null) {
                            entryCount++
                            if (entryCount > MAX_SUBTITLE_ZIP_ENTRIES) {
                                throw SecurityException("Subtitle ZIP exceeded maximum entry count.")
                            }
                            val lowerEntry = entry.name.lowercase(Locale.ROOT)
                            if (!entry.isDirectory && (lowerEntry.endsWith(".srt") || lowerEntry.endsWith(".vtt") || lowerEntry.endsWith(".ass") || lowerEntry.endsWith(".ssa"))) {
                                val entryExt = lowerEntry.substringAfterLast('.', "srt")
                                val stem = cleanBase.substringBeforeLast('.').ifBlank { "subtitle" }
                                outFile = File(subDir, "${stem}_${uniqueSuffix}.$entryExt")
                                if (!outFile.canonicalPath.startsWith(subDirPrefix)) return@withContext null
                                targetFile = outFile
                                FileOutputStream(outFile).use { out ->
                                    copyBounded(zipIn, out, MAX_SUBTITLE_DECOMPRESSED_BYTES)
                                }
                                break
                            }
                            entry = zipIn.nextEntry
                        }
                    }
                } else {
                    outFile.writeBytes(bytes)
                }

                if (outFile.exists() && outFile.length() > 0 && isValidSubtitleFile(outFile)) {
                    outFile
                } else {
                    runCatching { outFile.delete() }
                    null
                }
            }
        } catch (_: Exception) {
            runCatching { targetFile?.delete() }
            null
        }
    }

    internal fun isValidSubtitleFile(file: File): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        return runCatching {
            val header = file.inputStream().use { input ->
                val buf = ByteArray(256)
                val read = input.read(buf)
                if (read <= 0) "" else String(buf, 0, read, Charsets.UTF_8).trimStart()
            }
            if (header.isBlank()) return@runCatching false
            val lower = header.lowercase(Locale.ROOT)
            !lower.startsWith("<!doctype") && !lower.startsWith("<html")
        }.getOrDefault(false)
    }

    fun findMatchingLocalSubtitles(file: FileReference): List<File> {
        val rawPath = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() } ?: file.uriOrPath
        val cleanPath = if (rawPath.startsWith("file://", ignoreCase = true)) {
            Uri.parse(rawPath).path ?: rawPath.removePrefix("file://")
        } else {
            rawPath
        }
        val videoFile = File(cleanPath)
        if (!videoFile.exists() || !videoFile.isFile) return emptyList()
        val parent = videoFile.parentFile ?: return emptyList()
        val baseName = videoFile.nameWithoutExtension.lowercase()

        val subExtensions = setOf("srt", "vtt", "ass", "ssa", "sub")
        return runCatching {
            parent.listFiles { f ->
                f.isFile && f.extension.lowercase() in subExtensions &&
                    (f.nameWithoutExtension.lowercase() == baseName || f.nameWithoutExtension.lowercase().startsWith(baseName))
            }?.toList()
        }.getOrNull() ?: emptyList()
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun attachSubtitleToPlayer(
        exoPlayer: ExoPlayer,
        subUri: Uri,
        subLanguage: String = "en",
        subName: String = "Subtitle",
        onAttaching: (() -> Unit)? = null
    ) {
        val currentItem = exoPlayer.currentMediaItem ?: return
        val nameLower = subName.lowercase(Locale.ROOT)
        val uriLower = (subUri.lastPathSegment ?: subUri.toString()).lowercase(Locale.ROOT)
        val mimeType = when {
            nameLower.endsWith(".vtt") || uriLower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            nameLower.endsWith(".ass") || nameLower.endsWith(".ssa") || uriLower.endsWith(".ass") || uriLower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            else -> MimeTypes.APPLICATION_SUBRIP
        }
        val subConfig = MediaItem.SubtitleConfiguration.Builder(subUri)
            .setMimeType(mimeType)
            .setLanguage(subLanguage)
            .setLabel(subName)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()

        val updatedItem = currentItem.buildUpon()
            .setSubtitleConfigurations(listOf(subConfig))
            .build()

        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val wasPlayingNow = exoPlayer.playWhenReady || exoPlayer.isPlaying
        onAttaching?.invoke()
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setPreferredTextLanguage(subLanguage)
            .build()
        exoPlayer.setMediaItem(updatedItem, pos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlayingNow
    }
}

private data class BuiltVideoPlayer(
    val player: ExoPlayer,
    val decoderManager: DecoderManager?
)

@androidx.annotation.OptIn(UnstableApi::class)
private fun buildVideoExoPlayer(
    context: Context,
    decoderMode: DecoderMode
): BuiltVideoPlayer {
    val appContext = context.applicationContext
    val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    val decoderMgr: DecoderManager? = if (!isRobolectric) {
        val (videoMode, audioMode) = when (decoderMode) {
            DecoderMode.HW -> NextDecoderMode.HARDWARE to NextDecoderMode.AUTO
            DecoderMode.HW_PLUS -> NextDecoderMode.AUTO to NextDecoderMode.FFMPEG
            DecoderMode.SW -> NextDecoderMode.FFMPEG to NextDecoderMode.FFMPEG
        }
        runCatching { DecoderManager(videoMode, audioMode) }.getOrNull()
    } else {
        null
    }

    val renderersFactory: DefaultRenderersFactory = if (decoderMgr != null) {
        NextRenderersFactory(appContext)
            .setDecoderManager(decoderMgr)
            .apply {
                setEnableDecoderFallback(true)
                setExtensionRendererMode(
                    when (decoderMode) {
                        DecoderMode.HW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
                        DecoderMode.HW_PLUS -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                        DecoderMode.SW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                    }
                )
            }
    } else {
        DefaultRenderersFactory(appContext).apply {
            setEnableDecoderFallback(true)
            when (decoderMode) {
                DecoderMode.HW -> setMediaCodecSelector(MediaCodecSelector.DEFAULT)
                DecoderMode.HW_PLUS -> {
                    setMediaCodecSelector(MediaCodecSelector.DEFAULT)
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                }
                DecoderMode.SW -> {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
                    setMediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                        try {
                            val decoders = MediaCodecUtil.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
                            decoders.sortedByDescending {
                                it.softwareOnly ||
                                    it.name.startsWith("c2.android", ignoreCase = true) ||
                                    it.name.startsWith("OMX.google", ignoreCase = true)
                            }
                        } catch (_: Exception) {
                            MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
                        }
                    }
                }
            }
        }
    }

    val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)

    // Route legacy containers (RealMedia, ASF, MPEG-PS, ...) through NextLib's FFmpeg
    // (libavformat) demuxer; everything else uses the platform extractors.
    val streamAwareDataSourceFactory = LockedContainerAwareDataSourceFactory(DefaultDataSource.Factory(appContext))
    val primarySourceFactory: MediaSource.Factory = DefaultMediaSourceFactory(streamAwareDataSourceFactory, extractorsFactory)
    val ffmpegSourceFactory = FfmpegMediaSourceFactory(streamAwareDataSourceFactory)
    val mediaSourceFactory = object : MediaSource.Factory by primarySourceFactory {
        override fun createMediaSource(mediaItem: MediaItem): MediaSource {
            val path = mediaItem.localConfiguration?.uri?.path.orEmpty()
            val title = mediaItem.mediaMetadata.title?.toString()
            val mime = mediaItem.localConfiguration?.mimeType
            return if (MediaContainerSupport.shouldUseFfmpegExtractor(path, title, mime)) {
                ffmpegSourceFactory.createMediaSource(mediaItem)
            } else {
                primarySourceFactory.createMediaSource(mediaItem)
            }
        }
    }

    // Fast, deadlock-free LoadControl for local & high-bitrate 1080p/4K videos:
    // - Prioritize time over byte cap (LENGTH_UNSET) so high-bitrate streams never stall permanently in STATE_BUFFERING on seek.
    // - Fast 250ms/500ms playback resume thresholds eliminate multi-second seek stalls.
    // - No 15s back-buffer retention prevents memory/allocator exhaustion during repeated seeks.
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            /* minBufferMs = */ 5_000,
            /* maxBufferMs = */ 15_000,
            /* bufferForPlaybackMs = */ 250,
            /* bufferForPlaybackAfterRebufferMs = */ 500
        )
        .setTargetBufferBytes(C.LENGTH_UNSET)
        .setPrioritizeTimeOverSizeThresholds(true)
        .setBackBuffer(/* backBufferDurationMs = */ 0, /* retainBackBufferFromKeyframe = */ false)
        .build()

    val audioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .setSpatializationBehavior(
            if (decoderMode == DecoderMode.HW) {
                C.SPATIALIZATION_BEHAVIOR_AUTO
            } else {
                C.SPATIALIZATION_BEHAVIOR_NEVER
            }
        )
        .build()

    val player = ExoPlayer.Builder(appContext, renderersFactory)
        .setMediaSourceFactory(mediaSourceFactory)
        .setLoadControl(loadControl)
        .build().apply {
            setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            setHandleAudioBecomingNoisy(true)
            runCatching { setWakeMode(C.WAKE_MODE_LOCAL) }
            setSeekParameters(SeekParameters.CLOSEST_SYNC)
        }
    runCatching { decoderMgr?.attach(player) }
    return BuiltVideoPlayer(player = player, decoderManager = decoderMgr)
}

internal fun isDecoderPlaybackError(errorCode: Int): Boolean {
    return errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
        errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
        errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun isDecoderPlaybackError(error: PlaybackException): Boolean {
    if (isDecoderPlaybackError(error.errorCode)) return true
    if (error is ExoPlaybackException && error.type == ExoPlaybackException.TYPE_RENDERER) return true
    val msg = (error.message.orEmpty() + " " + error.cause?.message.orEmpty()).lowercase()
    return msg.contains("mediacodec") ||
        msg.contains("decoder") ||
        msg.contains("ffmpeg") ||
        msg.contains("audiotrack") ||
        msg.contains("audiosink") ||
        msg.contains("format_supported")
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun isAudioRendererPlaybackError(error: PlaybackException): Boolean {
    if (error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED
    ) {
        return true
    }
    val msg = (error.message.orEmpty() + " " + error.cause?.message.orEmpty()).lowercase()
    return msg.contains("mediacodecaudiorenderer") ||
        msg.contains("ffmpegaudiorenderer") ||
        msg.contains("audiosink") ||
        msg.contains("audio/")
}

internal fun nextFallbackDecoderMode(
    currentMode: DecoderMode,
    triedModes: Set<DecoderMode>
): DecoderMode? {
    val ordered = listOf(DecoderMode.HW, DecoderMode.HW_PLUS, DecoderMode.SW)
    val startIdx = ordered.indexOf(currentMode).coerceAtLeast(0)
    for (i in (startIdx + 1) until ordered.size) {
        val candidate = ordered[i]
        if (candidate !in triedModes) return candidate
    }
    return null
}

internal fun buildReadablePlaybackError(error: PlaybackException): String {
    val base = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "Media file could not be found or permission was revoked."
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Network connection lost while streaming media."
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED -> "This media container or file appears corrupted or unsupported."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
            if (isAudioRendererPlaybackError(error)) {
                "Audio decoder failed for this stream. Try HW+ or SW decoder."
            } else {
                "Video decoder failed for this stream. Try switching to HW+ or SW decoder."
            }
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED -> "Audio output device failed during playback. Try HW+ or SW decoder."
        PlaybackException.ERROR_CODE_TIMEOUT -> "Playback timed out while seeking or decoding."
        else -> error.localizedMessage ?: "ExoPlayer playback error"
    }
    return "$base (${error.errorCodeName})"
}

/**
 * Built-in Modern Full-Featured Video Player powered by Jetpack Media3 ExoPlayer & PlayerView.
 * Features:
 * - Gesture swipe HUD controls: Left vertical = Brightness, Right vertical = Volume, Horizontal = Seek
 * - Progressive seekbar with buffered playback visualization
 * - Screen rotation toggle (Portrait <-> Sensor Landscape)
 * - Lock controls with floating unlock gesture
 * - Embedded, local file, and online subtitle search and download
 * - Audio track switcher and hardware acceleration (HW MediaCodec) badge
 * - Aspect ratio modes (Fit, Crop/Zoom, Stretch)
 * - Picture-in-Picture (PiP) support
 * - Option to play as audio with audio-only visualizer surface
 * - Video playlist / queue bottom sheet with "Play All" auto-advance
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerPreview(
    file: FileReference,
    playlist: List<FileReference> = emptyList(),
    translucentQueueSheets: Boolean = true,
    playerSheetTransparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY,
    onPlayerSheetTransparencyChange: ((Float) -> Unit)? = null,
    animationSpeed: Float = PlayerUiTuning.DEFAULT_ANIMATION_SPEED,
    autoEnableEmbeddedSubtitles: Boolean = true,
    persistSubtitleState: Boolean = true,
    lastSubtitleEnabled: Boolean? = null,
    preferredSubtitleLanguage: String = "",
    onSubtitlePreferenceChanged: ((enabled: Boolean, preferredLanguage: String?) -> Unit)? = null,
    onSelectMedia: ((FileReference) -> Unit)? = null,
    onOpenExternal: (() -> Unit)? = null,
    onOpenAs: ((FileReference) -> Unit)? = null,
    onOpenProperties: ((FileReference) -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    hasPrevious: Boolean = false,
    hasNext: Boolean = false,
    onDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val density = LocalDensity.current

    // Tracks which file the live player state belongs to so playlist switches reset cleanly
    // without allocating new MutableState delegates that would orphan long-lived listeners.
    var loadedFileKey by rememberSaveable { mutableStateOf(file.uriOrPath) }

    var currentPositionMs by rememberSaveable { mutableLongStateOf(0L) }
    var pendingRestorePositionMs by rememberSaveable { mutableLongStateOf(0L) }
    var bufferedPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by rememberSaveable { mutableLongStateOf(0L) }
    var wasPlaying by rememberSaveable { mutableStateOf(true) }
    var pendingAutoPlayOnReady by remember { mutableStateOf(true) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var playMode by rememberSaveable { mutableStateOf(VideoPlayMode.PLAY_ALL) }

    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isVideoBuffering by remember { mutableStateOf(false) }
    var lastSeekTriggeredAtMs by remember { mutableLongStateOf(0L) }
    var seekWatchdogRetried by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showVideoMoreMenu by remember { mutableStateOf(false) }
    var isCastDialogOpen by remember { mutableStateOf(false) }
    val videoSurfaceAlpha = PlayerUiTuning.surfaceAlpha(translucentQueueSheets, playerSheetTransparency)
    val videoScrimAlpha = PlayerUiTuning.scrimAlpha(translucentQueueSheets, playerSheetTransparency)
    val videoAnimDurationMs = PlayerUiTuning.scaledDurationMs(220, animationSpeed)
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var isSpeedBoosting by remember { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var hasRetriedAudioWithFfmpeg by remember { mutableStateOf(false) }
    var isUserSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }
    var activeAudioSessionId by remember { mutableIntStateOf(0) }
    var currentTracksSnapshot by remember { mutableStateOf(Tracks.EMPTY) }
    var baseMediaItemWithoutSubtitle by remember { mutableStateOf<MediaItem?>(null) }
    var pendingSubtitleAttach by remember { mutableStateOf(false) }
    var subtitlePolicyAppliedForFileKey by remember { mutableStateOf<String?>(null) }
    var sessionSubtitleEnabled by rememberSaveable { mutableStateOf<Boolean?>(lastSubtitleEnabled) }
    var sessionPreferredSubtitleLang by rememberSaveable { mutableStateOf(preferredSubtitleLanguage) }
    var triedDecoderModes by remember { mutableStateOf<Set<DecoderMode>>(emptySet()) }
    var isAudioErrorState by remember { mutableStateOf(false) }

    var isInPipMode by remember {
        mutableStateOf(activity?.isInPictureInPictureMode == true)
    }

    DisposableEffect(activity) {
        val compActivity = activity as? ComponentActivity
        val pipListener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPipMode = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                showControls = false
                showSpeedMenu = false
            }
        }
        compActivity?.addOnPictureInPictureModeChangedListener(pipListener)
        onDispose {
            compActivity?.removeOnPictureInPictureModeChangedListener(pipListener)
        }
    }

    LaunchedEffect(configuration) {
        isInPipMode = activity?.isInPictureInPictureMode == true
    }

    LaunchedEffect(Unit) {
        EqualizerEngine.initialize(context)
        // Cleanly pause any active background audio playback so audio sessions do not clash
        if (com.example.core.media.MediaPlaybackStateHolder.isPlaying.value) {
            com.example.core.media.MediaPlaybackStateHolder.activePlayer?.pause()
            com.example.core.media.MediaPlaybackStateHolder.updateIsPlaying(false)
        }
    }

    // Lock & Audio-only mode states
    var isControlsLocked by rememberSaveable { mutableStateOf(false) }
    var showUnlockButton by remember { mutableStateOf(false) }
    var isAudioOnlyMode by rememberSaveable { mutableStateOf(false) }

    // Aspect ratio modes: Fit, Zoom, Stretch
    val resizeModes = remember {
        listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit to Screen",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Crop to Fill",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Stretch"
        )
    }
    var currentResizeModeIndex by rememberSaveable { mutableIntStateOf(0) }
    var aspectToastMessage by remember { mutableStateOf<String?>(null) }

    // Gesture HUD overlay states
    var activeGestureHud by remember { mutableStateOf<GestureHudType?>(null) }
    var hudValue by remember { mutableFloatStateOf(0f) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var seekTargetMs by remember { mutableLongStateOf(0L) }
    var doubleTapFeedback by remember { mutableStateOf<DoubleTapFeedbackType?>(null) }
    var doubleTapAccumulatedSec by remember { mutableIntStateOf(10) }
    var lastDoubleTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastDoubleTapSide by remember { mutableStateOf<DoubleTapFeedbackType?>(null) }

    // Sheets & Dialogs
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showAudioTrackDialog by remember { mutableStateOf(false) }
    var showHwInfoDialog by remember { mutableStateOf(false) }
    val playerViewRef = remember { mutableStateOf<PlayerView?>(null) }

    // Decoder Mode: HW, HW+, SW
    var decoderMode by rememberSaveable { mutableStateOf(DecoderMode.HW) }

    // Single active ExoPlayer instance managed strictly via DisposableEffect(decoderMode)
    // so the previous MediaCodec instance is always released BEFORE creating a new one.
    var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }

    val currentFileState by rememberUpdatedState(file)
    val currentPlaylistState by rememberUpdatedState(playlist)
    val currentHasNextState by rememberUpdatedState(hasNext)
    val currentOnNextState by rememberUpdatedState(onNext)
    val currentOnSelectMediaState by rememberUpdatedState(onSelectMedia)
    val currentPlayModeState by rememberUpdatedState(playMode)
    val currentDecoderModeState by rememberUpdatedState(decoderMode)
    val currentAutoEnableSubtitlesState by rememberUpdatedState(autoEnableEmbeddedSubtitles)
    val currentPersistSubtitleState by rememberUpdatedState(persistSubtitleState)
    val currentEffectiveLastSubtitleEnabled by rememberUpdatedState(sessionSubtitleEnabled ?: lastSubtitleEnabled)
    val currentEffectivePreferredSubtitleLang by rememberUpdatedState(
        sessionPreferredSubtitleLang.ifBlank { preferredSubtitleLanguage }
    )

    DisposableEffect(decoderMode) {
        val built = buildVideoExoPlayer(context, decoderMode)
        val player = built.player
        val decoderMgr = built.decoderManager
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        isPrepared = true
                        isVideoBuffering = false
                        seekWatchdogRetried = false
                        pendingSubtitleAttach = false
                        val d = player.duration
                        if (d > 0L) durationMs = d
                        bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L)
                        // One-shot position restore (e.g., decoder switch or error retry) — never re-seeks on normal seeks
                        val restoreTarget = pendingRestorePositionMs
                        if (restoreTarget > 0L) {
                            pendingRestorePositionMs = 0L
                            val clamped = if (d > 0L) restoreTarget.coerceIn(0L, (d - 100L).coerceAtLeast(0L)) else restoreTarget
                            if (abs(player.currentPosition - clamped) > 1500L) {
                                player.seekTo(clamped)
                            }
                        }
                        if (pendingAutoPlayOnReady) {
                            pendingAutoPlayOnReady = false
                            wasPlaying = true
                            if (!player.playWhenReady) {
                                player.playWhenReady = true
                            }
                            if (!player.isPlaying) {
                                player.play()
                            }
                        }
                    }
                    Player.STATE_ENDED -> {
                        isVideoBuffering = false
                        pendingRestorePositionMs = 0L
                        VideoResumeStore.clearProgress(context, currentFileState.uriOrPath)
                        when (currentPlayModeState) {
                            VideoPlayMode.REPEAT_ONE -> {
                                player.seekTo(0L)
                                currentPositionMs = 0L
                                player.play()
                            }
                            VideoPlayMode.PLAY_ALL -> {
                                val nextCb = currentOnNextState
                                val pl = currentPlaylistState
                                val selectCb = currentOnSelectMediaState
                                if (currentHasNextState && nextCb != null) {
                                    nextCb()
                                } else if (pl.size > 1 && selectCb != null) {
                                    val currentIdx = pl.indexOfFirst { it.matchesMedia(currentFileState) }
                                    if (currentIdx in 0 until pl.size - 1) {
                                        selectCb(pl[currentIdx + 1])
                                    } else {
                                        isPlaying = false
                                        wasPlaying = false
                                        if (durationMs > 0L) currentPositionMs = durationMs
                                        showControls = true
                                    }
                                } else {
                                    isPlaying = false
                                    wasPlaying = false
                                    if (durationMs > 0L) currentPositionMs = durationMs
                                    showControls = true
                                }
                            }
                            VideoPlayMode.REPEAT_OFF -> {
                                isPlaying = false
                                wasPlaying = false
                                if (durationMs > 0L) currentPositionMs = durationMs
                                showControls = true
                            }
                        }
                    }
                    Player.STATE_BUFFERING -> {
                        isVideoBuffering = true
                    }
                    Player.STATE_IDLE -> {
                        isVideoBuffering = false
                    }
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                    activeAudioSessionId = audioSessionId
                    if (player.currentTracks.isTypeSupported(C.TRACK_TYPE_AUDIO)) {
                        EqualizerEngine.attachAudioSession(audioSessionId)
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracksSnapshot = tracks
                val hasAudio = tracks.isTypeSupported(C.TRACK_TYPE_AUDIO)
                val sid = player.audioSessionId
                if (hasAudio && sid != C.AUDIO_SESSION_ID_UNSET && sid > 0) {
                    activeAudioSessionId = sid
                    EqualizerEngine.attachAudioSession(sid)
                }

                // Issue #17: Auto-enable or restore persisted embedded subtitle state on video start
                val activeFileKey = currentFileState.uriOrPath
                if (!pendingSubtitleAttach && subtitlePolicyAppliedForFileKey != activeFileKey) {
                    val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
                    if (textGroups.isNotEmpty()) {
                        subtitlePolicyAppliedForFileKey = activeFileKey
                        val wantEnabled = SubtitlePreferencePolicy.shouldEnableSubtitlesOnStart(
                            autoEnableDefault = currentAutoEnableSubtitlesState,
                            persistState = currentPersistSubtitleState,
                            lastEnabled = currentEffectiveLastSubtitleEnabled
                        )
                        if (wantEnabled) {
                            val candidates = mutableListOf<SubtitleTrackCandidate>()
                            textGroups.forEachIndexed { gIdx, group ->
                                val mg = group.mediaTrackGroup
                                for (tIdx in 0 until mg.length) {
                                    val fmt = mg.getFormat(tIdx)
                                    candidates.add(
                                        SubtitleTrackCandidate(
                                            groupIndex = gIdx,
                                            trackIndex = tIdx,
                                            language = fmt.language,
                                            label = fmt.label,
                                            isDefault = (fmt.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0,
                                            isForced = (fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0
                                        )
                                    )
                                }
                            }
                            val pickedIdx = SubtitlePreferencePolicy.selectBestTrackIndex(
                                candidates = candidates,
                                preferredLanguage = currentEffectivePreferredSubtitleLang
                            )
                            val picked = pickedIdx?.let { candidates.getOrNull(it) }
                            if (picked != null) {
                                val targetGroup = textGroups[picked.groupIndex].mediaTrackGroup
                                player.trackSelectionParameters = player.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(TrackSelectionOverride(targetGroup, picked.trackIndex))
                                    .build()
                            }
                        } else {
                            player.trackSelectionParameters = player.trackSelectionParameters
                                .buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .build()
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    wasPlaying = true
                } else if (player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.coerceAtLeast(durationMs)
                    if (dur > 0L) {
                        VideoResumeStore.recordProgress(context, currentFileState.uriOrPath, pos, dur)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val failedPos = player.currentPosition.coerceAtLeast(currentPositionMs).coerceAtLeast(0L)
                // 1. Recover gracefully if an external subtitle failed to parse/load
                val fallbackBaseItem = baseMediaItemWithoutSubtitle
                if (pendingSubtitleAttach && fallbackBaseItem != null) {
                    pendingSubtitleAttach = false
                    runCatching {
                        player.stop()
                        player.trackSelectionParameters = player.trackSelectionParameters
                            .buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .build()
                        player.setMediaItem(fallbackBaseItem, failedPos)
                        player.prepare()
                        player.playWhenReady = true
                        aspectToastMessage = "Subtitle could not be loaded; resumed video"
                        return
                    }
                }

                // 2. Recover behind-live-window errors
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    runCatching {
                        player.seekToDefaultPosition()
                        player.prepare()
                        return
                    }
                }

                // 3. Multi-tier automatic decoder escalation: HW -> HW+ (FFmpeg Audio) -> SW (Full FFmpeg)
                if (isDecoderPlaybackError(error)) {
                    val updatedTried = triedDecoderModes + currentDecoderModeState
                    triedDecoderModes = updatedTried
                    val fallbackMode = nextFallbackDecoderMode(currentDecoderModeState, updatedTried)
                    if (fallbackMode != null) {
                        pendingRestorePositionMs = failedPos
                        currentPositionMs = failedPos
                        wasPlaying = true
                        pendingAutoPlayOnReady = true
                        isAudioErrorState = false
                        decoderMode = fallbackMode
                        aspectToastMessage = when (fallbackMode) {
                            DecoderMode.HW_PLUS -> "Switched to HW+ (FFmpeg audio)"
                            DecoderMode.SW -> "Switched to SW (FFmpeg decoder)"
                            DecoderMode.HW -> "Switched to HW decoder"
                        }
                        return
                    }
                }

                isAudioErrorState = isAudioRendererPlaybackError(error)
                pendingRestorePositionMs = failedPos
                currentPositionMs = failedPos
                isPlaying = false
                wasPlaying = false
                pendingAutoPlayOnReady = false
                isPrepared = false
                errorMessage = buildReadablePlaybackError(error)
            }
        }
        player.addListener(listener)
        exoPlayer = player

        onDispose {
            runCatching { decoderMgr?.detach() }
            runCatching {
                val sid = player.audioSessionId
                EqualizerEngine.setTemporaryVolumeBoostMb(0, 0)
                if (sid > 0) {
                    EqualizerEngine.detachAudioSession(sid)
                }
                if (playerViewRef.value?.player === player) {
                    playerViewRef.value?.player = null
                }
                if (loadedFileKey == currentFileState.uriOrPath &&
                    player.playbackState != Player.STATE_ENDED &&
                    player.playbackState != Player.STATE_IDLE
                ) {
                    val savedPos = player.currentPosition.coerceAtLeast(0L)
                    val savedDur = player.duration.coerceAtLeast(durationMs)
                    currentPositionMs = savedPos
                    pendingRestorePositionMs = savedPos
                    wasPlaying = player.playWhenReady || player.isPlaying
                    if (savedDur > 0L) {
                        VideoResumeStore.recordProgress(context, currentFileState.uriOrPath, savedPos, savedDur)
                    }
                }
                player.removeListener(listener)
                player.stop()
                player.release()
            }
            activeAudioSessionId = 0
            if (exoPlayer === player) {
                exoPlayer = null
            }
        }
    }

    // Load or switch media item when file or exoPlayer changes (reusing ExoPlayer when decoderMode is unchanged)
    LaunchedEffect(exoPlayer, file.uriOrPath) {
        val player = exoPlayer ?: return@LaunchedEffect
        val isSwitchingFile = loadedFileKey != file.uriOrPath
        if (isSwitchingFile) {
            currentPositionMs = 0L
            pendingRestorePositionMs = 0L
            bufferedPositionMs = 0L
            durationMs = 0L
            wasPlaying = true
            pendingAutoPlayOnReady = true
            isPrepared = false
            isPlaying = false
            isVideoBuffering = false
            lastSeekTriggeredAtMs = 0L
            seekWatchdogRetried = false
            isSpeedBoosting = false
            errorMessage = null
            hasRetriedAudioWithFfmpeg = false
            isUserSeeking = false
            seekFraction = 0f
            currentTracksSnapshot = Tracks.EMPTY
            baseMediaItemWithoutSubtitle = null
            pendingSubtitleAttach = false
            subtitlePolicyAppliedForFileKey = null
            triedDecoderModes = emptySet()
            isAudioErrorState = false
            isAudioOnlyMode = false
            activeGestureHud = null
            doubleTapFeedback = null
            doubleTapAccumulatedSec = 10
            lastDoubleTapTimeMs = 0L
            lastDoubleTapSide = null
            if (decoderMode != DecoderMode.HW) {
                // Reset decoder tier for the new file; DisposableEffect(decoderMode) will rebuild
                // the player without saving the previous file's position (loadedFileKey still differs).
                decoderMode = DecoderMode.HW
                return@LaunchedEffect
            }
            loadedFileKey = file.uriOrPath
        } else {
            errorMessage = null
            isPrepared = false
            isVideoBuffering = false
            isUserSeeking = false
            seekFraction = 0f
            bufferedPositionMs = 0L
            pendingSubtitleAttach = false
            currentTracksSnapshot = Tracks.EMPTY
        }

        if (isUnplayableRemoteMedia(file)) {
            runCatching {
                player.stop()
                player.clearMediaItems()
            }
            errorMessage = "Remote video must be downloaded first or opened with an external player."
            return@LaunchedEffect
        }

        // Cleanly pause any active background audio & foreground service before requesting video audio focus
        if (com.example.core.media.MediaPlaybackStateHolder.isPlaying.value ||
            com.example.core.media.MediaPlaybackStateHolder.activePlayer?.isPlaying == true
        ) {
            runCatching { com.example.core.media.MediaPlaybackStateHolder.activePlayer?.pause() }
            com.example.core.media.MediaPlaybackStateHolder.updateIsPlaying(false)
            if (com.example.core.media.MediaPlaybackStateHolder.isServiceRunning.value) {
                runCatching {
                    val pauseIntent = android.content.Intent(
                        context,
                        com.example.core.media.MediaPlaybackForegroundService::class.java
                    ).apply {
                        action = com.example.core.media.MediaPlaybackForegroundService.ACTION_PAUSE
                    }
                    context.startService(pauseIntent)
                }
            }
        }

        val targetUri = withContext(Dispatchers.IO) { resolveMediaUri(file) }
        withContext(Dispatchers.Main.immediate) {
            val mediaItem = MediaItem.fromUri(targetUri)
            baseMediaItemWithoutSubtitle = mediaItem
            val savedResumePos = VideoResumeStore.getProgress(context, file.uriOrPath)?.positionMs ?: 0L
            val restorePos = when {
                pendingRestorePositionMs > 0L -> pendingRestorePositionMs
                currentPositionMs > 0L -> currentPositionMs
                savedResumePos > 0L -> savedResumePos
                else -> 0L
            }
            pendingRestorePositionMs = restorePos
            wasPlaying = true
            pendingAutoPlayOnReady = true

            runCatching {
                player.stop()
                if (decoderMode == DecoderMode.HW) {
                    EqualizerEngine.setTemporaryVolumeBoostMb(activeAudioSessionId, 0)
                }
                if (restorePos > 0L) {
                    player.setMediaItem(mediaItem, restorePos)
                } else {
                    player.setMediaItem(mediaItem, /* resetPosition = */ true)
                }
                player.setPlaybackSpeed(playbackSpeed)
                player.repeatMode = if (playMode == VideoPlayMode.REPEAT_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                player.playWhenReady = true
                player.prepare()
                player.play()
            }.onFailure { e ->
                errorMessage = e.localizedMessage ?: "Failed to open video"
            }
        }
    }

    // Subtitle document picker
    val subtitleFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val player = exoPlayer
        if (uri != null && player != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Picked Subtitle"
            sessionSubtitleEnabled = true
            subtitlePolicyAppliedForFileKey = file.uriOrPath
            onSubtitlePreferenceChanged?.invoke(true, null)
            SubtitleManager.attachSubtitleToPlayer(
                exoPlayer = player,
                subUri = uri,
                subName = displayName,
                onAttaching = { pendingSubtitleAttach = true }
            )
        }
    }

    // Auto-show controls when playback pauses (unless in PiP or locked), while still allowing tap-to-hide
    LaunchedEffect(isPlaying, isInPipMode) {
        if (!isPlaying && !isInPipMode && !isControlsLocked) {
            showControls = true
        }
    }

    // Safety reset if user seeking was interrupted by controls hiding or PiP
    LaunchedEffect(showControls, isInPipMode) {
        if ((!showControls || isInPipMode) && isUserSeeking) {
            isUserSeeking = false
        }
    }

    // Keep screen ON while playing video to prevent display sleep / surface destruction
    DisposableEffect(activity, isPlaying) {
        if (activity != null && isPlaying) {
            runCatching {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        onDispose {
            if (activity != null) {
                runCatching {
                    activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    // Lifecycle-aware playback pause on app background / screen lock (unless in PiP or Audio-Only mode)
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentAudioOnlyMode by rememberUpdatedState(isAudioOnlyMode)
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val player = exoPlayer
        val observer = LifecycleEventObserver { _, event ->
            if (player == null) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    val inPip = activity?.isInPictureInPictureMode == true
                    if (!inPip && !currentAudioOnlyMode && player.isPlaying) {
                        pendingAutoPlayOnReady = false
                        wasPlaying = false
                        player.pause()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Enable sensor-based auto-rotation for video player lifecycle ONLY
    DisposableEffect(activity) {
        if (activity != null && !activity.isInMultiWindowMode && !activity.isInPictureInPictureMode) {
            runCatching {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
            }
        }
        onDispose {
            runCatching {
                val window = activity?.window
                if (window != null) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.show(WindowInsetsCompat.Type.systemBars())
                    window.attributes = window.attributes.apply {
                        screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    }
                }
                if (activity != null && !activity.isInMultiWindowMode) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }

    // Completely Fullscreen Immersive Mode (No status bar) when not in PiP
    DisposableEffect(activity, showControls, isInPipMode) {
        if (!isInPipMode) {
            runCatching {
                val window = activity?.window
                if (window != null) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (!showControls) {
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        controller.hide(WindowInsetsCompat.Type.statusBars())
                    }
                }
            }
        }
        onDispose { }
    }

    // Auto-hide controls after 4 seconds of inactivity while playing (paused while Cast or any player sheet/menu is open)
    val anyVideoOverlayOpen = isCastDialogOpen || showSubtitleSheet || showPlaylistSheet ||
        showAudioTrackDialog || showHwInfoDialog || showEqualizerSheet || showSpeedMenu || showVideoMoreMenu
    LaunchedEffect(showControls, isPlaying, isUserSeeking, isControlsLocked, isInPipMode, anyVideoOverlayOpen) {
        if (showControls && isPlaying && !isUserSeeking && !isControlsLocked && !isInPipMode && !anyVideoOverlayOpen) {
            delay(4000)
            showControls = false
        }
    }

    // Polling progress updater (every 250ms)
    LaunchedEffect(exoPlayer, isPlaying, isPrepared, isUserSeeking) {
        val player = exoPlayer ?: return@LaunchedEffect
        while (isActive && isPlaying && !isUserSeeking) {
            runCatching {
                if (player.playbackState != Player.STATE_IDLE) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    currentPositionMs = pos
                    bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L)
                    val dur = player.duration
                    if (dur > 0L) durationMs = dur
                }
            }
            delay(250)
        }
    }

    // Aspect ratio / status toast auto-dismiss
    LaunchedEffect(aspectToastMessage) {
        if (aspectToastMessage != null) {
            delay(1800)
            aspectToastMessage = null
        }
    }

    // Double tap feedback auto-dismiss
    LaunchedEffect(doubleTapFeedback, doubleTapAccumulatedSec, lastDoubleTapTimeMs) {
        if (doubleTapFeedback != null) {
            delay(850)
            doubleTapFeedback = null
            doubleTapAccumulatedSec = 10
        }
    }

    val currentPlaybackSpeedState by rememberUpdatedState(playbackSpeed)
    val currentDurationState by rememberUpdatedState(durationMs)
    val currentDecoderState by rememberUpdatedState(decoderMode)
    val currentAudioSidState by rememberUpdatedState(activeAudioSessionId)
    val currentIsPlayingState by rememberUpdatedState(isPlaying)
    var unlockButtonPingNonce by remember { mutableIntStateOf(0) }
    var isDraggingGesture by remember { mutableStateOf(false) }

    // Single race-free auto-hide timer for the locked-controls Unlock button
    LaunchedEffect(showUnlockButton, isControlsLocked, unlockButtonPingNonce) {
        if (isControlsLocked && showUnlockButton) {
            delay(2800)
            showUnlockButton = false
        }
    }

    // Ensure temporary 2.0x speed boost resets cleanly if playback pauses
    LaunchedEffect(isPlaying, exoPlayer) {
        if (!isPlaying && isSpeedBoosting) {
            isSpeedBoosting = false
            runCatching { exoPlayer?.setPlaybackSpeed(currentPlaybackSpeedState) }
        }
    }

    // Unified video seek helper that preserves playWhenReady and arms the seek-stall watchdog
    val performVideoSeek: (ExoPlayer, Long) -> Unit = { player, rawTargetMs ->
        runCatching {
            val dur = player.duration.takeIf { it > 0L } ?: currentDurationState
            val clamped = if (dur > 0L) rawTargetMs.coerceIn(0L, dur) else rawTargetMs.coerceAtLeast(0L)
            val shouldResume = player.playWhenReady || wasPlaying
            seekWatchdogRetried = false
            lastSeekTriggeredAtMs = System.currentTimeMillis()
            player.seekTo(clamped)
            currentPositionMs = clamped
            if (shouldResume) {
                player.playWhenReady = true
                if (!player.isPlaying) {
                    player.play()
                }
            }
        }
    }

    // Seek-stall watchdog: if a local video codec gets wedged in STATE_BUFFERING for > 4s after seeking,
    // flush the decoder pipeline once (and escalate decoder tier if it remains wedged) so playback never freezes.
    LaunchedEffect(isVideoBuffering, lastSeekTriggeredAtMs, exoPlayer) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (isVideoBuffering && lastSeekTriggeredAtMs > 0L && (player.playWhenReady || wasPlaying)) {
            delay(4_000L)
            if (isVideoBuffering && player.playbackState == Player.STATE_BUFFERING) {
                if (!seekWatchdogRetried) {
                    seekWatchdogRetried = true
                    runCatching {
                        val resumePos = player.currentPosition.coerceAtLeast(currentPositionMs).coerceAtLeast(0L)
                        player.seekTo(resumePos)
                        player.playWhenReady = true
                        player.play()
                    }
                } else {
                    val updatedTried = triedDecoderModes + currentDecoderModeState
                    triedDecoderModes = updatedTried
                    val fallbackMode = nextFallbackDecoderMode(currentDecoderModeState, updatedTried)
                    if (fallbackMode != null) {
                        val resumePos = player.currentPosition.coerceAtLeast(currentPositionMs).coerceAtLeast(0L)
                        pendingRestorePositionMs = resumePos
                        currentPositionMs = resumePos
                        wasPlaying = true
                        pendingAutoPlayOnReady = true
                        decoderMode = fallbackMode
                        aspectToastMessage = "Recovered seek with ${fallbackMode.title}"
                    }
                }
            }
        }
    }

    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("video_player_preview")
    ) {
        // 1. Native Media3 PlayerView Container (Kept mounted even on error to avoid Surface destruction on retry)
        if (!isAudioOnlyMode) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.Center),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        useController = false
                        keepScreenOn = true
                        setKeepContentOnPlayerReset(true)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        resizeMode = resizeModes[currentResizeModeIndex].first
                        player = exoPlayer
                        playerViewRef.value = this
                    }
                },
                update = { view ->
                    if (playerViewRef.value !== view) {
                        playerViewRef.value = view
                    }
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                    val desiredResize = resizeModes[currentResizeModeIndex].first
                    if (view.resizeMode != desiredResize) {
                        view.resizeMode = desiredResize
                    }
                },
                onRelease = { view ->
                    view.player = null
                    if (playerViewRef.value === view) {
                        playerViewRef.value = null
                    }
                }
            )
        } else {
            // Audio-Only Mode Surface
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF1E102F),
                                Color(0xFF0F0817),
                                Color.Black
                            )
                        )
                    )
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = VideoCoral.copy(alpha = 0.15f),
                    modifier = Modifier.size(130.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = "Audio Mode",
                            tint = VideoCoral,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = PlayerOnDarkPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Playing as Audio • ${file.formattedSize}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.LightGray
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (isPlaying) {
                    AudioWaveformIndicator()
                }
            }
        }

        // Loading spinner before video prepares
        if (!isPrepared && errorMessage == null) {
            CircularProgressIndicator(
                color = VideoCoral,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 2. Gesture Detector Layer (Disabled in PiP or Error screen)
        if (!isInPipMode && errorMessage == null) {
            val edgeMarginPx = with(density) { 28.dp.toPx() }
            val verticalMarginPx = with(density) { 40.dp.toPx() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isControlsLocked, exoPlayer) {
                        val player = exoPlayer ?: return@pointerInput
                        if (isControlsLocked) {
                            detectTapGestures(
                                onTap = {
                                    showUnlockButton = true
                                    unlockButtonPingNonce++
                                }
                            )
                        } else {
                            var dragDirection = 0 // 0: none, 1: horizontal (seek), 2: vertical (brightness/volume)
                            var touchStartX = 0f
                            var touchStartY = 0f
                            var initialBrightness = 0.5f
                            var initialVolumeFraction = 0.5f
                            var initialPosition = 0L
                            var ignoreEdgeDrag = false

                            detectDragGestures(
                                onDragStart = { offset ->
                                    dragDirection = 0
                                    isDraggingGesture = true
                                    touchStartX = offset.x
                                    touchStartY = offset.y
                                    ignoreEdgeDrag = offset.x < edgeMarginPx ||
                                        offset.x > (size.width - edgeMarginPx) ||
                                        offset.y < verticalMarginPx ||
                                        offset.y > (size.height - verticalMarginPx)
                                    if (isSpeedBoosting) {
                                        isSpeedBoosting = false
                                        runCatching { player.setPlaybackSpeed(currentPlaybackSpeedState) }
                                    }
                                    runCatching {
                                        val winAttrs = activity?.window?.attributes
                                        val sysBright = runCatching {
                                            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
                                        }.getOrDefault(0.5f).coerceIn(0.05f, 1f)
                                        initialBrightness = winAttrs?.screenBrightness?.takeIf { it in 0.01f..1.0f } ?: sysBright
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val sysVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        val boostFraction = if (currentDecoderState != DecoderMode.HW) {
                                            (EqualizerEngine.getTemporaryVolumeBoostMb() / 1500f).coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        }
                                        initialVolumeFraction = (sysVol.toFloat() / maxVol.toFloat()) + boostFraction
                                        initialPosition = player.currentPosition.coerceAtLeast(0L)
                                    }
                                },
                                onDrag = { change, _ ->
                                    if (ignoreEdgeDrag) return@detectDragGestures
                                    change.consume()
                                    val totalDx = change.position.x - touchStartX
                                    val totalDy = change.position.y - touchStartY

                                    if (dragDirection == 0) {
                                        if (abs(totalDx) > 25f || abs(totalDy) > 25f) {
                                            dragDirection = if (abs(totalDx) > abs(totalDy)) 1 else 2
                                            if (isSpeedBoosting) {
                                                isSpeedBoosting = false
                                                runCatching { player.setPlaybackSpeed(currentPlaybackSpeedState) }
                                            }
                                        }
                                    }

                                    if (dragDirection == 1) {
                                        // Horizontal Seek Gesture
                                        val dur = currentDurationState
                                        val screenWidth = size.width.toFloat().coerceAtLeast(1f)
                                        val maxScrub = (dur.coerceAtLeast(60_000L) / 2).coerceIn(30_000L, 240_000L)
                                        val seekDelta = ((totalDx / screenWidth) * maxScrub).toLong()
                                        val rawTarget = (initialPosition + seekDelta).coerceAtLeast(0L)
                                        val target = if (dur > 0L) rawTarget.coerceAtMost(dur) else rawTarget
                                        seekDeltaMs = target - initialPosition
                                        seekTargetMs = target
                                        activeGestureHud = GestureHudType.SEEK
                                    } else if (dragDirection == 2) {
                                        // Vertical Drag: Left half = Brightness, Right half = Volume
                                        val screenHeight = size.height.toFloat().coerceAtLeast(1f)
                                        val deltaFraction = -totalDy / screenHeight
                                        if (touchStartX < size.width / 2) {
                                            val newB = (initialBrightness + deltaFraction).coerceIn(0.01f, 1f)
                                            runCatching {
                                                activity?.window?.attributes = activity?.window?.attributes?.apply {
                                                    screenBrightness = newB
                                                }
                                            }
                                            hudValue = newB
                                            activeGestureHud = GestureHudType.BRIGHTNESS
                                        } else {
                                            // Volume (with HW+ / SW 200% boost via LoudnessEnhancer)
                                            runCatching {
                                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                                val isBoostSupported = currentDecoderState != DecoderMode.HW
                                                val totalScale = if (isBoostSupported) 2.0f else 1.0f
                                                val currentFraction = initialVolumeFraction + (deltaFraction * totalScale)
                                                val clampedFraction = if (currentFraction.isFinite()) currentFraction.coerceIn(0f, totalScale) else 1.0f
                                                player.volume = 1.0f
                                                if (clampedFraction <= 1.0f) {
                                                    val targetSysVol = (clampedFraction * maxVol).toInt().coerceIn(0, maxVol)
                                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetSysVol, 0)
                                                    EqualizerEngine.setTemporaryVolumeBoostMb(currentAudioSidState, 0)
                                                    hudValue = clampedFraction
                                                } else {
                                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, 0)
                                                    val boostMb = ((clampedFraction - 1.0f) * 1500f).toInt().coerceIn(0, 1500)
                                                    EqualizerEngine.setTemporaryVolumeBoostMb(currentAudioSidState, boostMb)
                                                    hudValue = clampedFraction
                                                }
                                                activeGestureHud = GestureHudType.VOLUME
                                            }
                                        }
                                    }
                                },
                                onDragEnd = {
                                    isDraggingGesture = false
                                    if (dragDirection == 1 && activeGestureHud == GestureHudType.SEEK) {
                                        performVideoSeek(player, seekTargetMs)
                                    }
                                    activeGestureHud = null
                                },
                                onDragCancel = {
                                    isDraggingGesture = false
                                    activeGestureHud = null
                                }
                            )
                        }
                    }
                    .pointerInput(isControlsLocked, exoPlayer) {
                        val player = exoPlayer ?: return@pointerInput
                        if (!isControlsLocked) {
                            detectTapGestures(
                                onPress = {
                                    var isBoosting = false
                                    val boostJob = coroutineScope.launch {
                                        delay(380)
                                        if (currentIsPlayingState && !isDraggingGesture && activeGestureHud == null && !isUserSeeking) {
                                            isBoosting = true
                                            isSpeedBoosting = true
                                            runCatching { player.setPlaybackSpeed(2.0f) }
                                        }
                                    }
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        boostJob.cancel()
                                        if (isBoosting || isSpeedBoosting) {
                                            isSpeedBoosting = false
                                            runCatching { player.setPlaybackSpeed(currentPlaybackSpeedState) }
                                        }
                                    }
                                },
                                onTap = {
                                    showControls = !showControls
                                },
                                onDoubleTap = { offset ->
                                    runCatching {
                                        val dur = currentDurationState
                                        val side = if (offset.x < size.width / 2) DoubleTapFeedbackType.REWIND else DoubleTapFeedbackType.FORWARD
                                        val now = System.currentTimeMillis()
                                        if (now - lastDoubleTapTimeMs < 900L && lastDoubleTapSide == side) {
                                            doubleTapAccumulatedSec += 10
                                        } else {
                                            doubleTapAccumulatedSec = 10
                                        }
                                        lastDoubleTapTimeMs = now
                                        lastDoubleTapSide = side

                                        val basePos = player.currentPosition.coerceAtLeast(0L)
                                        val rawTarget = if (side == DoubleTapFeedbackType.REWIND) {
                                            (basePos - 10_000L).coerceAtLeast(0L)
                                        } else {
                                            basePos + 10_000L
                                        }
                                        val target = if (dur > 0L) rawTarget.coerceIn(0L, dur) else rawTarget.coerceAtLeast(0L)
                                        performVideoSeek(player, target)
                                        doubleTapFeedback = side
                                    }
                                }
                            )
                        }
                    }
            )
        }

        // 2b. Non-blocking buffering spinner when seeking/buffering
        if (isVideoBuffering && errorMessage == null && activeGestureHud == null && !isInPipMode) {
            CircularProgressIndicator(
                color = VideoCoral,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
            )
        }

        // 3. Gesture HUD Overlays (Volume, Brightness, Seek, Double-Tap)
        if (!isInPipMode) {
            activeGestureHud?.let { hud ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    modifier = Modifier
                        .align(
                            when (hud) {
                                // Show indicator on the opposite side of the swipe so the hand never covers it
                                GestureHudType.BRIGHTNESS -> Alignment.CenterEnd
                                GestureHudType.VOLUME -> Alignment.CenterStart
                                GestureHudType.SEEK -> Alignment.Center
                            }
                        )
                        .padding(32.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        when (hud) {
                            GestureHudType.BRIGHTNESS -> {
                                Icon(Icons.Filled.BrightnessMedium, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("${(hudValue * 100).toInt()}%", color = PlayerOnDarkPrimary, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { hudValue },
                                    modifier = Modifier.width(100.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = Color(0xFFFFD54F),
                                    trackColor = Color.White.copy(alpha = 0.2f),
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                            }
                            GestureHudType.VOLUME -> {
                                val isBoosted = hudValue > 1.0f
                                val volColor = if (isBoosted) VideoCoral else Color(0xFF4FC3F7)
                                Icon(
                                    if (hudValue <= 0.02f) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = volColor,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                val volPercent = (hudValue * 100).toInt()
                                Text(
                                    if (isBoosted) "$volPercent% (Boost)" else "$volPercent%",
                                    color = if (isBoosted) VideoCoral else Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                val progressFrac = if (decoderMode != DecoderMode.HW) (hudValue / 2.0f).coerceIn(0f, 1f) else hudValue.coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { progressFrac },
                                    modifier = Modifier.width(100.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = volColor,
                                    trackColor = Color.White.copy(alpha = 0.2f),
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                            }
                            GestureHudType.SEEK -> {
                                val deltaSec = seekDeltaMs / 1000
                                val sign = if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"
                                Text("[$sign]", color = VideoCoral, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("${formatMediaDuration(seekTargetMs)} / ${formatMediaDuration(durationMs)}", color = PlayerOnDarkPrimary, fontWeight = FontWeight.Medium)
                                Spacer(modifier = Modifier.height(8.dp))
                                val prog = if (durationMs > 0L) (seekTargetMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                                LinearProgressIndicator(
                                    progress = { prog },
                                    modifier = Modifier.width(160.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = VideoCoral,
                                    trackColor = Color.White.copy(alpha = 0.2f),
                                    gapSize = 0.dp,
                                    drawStopIndicator = {}
                                )
                            }
                        }
                    }
                }
            }

            // Double-Tap Skip Feedback Ripple
            doubleTapFeedback?.let { fb ->
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(if (fb == DoubleTapFeedbackType.REWIND) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(48.dp)
                        .size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (fb == DoubleTapFeedbackType.REWIND) Icons.Filled.Replay10 else Icons.Filled.Forward10,
                                contentDescription = null,
                                tint = PlayerOnDarkPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                if (fb == DoubleTapFeedbackType.REWIND) "-${doubleTapAccumulatedSec}s" else "+${doubleTapAccumulatedSec}s",
                                color = PlayerOnDarkPrimary,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            // Aspect Ratio / Status Toast Banner
            aspectToastMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.8f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 70.dp)
                ) {
                    Text(
                        text = msg,
                        color = PlayerOnDarkPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // 2.0X Speed Boost Floating Indicator
            if (isSpeedBoosting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 28.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.Black.copy(alpha = 0.85f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, VideoCoral.copy(alpha = 0.8f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Speed, contentDescription = null, tint = VideoCoral, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "2.0X SPEED >>",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
                                color = PlayerOnDarkPrimary
                            )
                        }
                    }
                }
            }

            // 4. Floating Unlock Button (When Locked)
            AnimatedVisibility(
                visible = isControlsLocked && showUnlockButton,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp)
            ) {
                FilledIconButton(
                    onClick = {
                        isControlsLocked = false
                        showUnlockButton = false
                        showControls = true
                    },
                    modifier = Modifier.size(56.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = VideoCoral,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Filled.LockOpen, contentDescription = "Unlock Controls", modifier = Modifier.size(28.dp))
                }
            }
        }

        // 5. Full On-Screen Controls Overlay (Hidden in PiP, Locked, or Error)
        val isCompactHeight = configuration.screenHeightDp < 450
        val isNarrowWidth = configuration.screenWidthDp < 600
        AnimatedVisibility(
            visible = !isInPipMode && errorMessage == null && !isControlsLocked && showControls,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                // Top Overlay Bar: Single row on wide screens, two-row layout on narrow/portrait screens
                val decoderBadge: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClickLabel = "Decoder mode ${decoderMode.code}") {
                                showHwInfoDialog = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = when (decoderMode) {
                                DecoderMode.HW -> Color.White.copy(alpha = 0.2f)
                                DecoderMode.HW_PLUS -> VideoCoral.copy(alpha = 0.85f)
                                DecoderMode.SW -> Color(0xFF7E57C2)
                            }
                        ) {
                            Text(
                                text = decoderMode.code,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PlayerOnDarkPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                val topActionIcons: @Composable () -> Unit = {
                    // Queue / Playlist Icon
                    IconButton(onClick = { showPlaylistSheet = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = "Playlist Queue",
                            tint = PlayerOnDarkPrimary
                        )
                    }

                    // Audio Track Selector
                    IconButton(onClick = { showAudioTrackDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.Audiotrack,
                            contentDescription = "Audio Tracks",
                            tint = PlayerOnDarkPrimary
                        )
                    }

                    // Subtitles Selector
                    IconButton(onClick = { showSubtitleSheet = true }) {
                        Icon(
                            imageVector = Icons.Filled.Subtitles,
                            contentDescription = "Subtitles",
                            tint = PlayerOnDarkPrimary
                        )
                    }

                    // Studio Equalizer & Audio FX
                    IconButton(onClick = { showEqualizerSheet = true }) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = "Studio Equalizer & DSP",
                            tint = PlayerOnDarkPrimary
                        )
                    }

                    // Cast the current video to a TV (opens a device picker when none is connected)
                    CastToTvButton(
                        file = file,
                        containerColor = Color(0xFF1E1E24).copy(alpha = videoSurfaceAlpha),
                        onCastStarted = {
                            exoPlayer?.pause()
                            exoPlayer?.playWhenReady = false
                            wasPlaying = false
                            isPlaying = false
                        },
                        onDialogVisibilityChange = { open ->
                            isCastDialogOpen = open
                            if (open) showControls = true
                        }
                    )
                }

                val titleBlock: @Composable (Modifier) -> Unit = { rowModifier ->
                    Row(
                        modifier = rowModifier,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onDismiss?.invoke() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = PlayerOnDarkPrimary
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = PlayerOnDarkPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${file.extension.uppercase()} • ${file.formattedSize}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.LightGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = if (isCompactHeight) 2.dp else 6.dp)
                ) {
                    if (isNarrowWidth) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            titleBlock(Modifier.weight(1f).padding(end = 6.dp))
                            decoderBadge()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = if (isCompactHeight) 0.dp else 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            topActionIcons()
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            titleBlock(Modifier.weight(1f).padding(end = 6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                decoderBadge()
                                topActionIcons()
                            }
                        }
                    }
                }

                // Center Play / Pause & Prev / Next Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompactHeight) 22.dp else 28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Skip Previous Video (|<<)
                    FilledTonalIconButton(
                        onClick = {
                            val player = exoPlayer ?: return@FilledTonalIconButton
                            val curIdx = playlist.indexOfFirst { it.matchesMedia(file) }
                            val canStepPrevFromPlaylist = curIdx > 0 && onSelectMedia != null
                            if (player.currentPosition > 3000L) {
                                player.seekTo(0L)
                                currentPositionMs = 0L
                                player.play()
                            } else if (hasPrevious && onPrevious != null) {
                                onPrevious()
                            } else if (canStepPrevFromPlaylist) {
                                onSelectMedia?.invoke(playlist[curIdx - 1])
                            } else {
                                player.seekTo(0L)
                                currentPositionMs = 0L
                                player.play()
                            }
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.6f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(if (isCompactHeight) 44.dp else 50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "Previous Video",
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    // Main Center Play / Pause
                    FilledIconButton(
                        onClick = {
                            val player = exoPlayer ?: return@FilledIconButton
                            if (isPlaying) {
                                pendingAutoPlayOnReady = false
                                wasPlaying = false
                                player.pause()
                            } else {
                                if (durationMs > 0L && currentPositionMs >= durationMs) {
                                    player.seekTo(0L)
                                    currentPositionMs = 0L
                                }
                                pendingAutoPlayOnReady = true
                                wasPlaying = true
                                player.play()
                            }
                        },
                        modifier = Modifier
                            .size(if (isCompactHeight) 64.dp else 76.dp)
                            .testTag("video_play_pause_button"),
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = VideoCoral,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(if (isCompactHeight) 38.dp else 46.dp)
                        )
                    }

                    // Skip Next Video (>>|)
                    FilledTonalIconButton(
                        onClick = {
                            val player = exoPlayer ?: return@FilledTonalIconButton
                            val curIdx = playlist.indexOfFirst { it.matchesMedia(file) }
                            val canStepNextFromPlaylist = curIdx in 0 until (playlist.size - 1) && onSelectMedia != null
                            if (hasNext && onNext != null) {
                                onNext()
                            } else if (canStepNextFromPlaylist) {
                                onSelectMedia?.invoke(playlist[curIdx + 1])
                            } else {
                                player.seekTo(0L)
                                currentPositionMs = 0L
                                player.play()
                            }
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.6f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(if (isCompactHeight) 44.dp else 50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "Next Video",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Bottom Controls: Seek preview pill, Time & Speed row, Progressive Seek Bar, Bottom Actions row
                val displayedPositionMs = if (isUserSeeking && durationMs > 0L) {
                    (seekFraction.coerceIn(0f, 1f) * durationMs).toLong()
                } else {
                    currentPositionMs
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 14.dp, vertical = if (isCompactHeight) 2.dp else 6.dp)
                        .padding(bottom = if (isCompactHeight) 4.dp else 10.dp)
                ) {
                    if (isUserSeeking && durationMs > 0L) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.8f),
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 6.dp)
                        ) {
                            Text(
                                text = "${formatMediaDuration(displayedPositionMs)} / ${formatMediaDuration(durationMs)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = VideoCoral,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Time Label (Left) and Speed / Rotate Buttons (Right)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatMediaDuration(displayedPositionMs)} / ${formatMediaDuration(durationMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PlayerOnDarkPrimary
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Speed Chip Dropdown
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.White.copy(alpha = 0.2f),
                                    modifier = Modifier.clickable { showSpeedMenu = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(14.dp), tint = PlayerOnDarkPrimary)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(text = "${playbackSpeed}x", style = MaterialTheme.typography.labelSmall, color = PlayerOnDarkPrimary, fontWeight = FontWeight.Bold)
                                    }
                                }

                                val videoFollowGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
                                val speedMenuBg = (if (videoFollowGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF1E1E24))
                                    .copy(alpha = if (videoFollowGlobal) maxOf(videoSurfaceAlpha, 0.94f) else videoSurfaceAlpha)
                                val speedMenuFg = if (videoFollowGlobal) MaterialTheme.colorScheme.onSurface else PlayerOnDarkPrimary
                                DropdownMenu(
                                    expanded = showSpeedMenu,
                                    onDismissRequest = { showSpeedMenu = false },
                                    containerColor = speedMenuBg
                                ) {
                                    listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                                        val isCurrentSpeed = playbackSpeed == speed
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "${speed}x",
                                                    color = if (isCurrentSpeed) VideoCoral else speedMenuFg,
                                                    fontWeight = if (isCurrentSpeed) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                playbackSpeed = speed
                                                exoPlayer?.setPlaybackSpeed(speed)
                                                showSpeedMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Rotate Screen Button (Portrait <-> Sensor Landscape)
                            IconButton(
                                onClick = {
                                    val isLand = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                                    activity?.requestedOrientation = if (isLand) {
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ScreenRotation,
                                    contentDescription = "Rotate Screen",
                                    tint = PlayerOnDarkPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 2.dp else 4.dp))

                    // Progressive Seek Bar (Progress + Buffer Visualization)
                    val progressFraction = if (durationMs > 0L) {
                        if (isUserSeeking) seekFraction.coerceIn(0f, 1f)
                        else (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val bufferFraction = if (durationMs > 0L) (bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(
                            progress = { bufferFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = Color.White.copy(alpha = 0.45f),
                            trackColor = Color.White.copy(alpha = 0.2f),
                            gapSize = 0.dp,
                            drawStopIndicator = {}
                        )

                        Slider(
                            value = progressFraction,
                            onValueChange = { frac ->
                                isUserSeeking = true
                                seekFraction = frac.coerceIn(0f, 1f)
                            },
                            onValueChangeFinished = {
                                val targetMs = (seekFraction.coerceIn(0f, 1f) * durationMs).toLong().coerceIn(0L, durationMs)
                                exoPlayer?.let { performVideoSeek(it, targetMs) }
                                isUserSeeking = false
                            },
                            enabled = isPrepared && durationMs > 0L,
                            colors = SliderDefaults.colors(
                                thumbColor = VideoCoral,
                                activeTrackColor = VideoCoral,
                                inactiveTrackColor = Color.Transparent
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("video_seek_slider")
                        )
                    }

                    // Bottom Row Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Lock Button
                        IconButton(
                            onClick = {
                                isControlsLocked = true
                                showControls = false
                                showUnlockButton = true
                                unlockButtonPingNonce++
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Lock Controls",
                                tint = PlayerOnDarkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 2. Aspect Ratio Button (Fit, Crop/Zoom, Stretch)
                        IconButton(
                            onClick = {
                                currentResizeModeIndex = (currentResizeModeIndex + 1) % resizeModes.size
                                aspectToastMessage = resizeModes[currentResizeModeIndex].second
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AspectRatio,
                                contentDescription = "Aspect Ratio",
                                tint = PlayerOnDarkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 3. Picture-in-Picture (PiP)
                        IconButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                                    runCatching {
                                        showControls = false
                                        val pipBuilder = PictureInPictureParams.Builder()
                                        val videoSize = exoPlayer?.videoSize
                                        if (videoSize != null && videoSize.width > 0 && videoSize.height > 0) {
                                            val rational = android.util.Rational(videoSize.width, videoSize.height)
                                            if (rational.toFloat() in 0.41841f..2.39f) {
                                                pipBuilder.setAspectRatio(rational)
                                            }
                                        }
                                        activity.enterPictureInPictureMode(pipBuilder.build())
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureInPictureAlt,
                                contentDescription = "Picture in Picture",
                                tint = PlayerOnDarkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 4. Headphones (Play as Audio)
                        IconButton(
                            onClick = {
                                isAudioOnlyMode = !isAudioOnlyMode
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Headphones,
                                contentDescription = "Play as Audio",
                                tint = if (isAudioOnlyMode) VideoCoral else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 5. Repeat / Play All Mode
                        IconButton(
                            onClick = {
                                playMode = when (playMode) {
                                    VideoPlayMode.PLAY_ALL -> VideoPlayMode.REPEAT_ONE
                                    VideoPlayMode.REPEAT_ONE -> VideoPlayMode.REPEAT_OFF
                                    VideoPlayMode.REPEAT_OFF -> VideoPlayMode.PLAY_ALL
                                }
                                exoPlayer?.repeatMode = if (playMode == VideoPlayMode.REPEAT_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                                aspectToastMessage = when (playMode) {
                                    VideoPlayMode.PLAY_ALL -> "Play All"
                                    VideoPlayMode.REPEAT_ONE -> "Repeat One"
                                    VideoPlayMode.REPEAT_OFF -> "Repeat Off"
                                }
                            }
                        ) {
                            Icon(
                                imageVector = when (playMode) {
                                    VideoPlayMode.PLAY_ALL -> Icons.AutoMirrored.Filled.PlaylistPlay
                                    VideoPlayMode.REPEAT_ONE -> Icons.Filled.RepeatOne
                                    VideoPlayMode.REPEAT_OFF -> Icons.Filled.Repeat
                                },
                                contentDescription = "Play Mode",
                                tint = if (playMode != VideoPlayMode.REPEAT_OFF) VideoCoral else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // 6. More Options (3-dots menu containing Open With)
                        if (onOpenExternal != null) {
                            Box {
                                IconButton(
                                    onClick = { showVideoMoreMenu = true },
                                    modifier = Modifier.testTag("video_more_options_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreVert,
                                        contentDescription = "More Options",
                                        tint = PlayerOnDarkPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                val videoFollowGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
                                val moreMenuBg = (if (videoFollowGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF1E1E24))
                                    .copy(alpha = if (videoFollowGlobal) maxOf(videoSurfaceAlpha, 0.94f) else videoSurfaceAlpha)
                                val moreMenuFg = if (videoFollowGlobal) MaterialTheme.colorScheme.onSurface else PlayerOnDarkPrimary
                                DropdownMenu(
                                    expanded = showVideoMoreMenu,
                                    onDismissRequest = { showVideoMoreMenu = false },
                                    containerColor = moreMenuBg
                                ) {
                                    if (onPlayerSheetTransparencyChange != null) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    "Sheet Transparency: ${PlayerUiTuning.transparencyLabel(translucentQueueSheets, playerSheetTransparency)}",
                                                    color = moreMenuFg
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Tune,
                                                    contentDescription = null,
                                                    tint = VideoCoral
                                                )
                                            },
                                            onClick = {
                                                onPlayerSheetTransparencyChange(
                                                    PlayerUiTuning.nextTransparencyPreset(translucentQueueSheets, playerSheetTransparency)
                                                )
                                            }
                                        )
                                    }
                                    if (onOpenAs != null) {
                                        DropdownMenuItem(
                                            text = { Text("Open as...", color = moreMenuFg) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = null,
                                                    tint = moreMenuFg
                                                )
                                            },
                                            onClick = {
                                                showVideoMoreMenu = false
                                                onOpenAs(file)
                                            }
                                        )
                                    }
                                    if (onOpenProperties != null) {
                                        DropdownMenuItem(
                                            text = { Text("Properties", color = moreMenuFg) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Info,
                                                    contentDescription = null,
                                                    tint = moreMenuFg
                                                )
                                            },
                                            onClick = {
                                                showVideoMoreMenu = false
                                                onOpenProperties(file)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Open With...", color = moreMenuFg) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = null,
                                                tint = moreMenuFg
                                            )
                                        },
                                        onClick = {
                                            showVideoMoreMenu = false
                                            onOpenExternal()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Playback Error Overlay (Keeps PlayerView mounted underneath for instant retry/fallback)
        if (errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
            ) {
                if (onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .align(Alignment.TopStart)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = PlayerOnDarkPrimary
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = VideoCoral,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Playback Error",
                        color = PlayerOnDarkPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage ?: "Unable to play video",
                        color = Color.LightGray,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val player = exoPlayer ?: return@Button
                                errorMessage = null
                                isAudioErrorState = false
                                triedDecoderModes = emptySet()
                                isPrepared = false
                                val resumePos = currentPositionMs.coerceAtLeast(0L)
                                pendingRestorePositionMs = resumePos
                                wasPlaying = true
                                pendingAutoPlayOnReady = true
                                val item = baseMediaItemWithoutSubtitle ?: MediaItem.fromUri(resolveMediaUri(file))
                                runCatching {
                                    player.stop()
                                    if (resumePos > 0L) player.setMediaItem(item, resumePos)
                                    else player.setMediaItem(item, true)
                                    player.playWhenReady = true
                                    player.prepare()
                                    player.play()
                                }.onFailure { e ->
                                    errorMessage = e.localizedMessage ?: "Retry failed"
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = VideoCoral)
                        ) {
                            Text("Retry")
                        }
                        if (decoderMode != DecoderMode.HW_PLUS) {
                            OutlinedButton(
                                onClick = {
                                    errorMessage = null
                                    isAudioErrorState = false
                                    pendingRestorePositionMs = currentPositionMs.coerceAtLeast(0L)
                                    wasPlaying = true
                                    pendingAutoPlayOnReady = true
                                    decoderMode = DecoderMode.HW_PLUS
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Text("Try HW+")
                            }
                        }
                        if (decoderMode != DecoderMode.SW) {
                            OutlinedButton(
                                onClick = {
                                    errorMessage = null
                                    isAudioErrorState = false
                                    pendingRestorePositionMs = currentPositionMs.coerceAtLeast(0L)
                                    wasPlaying = true
                                    pendingAutoPlayOnReady = true
                                    decoderMode = DecoderMode.SW
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Text("Try SW")
                            }
                        }
                    }
                    if (isAudioErrorState || onOpenExternal != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isAudioErrorState) {
                                OutlinedButton(
                                    onClick = {
                                        val player = exoPlayer ?: return@OutlinedButton
                                        errorMessage = null
                                        isAudioErrorState = false
                                        val resumePos = currentPositionMs.coerceAtLeast(0L)
                                        pendingRestorePositionMs = resumePos
                                        wasPlaying = true
                                        pendingAutoPlayOnReady = true
                                        val item = baseMediaItemWithoutSubtitle ?: MediaItem.fromUri(resolveMediaUri(file))
                                        runCatching {
                                            player.stop()
                                            player.trackSelectionParameters = player.trackSelectionParameters
                                                .buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                                                .build()
                                            if (resumePos > 0L) player.setMediaItem(item, resumePos)
                                            else player.setMediaItem(item, true)
                                            player.playWhenReady = true
                                            player.prepare()
                                            player.play()
                                            aspectToastMessage = "Playing muted (audio track disabled)"
                                        }.onFailure { e ->
                                            errorMessage = e.localizedMessage ?: "Muted playback failed"
                                        }
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) {
                                    Text("Play Muted")
                                }
                            }
                            if (onOpenExternal != null) {
                                OutlinedButton(
                                    onClick = onOpenExternal,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                                ) {
                                    Text("Open in External Player")
                                }
                            }
                        }
                    }
                    if ((hasPrevious && onPrevious != null) || (hasNext && onNext != null)) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (hasPrevious && onPrevious != null) {
                                TextButton(onClick = onPrevious) {
                                    Text("Previous Video", color = Color.LightGray)
                                }
                            }
                            if (hasNext && onNext != null) {
                                TextButton(onClick = onNext) {
                                    Text("Next Video", color = Color.LightGray)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Subtitles Modal Bottom Sheet ---
    val activePlayer = exoPlayer
    if (showSubtitleSheet && activePlayer != null && !isInPipMode) {
        VideoSubtitleSheet(
            file = file,
            exoPlayer = activePlayer,
            currentTracks = currentTracksSnapshot,
            translucent = translucentQueueSheets,
            transparency = playerSheetTransparency,
            onTransparencyChange = onPlayerSheetTransparencyChange,
            onAttachingSubtitle = {
                pendingSubtitleAttach = true
                subtitlePolicyAppliedForFileKey = file.uriOrPath
            },
            onSubtitleSelectionChanged = { enabled, preferredLang ->
                subtitlePolicyAppliedForFileKey = file.uriOrPath
                if (persistSubtitleState) {
                    sessionSubtitleEnabled = enabled
                    if (!preferredLang.isNullOrBlank()) {
                        sessionPreferredSubtitleLang = preferredLang
                    }
                }
                onSubtitlePreferenceChanged?.invoke(enabled, preferredLang)
            },
            onPickSubtitleFile = {
                subtitleFilePicker.launch(arrayOf("*/*"))
            },
            onDismiss = { showSubtitleSheet = false }
        )
    }

    // --- Playlist / Queue Modal Bottom Sheet ---
    if (showPlaylistSheet && !isInPipMode) {
        VideoPlaylistSheet(
            playlist = if (playlist.isNotEmpty()) playlist else listOf(file),
            currentFile = file,
            playMode = playMode,
            translucent = translucentQueueSheets,
            transparency = playerSheetTransparency,
            onTogglePlayMode = { newMode ->
                playMode = newMode
                exoPlayer?.repeatMode = if (newMode == VideoPlayMode.REPEAT_ONE) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            },
            onSelect = { selected ->
                showPlaylistSheet = false
                onSelectMedia?.invoke(selected)
            },
            onDismiss = { showPlaylistSheet = false }
        )
    }

    // --- Audio Track Selector Dialog ---
    if (showAudioTrackDialog && activePlayer != null && !isInPipMode) {
        AudioTrackSelectorDialog(
            exoPlayer = activePlayer,
            currentTracks = currentTracksSnapshot,
            translucent = translucentQueueSheets,
            transparency = playerSheetTransparency,
            onDismiss = { showAudioTrackDialog = false }
        )
    }

    // --- Decoder Selector Dialog (HW, HW+, SW) ---
    if (showHwInfoDialog && activePlayer != null && !isInPipMode) {
        VideoDecoderSelectorDialog(
            currentMode = decoderMode,
            onSelectMode = { newMode ->
                if (newMode != decoderMode) {
                    val pos = activePlayer.currentPosition.coerceAtLeast(0L)
                    errorMessage = null
                    isAudioErrorState = false
                    currentPositionMs = pos
                    pendingRestorePositionMs = pos
                    wasPlaying = true
                    pendingAutoPlayOnReady = true
                    decoderMode = newMode
                    aspectToastMessage = "Decoder: ${newMode.code}"
                }
            },
            exoPlayer = activePlayer,
            file = file,
            translucent = translucentQueueSheets,
            transparency = playerSheetTransparency,
            onDismiss = { showHwInfoDialog = false }
        )
    }

    // --- Studio Equalizer Sheet for Video ---
    if (showEqualizerSheet && !isInPipMode) {
        EqualizerStudioSheet(
            onDismiss = { showEqualizerSheet = false },
            translucent = translucentQueueSheets,
            transparency = playerSheetTransparency
        )
    }
    }
}

/**
 * Subtitle Bottom Sheet with Embedded Tracks, Local Subtitles (.srt/.vtt/.ass), and Online Search & Download.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoSubtitleSheet(
    file: FileReference,
    exoPlayer: ExoPlayer,
    currentTracks: Tracks,
    translucent: Boolean = true,
    transparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY,
    onTransparencyChange: ((Float) -> Unit)? = null,
    onAttachingSubtitle: () -> Unit,
    onSubtitleSelectionChanged: (enabled: Boolean, preferredLanguage: String?) -> Unit = { _, _ -> },
    onPickSubtitleFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember {
        mutableStateOf(
            file.displayName.substringBeforeLast('.', file.displayName)
                .replace(Regex("""(?i)\b(1080p|720p|480p|2160p|4k|bluray|web-dl|webrip|brrip|x264|x265|hevc|h264|aac|ac3|dts|hdrip|yify|yts)\b"""), "")
                .replace(Regex("""[._\-\[\]()]"""), " ")
                .trim()
        )
    }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<OnlineSubtitleItem>>(emptyList()) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    var downloadingUrl by remember { mutableStateOf<String?>(null) }

    val localSubtitles by produceState(initialValue = emptyList<File>(), key1 = file.uriOrPath) {
        value = withContext(Dispatchers.IO) {
            SubtitleManager.findMatchingLocalSubtitles(file)
        }
    }

    val effectiveTracks = if (currentTracks != Tracks.EMPTY) currentTracks else exoPlayer.currentTracks
    val isTextDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

    // Query embedded subtitle tracks from live Tracks snapshot
    val embeddedTracks = remember(effectiveTracks) {
        val tracksList = mutableListOf<Triple<String, Boolean, () -> Unit>>()
        val trackGroups = effectiveTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        for (group in trackGroups) {
            val mg = group.mediaTrackGroup
            for (i in 0 until mg.length) {
                val format = mg.getFormat(i)
                val label = format.label?.takeIf { it.isNotBlank() }
                    ?: (format.language?.takeIf { it.isNotBlank() }?.let { "Track ${i + 1} ($it)" } ?: "Track ${i + 1}")
                val isSelected = group.isTrackSelected(i)
                val preferredTag = format.language?.takeIf { it.isNotBlank() } ?: label
                tracksList.add(Triple(label, isSelected) {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(mg, i))
                        .build()
                    onSubtitleSelectionChanged(true, preferredTag)
                })
            }
        }
        tracksList
    }
    val noTrackSelected = isTextDisabled || embeddedTracks.none { it.second }

    val subSurfaceAlpha = PlayerUiTuning.surfaceAlpha(translucent, transparency)
    val subScrimAlpha = PlayerUiTuning.scrimAlpha(translucent, transparency)
    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val subFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else PlayerOnDarkPrimary
    val subMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray
    val resolvedSubAlpha = if (followGlobal) maxOf(subSurfaceAlpha, 0.94f) else subSurfaceAlpha
    val subContainer = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF1E1E24)).copy(alpha = resolvedSubAlpha)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = subContainer,
        scrimColor = Color.Black.copy(alpha = subScrimAlpha)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Subtitles",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = subFg
                    )
                    if (onTransparencyChange != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHighest else Color.White.copy(alpha = 0.10f),
                            modifier = Modifier.clickable {
                                onTransparencyChange(PlayerUiTuning.nextTransparencyPreset(translucent, transparency))
                            }
                        ) {
                            Text(
                                text = PlayerUiTuning.transparencyLabel(translucent, transparency),
                                style = MaterialTheme.typography.labelSmall,
                                color = subFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = subFg)
                }
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = VideoCoral
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Local & Embedded", color = if (selectedTab == 0) VideoCoral else subMuted) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Online Search", color = if (selectedTab == 1) VideoCoral else subMuted) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab == 0) {
                // Embedded & Local Subtitles
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Actions",
                        style = MaterialTheme.typography.labelMedium,
                        color = VideoCoral,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .build()
                                onSubtitleSelectionChanged(false, null)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = subMuted, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            "Disable Subtitles (Off)",
                            color = if (noTrackSelected) VideoCoral else subFg,
                            fontWeight = if (noTrackSelected) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (noTrackSelected) {
                            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = VideoCoral, modifier = Modifier.size(18.dp))
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onPickSubtitleFile()
                            }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = VideoCoral, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Pick Subtitle from Storage (.srt, .vtt, .ass)", color = subFg, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (embeddedTracks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Embedded Subtitle Tracks (${embeddedTracks.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = VideoCoral,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        embeddedTracks.forEach { (label, isSelected, onSelect) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelect()
                                        onDismiss()
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Subtitles,
                                    contentDescription = null,
                                    tint = if (isSelected) VideoCoral else subMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    label,
                                    color = if (isSelected) VideoCoral else subFg,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = VideoCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    if (localSubtitles.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Auto-Detected in Folder (${localSubtitles.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = VideoCoral,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                        localSubtitles.forEach { subFile ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSubtitleSelectionChanged(true, null)
                                        SubtitleManager.attachSubtitleToPlayer(
                                            exoPlayer = exoPlayer,
                                            subUri = Uri.fromFile(subFile),
                                            subName = subFile.name,
                                            onAttaching = onAttachingSubtitle
                                        )
                                        onDismiss()
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.FileDownload, contentDescription = null, tint = subMuted, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(subFile.name, color = subFg, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            } else {
                // Online Subtitle Search Tab
                val performSearch: () -> Unit = {
                    if (searchQuery.isNotBlank()) {
                        isSearching = true
                        searchMessage = null
                        coroutineScope.launch {
                            val results = SubtitleManager.searchOnlineSubtitles(searchQuery)
                            searchResults = results
                            isSearching = false
                            if (results.isEmpty()) {
                                searchMessage = "No subtitles found. Try a different title."
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Movie / Video Name", color = subMuted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = subFg,
                            unfocusedTextColor = subFg,
                            focusedBorderColor = VideoCoral,
                            unfocusedBorderColor = if (followGlobal) MaterialTheme.colorScheme.outline else Color.Gray
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { performSearch() }),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { performSearch() }
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Search", tint = VideoCoral)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (isSearching) {
                    Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = VideoCoral)
                    }
                } else if (searchMessage != null) {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        Text(searchMessage!!, color = subMuted, textAlign = TextAlign.Center)
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        searchResults.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(sub.title, color = subFg, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${sub.language} • ${sub.format.uppercase()}", color = subMuted, style = MaterialTheme.typography.labelSmall)
                                }

                                if (downloadingUrl == sub.downloadUrl) {
                                    CircularProgressIndicator(color = VideoCoral, modifier = Modifier.size(24.dp))
                                } else {
                                    FilledTonalIconButton(
                                        onClick = {
                                            downloadingUrl = sub.downloadUrl
                                            coroutineScope.launch {
                                                val downloaded = SubtitleManager.downloadSubtitle(context, sub.downloadUrl, sub.title)
                                                downloadingUrl = null
                                                if (downloaded != null) {
                                                    onSubtitleSelectionChanged(true, sub.language.takeIf { it.isNotBlank() })
                                                    SubtitleManager.attachSubtitleToPlayer(
                                                        exoPlayer = exoPlayer,
                                                        subUri = Uri.fromFile(downloaded),
                                                        subLanguage = sub.language,
                                                        subName = sub.title,
                                                        onAttaching = onAttachingSubtitle
                                                    )
                                                    onDismiss()
                                                } else {
                                                    searchMessage = "Failed to download valid subtitle file."
                                                }
                                            }
                                        },
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = VideoCoral.copy(alpha = 0.2f),
                                            contentColor = VideoCoral
                                        ),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Filled.CloudDownload, contentDescription = "Download Subtitle", modifier = Modifier.size(20.dp))
                                    }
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
}

/**
 * Queue / Playlist Bottom Sheet with "Play All" switch and selectable video items.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPlaylistSheet(
    playlist: List<FileReference>,
    currentFile: FileReference,
    playMode: VideoPlayMode,
    translucent: Boolean = true,
    transparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY,
    onTogglePlayMode: (VideoPlayMode) -> Unit,
    onSelect: (FileReference) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetContainerColor = Color(0xFF1A1A22).copy(alpha = PlayerUiTuning.surfaceAlpha(translucent, transparency))
    val sheetScrimColor = Color.Black.copy(alpha = PlayerUiTuning.scrimAlpha(translucent, transparency))
    val videoListState = rememberLazyListState()
    val currentVideoIdx = remember(playlist, currentFile.uriOrPath) {
        playlist.indexOfFirst { it.matchesMedia(currentFile) }.coerceAtLeast(0)
    }
    LaunchedEffect(currentVideoIdx, playlist.size) {
        if (playlist.isNotEmpty() && currentVideoIdx in playlist.indices) {
            runCatching { videoListState.scrollToItem((currentVideoIdx - 1).coerceAtLeast(0)) }
        }
    }
    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val plAlpha = PlayerUiTuning.surfaceAlpha(translucent, transparency)
    val plContainer = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF1A1A22))
        .copy(alpha = if (followGlobal) maxOf(plAlpha, 0.94f) else plAlpha)
    val plFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else PlayerOnDarkPrimary
    val plMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = plContainer,
        scrimColor = sheetScrimColor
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
                Column {
                    Text(
                        text = "Playlist Queue",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = plFg
                    )
                    Text(
                        text = "${com.example.core.model.formatPlural(playlist.size, "video")} in folder",
                        style = MaterialTheme.typography.labelSmall,
                        color = plMuted
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Play All", color = plFg, style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = playMode == VideoPlayMode.PLAY_ALL,
                        onCheckedChange = { checked ->
                            onTogglePlayMode(if (checked) VideoPlayMode.PLAY_ALL else VideoPlayMode.REPEAT_OFF)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = VideoCoral,
                            checkedTrackColor = VideoCoral.copy(alpha = 0.4f)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                state = videoListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
            ) {
                itemsIndexed(playlist) { idx, item ->
                    val isCurrent = item.uriOrPath == currentFile.uriOrPath
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrent) VideoCoral.copy(alpha = 0.18f) else Color.Transparent,
                        border = if (isCurrent) androidx.compose.foundation.BorderStroke(1.dp, VideoCoral) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item) }
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Issue #12: Compact video thumbnail preview with preserved queue index badge
                            Box(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                VideoThumbnailBadge(
                                    file = item,
                                    size = 56.dp,
                                    fallbackTint = if (isCurrent) VideoCoral else VideoCoral.copy(alpha = 0.8f),
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isCurrent) VideoCoral else Color.Black.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(2.dp)
                                ) {
                                    if (isCurrent) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = null,
                                            tint = PlayerOnDarkPrimary,
                                            modifier = Modifier.padding(1.dp).size(12.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "${idx + 1}",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    color = if (isCurrent) VideoCoral else plFg,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.extension.uppercase()} • ${item.formattedSize}",
                                    color = plMuted,
                                    style = MaterialTheme.typography.labelSmall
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

/**
 * Audio Track Switcher Dialog for multi-stream audio videos.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun AudioTrackSelectorDialog(
    exoPlayer: ExoPlayer,
    currentTracks: Tracks,
    translucent: Boolean = true,
    transparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY,
    onDismiss: () -> Unit
) {
    val effectiveTracks = if (currentTracks != Tracks.EMPTY) currentTracks else exoPlayer.currentTracks
    val isAudioDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO)
    val audioTracks = remember(effectiveTracks, isAudioDisabled) {
        val tracksList = mutableListOf<Triple<String, Boolean, () -> Unit>>()
        val audioGroups = effectiveTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        for (group in audioGroups) {
            val mg = group.mediaTrackGroup
            for (i in 0 until mg.length) {
                val format = mg.getFormat(i)
                val label = format.label?.takeIf { it.isNotBlank() }
                    ?: (format.language?.takeIf { it.isNotBlank() }?.let { "Audio ($it)" } ?: "Audio Track ${i + 1}")
                val details = listOfNotNull(
                    format.sampleMimeType?.substringAfter('/'),
                    if (format.channelCount > 0) "${format.channelCount}ch" else null
                ).joinToString(" • ")
                val fullText = if (details.isNotBlank()) "$label ($details)" else label
                val isSelected = !isAudioDisabled && group.isTrackSelected(i)

                tracksList.add(Triple(fullText, isSelected) {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                        .setOverrideForType(TrackSelectionOverride(mg, i))
                        .build()
                })
            }
        }
        tracksList
    }

    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val dlgFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else PlayerOnDarkPrimary
    val dlgMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray
    val dlgContainer = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF22222A))
        .copy(alpha = if (followGlobal) 1f else PlayerUiTuning.surfaceAlpha(translucent, transparency))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Audio Tracks", fontWeight = FontWeight.Bold, color = dlgFg)
        },
        text = {
            Column {
                TextButton(
                    onClick = {
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                            .build()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeMute,
                            contentDescription = null,
                            tint = if (isAudioDisabled) VideoCoral else dlgMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "Disable Audio (Mute)",
                            color = if (isAudioDisabled) VideoCoral else dlgFg,
                            fontWeight = if (isAudioDisabled) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAudioDisabled) {
                            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = VideoCoral, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (audioTracks.isEmpty()) {
                    Text(
                        "Default audio stream active.",
                        color = dlgMuted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                } else {
                    audioTracks.forEach { (label, isSelected, onSelect) ->
                        TextButton(
                            onClick = {
                                onSelect()
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Audiotrack,
                                    contentDescription = null,
                                    tint = if (isSelected) VideoCoral else dlgMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    label,
                                    color = if (isSelected) VideoCoral else dlgFg,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected", tint = VideoCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = VideoCoral)
            }
        },
        containerColor = dlgContainer
    )
    }
}

/**
 * Decoder Selection & Hardware Acceleration Information Dialog (HW, HW+, SW).
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoDecoderSelectorDialog(
    currentMode: DecoderMode,
    onSelectMode: (DecoderMode) -> Unit,
    exoPlayer: ExoPlayer,
    file: FileReference,
    translucent: Boolean = true,
    transparency: Float = PlayerUiTuning.DEFAULT_TRANSPARENCY,
    onDismiss: () -> Unit
) {
    val videoFormat = exoPlayer.videoFormat
    val resText = if (videoFormat != null && videoFormat.width > 0 && videoFormat.height > 0) {
        "${videoFormat.width} x ${videoFormat.height}"
    } else "Native"
    val fpsText = if (videoFormat != null && videoFormat.frameRate > 0f) {
        "${videoFormat.frameRate.toInt()} fps"
    } else "Auto"
    val codecText = videoFormat?.sampleMimeType ?: "MediaCodec / Hardware Accelerated"

    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val decFg = if (followGlobal) MaterialTheme.colorScheme.onSurface else PlayerOnDarkPrimary
    val decMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color.LightGray
    val decCard = if (followGlobal) MaterialTheme.colorScheme.surfaceContainer else Color.White.copy(alpha = 0.05f)
    val decDivider = if (followGlobal) MaterialTheme.colorScheme.outlineVariant else Color.White.copy(alpha = 0.15f)
    val decContainer = (if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF22222A))
        .copy(alpha = if (followGlobal) 1f else PlayerUiTuning.surfaceAlpha(translucent, transparency))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = when (currentMode) {
                        DecoderMode.HW -> VideoCoral
                        DecoderMode.HW_PLUS -> Color(0xFFFFB300)
                        DecoderMode.SW -> Color(0xFF7E57C2)
                    },
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text(
                        currentMode.code,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Text("Select Decoder", color = decFg, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DecoderMode.entries.forEach { mode ->
                    val isSelected = mode == currentMode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) VideoCoral.copy(alpha = 0.18f) else decCard,
                        border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, VideoCoral) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectMode(mode)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = when (mode) {
                                    DecoderMode.HW -> VideoCoral
                                    DecoderMode.HW_PLUS -> Color(0xFFFFB300)
                                    DecoderMode.SW -> Color(0xFF7E57C2)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        mode.code,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    mode.title,
                                    color = if (isSelected) VideoCoral else decFg,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    mode.description,
                                    color = decMuted,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = VideoCoral,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(color = decDivider)

                // Technical stream info
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Stream Information",
                        color = VideoCoral,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text("Video Codec: $codecText", color = decMuted, style = MaterialTheme.typography.labelSmall)
                    Text("Resolution: $resText", color = decMuted, style = MaterialTheme.typography.labelSmall)
                    Text("Frame Rate: $fpsText", color = decMuted, style = MaterialTheme.typography.labelSmall)
                    Text("Container: ${file.extension.uppercase()} (${file.formattedSize})", color = decMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = VideoCoral)
            }
        },
        containerColor = decContainer
    )
    }
}

