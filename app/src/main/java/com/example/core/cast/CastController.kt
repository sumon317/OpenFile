package com.example.core.cast

import android.content.Context
import com.example.core.model.FileReference
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicBoolean

data class CastRemoteState(
    val isConnected: Boolean = false,
    val deviceName: String = "",
    val mediaTitle: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

/**
 * Sends local audio and video media to a connected Cast device (Android TV / Chromecast)
 * and exposes remote playback controls (play/pause, seek, stop, disconnect).
 *
 * The file is served from this device over [LocalHttpFileServer] because the TV
 * cannot read the phone's storage directly.
 */
object CastController {

    private var server: LocalHttpFileServer? = null
    private val listenerRegistered = AtomicBoolean(false)

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "wma", "amr", "mid", "midi", "aiff"
    )

    private val sessionCleanupListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionStarted(session: CastSession, sessionId: String) = Unit
        override fun onSessionStartFailed(session: CastSession, error: Int) = stopServer()
        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionEnded(session: CastSession, error: Int) = stopServer()
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = Unit
        override fun onSessionResumeFailed(session: CastSession, error: Int) = stopServer()
        override fun onSessionSuspended(session: CastSession, reason: Int) = stopServer()
    }

    private fun ensureSessionCleanupListener(castContext: CastContext) {
        if (listenerRegistered.compareAndSet(false, true)) {
            runCatching {
                castContext.sessionManager.addSessionManagerListener(
                    sessionCleanupListener,
                    CastSession::class.java
                )
            }.onFailure {
                listenerRegistered.set(false)
            }
        }
    }

    /** True when a Cast device is connected. Must be called from the main thread. */
    fun isConnected(context: Context): Boolean =
        runCatching {
            val castContext = CastContext.getSharedInstance(context.applicationContext)
            ensureSessionCleanupListener(castContext)
            castContext.sessionManager.currentCastSession?.isConnected == true
        }.getOrDefault(false)

    /** Resolves whether [fileRef] should be cast with music or movie metadata. */
    fun isAudioMedia(fileRef: FileReference): Boolean {
        val mime = fileRef.mimeType.lowercase()
        if (mime.startsWith("audio/")) return true
        if (mime.startsWith("video/")) return false
        return fileRef.extension.lowercase() in AUDIO_EXTENSIONS
    }

    private val CAST_EXTENSION_MIME_MAP = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "avi" to "video/x-msvideo",
        "ts" to "video/mp2t",
        "3gp" to "video/3gpp",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "flac" to "audio/flac",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "opus" to "audio/ogg"
    )

    /** Resolves an appropriate MIME type for casting [fileRef]. */
    fun resolveCastMimeType(fileRef: FileReference): String {
        val declared = fileRef.mimeType.trim()
        if (declared.isNotBlank() && declared != "*/*" && declared != "application/octet-stream") {
            return declared
        }
        val ext = fileRef.extension.lowercase().trimStart('.')
            .ifBlank { fileRef.displayName.substringAfterLast('.', "").lowercase() }
        CAST_EXTENSION_MIME_MAP[ext]?.let { return it }
        return if (isAudioMedia(fileRef)) "audio/mpeg" else "video/mp4"
    }

    /** Reads the current Cast session and remote playback status (call on main thread). */
    fun queryRemoteState(context: Context): CastRemoteState = runCatching {
        val castContext = CastContext.getSharedInstance(context.applicationContext)
        ensureSessionCleanupListener(castContext)
        val session = castContext.sessionManager.currentCastSession
        if (session == null || !session.isConnected) {
            return@runCatching CastRemoteState(isConnected = false)
        }
        val client = session.remoteMediaClient
        val mediaInfo = client?.mediaInfo
        val status = client?.mediaStatus
        val title = mediaInfo?.metadata?.getString(MediaMetadata.KEY_TITLE).orEmpty()
        val playing = status?.playerState == MediaStatus.PLAYER_STATE_PLAYING ||
            status?.playerState == MediaStatus.PLAYER_STATE_BUFFERING
        val position = (client?.approximateStreamPosition ?: 0L).coerceAtLeast(0L)
        val duration = (mediaInfo?.streamDuration ?: 0L).coerceAtLeast(0L)
        CastRemoteState(
            isConnected = true,
            deviceName = session.castDevice?.friendlyName.orEmpty().ifBlank { "Cast Device" },
            mediaTitle = title,
            isPlaying = playing,
            positionMs = position,
            durationMs = duration
        )
    }.getOrDefault(CastRemoteState(isConnected = false))

    fun togglePlayPause(context: Context) {
        runCatching {
            val client = CastContext.getSharedInstance(context.applicationContext)
                .sessionManager.currentCastSession?.remoteMediaClient ?: return
            if (client.isPlaying) client.pause() else client.play()
        }
    }

    fun seekTo(context: Context, positionMs: Long) {
        runCatching {
            val client = CastContext.getSharedInstance(context.applicationContext)
                .sessionManager.currentCastSession?.remoteMediaClient ?: return
            val opts = MediaSeekOptions.Builder()
                .setPosition(positionMs.coerceAtLeast(0L))
                .build()
            client.seek(opts)
        }
    }

    fun seekBy(context: Context, deltaMs: Long) {
        runCatching {
            val client = CastContext.getSharedInstance(context.applicationContext)
                .sessionManager.currentCastSession?.remoteMediaClient ?: return
            val duration = (client.mediaInfo?.streamDuration ?: Long.MAX_VALUE).coerceAtLeast(0L)
            val target = (client.approximateStreamPosition + deltaMs).coerceIn(0L, duration)
            val opts = MediaSeekOptions.Builder().setPosition(target).build()
            client.seek(opts)
        }
    }

    fun stopPlayback(context: Context) {
        runCatching {
            CastContext.getSharedInstance(context.applicationContext)
                .sessionManager.currentCastSession?.remoteMediaClient?.stop()
        }
        stopServer()
    }

    fun disconnect(context: Context) {
        runCatching {
            CastContext.getSharedInstance(context.applicationContext)
                .sessionManager.endCurrentSession(true)
        }
        stopServer()
    }

    private val excludedInterfacePrefixes = listOf(
        "tun", "tap", "ppp", "rmnet", "ccmni", "v4-rmnet", "dummy", "docker", "br-"
    )
    private val preferredInterfacePrefixes = listOf("wlan", "swlan", "softap", "eth", "en", "ap")

    /** This device's LAN IPv4 address that the TV can reach (preferring Wi-Fi/Ethernet). */
    fun localIpv4Address(): String? = runCatching {
        val candidates = NetworkInterface.getNetworkInterfaces()
            ?.toList()
            .orEmpty()
            .filter { iface ->
                iface.isUp && !iface.isLoopback &&
                    excludedInterfacePrefixes.none { prefix -> iface.name.startsWith(prefix, ignoreCase = true) }
            }
            .flatMap { iface ->
                iface.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    .map { addr -> iface.name.lowercase() to addr }
            }

        candidates.firstOrNull { (name, addr) ->
            addr.isSiteLocalAddress && preferredInterfacePrefixes.any { name.startsWith(it) }
        }?.second?.hostAddress
            ?: candidates.firstOrNull { (_, addr) -> addr.isSiteLocalAddress }?.second?.hostAddress
            ?: candidates.firstOrNull()?.second?.hostAddress
    }.getOrNull()

    /**
     * Serves [fileRef]'s local backing file over HTTP and loads it on the connected
     * Cast device using the default media receiver.
     */
    suspend fun castLocalFile(
        context: Context,
        fileRef: FileReference,
        waitForConnectionMs: Long = 8_000L
    ): Result<Unit> = runCatching {
        val appContext = context.applicationContext

        // Play Services Cast SDK requires main-thread access.
        val client = withContext(Dispatchers.Main) {
            val castContext = CastContext.getSharedInstance(appContext)
            ensureSessionCleanupListener(castContext)

            // The session connects asynchronously after the user picks a device.
            val deadline = System.currentTimeMillis() + waitForConnectionMs
            while (castContext.sessionManager.currentCastSession?.isConnected != true &&
                System.currentTimeMillis() < deadline
            ) {
                delay(250)
            }
            val session = castContext.sessionManager.currentCastSession
                ?.takeIf { it.isConnected }
                ?: throw IllegalStateException("No TV connected - tap Cast and pick a device first.")
            session.remoteMediaClient
                ?: throw IllegalStateException("Cast session is not ready.")
        }

        val castMimeType = resolveCastMimeType(fileRef)
        val mediaUrl = withContext(Dispatchers.IO) {
            val host = localIpv4Address()
                ?: throw IllegalStateException("No local network address found - connect to Wi-Fi.")

            val localPath = fileRef.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                ?: fileRef.uriOrPath
            val localFile = File(localPath)
            if (!localFile.exists() || !localFile.isFile) {
                throw IllegalStateException("File is not available locally: ${fileRef.displayName}")
            }
            if (com.example.core.apps.AppManagerEngine.isBlockedAppPrivateFile(appContext, localFile)) {
                throw SecurityException("Refusing to cast app-private internal file.")
            }

            stopServer()
            val httpServer = LocalHttpFileServer(localFile, castMimeType, bindAddress = host)
            synchronized(CastController) {
                server = httpServer
            }
            httpServer.start()
            httpServer.url(host)
        }

        val mediaType = if (isAudioMedia(fileRef)) {
            MediaMetadata.MEDIA_TYPE_MUSIC_TRACK
        } else {
            MediaMetadata.MEDIA_TYPE_MOVIE
        }
        val mediaMetadata = MediaMetadata(mediaType).apply {
            putString(MediaMetadata.KEY_TITLE, fileRef.displayName)
        }
        val mediaInfo = MediaInfo.Builder(mediaUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(castMimeType)
            .setMetadata(mediaMetadata)
            .build()
        val loadRequest = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfo)
            .setAutoplay(true)
            .build()

        try {
            withContext(Dispatchers.Main) {
                client.load(loadRequest)
            }
        } catch (t: Throwable) {
            stopServer()
            throw t
        }
        Unit
    }

    @Synchronized
    fun stopServer() {
        server?.stop()
        server = null
    }
}
