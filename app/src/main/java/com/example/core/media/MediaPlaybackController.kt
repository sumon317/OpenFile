package com.example.core.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Looper
import androidx.lifecycle.LifecycleObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.example.core.model.FileReference
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderManager
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderMode as NextDecoderMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class MediaPlaybackController(
    private val context: Context,
    private val scope: CoroutineScope
) : LifecycleObserver {

    val isPlayingState: StateFlow<Boolean> = MediaPlaybackStateHolder.isPlaying
    val currentPositionState: StateFlow<Long> = MediaPlaybackStateHolder.currentPosition
    val durationState: StateFlow<Long> = MediaPlaybackStateHolder.duration
    val currentFileState: StateFlow<FileReference?> = MediaPlaybackStateHolder.currentFile
    val repeatModeState: StateFlow<Int> = MediaPlaybackStateHolder.repeatMode
    val shuffleModeState: StateFlow<Int> = MediaPlaybackStateHolder.shuffleMode
    val playbackSpeedState: StateFlow<Float> = MediaPlaybackStateHolder.playbackSpeed
    val playbackErrorState: StateFlow<String?> = MediaPlaybackStateHolder.playbackError
    val sleepTimerMinutesState: StateFlow<Int> = MediaPlaybackStateHolder.sleepTimerMinutes
    val sleepTimerRemainingSecondsState: StateFlow<Int> = MediaPlaybackStateHolder.sleepTimerRemainingSeconds

    val isPlaying: StateFlow<Boolean> get() = isPlayingState
    val currentPosition: StateFlow<Long> get() = currentPositionState
    val duration: StateFlow<Long> get() = durationState
    val currentFile: StateFlow<FileReference?> get() = currentFileState
    val repeatMode: StateFlow<Int> get() = repeatModeState
    val shuffleMode: StateFlow<Int> get() = shuffleModeState
    val playbackSpeed: StateFlow<Float> get() = playbackSpeedState
    val playbackError: StateFlow<String?> get() = playbackErrorState

    fun connect() {
        // State is directly exposed via MediaPlaybackStateHolder StateFlows
    }

    fun disconnect() {
    }

    fun play(file: FileReference, playlist: List<FileReference>, index: Int) {
        val safePlaylist = if (playlist.isNotEmpty()) playlist else listOf(file)
        val safeIndex = index.coerceIn(0, (safePlaylist.size - 1).coerceAtLeast(0))
        MediaPlaybackStateHolder.updatePlaylist(safePlaylist, safeIndex)
        MediaPlaybackStateHolder.updateCurrentFile(file)
        MediaPlaybackStateHolder.updateCurrentPosition(0L)
        MediaPlaybackStateHolder.updateDuration(0L)
        MediaPlaybackStateHolder.updatePlaybackError(null)
        MediaPlaybackStateHolder.updateIsPlaying(true)
        MediaPlaybackStateHolder.markPlayRequest(file)

        // Start playback immediately on the shared ExoPlayer instance when already running on main thread
        // (or if not yet running in service), avoiding IPC startup delay so clicking an audio file plays right away.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching {
                val player = MediaPlaybackStateHolder.getOrCreatePlayer(context)
                val targetUri = MediaPlaybackStateHolder.resolvePlayableUri(file)
                val speed = MediaPlaybackStateHolder.playbackSpeed.value
                val repeat = MediaPlaybackStateHolder.repeatMode.value
                val sleepMins = MediaPlaybackStateHolder.sleepTimerMinutes.value
                player.repeatMode = if (repeat == Player.REPEAT_MODE_ONE && sleepMins != -1) {
                    Player.REPEAT_MODE_ONE
                } else {
                    Player.REPEAT_MODE_OFF
                }
                if (speed != 1.0f) {
                    player.setPlaybackSpeed(speed)
                }
                player.setMediaItem(MediaItem.fromUri(targetUri), /* resetPosition = */ true)
                player.playWhenReady = true
                player.prepare()
                player.play()
            }
        }

        val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
            action = MediaPlaybackForegroundService.ACTION_SET_PLAYLIST
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_PATH, file.uriOrPath)
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_NAME, file.displayName)
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_MIME, file.mimeType)
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_SIZE, file.sizeBytes)
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_MODIFIED, file.lastModifiedEpochMs)
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_PROVIDER, file.providerType.name)
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_LOCAL_BACKING, file.metadata["localBackingPath"] ?: "")
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_PARENT, file.parentUriOrPath ?: "")
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_EXTENSION, file.extension)
            putExtra(MediaPlaybackForegroundService.EXTRA_FILE_IS_DIR, file.isDirectory)
            putExtra(MediaPlaybackForegroundService.EXTRA_INDEX, safeIndex)
        }
        startService(intent)
    }

    fun playPause() {
        if (isPlaying.value) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        MediaPlaybackStateHolder.updateIsPlaying(true)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching {
                MediaPlaybackStateHolder.activePlayer?.let { p ->
                    p.playWhenReady = true
                    p.play()
                }
            }
        }
        val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
            action = MediaPlaybackForegroundService.ACTION_PLAY
        }
        startService(intent, requireForeground = true)
    }

    fun pause() {
        MediaPlaybackStateHolder.updateIsPlaying(false)
        if (MediaPlaybackStateHolder.activePlayer == null && MediaPlaybackStateHolder.currentFile.value == null) {
            return
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { MediaPlaybackStateHolder.activePlayer?.pause() }
        }
        if (MediaPlaybackStateHolder.isServiceRunning.value) {
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_PAUSE
            }
            startService(intent, requireForeground = false)
        }
    }

    fun next() {
        val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
            action = MediaPlaybackForegroundService.ACTION_NEXT
        }
        startService(intent, requireForeground = !MediaPlaybackStateHolder.isServiceRunning.value)
    }

    fun previous() {
        val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
            action = MediaPlaybackForegroundService.ACTION_PREVIOUS
        }
        startService(intent, requireForeground = !MediaPlaybackStateHolder.isServiceRunning.value)
    }

    fun seekTo(position: Long) {
        val safePos = position.coerceAtLeast(0L)
        MediaPlaybackStateHolder.updateCurrentPosition(safePos)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { MediaPlaybackStateHolder.activePlayer?.seekTo(safePos) }
        }
        if (MediaPlaybackStateHolder.isServiceRunning.value) {
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_SEEK
                putExtra(MediaPlaybackForegroundService.EXTRA_POSITION, safePos)
            }
            startService(intent, requireForeground = false)
        }
    }

    fun setRepeatMode(mode: Int) {
        MediaPlaybackStateHolder.updateRepeatMode(mode)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            val sleepMins = MediaPlaybackStateHolder.sleepTimerMinutes.value
            runCatching {
                MediaPlaybackStateHolder.activePlayer?.repeatMode =
                    if (mode == Player.REPEAT_MODE_ONE && sleepMins != -1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            }
        }
        if (MediaPlaybackStateHolder.isServiceRunning.value) {
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_SET_REPEAT_MODE
                putExtra(MediaPlaybackForegroundService.EXTRA_REPEAT_MODE, mode)
            }
            startService(intent, requireForeground = false)
        }
    }

    fun setShuffleMode(shuffle: Boolean) {
        MediaPlaybackStateHolder.updateShuffleMode(if (shuffle) 1 else 0)
        if (MediaPlaybackStateHolder.isServiceRunning.value) {
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_SET_SHUFFLE
                putExtra(MediaPlaybackForegroundService.EXTRA_SHUFFLE, shuffle)
            }
            startService(intent, requireForeground = false)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val safeSpeed = speed.coerceIn(0.25f, 3.0f)
        MediaPlaybackStateHolder.updatePlaybackSpeed(safeSpeed)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { MediaPlaybackStateHolder.activePlayer?.setPlaybackSpeed(safeSpeed) }
        }
        if (MediaPlaybackStateHolder.isServiceRunning.value) {
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_SET_SPEED
                putExtra(MediaPlaybackForegroundService.EXTRA_SPEED, safeSpeed)
            }
            startService(intent, requireForeground = false)
        }
    }

    fun setSleepTimer(minutes: Int) {
        MediaPlaybackStateHolder.setSleepTimer(minutes)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            val repeat = MediaPlaybackStateHolder.repeatMode.value
            runCatching {
                MediaPlaybackStateHolder.activePlayer?.repeatMode =
                    if (repeat == Player.REPEAT_MODE_ONE && minutes != -1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            }
        }
        if (MediaPlaybackStateHolder.isServiceRunning.value) {
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_SET_SLEEP_TIMER
                putExtra(MediaPlaybackForegroundService.EXTRA_SLEEP_TIMER_MINUTES, minutes)
            }
            startService(intent, requireForeground = false)
        }
    }

    fun stop() {
        MediaPlaybackStateHolder.updateIsPlaying(false)
        MediaPlaybackStateHolder.updateCurrentPosition(0L)
        MediaPlaybackStateHolder.updateDuration(0L)
        MediaPlaybackStateHolder.updateCurrentFile(null)
        MediaPlaybackStateHolder.updatePlaybackError(null)
        MediaPlaybackStateHolder.setSleepTimer(0)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { MediaPlaybackStateHolder.activePlayer?.stop() }
        }
        if (!MediaPlaybackStateHolder.isServiceRunning.value && MediaPlaybackStateHolder.activePlayer == null) {
            return
        }
        if (MediaPlaybackStateHolder.isServiceRunning.value) {
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_STOP
            }
            startService(intent, requireForeground = false)
        }
    }

    fun release() {
        disconnect()
    }

    private fun startService(intent: Intent, requireForeground: Boolean = true) {
        try {
            if (requireForeground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !MediaPlaybackStateHolder.isServiceRunning.value) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (_: Exception) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                }
            }
        }
    }
}

// Singleton to hold shared state and ExoPlayer between service and UI
@androidx.annotation.OptIn(UnstableApi::class)
object MediaPlaybackStateHolder {
    @Volatile
    private var _exoPlayer: ExoPlayer? = null
    @Volatile
    private var _audioDecoderManager: DecoderManager? = null

    val activePlayer: ExoPlayer?
        get() = _exoPlayer
    val audioDecoderManager: DecoderManager?
        get() = _audioDecoderManager

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        synchronized(this) {
            val existing = _exoPlayer
            if (existing != null) return existing
            val appContext = context.applicationContext
            val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
            val decoderMgr = if (!isRobolectric) {
                runCatching { DecoderManager(NextDecoderMode.AUTO, NextDecoderMode.AUTO) }.getOrNull()
            } else {
                null
            }
            val renderersFactory: DefaultRenderersFactory = if (decoderMgr != null) {
                NextRenderersFactory(appContext).setDecoderManager(decoderMgr).apply {
                    setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                    setEnableDecoderFallback(true)
                }
            } else {
                DefaultRenderersFactory(appContext).apply {
                    setEnableDecoderFallback(true)
                }
            }
            val extractorsFactory = DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .setConstantBitrateSeekingAlwaysEnabled(true)
            val mediaSourceFactory = DefaultMediaSourceFactory(appContext, extractorsFactory)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
                .build()
            val player = ExoPlayer.Builder(appContext, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLooper(Looper.getMainLooper())
                .build().apply {
                    setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
                    setHandleAudioBecomingNoisy(true)
                    setWakeMode(C.WAKE_MODE_LOCAL)
                }
            runCatching { decoderMgr?.attach(player) }
            _audioDecoderManager = decoderMgr
            _exoPlayer = player
            return player
        }
    }

    fun releasePlayer() {
        synchronized(this) {
            runCatching { _audioDecoderManager?.detach() }
            _audioDecoderManager = null
            _exoPlayer?.run {
                val sid = audioSessionId
                if (sid > 0) {
                    EqualizerEngine.detachAudioSession(sid)
                }
                stop()
                release()
            }
            _exoPlayer = null
            updateIsPlaying(false)
            updateCurrentPosition(0L)
            updateDuration(0L)
            updateCurrentFile(null)
            updatePlaybackError(null)
            setSleepTimer(0)
        }
    }

    private val _isPlaying = MutableStateFlow(false)
    private val _currentPosition = MutableStateFlow(0L)
    private val _duration = MutableStateFlow(0L)
    private val _currentFile = MutableStateFlow<FileReference?>(null)
    private val _playlist = MutableStateFlow<List<FileReference>>(emptyList())
    private val _playlistIndex = MutableStateFlow(0)
    private val _isServiceRunning = MutableStateFlow(false)
    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    private val _shuffleMode = MutableStateFlow(0)
    private val _playbackSpeed = MutableStateFlow(1.0f)
    private val _playbackError = MutableStateFlow<String?>(null)
    private val _sleepTimerMinutes = MutableStateFlow(0)
    private val _sleepTimerRemainingSeconds = MutableStateFlow(0)

    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()
    val duration: StateFlow<Long> = _duration.asStateFlow()
    val currentFile: StateFlow<FileReference?> = _currentFile.asStateFlow()
    val playlist: StateFlow<List<FileReference>> = _playlist.asStateFlow()
    val playlistIndex: StateFlow<Int> = _playlistIndex.asStateFlow()
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()
    val shuffleMode: StateFlow<Int> = _shuffleMode.asStateFlow()
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()
    val playbackError: StateFlow<String?> = _playbackError.asStateFlow()
    val sleepTimerMinutes: StateFlow<Int> = _sleepTimerMinutes.asStateFlow()
    val sleepTimerRemainingSeconds: StateFlow<Int> = _sleepTimerRemainingSeconds.asStateFlow()

    fun resolvePlayableUri(file: FileReference): Uri {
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

    @Volatile
    private var lastPlayRequestUri: String? = null
    @Volatile
    private var lastPlayRequestEpochMs: Long = 0L

    fun markPlayRequest(file: FileReference) {
        lastPlayRequestUri = file.uriOrPath
        lastPlayRequestEpochMs = System.currentTimeMillis()
    }

    fun wasRecentlyStartedByController(file: FileReference): Boolean {
        val recentUri = lastPlayRequestUri ?: return false
        return recentUri == file.uriOrPath && (System.currentTimeMillis() - lastPlayRequestEpochMs) <= 2_500L
    }

    fun updateIsPlaying(value: Boolean) { _isPlaying.value = value }
    fun updateCurrentPosition(value: Long) { _currentPosition.value = value }
    fun updateDuration(value: Long) { _duration.value = value }
    fun updateCurrentFile(value: FileReference?) { _currentFile.value = value }
    fun updatePlaylist(items: List<FileReference>, index: Int) {
        _playlist.value = items
        _playlistIndex.value = index.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    }
    fun updateServiceRunning(running: Boolean) { _isServiceRunning.value = running }
    fun updateRepeatMode(value: Int) { _repeatMode.value = value }
    fun updateShuffleMode(value: Int) { _shuffleMode.value = value }
    fun updatePlaybackSpeed(value: Float) { _playbackSpeed.value = value }
    fun updatePlaybackError(value: String?) { _playbackError.value = value }
    fun setSleepTimer(minutes: Int) {
        _sleepTimerMinutes.value = minutes
        _sleepTimerRemainingSeconds.value = if (minutes > 0) minutes * 60 else 0
    }
    fun updateSleepTimerRemainingSeconds(seconds: Int) {
        _sleepTimerRemainingSeconds.value = seconds.coerceAtLeast(0)
    }
}
