package com.example.core.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.LifecycleObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import com.example.core.model.FileReference
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderManager
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderMode as NextDecoderMode
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
        MediaPlaybackStateHolder.loadAndPlayTrack(
            context = context,
            file = file,
            playlist = safePlaylist,
            index = safeIndex
        )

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
        MediaPlaybackStateHolder.runOnMain {
            runCatching {
                val p = MediaPlaybackStateHolder.activePlayer
                if (p != null) {
                    if (p.playbackState == Player.STATE_ENDED) {
                        p.seekTo(0L)
                        MediaPlaybackStateHolder.updateCurrentPosition(0L)
                    } else if (p.playbackState == Player.STATE_IDLE) {
                        val cur = MediaPlaybackStateHolder.currentFile.value
                        if (cur != null) {
                            p.setMediaItem(MediaItem.fromUri(MediaPlaybackStateHolder.resolvePlayableUri(cur)), false)
                            p.prepare()
                        }
                    }
                    p.playWhenReady = true
                    p.play()
                } else {
                    val cur = MediaPlaybackStateHolder.currentFile.value
                    if (cur != null) {
                        val pl = MediaPlaybackStateHolder.playlist.value.ifEmpty { listOf(cur) }
                        val idx = MediaPlaybackStateHolder.playlistIndex.value.coerceIn(0, (pl.size - 1).coerceAtLeast(0))
                        MediaPlaybackStateHolder.loadAndPlayTrack(context, cur, pl, idx)
                    }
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
        MediaPlaybackStateHolder.runOnMain {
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
        // Execute immediately on the shared authoritative state holder so track skipping
        // works reliably even if the foreground service was restricted by the OS.
        val advanced = MediaPlaybackStateHolder.skipNext(context)
        if (advanced && MediaPlaybackStateHolder.isServiceRunning.value) {
            val cur = MediaPlaybackStateHolder.currentFile.value
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_SYNC_STATE
                if (cur != null) {
                    putExtra(MediaPlaybackForegroundService.EXTRA_FILE_PATH, cur.uriOrPath)
                }
            }
            startService(intent, requireForeground = false)
        }
    }

    fun previous() {
        val moved = MediaPlaybackStateHolder.skipPrevious(context)
        if (moved && MediaPlaybackStateHolder.isServiceRunning.value) {
            val cur = MediaPlaybackStateHolder.currentFile.value
            val intent = Intent(context, MediaPlaybackForegroundService::class.java).apply {
                action = MediaPlaybackForegroundService.ACTION_SYNC_STATE
                if (cur != null) {
                    putExtra(MediaPlaybackForegroundService.EXTRA_FILE_PATH, cur.uriOrPath)
                }
            }
            startService(intent, requireForeground = false)
        }
    }

    fun seekTo(position: Long) {
        val safePos = position.coerceAtLeast(0L)
        MediaPlaybackStateHolder.updateCurrentPosition(safePos)
        MediaPlaybackStateHolder.runOnMain {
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
        MediaPlaybackStateHolder.syncActivePlayerRepeatMode()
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
        MediaPlaybackStateHolder.runOnMain {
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
        MediaPlaybackStateHolder.syncActivePlayerRepeatMode()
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
        MediaPlaybackStateHolder.runOnMain {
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
        } catch (_: Throwable) {
            runCatching {
                context.startService(intent)
            }
        }
    }
}

// Singleton to hold shared state, playlist queue, and authoritative ExoPlayer between service and UI
@androidx.annotation.OptIn(UnstableApi::class)
object MediaPlaybackStateHolder {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val holderScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var _exoPlayer: ExoPlayer? = null
    @Volatile
    private var _audioDecoderManager: DecoderManager? = null
    @Volatile
    private var _appContext: Context? = null
    @Volatile
    private var retriedWithFfmpegUri: String? = null
    @Volatile
    private var positionTickerJob: Job? = null

    val activePlayer: ExoPlayer?
        get() = _exoPlayer
    val audioDecoderManager: DecoderManager?
        get() = _audioDecoderManager

    fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private val authoritativeListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = _exoPlayer ?: return
            when (playbackState) {
                Player.STATE_READY -> {
                    updatePlaybackError(null)
                    val d = player.duration.takeIf { it > 0L } ?: 0L
                    if (d > 0L) updateDuration(d)
                    updateCurrentPosition(player.currentPosition.coerceAtLeast(0L))
                    if (player.playWhenReady || player.isPlaying) {
                        updateIsPlaying(true)
                        startPositionTicker()
                    }
                }
                Player.STATE_BUFFERING -> {
                    if (player.playWhenReady) {
                        startPositionTicker()
                    }
                }
                Player.STATE_ENDED -> {
                    handleTrackEnded(_appContext)
                }
                else -> {}
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val player = _exoPlayer ?: return
            updateCurrentPosition(player.currentPosition.coerceAtLeast(0L))
            val d = player.duration.takeIf { it > 0L } ?: 0L
            if (d > 0L) updateDuration(d)
            if (player.playWhenReady || player.isPlaying) {
                startPositionTicker()
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                runCatching { EqualizerEngine.attachAudioSession(audioSessionId) }
            }
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            val player = _exoPlayer
            if (playing) {
                updateIsPlaying(true)
                startPositionTicker()
            } else {
                // Do not kill the ticker during brief track-switch buffering while playWhenReady is true
                val isTrackTransitionBuffering = player != null &&
                    player.playWhenReady &&
                    player.playbackState == Player.STATE_BUFFERING
                if (!isTrackTransitionBuffering) {
                    updateIsPlaying(false)
                    stopPositionTicker()
                }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            updateCurrentPosition(newPosition.positionMs.coerceAtLeast(0L))
        }

        override fun onPlayerError(error: PlaybackException) {
            val activeFile = _currentFile.value
            val decoderMgr = _audioDecoderManager
            val ctx = _appContext
            if (activeFile != null && decoderMgr != null && ctx != null && retriedWithFfmpegUri != activeFile.uriOrPath) {
                retriedWithFfmpegUri = activeFile.uriOrPath
                val retried = runCatching {
                    decoderMgr.selectAudioDecoder(NextDecoderMode.FFMPEG)
                    val pl = _playlist.value.ifEmpty { listOf(activeFile) }
                    val idx = _playlistIndex.value.coerceIn(0, (pl.size - 1).coerceAtLeast(0))
                    loadAndPlayTrack(ctx, activeFile, pl, idx, resetFfmpegRetry = false)
                }.isSuccess
                if (retried) return
            }
            updatePlaybackError(error.localizedMessage ?: "Playback error")
            updateIsPlaying(false)
            stopPositionTicker()
        }
    }

    private fun startPositionTicker() {
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = holderScope.launch {
            try {
                while (isActive) {
                    val player = _exoPlayer ?: break
                    val state = player.playbackState
                    val stillActive = player.isPlaying ||
                        (player.playWhenReady && (state == Player.STATE_BUFFERING || state == Player.STATE_READY))
                    if (!stillActive) break
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    updateCurrentPosition(pos)
                    val d = player.duration
                    if (d > 0L) updateDuration(d)
                    delay(180)
                }
            } finally {
                positionTickerJob = null
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
        _exoPlayer?.let { p ->
            runCatching { updateCurrentPosition(p.currentPosition.coerceAtLeast(0L)) }
        }
    }

    fun getOrCreatePlayer(context: Context): ExoPlayer {
        synchronized(this) {
            _appContext = context.applicationContext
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
            // Route legacy containers (RealMedia, ASF, MPEG-PS, ...) through NextLib's FFmpeg
            // (libavformat) demuxer. Everything else keeps the platform extractor path.
            val primarySourceFactory: MediaSource.Factory = DefaultMediaSourceFactory(appContext, extractorsFactory)
            val ffmpegSourceFactory = FfmpegMediaSourceFactory(DefaultDataSource.Factory(appContext))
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
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 3_000,
                    /* maxBufferMs = */ 15_000,
                    /* bufferForPlaybackMs = */ 200,
                    /* bufferForPlaybackAfterRebufferMs = */ 400
                )
                .setTargetBufferBytes(C.LENGTH_UNSET)
                .setPrioritizeTimeOverSizeThresholds(true)
                .setBackBuffer(0, false)
                .build()
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
                .build()
            val player = ExoPlayer.Builder(appContext, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .setLooper(Looper.getMainLooper())
                .build().apply {
                    setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
                    setHandleAudioBecomingNoisy(true)
                    runCatching { setWakeMode(C.WAKE_MODE_LOCAL) }
                    addListener(authoritativeListener)
                }
            runCatching { decoderMgr?.attach(player) }
            runCatching {
                val sid = player.audioSessionId
                if (sid != C.AUDIO_SESSION_ID_UNSET && sid > 0) {
                    EqualizerEngine.attachAudioSession(sid)
                }
            }
            _audioDecoderManager = decoderMgr
            _exoPlayer = player
            return player
        }
    }

    fun releasePlayer() {
        synchronized(this) {
            stopPositionTicker()
            runCatching { _audioDecoderManager?.detach() }
            _audioDecoderManager = null
            _exoPlayer?.run {
                runCatching { removeListener(authoritativeListener) }
                val sid = audioSessionId
                if (sid > 0) {
                    runCatching { EqualizerEngine.detachAudioSession(sid) }
                }
                runCatching { stop() }
                runCatching { release() }
            }
            _exoPlayer = null
            retriedWithFfmpegUri = null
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

    /**
     * Returns true when [file] is already the active media item loaded in the shared ExoPlayer
     * without an error, allowing seamless Mini -> Full-screen player expansion without interrupting playback.
     */
    fun isSameTrackLoaded(file: FileReference): Boolean {
        val player = _exoPlayer ?: return false
        if (player.playbackState == Player.STATE_IDLE || player.playerError != null) return false
        val targetUri = resolvePlayableUri(file)
        val loadedUri = player.currentMediaItem?.localConfiguration?.uri
        if (loadedUri != null && loadedUri == targetUri) return true
        val cur = _currentFile.value
        return cur != null && cur.matchesMedia(file) && player.mediaItemCount > 0
    }

    fun syncActivePlayerRepeatMode() {
        val repeat = _repeatMode.value
        val sleepMins = _sleepTimerMinutes.value
        runOnMain {
            runCatching {
                _exoPlayer?.repeatMode =
                    if (repeat == Player.REPEAT_MODE_ONE && sleepMins != -1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            }
        }
    }

    fun loadAndPlayTrack(
        context: Context?,
        file: FileReference,
        playlist: List<FileReference>,
        index: Int,
        resetFfmpegRetry: Boolean = true
    ) {
        val safePlaylist = if (playlist.isNotEmpty()) playlist else listOf(file)
        val safeIndex = index.coerceIn(0, (safePlaylist.size - 1).coerceAtLeast(0))
        updatePlaylist(safePlaylist, safeIndex)
        updateCurrentFile(file)
        updateCurrentPosition(0L)
        updateDuration(0L)
        updatePlaybackError(null)
        updateIsPlaying(true)
        markPlayRequest(file)

        if (resetFfmpegRetry && retriedWithFfmpegUri != file.uriOrPath) {
            retriedWithFfmpegUri = null
            runCatching { _audioDecoderManager?.selectAudioDecoder(NextDecoderMode.AUTO) }
        }

        val ctx = context?.applicationContext ?: _appContext ?: return
        runOnMain {
            runCatching {
                val player = getOrCreatePlayer(ctx)
                val targetUri = resolvePlayableUri(file)
                val speed = _playbackSpeed.value
                val repeat = _repeatMode.value
                val sleepMins = _sleepTimerMinutes.value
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
                positionTickerJob?.cancel()
                positionTickerJob = null
                startPositionTicker()
            }
        }
    }

    /**
     * Resolves the next index in [playlist] given [currentIndex], [repeatModeVal], and [shuffleModeVal].
     * Returns -1 when playback should stop at the end of the queue.
     */
    fun computeNextIndex(
        playlistSize: Int,
        currentIndex: Int,
        repeatModeVal: Int,
        shuffleModeVal: Int,
        randomIndexProvider: (List<Int>) -> Int = { it.random() }
    ): Int {
        if (playlistSize <= 0) return -1
        if (shuffleModeVal == 1 && playlistSize > 1) {
            val candidates = (0 until playlistSize).filter { it != currentIndex }
            if (candidates.isNotEmpty()) return randomIndexProvider(candidates)
        }
        val next = currentIndex + 1
        return when {
            next < playlistSize -> next
            repeatModeVal == Player.REPEAT_MODE_ALL -> 0
            else -> -1
        }
    }

    fun skipNext(context: Context? = _appContext): Boolean {
        val pl = _playlist.value
        if (pl.isEmpty()) return false
        val curIdx = resolveCurrentPlaylistIndex(pl)
        val nextIndex = computeNextIndex(
            playlistSize = pl.size,
            currentIndex = curIdx,
            repeatModeVal = _repeatMode.value,
            shuffleModeVal = _shuffleMode.value
        )
        if (nextIndex !in pl.indices) {
            runOnMain { runCatching { _exoPlayer?.pause() } }
            updateIsPlaying(false)
            return false
        }
        val nextFile = pl[nextIndex]
        loadAndPlayTrack(context, nextFile, pl, nextIndex)
        return true
    }

    fun skipPrevious(context: Context? = _appContext, allowRestartCurrentTrack: Boolean = true): Boolean {
        val pl = _playlist.value
        if (pl.isEmpty()) return false
        val currentPos = _exoPlayer?.let { p ->
            if (Looper.myLooper() == Looper.getMainLooper()) p.currentPosition else _currentPosition.value
        } ?: _currentPosition.value
        if (allowRestartCurrentTrack && currentPos > 3_000L) {
            updateCurrentPosition(0L)
            updateIsPlaying(true)
            runOnMain {
                runCatching {
                    _exoPlayer?.seekTo(0L)
                    _exoPlayer?.playWhenReady = true
                    _exoPlayer?.play()
                }
            }
            return true
        }
        val curIdx = resolveCurrentPlaylistIndex(pl)
        var prevIndex = curIdx - 1
        if (prevIndex < 0) {
            if (_repeatMode.value == Player.REPEAT_MODE_ALL) {
                prevIndex = pl.size - 1
            } else {
                updateCurrentPosition(0L)
                runOnMain { runCatching { _exoPlayer?.seekTo(0L) } }
                return false
            }
        }
        if (prevIndex !in pl.indices) return false
        val prevFile = pl[prevIndex]
        loadAndPlayTrack(context, prevFile, pl, prevIndex)
        return true
    }

    /**
     * Authoritative handler invoked when a track reaches [Player.STATE_ENDED].
     * Guarantees automatic track advancement across Mini Player, Big Player, and Background Service.
     */
    fun handleTrackEnded(context: Context? = _appContext): Boolean {
        if (_sleepTimerMinutes.value == -1) {
            runOnMain { runCatching { _exoPlayer?.pause() } }
            setSleepTimer(0)
            syncActivePlayerRepeatMode()
            updateIsPlaying(false)
            return false
        }

        val repeatVal = _repeatMode.value
        if (repeatVal == Player.REPEAT_MODE_ONE) {
            updateCurrentPosition(0L)
            updateIsPlaying(true)
            runOnMain {
                runCatching {
                    _exoPlayer?.seekTo(0L)
                    _exoPlayer?.playWhenReady = true
                    _exoPlayer?.play()
                }
            }
            return true
        }

        val pl = _playlist.value
        val curIdx = resolveCurrentPlaylistIndex(pl)
        val hasNext = repeatVal == Player.REPEAT_MODE_ALL ||
            (_shuffleMode.value == 1 && pl.size > 1) ||
            (curIdx in 0 until pl.size - 1)
        return if (hasNext) {
            skipNext(context)
        } else {
            updateIsPlaying(false)
            false
        }
    }

    private fun resolveCurrentPlaylistIndex(pl: List<FileReference>): Int {
        val idx = _playlistIndex.value
        val cur = _currentFile.value
        if (cur != null && idx in pl.indices && pl[idx].matchesMedia(cur)) {
            return idx
        }
        if (cur != null) {
            val found = pl.indexOfFirst { it.matchesMedia(cur) }
            if (found >= 0) return found
        }
        return idx.coerceIn(0, (pl.size - 1).coerceAtLeast(0))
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
