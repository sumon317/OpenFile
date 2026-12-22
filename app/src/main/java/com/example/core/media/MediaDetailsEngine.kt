package com.example.core.media

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.core.model.FileCategory
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/** One label/value pair rendered in the Properties sheet's Media Details section. */
data class MediaDetailField(val label: String, val value: String)

/** Type-aware media metadata for the Properties sheet (#27). */
data class MediaDetails(
    val kind: String,
    val fields: List<MediaDetailField>
)

/**
 * Extracts image/video/audio metadata for the Properties sheet without blocking the UI:
 * decode bounds + EXIF for images, MediaExtractor tracks (codecs, resolution, FPS, sample
 * rate, channels, bitrate) and MediaMetadataRetriever tags for audio/video.
 *
 * Every field is best-effort: unsupported containers/keys are simply omitted so the sheet
 * degrades gracefully (RMVB, stripped EXIF, remote files without a backing path, ...).
 */
object MediaDetailsEngine {

    fun isMediaFile(file: FileReference): Boolean {
        if (file.isDirectory) return false
        val ext = file.extension.lowercase()
        return ext in FileCategory.IMAGES.extensions ||
            ext in FileCategory.VIDEOS.extensions ||
            ext in FileCategory.AUDIO.extensions
    }

    suspend fun load(context: Context, file: FileReference): MediaDetails? = withContext(Dispatchers.IO) {
        runCatching {
            if (file.isDirectory) return@runCatching null
            val ext = file.extension.lowercase()
            when {
                ext in FileCategory.IMAGES.extensions -> loadImageDetails(context, file)
                ext in FileCategory.VIDEOS.extensions -> loadAvDetails(context, file, isVideo = true)
                ext in FileCategory.AUDIO.extensions -> loadAvDetails(context, file, isVideo = false)
                else -> null
            }
        }.getOrNull()
    }

    private fun localFile(file: FileReference): File? {
        val backing = file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
        if (backing != null) return File(backing)
        return if (file.providerType == ProviderType.LOCAL && !file.uriOrPath.startsWith("content://")) {
            File(file.uriOrPath)
        } else {
            null
        }
    }

    private fun openStream(context: Context, file: FileReference) =
        context.contentResolver.openInputStream(Uri.parse(file.uriOrPath))

    // ---------------------------------------------------------------------------------------------
    // Images
    // ---------------------------------------------------------------------------------------------

    private fun loadImageDetails(context: Context, file: FileReference): MediaDetails {
        val fields = mutableListOf<MediaDetailField>()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            val local = localFile(file)
            if (local != null && local.exists()) {
                BitmapFactory.decodeFile(local.absolutePath, bounds)
            } else {
                openStream(context, file)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            }
        }
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            fields += MediaDetailField("Resolution", "${bounds.outWidth} × ${bounds.outHeight} px")
            val megapixels = bounds.outWidth.toLong() * bounds.outHeight.toLong() / 1_000_000.0
            fields += MediaDetailField("Megapixels", String.format(Locale.US, "%.1f MP", megapixels))
        }

        val exif = runCatching {
            val local = localFile(file)
            if (local != null && local.exists()) {
                ExifInterface(local.absolutePath)
            } else {
                openStream(context, file)?.use { ExifInterface(it) }
            }
        }.getOrNull()
        if (exif != null) {
            orientationLabel(exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL))
                ?.let { fields += MediaDetailField("Orientation", it) }
            exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?.takeIf { it.isNotBlank() }
                ?.let { fields += MediaDetailField("Captured", formatExifDate(it)) }
            val flash = runCatching { exif.getAttributeInt(ExifInterface.TAG_FLASH, -1) }.getOrDefault(-1)
            if (flash >= 0) {
                fields += MediaDetailField("Flash", if ((flash and 1) != 0) "Fired" else "Off")
            }
            exif.getAttribute(ExifInterface.TAG_MAKE)?.takeIf { it.isNotBlank() }
                ?.let { make ->
                    val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
                    fields += MediaDetailField("Camera", listOf(make.trim(), model).filter { it.isNotBlank() }.joinToString(" "))
                }
        }

        colorAlphaLabel(bounds.outMimeType ?: file.mimeType)
            ?.let { fields += MediaDetailField("Color / Alpha", it) }

        return MediaDetails(kind = "Image", fields = fields)
    }

    // ---------------------------------------------------------------------------------------------
    // Audio / Video
    // ---------------------------------------------------------------------------------------------

    private fun loadAvDetails(context: Context, file: FileReference, isVideo: Boolean): MediaDetails {
        val fields = mutableListOf<MediaDetailField>()
        val local = localFile(file)
        val uri = Uri.parse(file.uriOrPath)

        val extractor = MediaExtractor()
        var pfd: android.os.ParcelFileDescriptor? = null
        var durationMs = 0L
        try {
            if (local != null && local.exists()) {
                extractor.setDataSource(local.absolutePath)
            } else {
                pfd = context.contentResolver.openFileDescriptor(uri, "r")
                val fd = pfd?.fileDescriptor ?: throw IllegalStateException("Cannot open media source")
                extractor.setDataSource(fd)
            }

            for (i in 0 until extractor.trackCount) {
                val format = runCatching { extractor.getTrackFormat(i) }.getOrNull() ?: continue
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && isVideo) {
                    fields += MediaDetailField("Video Codec", codecLabel(mime))
                    val w = formatInt(format, MediaFormat.KEY_WIDTH)
                    val h = formatInt(format, MediaFormat.KEY_HEIGHT)
                    if (w != null && h != null) {
                        fields += MediaDetailField("Video Resolution", "$w × $h px")
                    }
                    formatInt(format, MediaFormat.KEY_FRAME_RATE)
                        ?.let { fields += MediaDetailField("Frame Rate", "$it fps") }
                    formatInt(format, MediaFormat.KEY_BIT_RATE)
                        ?.takeIf { it > 0 }
                        ?.let { fields += MediaDetailField("Video Bitrate", formatBitrate(it)) }
                    formatInt(format, MediaFormat.KEY_ROTATION)
                        ?.takeIf { it != 0 }
                        ?.let { fields += MediaDetailField("Rotation", "$it°") }
                } else if (mime.startsWith("audio/")) {
                    fields += MediaDetailField("Audio Codec", codecLabel(mime))
                    formatInt(format, MediaFormat.KEY_SAMPLE_RATE)
                        ?.takeIf { it > 0 }
                        ?.let { fields += MediaDetailField("Sample Rate", formatSampleRate(it)) }
                    formatInt(format, MediaFormat.KEY_CHANNEL_COUNT)
                        ?.takeIf { it > 0 }
                        ?.let { fields += MediaDetailField("Channels", channelLayout(it)) }
                    formatInt(format, MediaFormat.KEY_BIT_RATE)
                        ?.takeIf { it > 0 }
                        ?.let { fields += MediaDetailField("Audio Bitrate", formatBitrate(it)) }
                }
            }

            // Duration + tags via MediaMetadataRetriever (best effort on every container)
            val retriever = MediaMetadataRetriever()
            try {
                runCatching {
                    if (local != null && local.exists()) {
                        retriever.setDataSource(local.absolutePath)
                    } else {
                        retriever.setDataSource(context, uri)
                    }
                }
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                if (!isVideo) {
                    listOf(
                        "Title" to MediaMetadataRetriever.METADATA_KEY_TITLE,
                        "Artist" to MediaMetadataRetriever.METADATA_KEY_ARTIST,
                        "Album" to MediaMetadataRetriever.METADATA_KEY_ALBUM,
                        "Year" to MediaMetadataRetriever.METADATA_KEY_YEAR
                    ).forEach { (label, key) ->
                        retriever.extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
                            ?.let { fields += MediaDetailField(label, it) }
                    }
                }
            } finally {
                runCatching { retriever.release() }
            }
        } catch (_: Throwable) {
            // Unsupported/remote source: fall through with whatever was collected.
        } finally {
            runCatching { extractor.release() }
            runCatching { pfd?.close() }
        }

        if (durationMs > 0L) {
            fields.add(
                0,
                MediaDetailField("Duration", VideoMetadataCache.formatDuration(durationMs))
            )
        }
        return MediaDetails(kind = if (isVideo) "Video" else "Audio", fields = fields)
    }

    private fun formatInt(format: MediaFormat, key: String): Int? =
        runCatching { if (format.containsKey(key)) format.getInteger(key) else null }.getOrNull()

    // ---------------------------------------------------------------------------------------------
    // Pure formatting helpers (unit-tested)
    // ---------------------------------------------------------------------------------------------

    fun codecLabel(mime: String?): String {
        val normalized = mime?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            normalized.isEmpty() -> "Unknown"
            normalized == "video/avc" -> "H.264 (AVC)"
            normalized == "video/hevc" -> "HEVC (H.265)"
            normalized == "video/av01" -> "AV1"
            normalized == "video/x-vnd.on2.vp9" -> "VP9"
            normalized.startsWith("video/x-vnd.on2.vp8") -> "VP8"
            normalized == "video/mp4v-es" -> "MPEG-4"
            normalized == "video/mpeg2" -> "MPEG-2"
            normalized == "video/3gpp" -> "H.263"
            normalized == "audio/mp4a-latm" -> "AAC"
            normalized == "audio/mpeg" -> "MP3"
            normalized == "audio/flac" -> "FLAC"
            normalized == "audio/opus" -> "Opus"
            normalized == "audio/vorbis" -> "Vorbis"
            normalized == "audio/amr-wb" -> "AMR-WB"
            normalized == "audio/amr-nb" -> "AMR-NB"
            normalized == "audio/raw" -> "PCM"
            normalized == "audio/ac3" -> "AC-3"
            normalized == "audio/eac3" -> "E-AC-3"
            else -> normalized.substringAfter('/').uppercase(Locale.ROOT)
        }
    }

    fun channelLayout(channels: Int): String = when (channels) {
        1 -> "Mono"
        2 -> "Stereo"
        3 -> "2.1"
        4 -> "Quad"
        5 -> "5.0"
        6 -> "5.1"
        7 -> "6.1"
        8 -> "7.1"
        else -> "$channels channels"
    }

    fun formatSampleRate(hz: Int): String {
        if (hz <= 0) return "Unknown"
        val khz = hz / 1000.0
        return if (hz % 1000 == 0) {
            String.format(Locale.US, "%.0f kHz", khz)
        } else {
            String.format(Locale.US, "%.1f kHz", khz)
        }
    }

    fun formatBitrate(bitsPerSecond: Int): String {
        if (bitsPerSecond <= 0) return "Unknown"
        return if (bitsPerSecond >= 1_000_000) {
            String.format(Locale.US, "%.1f Mbps", bitsPerSecond / 1_000_000.0)
        } else {
            "${(bitsPerSecond + 500) / 1000} kbps"
        }
    }

    fun orientationLabel(exifOrientation: Int): String? = when (exifOrientation) {
        ExifInterface.ORIENTATION_NORMAL -> "Normal"
        ExifInterface.ORIENTATION_ROTATE_90 -> "Rotated 90° CW"
        ExifInterface.ORIENTATION_ROTATE_180 -> "Rotated 180°"
        ExifInterface.ORIENTATION_ROTATE_270 -> "Rotated 270° CW"
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Flipped horizontally"
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flipped vertically"
        ExifInterface.ORIENTATION_TRANSPOSE -> "Transposed"
        ExifInterface.ORIENTATION_TRANSVERSE -> "Transversed"
        else -> null
    }

    /** EXIF timestamps look like `2026:12:20 11:45:00`; render them in the user's locale format. */
    fun formatExifDate(raw: String): String {
        return runCatching {
            val parsed = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(raw.trim())
                ?: return raw.trim()
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(parsed)
        }.getOrDefault(raw.trim())
    }

    fun colorAlphaLabel(mime: String?): String? {
        val normalized = mime?.lowercase(Locale.ROOT).orEmpty()
        return when {
            normalized.contains("png") -> "Alpha-capable (PNG)"
            normalized.contains("webp") -> "Alpha-capable (WebP)"
            normalized.contains("gif") -> "Alpha-capable (GIF)"
            normalized.contains("jpeg") || normalized.contains("jpg") -> "Opaque (JPEG)"
            normalized.contains("heic") || normalized.contains("heif") -> "Opaque (HEIF)"
            normalized.isBlank() -> null
            else -> null
        }
    }
}
