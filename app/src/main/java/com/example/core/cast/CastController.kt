package com.example.core.cast

import android.content.Context
import com.example.core.model.FileReference
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Sends local media to a connected Cast device (TV / Chromecast).
 *
 * The file is served from this device over [LocalHttpFileServer] because the TV
 * cannot read the phone's storage directly.
 */
object CastController {

    private var server: LocalHttpFileServer? = null

    /** True when a Cast device is connected. */
    fun isConnected(context: Context): Boolean =
        runCatching {
            CastContext.getSharedInstance(context).sessionManager.currentCastSession?.isConnected == true
        }.getOrDefault(false)

    /** This device's LAN IPv4 address that the TV can reach. */
    fun localIpv4Address(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull()
            ?.hostAddress
    }.getOrNull()

    /**
     * Serves [fileRef]'s local backing file over HTTP and loads it on the connected
     * Cast device using the default media receiver.
     */
    suspend fun castLocalFile(
        context: Context,
        fileRef: FileReference,
        waitForConnectionMs: Long = 8_000L
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val castContext = CastContext.getSharedInstance(context)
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
                val client = session.remoteMediaClient
                    ?: throw IllegalStateException("Cast session is not ready.")
                val host = localIpv4Address()
                    ?: throw IllegalStateException("No local network address found - connect to Wi-Fi.")

                val localPath = fileRef.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                    ?: fileRef.uriOrPath
                val localFile = File(localPath)
                if (!localFile.exists() || !localFile.isFile) {
                    throw IllegalStateException("File is not available locally: ${fileRef.displayName}")
                }

                server?.stop()
                val httpServer = LocalHttpFileServer(
                    localFile,
                    fileRef.mimeType.ifBlank { "video/mp4" }
                )
                server = httpServer
                httpServer.start()

                val mediaMetadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                    putString(MediaMetadata.KEY_TITLE, fileRef.displayName)
                }
                val mediaInfo = MediaInfo.Builder(httpServer.url(host))
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                    .setContentType(fileRef.mimeType.ifBlank { "video/mp4" })
                    .setMetadata(mediaMetadata)
                    .build()

                client.load(mediaInfo)
                Unit
            }
        }

    fun stopServer() {
        server?.stop()
        server = null
    }
}
