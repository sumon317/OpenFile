package com.example.core.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

data class AudioExtractionBatchResult(
    val createdFiles: List<File>,
    val skippedNames: List<String>,
    val errors: List<String>
)

/**
 * Lossless, zero-reencode audio track extractor using native Android [MediaExtractor] + [MediaMuxer] (#38).
 * Copies compressed audio samples directly without decoding/re-encoding, keeping memory and CPU usage minimal.
 */
object VideoAudioExtractor {

    private const val DEFAULT_BUFFER_SIZE = 256 * 1024
    private const val MAX_BUFFER_SIZE = 2 * 1024 * 1024

    /** Pure JVM: maps an audio track MIME type to a supported output muxer format & extension. */
    fun resolveOutputContainer(audioMime: String): Pair<Int, String>? = when (audioMime.lowercase()) {
        "audio/mp4a-latm", "audio/aac", "audio/3gpp", "audio/amr-wb" ->
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 to "m4a"
        "audio/opus", "audio/vorbis" ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG to "ogg"
            } else {
                MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM to "webm"
            }
        else -> null
    }

    /** Pure JVM: creates a collision-free output [File] inside [outputDir]. */
    fun buildUniqueOutputFile(outputDir: File, sourceDisplayName: String, extension: String): File {
        val base = sourceDisplayName
            .substringBeforeLast('.')
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), "_")
            .trim()
            .ifBlank { "extracted_audio" }
        var candidate = File(outputDir, "${base}_audio.$extension")
        var idx = 1
        while (candidate.exists() && idx < 500) {
            candidate = File(outputDir, "${base}_audio_$idx.$extension")
            idx++
        }
        return candidate
    }

    suspend fun extractBatch(
        context: Context,
        videos: List<FileReference>,
        outputDirectory: File?
    ): AudioExtractionBatchResult = withContext(Dispatchers.IO) {
        val created = mutableListOf<File>()
        val skipped = mutableListOf<String>()
        val errors = mutableListOf<String>()

        for (video in videos) {
            val fallbackDir = video.parentUriOrPath?.let { File(it) }
                ?.takeIf { it.exists() && it.isDirectory && it.canWrite() }
            val targetDir = outputDirectory?.takeIf { it.exists() && it.isDirectory && it.canWrite() }
                ?: fallbackDir
            if (targetDir == null) {
                errors += "${video.displayName}: No writable local folder"
                continue
            }

            val result = extractSingle(context, video, targetDir)
            result.onSuccess { outFile ->
                created += outFile
            }.onFailure { err ->
                if (err is UnsupportedAudioTrackException) {
                    skipped += "${video.displayName} (${err.reason})"
                } else {
                    errors += "${video.displayName}: ${err.message ?: "Extraction failed"}"
                }
            }
        }

        AudioExtractionBatchResult(createdFiles = created, skippedNames = skipped, errors = errors)
    }

    private fun extractSingle(
        context: Context,
        video: FileReference,
        outputDir: File
    ): Result<File> {
        val extractor = MediaExtractor()
        var pfd: ParcelFileDescriptor? = null
        var muxer: MediaMuxer? = null
        var outFile: File? = null
        var muxerStarted = false

        return runCatching {
            val localPath = video.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                ?: if (video.providerType == ProviderType.LOCAL && !video.uriOrPath.startsWith("content://")) {
                    video.uriOrPath
                } else null
            val localFile = localPath?.let { File(it) }?.takeIf { it.exists() && it.isFile }
            if (localFile != null) {
                extractor.setDataSource(localFile.absolutePath)
            } else {
                pfd = context.contentResolver.openFileDescriptor(Uri.parse(video.uriOrPath), "r")
                    ?: throw IllegalStateException("Cannot open video file")
                extractor.setDataSource(pfd!!.fileDescriptor)
            }

            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            var audioMime = ""
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/", ignoreCase = true)) {
                    audioTrackIdx = i
                    audioFormat = format
                    audioMime = mime
                    break
                }
            }

            if (audioTrackIdx < 0 || audioFormat == null) {
                throw UnsupportedAudioTrackException("no audio track")
            }

            val (outputFormat, ext) = resolveOutputContainer(audioMime)
                ?: throw UnsupportedAudioTrackException("codec $audioMime not muxable")

            extractor.selectTrack(audioTrackIdx)
            val destination = buildUniqueOutputFile(outputDir, video.displayName, ext)
            outFile = destination

            val maxInputSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                runCatching { audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }
                    .getOrDefault(DEFAULT_BUFFER_SIZE)
                    .coerceIn(DEFAULT_BUFFER_SIZE, MAX_BUFFER_SIZE)
            } else {
                DEFAULT_BUFFER_SIZE
            }

            val buffer = ByteBuffer.allocate(maxInputSize)
            val bufferInfo = MediaCodec.BufferInfo()

            muxer = MediaMuxer(destination.absolutePath, outputFormat)
            val muxerTrack = muxer!!.addTrack(audioFormat)
            muxer!!.start()
            muxerStarted = true

            var lastPtsUs = -1L
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTime = extractor.sampleTime.coerceAtLeast(0L)
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = if (sampleTime <= lastPtsUs) lastPtsUs + 1L else sampleTime
                lastPtsUs = bufferInfo.presentationTimeUs
                bufferInfo.flags = extractor.sampleFlags
                muxer!!.writeSampleData(muxerTrack, buffer, bufferInfo)
                if (!extractor.advance()) break
            }

            destination
        }.onFailure {
            runCatching { outFile?.delete() }
        }.also {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            runCatching { pfd?.close() }
        }
    }

    private class UnsupportedAudioTrackException(val reason: String) : Exception(reason)
}
