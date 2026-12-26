package com.example.core.cast

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.example.core.model.FileReference
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.common.images.WebImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicBoolean

data class ExtractedCastMetadata(
    val title: String,
    val artist: String = "",
    val albumArtist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkBytes: ByteArray? = null,
    val artworkMimeType: String? = null
)

data class CastRemoteState(
    val isConnected: Boolean = false,
    val deviceName: String = "",
    val mediaTitle: String = "",
    val mediaArtist: String = "",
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
    private var stagedArtworkFile: File? = null
    private val listenerRegistered = AtomicBoolean(false)

    private val FOLDER_ART_CANDIDATES = listOf(
        "cover.jpg", "cover.jpeg", "cover.png", "cover.webp",
        "folder.jpg", "folder.jpeg", "folder.png", "folder.webp",
        "album.jpg", "album.jpeg", "album.png", "album.webp",
        "front.jpg", "front.jpeg", "front.png"
    )

    /** Removes file extension and normalizes underscores for clean fallback Cast titles (#35). */
    fun cleanTitleFromFileName(displayName: String): String {
        val stripped = displayName.substringBeforeLast('.', missingDelimiterValue = displayName).trim()
        return stripped.replace('_', ' ').replace(Regex("\\s+"), " ").trim().ifBlank { displayName }
    }

    /** Detects image MIME type from magic header bytes so Cast receivers render artwork reliably (#35). */
    fun detectImageMimeType(bytes: ByteArray?): String? {
        if (bytes == null || bytes.size < 12) return null
        if ((bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xD8 &&
            (bytes[2].toInt() and 0xFF) == 0xFF
        ) return "image/jpeg"
        if ((bytes[0].toInt() and 0xFF) == 0x89 &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) return "image/png"
        if (bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) return "image/webp"
        if (bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte()
        ) return "image/gif"
        return null
    }

    /** Looks for a sibling album-art image when an audio file has no embedded APIC picture (#35). */
    fun findFolderCoverArt(parentDir: File?): File? {
        if (parentDir == null || !parentDir.isDirectory) return null
        val children = parentDir.listFiles() ?: return null
        val byLower = children.filter { it.isFile && it.length() in 1L..(10L * 1024L * 1024L) }
            .associateBy { it.name.lowercase() }
        for (name in FOLDER_ART_CANDIDATES) {
            byLower[name]?.let { return it }
        }
        return null
    }

    private fun imageMimeToExtension(mimeType: String?): String = when (mimeType?.lowercase()) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        else -> "jpg"
    }

    private fun imageExtensionToMime(file: File): String = when (file.extension.lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "image/jpeg"
    }

    private fun extractLocalCastMetadata(localFile: File, displayName: String, isAudio: Boolean): ExtractedCastMetadata {
        val fallbackTitle = cleanTitleFromFileName(displayName)
        var title = ""
        var artist = ""
        var albumArtist = ""
        var album = ""
        var durationMs = 0L
        var artBytes: ByteArray? = null
        var artMime: String? = null
        var retriever: MediaMetadataRetriever? = null
        try {
            retriever = MediaMetadataRetriever()
            retriever.setDataSource(localFile.absolutePath)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim().orEmpty()
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim().orEmpty()
            albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim().orEmpty()
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim().orEmpty()
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            if (isAudio) {
                val pic = retriever.embeddedPicture
                if (pic != null && pic.isNotEmpty() && pic.size <= 10 * 1024 * 1024) {
                    artBytes = pic
                    artMime = detectImageMimeType(pic) ?: "image/jpeg"
                }
            } else {
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        1_000_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        640,
                        360
                    ) ?: retriever.frameAtTime
                } else {
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                }
                if (frame != null) {
                    val out = java.io.ByteArrayOutputStream()
                    frame.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
                    val jpg = out.toByteArray()
                    frame.recycle()
                    if (jpg.isNotEmpty() && jpg.size <= 2 * 1024 * 1024) {
                        artBytes = jpg
                        artMime = "image/jpeg"
                    }
                }
            }
        } catch (_: Throwable) {
            // Fall back cleanly to filename when a container lacks readable tags.
        } finally {
            runCatching { retriever?.release() }
        }
        return ExtractedCastMetadata(
            title = title.ifBlank { fallbackTitle },
            artist = artist,
            albumArtist = albumArtist.ifBlank { artist },
            album = album,
            durationMs = durationMs,
            artworkBytes = artBytes,
            artworkMimeType = artMime
        )
    }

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
        if (com.example.core.media.isPlaylistFileReference(fileRef)) return false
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
        val artist = mediaInfo?.metadata?.getString(MediaMetadata.KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: mediaInfo?.metadata?.getString(MediaMetadata.KEY_ALBUM_ARTIST)
                ?.takeIf { it.isNotBlank() }
            ?: mediaInfo?.metadata?.getString(MediaMetadata.KEY_SUBTITLE).orEmpty()
        val playing = status?.playerState == MediaStatus.PLAYER_STATE_PLAYING ||
            status?.playerState == MediaStatus.PLAYER_STATE_BUFFERING
        val position = (client?.approximateStreamPosition ?: 0L).coerceAtLeast(0L)
        val duration = (mediaInfo?.streamDuration ?: 0L).coerceAtLeast(0L)
        CastRemoteState(
            isConnected = true,
            deviceName = session.castDevice?.friendlyName.orEmpty().ifBlank { "Cast Device" },
            mediaTitle = title,
            mediaArtist = artist,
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

        val isAudio = isAudioMedia(fileRef)
        val castMimeType = resolveCastMimeType(fileRef)
        val (mediaUrl, artworkUrl, extractedMeta) = withContext(Dispatchers.IO) {
            val host = localIpv4Address()
                ?: throw IllegalStateException("No local network address found - connect to Wi-Fi.")

            val rawPath = fileRef.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                ?: fileRef.uriOrPath
            val localPath = if (rawPath.startsWith("file://", ignoreCase = true)) {
                Uri.parse(rawPath).path ?: rawPath.removePrefix("file://")
            } else {
                rawPath
            }
            if (localPath.startsWith("content://", ignoreCase = true)) {
                throw IllegalStateException("This file must be saved locally before casting: ${fileRef.displayName}")
            }
            val localFile = File(localPath)
            if (!localFile.exists() || !localFile.isFile) {
                throw IllegalStateException("File is not available locally: ${fileRef.displayName}")
            }
            if (com.example.core.apps.AppManagerEngine.isBlockedAppPrivateFile(appContext, localFile)) {
                throw SecurityException("Refusing to cast app-private internal file.")
            }

            stopServer()
            val meta = extractLocalCastMetadata(localFile, fileRef.displayName, isAudio)
            var tempArt: File? = null
            var artFileToServe: File? = null
            var artMimeToServe: String? = null
            val embedded = meta.artworkBytes
            if (embedded != null && embedded.isNotEmpty()) {
                val artDir = File(appContext.cacheDir, "cast_artwork").apply { mkdirs() }
                val ext = imageMimeToExtension(meta.artworkMimeType)
                val out = File(artDir, "current_cover.$ext")
                runCatching {
                    out.writeBytes(embedded)
                    tempArt = out
                    artFileToServe = out
                    artMimeToServe = meta.artworkMimeType ?: "image/jpeg"
                }
            } else if (isAudio) {
                findFolderCoverArt(localFile.parentFile)?.let { cover ->
                    artFileToServe = cover
                    artMimeToServe = imageExtensionToMime(cover)
                }
            }

            val httpServer = LocalHttpFileServer(
                file = localFile,
                contentType = castMimeType,
                bindAddress = host,
                artworkFile = artFileToServe,
                artworkContentType = artMimeToServe
            )
            synchronized(CastController) {
                server = httpServer
                stagedArtworkFile = tempArt
            }
            httpServer.start()
            Triple(httpServer.url(host), httpServer.artworkUrl(host), meta)
        }

        val mediaType = if (isAudio) {
            MediaMetadata.MEDIA_TYPE_MUSIC_TRACK
        } else {
            MediaMetadata.MEDIA_TYPE_MOVIE
        }
        val mediaMetadata = MediaMetadata(mediaType).apply {
            putString(MediaMetadata.KEY_TITLE, extractedMeta.title)
            if (extractedMeta.artist.isNotBlank()) {
                putString(MediaMetadata.KEY_ARTIST, extractedMeta.artist)
            }
            if (isAudio) {
                if (extractedMeta.albumArtist.isNotBlank()) {
                    putString(MediaMetadata.KEY_ALBUM_ARTIST, extractedMeta.albumArtist)
                }
                if (extractedMeta.album.isNotBlank()) {
                    putString(MediaMetadata.KEY_ALBUM_TITLE, extractedMeta.album)
                }
            }
            if (!artworkUrl.isNullOrBlank()) {
                addImage(WebImage(Uri.parse(artworkUrl)))
            }
        }
        val mediaInfoBuilder = MediaInfo.Builder(mediaUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(castMimeType)
            .setMetadata(mediaMetadata)
        if (extractedMeta.durationMs > 0L) {
            mediaInfoBuilder.setStreamDuration(extractedMeta.durationMs)
        }
        val mediaInfo = mediaInfoBuilder.build()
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
        stagedArtworkFile?.let { runCatching { it.delete() } }
        stagedArtworkFile = null
    }
}
