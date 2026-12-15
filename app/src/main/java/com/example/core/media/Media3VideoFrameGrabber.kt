package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.graphics.PixelFormat
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Extracts the first video frame through a headless Media3 player.
 *
 * The platform [android.media.MediaMetadataRetriever] only understands codecs and
 * containers supported by the device's media framework; this grabber reuses the app's
 * Media3 + NextLib FFmpeg stack instead, so it also works for legacy containers
 * (MPEG-PS, M2TS, ...) that the platform cannot open.
 */
object Media3VideoFrameGrabber {

    private const val TAG = "Media3FrameGrabber"

    /**
     * Returns a [Bitmap] of the first decodable frame of [path], or null when the file
     * cannot be demuxed/decoded within [timeoutMs].
     *
     * Blocking - call from a background thread.
     */
    fun grabFirstFrame(
        context: Context,
        path: String,
        targetPx: Int = 128,
        timeoutMs: Long = 6_000L
    ): Bitmap? {
        val appContext = context.applicationContext
        val handlerThread = HandlerThread("openfile-frame-grabber")
        handlerThread.start()
        val handler = Handler(handlerThread.looper)
        val latch = CountDownLatch(1)
        var result: Bitmap? = null
        var reader: ImageReader? = null
        var player: ExoPlayer? = null

        try {
            val extractorsFactory = DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)
            val primaryFactory: MediaSource.Factory = DefaultMediaSourceFactory(appContext, extractorsFactory)
            val ffmpegFactory = FfmpegMediaSourceFactory(DefaultDataSource.Factory(appContext))
            val sourceFactory = object : MediaSource.Factory by primaryFactory {
                override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                    val itemPath = mediaItem.localConfiguration?.uri?.path.orEmpty()
                    return if (MediaContainerSupport.shouldUseFfmpegExtractor(itemPath)) {
                        ffmpegFactory.createMediaSource(mediaItem)
                    } else {
                        primaryFactory.createMediaSource(mediaItem)
                    }
                }
            }

            player = ExoPlayer.Builder(appContext, DefaultRenderersFactory(appContext))
                .setMediaSourceFactory(sourceFactory)
                .setLooper(handler.looper)
                .build()

            player.addListener(object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (reader != null || videoSize.width <= 0 || videoSize.height <= 0) return
                    val scale = targetPx.toFloat() / maxOf(videoSize.width, videoSize.height)
                    val width = (videoSize.width * scale).toInt().coerceAtLeast(1)
                    val height = (videoSize.height * scale).toInt().coerceAtLeast(1)
                    val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
                    imageReader.setOnImageAvailableListener({ ir ->
                        runCatching {
                            val image = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                            result = imageToBitmap(image)
                            image.close()
                        }
                        latch.countDown()
                    }, handler)
                    reader = imageReader
                    player?.setVideoSurface(imageReader.surface)
                }

                override fun onPlayerError(error: PlaybackException) {
                    latch.countDown()
                }
            })

            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
            player.prepare()
            player.playWhenReady = true
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            Log.d(TAG, "Frame grab failed for $path: ${t.message}")
        } finally {
            runCatching { player?.release() }
            runCatching { reader?.close() }
            runCatching { handlerThread.quitSafely() }
        }
        Log.d(TAG, if (result != null) "Frame grabbed for $path" else "No frame for $path")
        return result
    }

    private fun imageToBitmap(image: android.media.Image): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val padded = Bitmap.createBitmap(
            image.width + rowPadding / pixelStride,
            image.height,
            Bitmap.Config.ARGB_8888
        )
        padded.copyPixelsFromBuffer(buffer)
        return if (rowPadding == 0) padded else {
            Bitmap.createBitmap(padded, 0, 0, image.width, image.height).also { padded.recycle() }
        }
    }
}
