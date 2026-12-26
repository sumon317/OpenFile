package com.example.core.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import com.example.core.model.ConflictResolution
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

data class AudioExtractionBatchResult(
    val createdFiles: List<File>,
    val skippedNames: List<String>,
    val errors: List<String>,
    val cancelled: Boolean = false
)

data class AudioExtractionItemIssue(
    val displayName: String,
    val status: String,
    val detail: String
)

data class AudioExtractionProgressSnapshot(
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val activeFileName: String = "",
    val activeOutputName: String = "",
    val currentFileFraction: Float = 0f,
    val overallFraction: Float = 0f,
    val elapsedSeconds: Long = 0L,
    val etaSeconds: Long? = null,
    val succeededCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val issues: List<AudioExtractionItemIssue> = emptyList(),
    val isRunning: Boolean = false,
    val isCancelled: Boolean = false,
    val isFinished: Boolean = false,
    val isMinimized: Boolean = false,
    val outputDirLabel: String = "Same folder as video"
)

/**
 * Lossless, zero-reencode audio track extractor using native Android [MediaExtractor] + [MediaMuxer] (#38, #51).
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

    /** Pure JVM: resolves destination file under [conflictResolution] (`null` means skip existing). */
    fun resolveOutputFile(
        outputDir: File,
        sourceDisplayName: String,
        extension: String,
        conflictResolution: ConflictResolution
    ): File? {
        val base = sourceDisplayName
            .substringBeforeLast('.')
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), "_")
            .trim()
            .ifBlank { "extracted_audio" }
        val primary = File(outputDir, "${base}_audio.$extension")
        if (!primary.exists()) return primary
        return when (conflictResolution) {
            ConflictResolution.KEEP_BOTH -> buildUniqueOutputFile(outputDir, sourceDisplayName, extension)
            ConflictResolution.OVERWRITE -> primary
            ConflictResolution.SKIP -> null
        }
    }

    /** Pure JVM: estimates remaining ETA seconds from elapsed time and overall fraction. */
    fun estimateEtaSeconds(elapsedMs: Long, overallFraction: Float): Long? {
        if (elapsedMs < 500L || overallFraction <= 0.02f || overallFraction >= 1f) return null
        val totalEstimatedMs = elapsedMs / overallFraction
        return ((totalEstimatedMs - elapsedMs) / 1000f).toLong().coerceAtLeast(0L)
    }

    suspend fun extractBatch(
        context: Context,
        videos: List<FileReference>,
        outputDirectory: File?
    ): AudioExtractionBatchResult = extractBatchWithProgress(
        context = context,
        videos = videos,
        outputDirectory = outputDirectory,
        conflictResolution = ConflictResolution.KEEP_BOTH,
        onProgress = {}
    )

    suspend fun extractBatchWithProgress(
        context: Context,
        videos: List<FileReference>,
        outputDirectory: File?,
        conflictResolution: ConflictResolution = ConflictResolution.KEEP_BOTH,
        onProgress: (AudioExtractionProgressSnapshot) -> Unit
    ): AudioExtractionBatchResult = withContext(Dispatchers.IO) {
        val created = mutableListOf<File>()
        val skipped = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val issues = mutableListOf<AudioExtractionItemIssue>()
        val total = videos.size
        val dirLabel = outputDirectory?.absolutePath ?: "Same folder as video"

        // Upfront validation when a custom output folder was requested.
        if (outputDirectory != null) {
            val ready = (outputDirectory.exists() || outputDirectory.mkdirs()) &&
                outputDirectory.isDirectory &&
                outputDirectory.canWrite()
            if (!ready) {
                val msg = "Output folder is not writable: ${outputDirectory.absolutePath}"
                onProgress(
                    AudioExtractionProgressSnapshot(
                        totalCount = total,
                        failedCount = total,
                        issues = listOf(AudioExtractionItemIssue("Output folder", "Failed", msg)),
                        isRunning = false,
                        isFinished = true,
                        outputDirLabel = dirLabel
                    )
                )
                return@withContext AudioExtractionBatchResult(emptyList(), emptyList(), listOf(msg))
            }
        }

        val startedAtMs = System.currentTimeMillis()
        var lastEmitAtMs = 0L
        var cancelled = false

        fun emit(
            idx: Int,
            activeName: String,
            outputName: String,
            fileFraction: Float,
            force: Boolean = false,
            running: Boolean = true,
            finished: Boolean = false,
            isCancelledFlag: Boolean = false
        ) {
            val now = System.currentTimeMillis()
            if (!force && now - lastEmitAtMs < 100L) return
            lastEmitAtMs = now
            val elapsedMs = (now - startedAtMs).coerceAtLeast(0L)
            val overall = if (total == 0) 1f else (((idx - 1).coerceAtLeast(0) + fileFraction.coerceIn(0f, 1f)) / total.toFloat()).coerceIn(0f, 1f)
            onProgress(
                AudioExtractionProgressSnapshot(
                    currentIndex = idx.coerceIn(0, total),
                    totalCount = total,
                    activeFileName = activeName,
                    activeOutputName = outputName,
                    currentFileFraction = fileFraction.coerceIn(0f, 1f),
                    overallFraction = if (finished && !isCancelledFlag) 1f else overall,
                    elapsedSeconds = elapsedMs / 1000L,
                    etaSeconds = if (running) estimateEtaSeconds(elapsedMs, overall) else null,
                    succeededCount = created.size,
                    skippedCount = skipped.size,
                    failedCount = errors.size,
                    issues = issues.toList(),
                    isRunning = running,
                    isCancelled = isCancelledFlag,
                    isFinished = finished,
                    outputDirLabel = dirLabel
                )
            )
        }

        try {
            for ((pos, video) in videos.withIndex()) {
                currentCoroutineContext().ensureActive()
                val itemNumber = pos + 1
                emit(itemNumber, video.displayName, "", 0f, force = true)

                // Never silently fall back to the source folder when the user picked a custom destination.
                val targetDir = if (outputDirectory != null) {
                    if ((outputDirectory.exists() || outputDirectory.mkdirs()) &&
                        outputDirectory.isDirectory &&
                        outputDirectory.canWrite()
                    ) {
                        outputDirectory
                    } else {
                        null
                    }
                } else {
                    video.parentUriOrPath?.let { File(it) }
                        ?.takeIf { it.exists() && it.isDirectory && it.canWrite() }
                }
                if (targetDir == null) {
                    val detail = if (outputDirectory != null) {
                        "Output folder is not writable: ${outputDirectory.absolutePath}"
                    } else {
                        "No writable local folder"
                    }
                    errors += "${video.displayName}: $detail"
                    issues += AudioExtractionItemIssue(video.displayName, "Failed", detail)
                    continue
                }

                val result = extractSingle(
                    context = context,
                    video = video,
                    outputDir = targetDir,
                    conflictResolution = conflictResolution,
                    onSampleProgress = { outputName, fraction ->
                        emit(itemNumber, video.displayName, outputName, fraction)
                    }
                )
                result.onSuccess { outFile ->
                    if (outFile == null) {
                        skipped += "${video.displayName} (already exists)"
                        issues += AudioExtractionItemIssue(video.displayName, "Skipped", "Output file already exists")
                    } else {
                        created += outFile
                    }
                }.onFailure { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    if (err is UnsupportedAudioTrackException) {
                        skipped += "${video.displayName} (${err.reason})"
                        issues += AudioExtractionItemIssue(video.displayName, "Skipped", err.reason)
                    } else {
                        val detail = err.message ?: "Extraction failed"
                        errors += "${video.displayName}: $detail"
                        issues += AudioExtractionItemIssue(video.displayName, "Failed", detail)
                    }
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            cancelled = true
            emit(
                idx = (created.size + skipped.size + errors.size).coerceAtMost(total),
                activeName = "",
                outputName = "",
                fileFraction = 0f,
                force = true,
                running = false,
                finished = true,
                isCancelledFlag = true
            )
            throw ce
        }

        emit(total, "", "", 1f, force = true, running = false, finished = true, isCancelledFlag = cancelled)
        AudioExtractionBatchResult(createdFiles = created, skippedNames = skipped, errors = errors, cancelled = cancelled)
    }

    private suspend fun extractSingle(
        context: Context,
        video: FileReference,
        outputDir: File,
        conflictResolution: ConflictResolution,
        onSampleProgress: (outputName: String, fraction: Float) -> Unit
    ): Result<File?> {
        val extractor = MediaExtractor()
        var pfd: ParcelFileDescriptor? = null
        var muxer: MediaMuxer? = null
        var tempFile: File? = null
        var muxerStarted = false

        return runCatching {
            val localPath = video.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }
                ?: if (video.providerType == ProviderType.LOCAL && !video.uriOrPath.startsWith("content://")) {
                    video.uriOrPath.removePrefix("file://")
                } else null
            val localFile = localPath?.let { File(it) }?.takeIf { it.exists() && it.isFile }
            val extLower = video.displayName.substringAfterLast('.', "").lowercase()
            val requiresFfmpeg = MediaContainerSupport.shouldUseFfmpegExtractor(
                localPath ?: video.uriOrPath,
                video.displayName,
                video.mimeType
            ) || extLower in setOf("rmvb", "rm", "wmv", "flv", "avi", "asf")
            try {
                if (localFile != null) {
                    extractor.setDataSource(localFile.absolutePath)
                } else {
                    pfd = context.contentResolver.openFileDescriptor(Uri.parse(video.uriOrPath), "r")
                        ?: throw IllegalStateException("Cannot open video file")
                    extractor.setDataSource(pfd!!.fileDescriptor)
                }
            } catch (ioErr: Exception) {
                if (requiresFfmpeg) {
                    throw UnsupportedAudioTrackException("container .$extLower requires software demuxing (not supported for lossless copy)")
                }
                throw ioErr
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

            val destination = resolveOutputFile(outputDir, video.displayName, ext, conflictResolution)
                ?: return@runCatching null

            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                runCatching { audioFormat.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)
            } else 0L

            extractor.selectTrack(audioTrackIdx)
            // Write to temp file first so OVERWRITE never destroys an existing file if extraction fails or cancels.
            val stageFile = if (conflictResolution == ConflictResolution.OVERWRITE && destination.exists()) {
                File(outputDir, ".${destination.name}.extract_${System.nanoTime()}.tmp")
            } else {
                destination
            }
            tempFile = stageFile

            val maxInputSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                runCatching { audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }
                    .getOrDefault(DEFAULT_BUFFER_SIZE)
                    .coerceIn(DEFAULT_BUFFER_SIZE, MAX_BUFFER_SIZE)
            } else {
                DEFAULT_BUFFER_SIZE
            }

            val buffer = ByteBuffer.allocate(maxInputSize)
            val bufferInfo = MediaCodec.BufferInfo()

            muxer = MediaMuxer(stageFile.absolutePath, outputFormat)
            val muxerTrack = muxer!!.addTrack(audioFormat)
            muxer!!.start()
            muxerStarted = true

            onSampleProgress(destination.name, 0f)
            var lastPtsUs = -1L
            var sampleCount = 0
            while (true) {
                if ((sampleCount and 0x3F) == 0) {
                    currentCoroutineContext().ensureActive()
                }
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTime = extractor.sampleTime.coerceAtLeast(0L)
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = if (sampleTime <= lastPtsUs) lastPtsUs + 1L else sampleTime
                lastPtsUs = bufferInfo.presentationTimeUs
                bufferInfo.flags = extractor.sampleFlags
                muxer!!.writeSampleData(muxerTrack, buffer, bufferInfo)
                sampleCount++
                if (durationUs > 0L && (sampleCount and 0x3F) == 0) {
                    onSampleProgress(destination.name, (sampleTime.toFloat() / durationUs.toFloat()).coerceIn(0f, 0.99f))
                }
                if (!extractor.advance()) break
            }

            if (muxerStarted) {
                runCatching { muxer?.stop() }
                muxerStarted = false
            }
            runCatching { muxer?.release() }
            muxer = null

            if (stageFile != destination) {
                val backup = if (destination.exists()) {
                    File(outputDir, ".${destination.name}.bak_${System.nanoTime()}")
                } else null
                val movedOld = if (backup != null) destination.renameTo(backup) else false
                if (!stageFile.renameTo(destination)) {
                    try {
                        stageFile.copyTo(destination, overwrite = true)
                        stageFile.delete()
                        if (movedOld) backup?.delete()
                    } catch (copyErr: Throwable) {
                        if (movedOld && backup?.exists() == true) backup.renameTo(destination)
                        throw copyErr
                    }
                } else if (movedOld) {
                    backup?.delete()
                }
            }
            onSampleProgress(destination.name, 1f)
            destination
        }.onFailure {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
                muxerStarted = false
            }
            runCatching { muxer?.release() }
            muxer = null
            runCatching { tempFile?.delete() }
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
