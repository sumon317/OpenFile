package com.example.core.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.MainActivity
import com.example.R
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.DecoderMode as NextDecoderMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(UnstableApi::class)
class MediaPlaybackForegroundService : Service() {

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSessionCompat? = null
    private var currentFile: FileReference? = null
    private var playlist: List<FileReference> = emptyList()
    private var currentIndex = 0
    private var wasPlaying = true
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var isForegroundServiceStarted = false
    private var retriedWithFfmpegUri: String? = null
    private val mainScope = MainScope()

    private var cachedTitle: String = ""
    private var cachedArtist: String = ""
    private var cachedArtwork: Bitmap? = null

    companion object {
        const val ACTION_PLAY = "com.openfile.manager.media.ACTION_PLAY"
        const val ACTION_PAUSE = "com.openfile.manager.media.ACTION_PAUSE"
        const val ACTION_NEXT = "com.openfile.manager.media.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.openfile.manager.media.ACTION_PREVIOUS"
        const val ACTION_SEEK = "com.openfile.manager.media.ACTION_SEEK"
        const val ACTION_SET_PLAYLIST = "com.openfile.manager.media.ACTION_SET_PLAYLIST"
        const val ACTION_SET_REPEAT_MODE = "com.openfile.manager.media.ACTION_SET_REPEAT_MODE"
        const val ACTION_SET_SHUFFLE = "com.openfile.manager.media.ACTION_SET_SHUFFLE"
        const val ACTION_SET_SPEED = "com.openfile.manager.media.ACTION_SET_SPEED"
        const val ACTION_SET_SLEEP_TIMER = "com.openfile.manager.media.ACTION_SET_SLEEP_TIMER"
        const val ACTION_STOP = "com.openfile.manager.media.ACTION_STOP"

        const val EXTRA_FILE_PATH = "extra_file_path"
        const val EXTRA_FILE_NAME = "extra_file_name"
        const val EXTRA_FILE_MIME = "extra_file_mime"
        const val EXTRA_FILE_SIZE = "extra_file_size"
        const val EXTRA_FILE_MODIFIED = "extra_file_modified"
        const val EXTRA_FILE_PROVIDER = "extra_file_provider"
        const val EXTRA_FILE_LOCAL_BACKING = "extra_file_local_backing"
        const val EXTRA_FILE_PARENT = "extra_file_parent"
        const val EXTRA_FILE_EXTENSION = "extra_file_extension"
        const val EXTRA_FILE_IS_DIR = "extra_file_is_dir"

        const val EXTRA_PLAYLIST_PATHS = "extra_playlist_paths"
        const val EXTRA_PLAYLIST_NAMES = "extra_playlist_names"
        const val EXTRA_PLAYLIST_MIMES = "extra_playlist_mimes"
        const val EXTRA_PLAYLIST_SIZES = "extra_playlist_sizes"
        const val EXTRA_PLAYLIST_MODIFIED = "extra_playlist_modified"
        const val EXTRA_PLAYLIST_PROVIDERS = "extra_playlist_providers"
        const val EXTRA_PLAYLIST_LOCAL_BACKINGS = "extra_playlist_local_backings"
        const val EXTRA_PLAYLIST_PARENTS = "extra_playlist_parents"
        const val EXTRA_PLAYLIST_EXTENSIONS = "extra_playlist_extensions"
        const val EXTRA_PLAYLIST_IS_DIRS = "extra_playlist_is_dirs"

        const val EXTRA_INDEX = "extra_index"
        const val EXTRA_POSITION = "extra_position"
        const val EXTRA_REPEAT_MODE = "extra_repeat_mode"
        const val EXTRA_SHUFFLE = "extra_shuffle"
        const val EXTRA_SPEED = "extra_speed"
        const val EXTRA_SLEEP_TIMER_MINUTES = "extra_sleep_timer_minutes"

        private const val CHANNEL_ID = "openfile_media_playback_channel"
        private const val NOTIFICATION_ID = 4202
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> {
                    MediaPlaybackStateHolder.updatePlaybackError(null)
                    val d = exoPlayer?.duration?.takeIf { it > 0 } ?: 0L
                    MediaPlaybackStateHolder.updateDuration(d)
                    currentFile?.let { f ->
                        updateMediaSessionMetadata(f, cachedTitle, cachedArtist, cachedArtwork)
                    }
                    updateMediaSessionState()
                    updateNotification()
                }
                Player.STATE_ENDED -> handlePlaybackEnded()
                else -> {}
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                EqualizerEngine.attachAudioSession(audioSessionId)
            }
        }

        override fun onIsPlayingChanged(playing: Boolean) {
            wasPlaying = playing
            MediaPlaybackStateHolder.updateIsPlaying(playing)
            updateMediaSessionState()
            if (playing) {
                startPositionTracker()
                ensureSleepTimerTicking()
            } else {
                stopPositionTracker()
                sleepTimerJob?.cancel()
            }
            updateNotification()
        }

        override fun onPlayerError(error: PlaybackException) {
            val activeFile = currentFile
            val decoderMgr = MediaPlaybackStateHolder.audioDecoderManager
            if (activeFile != null && decoderMgr != null && retriedWithFfmpegUri != activeFile.uriOrPath) {
                retriedWithFfmpegUri = activeFile.uriOrPath
                runCatching {
                    decoderMgr.selectAudioDecoder(NextDecoderMode.FFMPEG)
                    playTrackAtCurrentIndex(activeFile)
                    return
                }
            }
            MediaPlaybackStateHolder.updatePlaybackError(error.localizedMessage ?: "Playback error")
            MediaPlaybackStateHolder.updateIsPlaying(false)
            updateMediaSessionState()
            updateNotification()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            MediaPlaybackStateHolder.updateCurrentPosition(newPosition.positionMs.coerceAtLeast(0L))
            updateMediaSessionState()
        }
    }

    override fun onCreate() {
        super.onCreate()
        MediaPlaybackStateHolder.updateServiceRunning(true)
        createNotificationChannel()
        updateNotification()

        mediaSession = MediaSessionCompat(this, "OpenFileMediaPlayback").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    exoPlayer?.play()
                }

                override fun onPause() {
                    exoPlayer?.pause()
                }

                override fun onSkipToNext() {
                    playNext()
                }

                override fun onSkipToPrevious() {
                    playPrevious()
                }

                override fun onSeekTo(pos: Long) {
                    exoPlayer?.seekTo(pos)
                    MediaPlaybackStateHolder.updateCurrentPosition(pos)
                    updateMediaSessionState()
                }

                override fun onStop() {
                    stopSelf()
                }
            })
            isActive = true
        }

        EqualizerEngine.initialize(this)
        exoPlayer = MediaPlaybackStateHolder.getOrCreatePlayer(this).apply {
            addListener(playerListener)
            val sid = audioSessionId
            if (sid != C.AUDIO_SESSION_ID_UNSET && sid > 0) {
                EqualizerEngine.attachAudioSession(sid)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!isForegroundServiceStarted) {
            updateNotification()
        }
        intent?.action?.let { action ->
            when (action) {
                ACTION_SET_PLAYLIST -> {
                    val fileRef = buildFileReferenceFromIntent(intent)
                    val holderPlaylist = MediaPlaybackStateHolder.playlist.value
                    val index = intent.getIntExtra(EXTRA_INDEX, 0)
                    if (fileRef != null) {
                        val pl = when {
                            holderPlaylist.isNotEmpty() && holderPlaylist.any { it.matchesMedia(fileRef) } -> holderPlaylist
                            else -> buildPlaylistFromIntent(intent) ?: listOf(fileRef)
                        }
                        val resolvedIndex = if (index in pl.indices && pl[index].matchesMedia(fileRef)) {
                            index
                        } else {
                            pl.indexOfFirst { it.matchesMedia(fileRef) }.coerceAtLeast(0)
                        }
                        setPlaylist(pl, resolvedIndex)
                    }
                }
                ACTION_PLAY -> {
                    exoPlayer?.playWhenReady = true
                    exoPlayer?.play()
                }
                ACTION_PAUSE -> {
                    exoPlayer?.pause()
                    if (currentFile == null && (exoPlayer?.mediaItemCount ?: 0) == 0) {
                        stopForegroundAndRemove()
                        stopSelf()
                    }
                }
                ACTION_NEXT -> playNext()
                ACTION_PREVIOUS -> playPrevious()
                ACTION_SEEK -> {
                    val position = intent.getLongExtra(EXTRA_POSITION, 0L)
                    exoPlayer?.seekTo(position)
                    MediaPlaybackStateHolder.updateCurrentPosition(position)
                    updateMediaSessionState()
                }
                ACTION_SET_REPEAT_MODE -> {
                    val mode = intent.getIntExtra(EXTRA_REPEAT_MODE, Player.REPEAT_MODE_OFF)
                    MediaPlaybackStateHolder.updateRepeatMode(mode)
                    syncPlayerRepeatMode()
                }
                ACTION_SET_SHUFFLE -> {
                    val shuffle = intent.getBooleanExtra(EXTRA_SHUFFLE, false)
                    MediaPlaybackStateHolder.updateShuffleMode(if (shuffle) 1 else 0)
                }
                ACTION_SET_SPEED -> {
                    val speed = intent.getFloatExtra(EXTRA_SPEED, 1.0f)
                    exoPlayer?.setPlaybackSpeed(speed)
                    MediaPlaybackStateHolder.updatePlaybackSpeed(speed)
                    updateMediaSessionState()
                }
                ACTION_SET_SLEEP_TIMER -> {
                    val minutes = intent.getIntExtra(EXTRA_SLEEP_TIMER_MINUTES, 0)
                    MediaPlaybackStateHolder.setSleepTimer(minutes)
                    syncPlayerRepeatMode()
                    ensureSleepTimerTicking()
                }
                ACTION_STOP -> {
                    sleepTimerJob?.cancel()
                    exoPlayer?.stop()
                    stopForegroundAndRemove()
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun syncPlayerRepeatMode() {
        val repeatModeVal = MediaPlaybackStateHolder.repeatMode.value
        val sleepMins = MediaPlaybackStateHolder.sleepTimerMinutes.value
        // Keep ExoPlayer at REPEAT_MODE_OFF for REPEAT_MODE_ALL (so STATE_ENDED advances playlist)
        // and whenever "End of current track" sleep timer (-1) is active (so STATE_ENDED stops cleanly).
        exoPlayer?.repeatMode = if (repeatModeVal == Player.REPEAT_MODE_ONE && sleepMins != -1) {
            Player.REPEAT_MODE_ONE
        } else {
            Player.REPEAT_MODE_OFF
        }
    }

    private fun ensureSleepTimerTicking() {
        sleepTimerJob?.cancel()
        val mins = MediaPlaybackStateHolder.sleepTimerMinutes.value
        val rem = MediaPlaybackStateHolder.sleepTimerRemainingSeconds.value
        if (mins > 0 && rem > 0 && exoPlayer?.isPlaying == true) {
            sleepTimerJob = mainScope.launch {
                while (isActive && MediaPlaybackStateHolder.sleepTimerMinutes.value > 0 && exoPlayer?.isPlaying == true) {
                    delay(1000)
                    val nextRem = (MediaPlaybackStateHolder.sleepTimerRemainingSeconds.value - 1).coerceAtLeast(0)
                    MediaPlaybackStateHolder.updateSleepTimerRemainingSeconds(nextRem)
                    if (nextRem <= 0) {
                        exoPlayer?.pause()
                        MediaPlaybackStateHolder.setSleepTimer(0)
                        updateMediaSessionState()
                        updateNotification()
                        break
                    }
                }
            }
        }
    }

    private fun startPositionTracker() {
        progressJob?.cancel()
        progressJob = mainScope.launch {
            while (isActive) {
                exoPlayer?.let { player ->
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    MediaPlaybackStateHolder.updateCurrentPosition(pos)
                    val d = player.duration
                    if (d > 0L) {
                        MediaPlaybackStateHolder.updateDuration(d)
                    }
                }
                delay(500)
            }
        }
    }

    private fun stopPositionTracker() {
        progressJob?.cancel()
        progressJob = null
        exoPlayer?.let { player ->
            MediaPlaybackStateHolder.updateCurrentPosition(player.currentPosition.coerceAtLeast(0L))
        }
    }

    private fun buildFileReferenceFromIntent(intent: Intent): FileReference? {
        val path = intent.getStringExtra(EXTRA_FILE_PATH) ?: return null
        val name = intent.getStringExtra(EXTRA_FILE_NAME) ?: ""
        val mime = intent.getStringExtra(EXTRA_FILE_MIME) ?: ""
        val size = intent.getLongExtra(EXTRA_FILE_SIZE, 0L)
        val modified = intent.getLongExtra(EXTRA_FILE_MODIFIED, 0L)
        val providerStr = intent.getStringExtra(EXTRA_FILE_PROVIDER) ?: "LOCAL"
        val localBacking = intent.getStringExtra(EXTRA_FILE_LOCAL_BACKING) ?: ""
        val parent = intent.getStringExtra(EXTRA_FILE_PARENT) ?: ""
        val extension = intent.getStringExtra(EXTRA_FILE_EXTENSION) ?: ""
        val isDir = intent.getBooleanExtra(EXTRA_FILE_IS_DIR, false)

        val provider = try {
            ProviderType.valueOf(providerStr)
        } catch (_: Exception) {
            ProviderType.LOCAL
        }
        val metadata = mutableMapOf<String, String>()
        if (localBacking.isNotBlank()) metadata["localBackingPath"] = localBacking

        val resolvedExt = extension.ifBlank { name.substringAfterLast('.', "").lowercase() }
        return FileReference(
            providerType = provider,
            uriOrPath = path,
            displayName = name,
            parentUriOrPath = parent,
            isDirectory = isDir,
            sizeBytes = size,
            lastModifiedEpochMs = modified,
            mimeType = mime,
            extension = resolvedExt,
            metadata = metadata
        )
    }

    private fun buildPlaylistFromIntent(intent: Intent): List<FileReference>? {
        val paths = intent.getStringArrayExtra(EXTRA_PLAYLIST_PATHS) ?: return null
        val names = intent.getStringArrayExtra(EXTRA_PLAYLIST_NAMES) ?: return null
        val mimes = intent.getStringArrayExtra(EXTRA_PLAYLIST_MIMES) ?: return null
        val sizes = intent.getLongArrayExtra(EXTRA_PLAYLIST_SIZES) ?: return null
        val modified = intent.getLongArrayExtra(EXTRA_PLAYLIST_MODIFIED) ?: return null
        val providers = intent.getStringArrayExtra(EXTRA_PLAYLIST_PROVIDERS) ?: return null
        val localBackings = intent.getStringArrayExtra(EXTRA_PLAYLIST_LOCAL_BACKINGS) ?: return null
        val parents = intent.getStringArrayExtra(EXTRA_PLAYLIST_PARENTS) ?: return null
        val extensions = intent.getStringArrayExtra(EXTRA_PLAYLIST_EXTENSIONS) ?: return null
        val isDirs = intent.getBooleanArrayExtra(EXTRA_PLAYLIST_IS_DIRS) ?: return null

        if (paths.size != names.size) return null

        return paths.indices.map { i ->
            val provider = try {
                ProviderType.valueOf(providers[i])
            } catch (_: Exception) {
                ProviderType.LOCAL
            }
            val metadata = mutableMapOf<String, String>()
            if (localBackings.getOrNull(i)?.isNotBlank() == true) metadata["localBackingPath"] = localBackings[i]

            val itemExt = extensions.getOrNull(i)?.takeIf { it.isNotBlank() }
                ?: names[i].substringAfterLast('.', "").lowercase()
            FileReference(
                providerType = provider,
                uriOrPath = paths[i],
                displayName = names[i],
                parentUriOrPath = parents.getOrNull(i) ?: "",
                isDirectory = isDirs.getOrNull(i) ?: false,
                sizeBytes = sizes.getOrNull(i) ?: 0L,
                lastModifiedEpochMs = modified.getOrNull(i) ?: 0L,
                mimeType = mimes.getOrNull(i) ?: "",
                extension = itemExt,
                metadata = metadata
            )
        }
    }

    private fun setPlaylist(newPlaylist: List<FileReference>, index: Int) {
        playlist = newPlaylist
        currentIndex = index.coerceIn(0, (playlist.size - 1).coerceAtLeast(0))
        MediaPlaybackStateHolder.updatePlaylist(playlist, currentIndex)
        currentFile = playlist.getOrNull(currentIndex)
        MediaPlaybackStateHolder.updateCurrentFile(currentFile)
        MediaPlaybackStateHolder.updateCurrentPosition(0L)
        MediaPlaybackStateHolder.updateDuration(0L)
        MediaPlaybackStateHolder.updatePlaybackError(null)
        val file = currentFile ?: return
        if (retriedWithFfmpegUri != file.uriOrPath) {
            retriedWithFfmpegUri = null
            runCatching { MediaPlaybackStateHolder.audioDecoderManager?.selectAudioDecoder(NextDecoderMode.AUTO) }
        }
        playTrackAtCurrentIndex(file)
    }

    private fun playTrackAtCurrentIndex(file: FileReference) {
        val player = exoPlayer ?: return
        val targetUri = MediaPlaybackStateHolder.resolvePlayableUri(file)
        val holderRepeat = MediaPlaybackStateHolder.repeatMode.value
        val speed = MediaPlaybackStateHolder.playbackSpeed.value
        val alreadyStartedSame = player.currentMediaItem?.localConfiguration?.uri == targetUri &&
            player.playbackState != Player.STATE_IDLE &&
            player.playerError == null &&
            MediaPlaybackStateHolder.wasRecentlyStartedByController(file)

        if (!alreadyStartedSame) {
            syncPlayerRepeatMode()
            if (speed != 1.0f) {
                player.setPlaybackSpeed(speed)
            }
            player.setMediaItem(MediaItem.fromUri(targetUri), /* resetPosition = */ true)
            player.playWhenReady = true
            player.prepare()
        } else {
            syncPlayerRepeatMode()
        }
        if (!player.playWhenReady) {
            player.playWhenReady = true
        }
        if (!player.isPlaying) {
            player.play()
        }
        if (player.isPlaying) {
            startPositionTracker()
        }
        val readyDur = player.duration.takeIf { it > 0L }
        if (readyDur != null) {
            MediaPlaybackStateHolder.updateDuration(readyDur)
        }
        wasPlaying = true
        MediaPlaybackStateHolder.updateIsPlaying(true)
        loadMetadataAndNotify(file)
    }

    private fun createMediaItem(file: FileReference): MediaItem {
        return MediaItem.fromUri(MediaPlaybackStateHolder.resolvePlayableUri(file))
    }

    private fun playNext() {
        if (playlist.isEmpty()) return
        var nextIndex = currentIndex + 1
        val repeatModeVal = MediaPlaybackStateHolder.repeatMode.value
        val shuffleModeVal = MediaPlaybackStateHolder.shuffleMode.value

        when {
            shuffleModeVal == 1 && playlist.size > 1 -> {
                val candidates = playlist.indices.filter { it != currentIndex }
                if (candidates.isNotEmpty()) {
                    nextIndex = candidates.random()
                }
            }
            nextIndex >= playlist.size -> {
                if (repeatModeVal == Player.REPEAT_MODE_ALL) {
                    nextIndex = 0
                } else {
                    exoPlayer?.pause()
                    wasPlaying = false
                    MediaPlaybackStateHolder.updateIsPlaying(false)
                    updateMediaSessionState()
                    updateNotification()
                    return
                }
            }
        }
        if (nextIndex in playlist.indices) {
            currentIndex = nextIndex
            currentFile = playlist[currentIndex]
            MediaPlaybackStateHolder.updatePlaylist(playlist, currentIndex)
            MediaPlaybackStateHolder.updateCurrentFile(currentFile)
            MediaPlaybackStateHolder.updateCurrentPosition(0L)
            MediaPlaybackStateHolder.updateDuration(0L)
            MediaPlaybackStateHolder.updatePlaybackError(null)
            val file = currentFile ?: return
            playTrackAtCurrentIndex(file)
        }
    }

    private fun playPrevious() {
        if (playlist.isEmpty()) return
        if ((exoPlayer?.currentPosition ?: 0L) > 3000L) {
            exoPlayer?.seekTo(0L)
            MediaPlaybackStateHolder.updateCurrentPosition(0L)
            exoPlayer?.play()
            wasPlaying = true
            MediaPlaybackStateHolder.updateIsPlaying(true)
            updateMediaSessionState()
            return
        }
        var prevIndex = currentIndex - 1
        if (prevIndex < 0) {
            val repeatModeVal = MediaPlaybackStateHolder.repeatMode.value
            if (repeatModeVal == Player.REPEAT_MODE_ALL) {
                prevIndex = playlist.size - 1
            } else {
                exoPlayer?.seekTo(0L)
                MediaPlaybackStateHolder.updateCurrentPosition(0L)
                updateMediaSessionState()
                return
            }
        }
        if (prevIndex in playlist.indices) {
            currentIndex = prevIndex
            currentFile = playlist[currentIndex]
            MediaPlaybackStateHolder.updatePlaylist(playlist, currentIndex)
            MediaPlaybackStateHolder.updateCurrentFile(currentFile)
            MediaPlaybackStateHolder.updateCurrentPosition(0L)
            MediaPlaybackStateHolder.updateDuration(0L)
            MediaPlaybackStateHolder.updatePlaybackError(null)
            val file = currentFile ?: return
            playTrackAtCurrentIndex(file)
        }
    }

    private fun handlePlaybackEnded() {
        if (MediaPlaybackStateHolder.sleepTimerMinutes.value == -1) {
            exoPlayer?.pause()
            MediaPlaybackStateHolder.setSleepTimer(0)
            syncPlayerRepeatMode()
            wasPlaying = false
            MediaPlaybackStateHolder.updateIsPlaying(false)
            updateMediaSessionState()
            updateNotification()
            return
        }

        val repeatModeVal = MediaPlaybackStateHolder.repeatMode.value
        val shuffleModeVal = MediaPlaybackStateHolder.shuffleMode.value

        when {
            repeatModeVal == Player.REPEAT_MODE_ONE -> {
                exoPlayer?.seekTo(0L)
                MediaPlaybackStateHolder.updateCurrentPosition(0L)
                exoPlayer?.play()
                wasPlaying = true
                MediaPlaybackStateHolder.updateIsPlaying(true)
                updateMediaSessionState()
            }
            repeatModeVal == Player.REPEAT_MODE_ALL || (shuffleModeVal == 1 && playlist.size > 1) || currentIndex < playlist.size - 1 -> {
                playNext()
            }
            else -> {
                wasPlaying = false
                MediaPlaybackStateHolder.updateIsPlaying(false)
                updateMediaSessionState()
                updateNotification()
            }
        }
    }

    private fun loadMetadataAndNotify(file: FileReference) {
        cachedTitle = file.displayName.substringBeforeLast('.')
        cachedArtist = "Loading..."
        cachedArtwork = null
        updateMediaSessionMetadata(file, cachedTitle, cachedArtist, null)
        updateMediaSessionState()
        updateNotification()

        mainScope.launch {
            val (title, artist, artwork) = withContext(Dispatchers.IO) {
                extractMetadata(file)
            }
            if (currentFile?.uriOrPath == file.uriOrPath) {
                cachedTitle = title ?: file.displayName.substringBeforeLast('.')
                cachedArtist = artist
                cachedArtwork = artwork
                updateMediaSessionMetadata(file, cachedTitle, artist, artwork)
                updateMediaSessionState()
                updateNotification()
            }
        }
    }

    private fun updateMediaSessionState() {
        val player = exoPlayer ?: return
        val isPlaying = player.isPlaying
        val state = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        val playbackSpeed = player.playbackParameters.speed
        val position = player.currentPosition.coerceAtLeast(0L)

        val playbackState = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_STOP
            )
            .setState(state, position, playbackSpeed)
            .build()
        mediaSession?.setPlaybackState(playbackState)
    }

    private fun updateMediaSessionMetadata(file: FileReference, title: String, artist: String, artwork: Bitmap?) {
        val dur = exoPlayer?.duration?.takeIf { it > 0 } ?: 0L
        val resolvedTitle = title.ifBlank { file.displayName.substringBeforeLast('.') }
        val meta = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, resolvedTitle)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM_ARTIST, artist)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, dur)
        if (artwork != null) {
            meta.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork)
            meta.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, artwork)
        }
        mediaSession?.setMetadata(meta.build())
    }

    private fun decodeSampledBitmap(data: ByteArray, reqWidth: Int, reqHeight: Int): Bitmap? {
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
            options.inPreferredConfig = Bitmap.Config.ARGB_8888
            BitmapFactory.decodeByteArray(data, 0, data.size, options)
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractMetadata(file: FileReference): Triple<String?, String, Bitmap?> {
        var retriever: MediaMetadataRetriever? = null
        return try {
            retriever = MediaMetadataRetriever()
            val rawPath = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() } ?: file.uriOrPath
            val cleanPath = if (rawPath.startsWith("file://", ignoreCase = true)) {
                Uri.parse(rawPath).path ?: rawPath.removePrefix("file://")
            } else {
                rawPath
            }
            val localBacking = File(cleanPath)
            if (localBacking.exists() && localBacking.isFile) {
                retriever.setDataSource(localBacking.absolutePath)
            } else {
                retriever.setDataSource(this, Uri.parse(file.uriOrPath))
            }
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
            val pic = retriever.embeddedPicture
            val artwork = if (pic != null) decodeSampledBitmap(pic, 512, 512) else null
            Triple(title, artist, artwork)
        } catch (_: Exception) {
            Triple(null, "Unknown Artist", null)
        } finally {
            try {
                retriever?.release()
            } catch (_: Exception) {}
        }
    }

    private fun updateNotification() {
        val notification = buildNotification()
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!isForegroundServiceStarted) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundServiceStarted = true
            }.onFailure {
                runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
            }
        } else {
            runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Media Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for audio playback"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val file = currentFile ?: return buildEmptyNotification()

        val title = cachedTitle.ifBlank { file.displayName.substringBeforeLast('.') }
        val artist = cachedArtist.ifBlank { "Unknown Artist" }
        val isCurrentlyPlaying = exoPlayer?.isPlaying == true
        val currentPos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val dur = exoPlayer?.duration?.takeIf { it > 0L } ?: 0L

        val playPauseAction = if (isCurrentlyPlaying) {
            NotificationCompat.Action(
                R.drawable.ic_pause,
                "Pause",
                createPendingIntent(ACTION_PAUSE)
            )
        } else {
            NotificationCompat.Action(
                R.drawable.ic_play,
                "Play",
                createPendingIntent(ACTION_PLAY)
            )
        }

        val mediaStyle = MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.let {
            mediaStyle.setMediaSession(it.sessionToken)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_media_notification)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText(file.extension.uppercase())
            .setOngoing(isCurrentlyPlaying)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setStyle(mediaStyle)
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_previous,
                    "Previous",
                    createPendingIntent(ACTION_PREVIOUS)
                )
            )
            .addAction(playPauseAction)
            .addAction(
                NotificationCompat.Action(
                    R.drawable.ic_next,
                    "Next",
                    createPendingIntent(ACTION_NEXT)
                )
            )
            .setContentIntent(createContentIntent())

        if (dur in 1L..Int.MAX_VALUE) {
            builder.setProgress(dur.toInt(), currentPos.coerceIn(0L, dur).toInt(), false)
        }

        val art = cachedArtwork ?: getDefaultArtwork()
        if (art != null) {
            builder.setLargeIcon(art)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }

        return builder.build()
    }

    private fun buildEmptyNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_media_notification)
            .setContentTitle("OpenFile Media Player")
            .setContentText("No media playing")
            .setOngoing(false)
            .build()
    }

    private fun getDefaultArtwork(): Bitmap? {
        return try {
            val drawable = ContextCompat.getDrawable(this, R.drawable.ic_audio_placeholder) ?: return null
            val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun createPendingIntent(action: String): PendingIntent {
        val intent = Intent(this, MediaPlaybackForegroundService::class.java).apply {
            this.action = action
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                action.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                action.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    private fun createContentIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val isPlaying = exoPlayer?.isPlaying == true
        if (!isPlaying) {
            stopForegroundAndRemove()
            stopSelf()
        }
    }

    private fun stopForegroundAndRemove() {
        if (isForegroundServiceStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            isForegroundServiceStarted = false
        }
    }

    override fun onDestroy() {
        MediaPlaybackStateHolder.updateServiceRunning(false)
        sleepTimerJob?.cancel()
        mainScope.cancel()
        stopPositionTracker()
        exoPlayer?.removeListener(playerListener)
        MediaPlaybackStateHolder.releasePlayer()
        mediaSession?.run {
            isActive = false
            release()
        }
        mediaSession = null
        stopForegroundAndRemove()
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(NOTIFICATION_ID)
        cachedArtwork = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
