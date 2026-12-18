package com.example.core.filesystem

import com.example.core.database.OpenFileDao
import com.example.core.database.TransferJobEntity
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Publishes the progress of an archive operation (extract/compress) as a
 * [TransferJobEntity], so the in-app Transfer Queue, the bottom progress strip and
 * the ongoing notification all show live progress for it.
 *
 * Usage: [start], then [report] from the archive engine's progress callback, and one
 * of [complete] / [fail] / [cancel] at the end.
 */
class ArchiveProgressTracker(
    private val dao: OpenFileDao,
    private val operationType: String,
    private val title: String,
    private val sourcePath: String = "",
    private val destPath: String = "",
    initialTotalBytes: Long = 0L
) {
    val jobId: String = UUID.randomUUID().toString()

    private var entity = TransferJobEntity(
        jobId = jobId,
        operationType = operationType,
        title = title,
        sourceProvider = "LOCAL",
        sourceUriOrPath = sourcePath,
        destProvider = "LOCAL",
        destUriOrPath = destPath,
        totalBytes = initialTotalBytes.coerceAtLeast(0L),
        transferredBytes = 0L,
        totalFiles = 0,
        processedFiles = 0,
        status = "RUNNING"
    )
    private var lastWriteMs = 0L

    suspend fun start() {
        dao.upsertTransferJob(entity)
    }

    /** Throttled progress write - safe to call from the extraction loop. */
    suspend fun report(
        processedFiles: Int,
        transferredBytes: Long,
        totalFiles: Int = entity.totalFiles,
        totalBytes: Long = entity.totalBytes
    ) {
        val now = System.currentTimeMillis()
        entity = entity.copy(
            transferredBytes = maxOf(transferredBytes, entity.transferredBytes),
            processedFiles = maxOf(processedFiles, entity.processedFiles),
            totalFiles = maxOf(totalFiles, entity.totalFiles),
            totalBytes = maxOf(totalBytes, entity.totalBytes),
            updatedAt = now
        )
        if (now - lastWriteMs < 400L) return
        lastWriteMs = now
        dao.upsertTransferJob(entity)
    }

    suspend fun complete() = finalize("COMPLETED", null)

    suspend fun fail(message: String) = finalize("FAILED", message)

    suspend fun cancel() = finalize("CANCELLED", "Cancelled by user")

    private suspend fun finalize(status: String, errorMessage: String?) {
        withContext(NonCancellable) {
            entity = entity.copy(
                status = status,
                errorMessage = errorMessage,
                totalBytes = maxOf(entity.totalBytes, entity.transferredBytes),
                totalFiles = maxOf(entity.totalFiles, entity.processedFiles),
                updatedAt = System.currentTimeMillis()
            )
            runCatching { dao.upsertTransferJob(entity) }
        }
    }
}
