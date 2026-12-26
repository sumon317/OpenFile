package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Extracts the first video frame through a silent, headless Media3 player.
 *
 * The platform [android.media.MediaMetadataRetriever] only understands codecs and
 * containers supported by the device's media framework; this grabber reuses the app's
 * Media3 + NextLib FFmpeg stack instead, so it also works for legacy containers
 * (MPEG-PS, M2TS, ...) that the platform cannot open.
 */
object Media3VideoFrameGrabber {

    private const val TAG = "Media3FrameGrabber"
    // Serialize headless frame grabs so scrolling through many legacy videos never spawns
    // overlapping ExoPlayer + FFmpeg decoder instances.
    private val grabSemaphore = Semaphore(1)

    internal fun buildSilentTrackParameters(base: TrackSelectionParameters): TrackSelectionParameters =
        base.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()

    internal fun hasSelectableVideoTrack(tracks: Tracks): Boolean =
        tracks.groups.any { group -> group.type == C.TRACK_TYPE_VIDEO && group.length > 0 }

    /**
     * Returns a [Bitmap] of the first decodable frame of [path], or null when the file
     * cannot be demuxed/decoded within [timeoutMs].
     *
     * Strictly silent: audio/text tracks are disabled, volume is forced to 0, audio focus
     * is never requested, and playback stays paused (`playWhenReady = false`).
     *
     * Blocking - call from a background thread.
     */
    fun grabFirstFrame(
        context: Context,
        path: String,
        targetPx: Int = 128,
        timeoutMs: Long = 6_000L
    ): Bitmap? {
        val acquired = runCatching {
            grabSemaphore.tryAcquire(timeoutMs, TimeUnit.MILLISECONDS)
        }.getOrDefault(false)
        if (!acquired) return null

        val appContext = context.applicationContext
        val handlerThread = HandlerThread("openfile-frame-grabber")
        handlerThread.start()
        val handler = Handler(handlerThread.looper)
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<Bitmap?>(null)
        val readerRef = AtomicReference<ImageReader?>(null)
        val playerRef = AtomicReference<ExoPlayer?>(null)

        try {
            val posted = handler.post {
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

                    val player = ExoPlayer.Builder(appContext, NextRenderersFactory(appContext))
                        .setMediaSourceFactory(sourceFactory)
                        .setLooper(handler.looper)
                        .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
                        .build()
                    player.volume = 0f
                    player.trackSelectionParameters = buildSilentTrackParameters(player.trackSelectionParameters)
                    player.playWhenReady = false
                    playerRef.set(player)

                    player.addListener(object : Player.Listener {
                        override fun onVideoSizeChanged(videoSize: VideoSize) {
                            if (readerRef.get() != null || videoSize.width <= 0 || videoSize.height <= 0) return
                            val scale = targetPx.toFloat() / maxOf(videoSize.width, videoSize.height)
                            val width = (videoSize.width * scale).toInt().coerceAtLeast(1)
                            val height = (videoSize.height * scale).toInt().coerceAtLeast(1)
                            val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
                            imageReader.setOnImageAvailableListener({ ir ->
                                runCatching {
                                    val image = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                                    try {
                                        resultRef.compareAndSet(null, imageToBitmap(image))
                                    } finally {
                                        image.close()
                                    }
                                }
                                latch.countDown()
                            }, handler)
                            readerRef.set(imageReader)
                            player.setVideoSurface(imageReader.surface)
                        }

                        override fun onTracksChanged(tracks: Tracks) {
                            if (!tracks.isEmpty && !hasSelectableVideoTrack(tracks)) {
                                latch.countDown()
                            }
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_ENDED) {
                                latch.countDown()
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            latch.countDown()
                        }
                    })

                    player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
                    player.prepare()
                } catch (t: Throwable) {
                    Log.d(TAG, "Frame grab setup failed: ${t.javaClass.simpleName}")
                    latch.countDown()
                }
            }
            if (posted) {
                latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Frame grab failed: ${t.javaClass.simpleName}")
        } finally {
            val releaseLatch = CountDownLatch(1)
            val postedRelease = handler.post {
                try {
                    runCatching { playerRef.getAndSet(null)?.release() }
                    runCatching { readerRef.getAndSet(null)?.close() }
                } finally {
                    releaseLatch.countDown()
                }
            }
            if (postedRelease) {
                runCatching { releaseLatch.await(2_000L, TimeUnit.MILLISECONDS) }
            }
            runCatching { handlerThread.quitSafely() }
            grabSemaphore.release()
        }
        val result = resultRef.get()
        Log.d(TAG, if (result != null) "Frame grabbed" else "No frame extracted")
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
