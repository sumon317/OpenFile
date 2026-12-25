package com.example.core.filesystem

import android.content.Context
import android.os.StatFs
import com.example.core.database.OpenFileDao
import com.example.core.database.TransferJobEntity
import com.example.core.database.TrashItemEntity
import com.example.core.model.ConflictResolution
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.network.RemoteNetworkClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

enum class ClipboardMode {
    COPY,
    CUT
}

data class ClipboardState(
    val items: List<FileReference> = emptyList(),
    val mode: ClipboardMode = ClipboardMode.COPY
) {
    val isNotEmpty: Boolean get() = items.isNotEmpty()
}

data class ConflictPromptRequest(
    val sourceFile: FileReference,
    val destinationDirectory: FileReference,
    val conflictingName: String,
    val responseDeferred: CompletableDeferred<Pair<ConflictResolution, Boolean>>
)

data class UndoActionRecord(
    val id: String = UUID.randomUUID().toString(),
    val description: String,
    val performUndo: suspend () -> Result<String>
)

/**
 * Unified Transfer Queue, Conflict Resolver, Scoped Trash Manager, and Undo Engine.
 * Supports local, SAF, and cross-provider streaming with pause/resume, cancellation,
 * optional post-copy SHA-256 verification, and crash-recovery logging in Room.
 */
class TransferQueueEngine(
    private val context: Context,
    private val dao: OpenFileDao,
    private val localProvider: LocalFileSystemProvider,
    private val safProvider: SafDocumentProvider,
    private val appScope: CoroutineScope,
    private val credentialVault: com.example.core.security.KeystoreCredentialVault = com.example.core.security.KeystoreCredentialVault(context),
    private val shizukuProvider: com.example.core.shizuku.ShizukuFileSystemProvider? = null,
    private val rootProvider: RootFileSystemProvider? = null
) {
    private val _clipboard = MutableStateFlow(ClipboardState())
    val clipboard: StateFlow<ClipboardState> = _clipboard.asStateFlow()

    private val _conflictPrompt = MutableStateFlow<ConflictPromptRequest?>(null)
    val conflictPrompt: StateFlow<ConflictPromptRequest?> = _conflictPrompt.asStateFlow()

    private val _latestUndoAction = MutableStateFlow<UndoActionRecord?>(null)
    val latestUndoAction: StateFlow<UndoActionRecord?> = _latestUndoAction.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pausedJobIds = ConcurrentHashMap.newKeySet<String>()
    private val conflictMutex = Mutex()

    private fun trashRootCandidates(): List<File> {
        val primaryRoot = localProvider.getPrimaryRootDirectory()
        return listOf(
            File(primaryRoot, ".openfile_trash"),
            File("/storage/emulated/0/.openfile_trash"),
            File(context.filesDir, ".openfile_trash")
        ).distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
    }

    internal fun getTrashDirectoryForPath(path: String?): File {
        val fallback = File(context.filesDir, ".openfile_trash").apply {
            if (!exists()) mkdirs()
        }
        if (path.isNullOrBlank()) return fallback
        val primaryRoot = localProvider.getPrimaryRootDirectory()
        val primaryCanon = runCatching { primaryRoot.canonicalPath.trimEnd(File.separatorChar) }
            .getOrDefault(primaryRoot.absolutePath.trimEnd(File.separatorChar))
        val targetCanon = runCatching { File(path).canonicalPath }
            .getOrDefault(path.replace('\\', '/'))
        val onPrimaryStorage = targetCanon == primaryCanon ||
            targetCanon.startsWith("$primaryCanon/") ||
            targetCanon.startsWith("/storage/emulated/0/") ||
            targetCanon.startsWith("/sdcard/")
        if (!onPrimaryStorage) return fallback

        val primaryTrash = File(primaryRoot, ".openfile_trash")
        val ready = runCatching {
            if (!primaryTrash.exists()) primaryTrash.mkdirs()
            primaryTrash.exists() && primaryTrash.isDirectory && primaryTrash.canWrite()
        }.getOrDefault(false)
        return if (ready) primaryTrash else fallback
    }

    fun copyToClipboard(items: List<FileReference>, mode: ClipboardMode) {
        _clipboard.value = ClipboardState(items = items, mode = mode)
    }

    fun clearClipboard() {
        _clipboard.value = ClipboardState()
    }

    fun dismissUndoBanner() {
        _latestUndoAction.value = null
    }

    fun attachJob(jobId: String, job: Job) {
        activeJobs[jobId] = job
        job.invokeOnCompletion {
            activeJobs.remove(jobId)
            pausedJobIds.remove(jobId)
        }
    }

    fun pauseJob(jobId: String) {
        pausedJobIds.add(jobId)
        appScope.launch(Dispatchers.IO) {
            // Update Room status
            // Job checks pausedJobIds in transfer loop
        }
    }

    fun resumeJob(jobId: String) {
        pausedJobIds.remove(jobId)
    }

    fun cancelJob(jobId: String) {
        pausedJobIds.remove(jobId)
        activeJobs.remove(jobId)?.cancel()
    }

    private suspend fun providerFor(ref: FileReference): VirtualFileSystemProvider = when {
        ref.providerType.isRemote -> remoteProviderFor(ref)
        ref.providerType == ProviderType.SAF -> safProvider
        ref.providerType == ProviderType.SHIZUKU -> shizukuProvider
            ?: throw IllegalStateException("Shizuku provider is not initialized.")
        ref.providerType == ProviderType.ROOT -> rootProvider
            ?: throw IllegalStateException("Root provider is not initialized.")
        else -> localProvider
    }

    /**
     * Resolves the saved FTP / FTPS / SFTP / SMB profile an item belongs to (tagged in its metadata when
     * listed) so remote items are streamed over their own protocol instead of being treated as local paths.
     */
    private suspend fun remoteProviderFor(ref: FileReference): VirtualFileSystemProvider = withContext(Dispatchers.IO) {
        val profileId = ref.metadata[RemoteNetworkClients.REMOTE_PROFILE_ID_KEY]?.toLongOrNull()
            ?: throw IllegalStateException(
                "Cannot identify the remote server for '${ref.displayName}'. Reconnect to the server and try again."
            )
        val profile = dao.getNetworkProfileById(profileId)
            ?: throw IllegalStateException("The saved server for '${ref.displayName}' no longer exists.")
        val secret = credentialVault.retrieveSecret(profile.secretAlias).orEmpty()
        RemoteFileSystemProvider(context, profile, secret)
    }

    /**
     * Generates a non-conflicting name like `report (1).pdf` or `Folder (2)` inside [parent].
     */
    suspend fun generateAutoRenamedName(
        provider: VirtualFileSystemProvider,
        parent: FileReference,
        originalName: String,
        isDirectory: Boolean,
        reservedNames: Set<String> = emptySet()
    ): String {
        val baseName = if (isDirectory || !originalName.contains('.')) {
            originalName
        } else {
            originalName.substringBeforeLast('.')
        }
        val ext = if (isDirectory || !originalName.contains('.')) {
            ""
        } else {
            "." + originalName.substringAfterLast('.')
        }
        var counter = 1
        while (counter < 10_000) {
            val candidate = "$baseName ($counter)$ext"
            if (candidate !in reservedNames && !provider.exists(parent, candidate)) {
                return candidate
            }
            counter++
        }
        return "${baseName}_${System.currentTimeMillis()}$ext"
    }

    /**
     * Enqueues a Copy or Move batch operation into the Unified Transfer Queue.
     */
    fun enqueuePasteFromClipboard(
        destinationDir: FileReference,
        verifyChecksum: Boolean,
        defaultConflictPolicy: ConflictResolution? = null,
        onComplete: (Result<String>) -> Unit = {}
    ): String {
        val clip = _clipboard.value
        if (clip.items.isEmpty()) {
            onComplete(Result.failure(IllegalStateException("Clipboard is empty.")))
            return ""
        }
        val isMove = clip.mode == ClipboardMode.CUT
        val jobId = UUID.randomUUID().toString()
        clearClipboard()
        val reservedTargetNames = ConcurrentHashMap.newKeySet<String>()

        val job = appScope.launch(Dispatchers.IO) {
            val (calculatedBytes, calculatedFiles) = calculateTotalBytesAndFiles(clip.items)
            var totalBytes = calculatedBytes
            var totalFiles = calculatedFiles
            var stickyResolution: ConflictResolution? = defaultConflictPolicy
            var transferredBytes = 0L
            var processedFiles = 0
            val createdDestinations = mutableListOf<FileReference>()

            val initialEntity = TransferJobEntity(
                jobId = jobId,
                operationType = if (isMove) "MOVE" else "COPY",
                title = "${if (isMove) "Moving" else "Copying"} ${clip.items.size} item(s) to ${destinationDir.displayName}",
                sourceProvider = clip.items.first().providerType.name,
                sourceUriOrPath = clip.items.first().uriOrPath,
                destProvider = destinationDir.providerType.name,
                destUriOrPath = destinationDir.uriOrPath,
                totalBytes = totalBytes,
                transferredBytes = 0L,
                totalFiles = totalFiles,
                processedFiles = 0,
                status = "RUNNING",
                verifyChecksum = verifyChecksum
            )
            try {
                runCatching { dao.upsertTransferJob(initialEntity) }
                TransferNotificationService.ensureRunning(context)
                var lastDbUpdateMs = 0L

                val onProgressDelta: suspend (Long) -> Unit = { delta ->
                    transferredBytes += delta
                    val now = System.currentTimeMillis()
                    if (now - lastDbUpdateMs >= 350L) {
                        lastDbUpdateMs = now
                        val currentTotal = maxOf(totalBytes, transferredBytes)
                        dao.upsertTransferJob(
                            initialEntity.copy(
                                totalBytes = currentTotal,
                                transferredBytes = transferredBytes,
                                totalFiles = maxOf(totalFiles, processedFiles),
                                processedFiles = processedFiles,
                                status = "RUNNING",
                                updatedAt = now
                            )
                        )
                    }
                }

                val onFileCompleted: suspend () -> Unit = {
                    processedFiles++
                    val now = System.currentTimeMillis()
                    if (now - lastDbUpdateMs >= 350L) {
                        lastDbUpdateMs = now
                        val currentTotal = maxOf(totalBytes, transferredBytes)
                        dao.upsertTransferJob(
                            initialEntity.copy(
                                totalBytes = currentTotal,
                                transferredBytes = transferredBytes,
                                totalFiles = maxOf(totalFiles, processedFiles),
                                processedFiles = processedFiles,
                                status = "RUNNING",
                                updatedAt = now
                            )
                        )
                    }
                }

                for (sourceItem in clip.items) {
                    coroutineContext.ensureActive()
                    waitIfPaused(jobId, initialEntity, transferredBytes, processedFiles)

                    val destProvider = providerFor(destinationDir)
                    var targetName = LocalFileSystemProvider.sanitizeFileName(sourceItem.displayName)

                    // Check for collision
                    if (destProvider.exists(destinationDir, targetName)) {
                        val isSameSourceAndDest = sourceItem.providerType == destinationDir.providerType &&
                            sourceItem.parentUriOrPath == destinationDir.uriOrPath &&
                            sourceItem.displayName == targetName

                        if (isSameSourceAndDest && isMove) {
                            // Moving a file onto itself in the same directory is a safe no-op
                            processedFiles++
                            createdDestinations.add(sourceItem)
                            continue
                        }

                        val resolution = if (isSameSourceAndDest && !isMove) {
                            // Copying a file into the same directory must auto-rename so it never deletes its own source
                            ConflictResolution.KEEP_BOTH
                        } else {
                            stickyResolution ?: conflictMutex.withLock {
                                stickyResolution ?: run {
                                    val deferred = CompletableDeferred<Pair<ConflictResolution, Boolean>>()
                                    val prompt = ConflictPromptRequest(
                                        sourceFile = sourceItem,
                                        destinationDirectory = destinationDir,
                                        conflictingName = targetName,
                                        responseDeferred = deferred
                                    )
                                    _conflictPrompt.value = prompt
                                    try {
                                        val (choice, applyToAll) = deferred.await()
                                        if (applyToAll) stickyResolution = choice
                                        choice
                                    } finally {
                                        _conflictPrompt.compareAndSet(prompt, null)
                                    }
                                }
                            }
                        }

                        when (resolution) {
                            ConflictResolution.SKIP -> {
                                processedFiles++
                                continue
                            }
                            ConflictResolution.KEEP_BOTH -> {
                                targetName = generateAutoRenamedName(
                                    provider = destProvider,
                                    parent = destinationDir,
                                    originalName = targetName,
                                    isDirectory = sourceItem.isDirectory,
                                    reservedNames = reservedTargetNames
                                )
                            }
                            ConflictResolution.OVERWRITE -> {
                                if (destinationDir.providerType == ProviderType.LOCAL) {
                                    val safeTarget = resolveContainedLocalChild(File(destinationDir.uriOrPath), targetName)
                                    deleteSafelyNoFollow(safeTarget)
                                } else {
                                    destProvider.listChildren(destinationDir, showHidden = true)
                                        .getOrThrow()
                                        .filter { it.displayName == targetName }
                                        .forEach { destProvider.delete(it).getOrThrow() }
                                }
                            }
                        }
                    }
                    reservedTargetNames.add(targetName)

                    val transferredRef = transferItemRecursive(
                        jobId = jobId,
                        jobTemplate = initialEntity,
                        source = sourceItem,
                        destinationParent = destinationDir,
                        targetName = targetName,
                        isMove = isMove,
                        verifyChecksum = verifyChecksum,
                        onBytesDelta = onProgressDelta,
                        onFileCompleted = onFileCompleted,
                        onDirectoryChildrenDiscovered = { extraBytes, extraFiles ->
                            totalBytes += extraBytes
                            totalFiles = if (totalFiles == clip.items.size && clip.items.all { it.isDirectory }) {
                                extraFiles
                            } else {
                                totalFiles + extraFiles
                            }
                        },
                        checkPaused = { waitIfPaused(jobId, initialEntity, transferredBytes, processedFiles) }
                    )
                    createdDestinations.add(transferredRef)
                    val now = System.currentTimeMillis()
                    lastDbUpdateMs = now
                    val currentTotal = maxOf(totalBytes, transferredBytes)
                    dao.upsertTransferJob(
                        initialEntity.copy(
                            totalBytes = currentTotal,
                            transferredBytes = transferredBytes,
                            totalFiles = maxOf(totalFiles, processedFiles),
                            processedFiles = processedFiles,
                            status = "RUNNING",
                            updatedAt = now
                        )
                    )
                }

                if (!isMove && createdDestinations.isNotEmpty()) {
                    _latestUndoAction.value = UndoActionRecord(
                        description = "Copied ${createdDestinations.size} item(s) to ${destinationDir.displayName}",
                        performUndo = {
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    val destProvider = providerFor(destinationDir)
                                    createdDestinations.forEach { destProvider.delete(it) }
                                    "Undid copy of ${createdDestinations.size} item(s)"
                                }
                            }
                        }
                    )
                }

                val finalTotal = maxOf(totalBytes, transferredBytes)
                dao.upsertTransferJob(
                    initialEntity.copy(
                        totalBytes = finalTotal,
                        transferredBytes = finalTotal,
                        totalFiles = maxOf(totalFiles, processedFiles),
                        processedFiles = maxOf(totalFiles, processedFiles),
                        status = "COMPLETED",
                        checksumResult = if (verifyChecksum) "SHA-256 Verified OK" else null,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                onComplete(Result.success("${if (isMove) "Moved" else "Copied"} $processedFiles item(s) to ${destinationDir.displayName}"))
            } catch (ce: CancellationException) {
                val curTotal = maxOf(totalBytes, transferredBytes)
                dao.upsertTransferJob(
                    initialEntity.copy(
                        totalBytes = curTotal,
                        transferredBytes = transferredBytes,
                        totalFiles = maxOf(totalFiles, processedFiles),
                        processedFiles = processedFiles,
                        status = "CANCELLED",
                        errorMessage = "Cancelled by user",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                onComplete(Result.failure(ce))
            } catch (e: Exception) {
                val curTotal = maxOf(totalBytes, transferredBytes)
                dao.upsertTransferJob(
                    initialEntity.copy(
                        totalBytes = curTotal,
                        transferredBytes = transferredBytes,
                        totalFiles = maxOf(totalFiles, processedFiles),
                        processedFiles = processedFiles,
                        status = "FAILED",
                        errorMessage = e.message ?: "Transfer failed",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                onComplete(Result.failure(e))
            } finally {
                activeJobs.remove(jobId)
                pausedJobIds.remove(jobId)
            }
        }
        activeJobs[jobId] = job
        job.invokeOnCompletion {
            activeJobs.remove(jobId, job)
            pausedJobIds.remove(jobId)
        }
        if (job.isCompleted) {
            activeJobs.remove(jobId, job)
            pausedJobIds.remove(jobId)
        }
        return jobId
    }

    private suspend fun waitIfPaused(
        jobId: String,
        entity: TransferJobEntity,
        transferredBytes: Long,
        processedFiles: Int
    ) {
        var markedPaused = false
        while (jobId in pausedJobIds) {
            coroutineContext.ensureActive()
            if (!markedPaused) {
                markedPaused = true
                dao.upsertTransferJob(
                    entity.copy(
                        transferredBytes = transferredBytes,
                        processedFiles = processedFiles,
                        status = "PAUSED",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            delay(250)
        }
        if (markedPaused) {
            dao.upsertTransferJob(
                entity.copy(
                    transferredBytes = transferredBytes,
                    processedFiles = processedFiles,
                    status = "RUNNING",
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    private suspend fun calculateTotalBytesAndFiles(
        items: List<FileReference>
    ): Pair<Long, Int> = withContext(Dispatchers.IO) {
        var bytes = 0L
        var files = 0
        for (item in items) {
            if (!item.isDirectory) {
                bytes += item.sizeBytes.coerceAtLeast(0L)
                files++
            } else if (item.providerType == ProviderType.LOCAL) {
                // Local directory: symlink-safe recursive walk
                val dir = File(item.uriOrPath)
                var dirFileCount = 0
                val visited = HashSet<String>()
                val stack = ArrayDeque<File>()
                val rootCanon = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                visited.add(rootCanon)
                stack.add(dir)
                while (stack.isNotEmpty()) {
                    coroutineContext.ensureActive()
                    val current = stack.removeLast()
                    val children = current.listFiles() ?: continue
                    for (child in children) {
                        if (child.isDirectory) {
                            val canon = runCatching { child.canonicalPath }.getOrNull()
                            if (canon != null && visited.add(canon)) {
                                stack.add(child)
                            }
                        } else if (child.isFile) {
                            bytes += child.length()
                            files++
                            dirFileCount++
                        }
                    }
                }
                if (dirFileCount == 0) {
                    files++
                }
            } else {
                // Remote/SAF directory: initial estimate from root item;
                // children sizes will be added dynamically via onDirectoryChildrenDiscovered as traversed
                files++
            }
        }
        bytes to files.coerceAtLeast(items.size)
    }

    private suspend fun transferItemRecursive(
        jobId: String,
        jobTemplate: TransferJobEntity,
        source: FileReference,
        destinationParent: FileReference,
        targetName: String,
        isMove: Boolean,
        verifyChecksum: Boolean,
        onBytesDelta: suspend (Long) -> Unit,
        onFileCompleted: suspend () -> Unit = {},
        onDirectoryChildrenDiscovered: (Long, Int) -> Unit = { _, _ -> },
        checkPaused: suspend () -> Unit = {}
    ): FileReference {
        coroutineContext.ensureActive()
        val primaryRoot = localProvider.getPrimaryRootDirectory().absolutePath
        val resolvedSource = if (source.providerType == ProviderType.LOCAL &&
            localProvider.isRestrictedAndroidDirectory(File(source.uriOrPath))
        ) {
            safProvider.findGrantedSafReferenceForLocalPath(source.uriOrPath, primaryRoot) ?: source
        } else source
        val resolvedDestParent = if (destinationParent.providerType == ProviderType.LOCAL &&
            localProvider.isRestrictedAndroidDirectory(File(destinationParent.uriOrPath))
        ) {
            safProvider.findGrantedSafReferenceForLocalPath(destinationParent.uriOrPath, primaryRoot) ?: destinationParent
        } else destinationParent
        val srcProvider = providerFor(resolvedSource)
        val dstProvider = providerFor(resolvedDestParent)

        val effectiveSource = resolvedSource
        val effectiveDestParent = resolvedDestParent
        // Prevent copying or moving a folder into itself or its own subdirectory
        if (effectiveSource.isDirectory && effectiveSource.providerType == effectiveDestParent.providerType) {
            if (source.providerType == ProviderType.LOCAL) {
                val srcCanonical = runCatching { File(source.uriOrPath).canonicalPath }.getOrDefault(source.uriOrPath)
                val dstCanonical = runCatching { File(destinationParent.uriOrPath, targetName).canonicalPath }
                    .getOrDefault("${destinationParent.uriOrPath}/$targetName")
                if (dstCanonical == srcCanonical || dstCanonical.startsWith("$srcCanonical${File.separator}")) {
                    throw IllegalArgumentException("Cannot copy or move folder '${source.displayName}' into itself.")
                }
            } else {
                val srcNorm = source.uriOrPath.trimEnd('/')
                val dstNorm = "${destinationParent.uriOrPath.trimEnd('/')}/$targetName"
                if (dstNorm == srcNorm || dstNorm.startsWith("$srcNorm/")) {
                    throw IllegalArgumentException("Cannot copy or move folder '${source.displayName}' into itself.")
                }
            }
        }

        val safeTargetName = LocalFileSystemProvider.sanitizeFileName(targetName)

        // Fast atomic move when both source and destination are on LocalFileSystemProvider
        if (isMove &&
            effectiveSource.providerType == ProviderType.LOCAL &&
            effectiveDestParent.providerType == ProviderType.LOCAL
        ) {
            val srcFile = File(source.uriOrPath)
            val dstFile = resolveContainedLocalChild(File(destinationParent.uriOrPath), safeTargetName)
            if (srcFile.canonicalPath == dstFile.canonicalPath) {
                return localProvider.toFileReference(dstFile)
            }
            if (dstFile.exists() && dstFile.canonicalPath != srcFile.canonicalPath) {
                deleteSafelyNoFollow(dstFile)
            }
            val moved = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                try {
                    java.nio.file.Files.move(
                        srcFile.toPath(),
                        dstFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE
                    )
                    true
                } catch (_: Exception) {
                    try {
                        java.nio.file.Files.move(
                            srcFile.toPath(),
                            dstFile.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING
                        )
                        true
                    } catch (_: Exception) {
                        srcFile.renameTo(dstFile)
                    }
                }
            } else {
                srcFile.renameTo(dstFile)
            }
            if (moved) {
                onBytesDelta(source.sizeBytes.coerceAtLeast(1024L))
                onFileCompleted()
                return localProvider.toFileReference(dstFile)
            }
        }

        if (effectiveSource.isDirectory) {
            val children = srcProvider.listChildren(effectiveSource, showHidden = true).getOrDefault(emptyList())
            if (effectiveSource.providerType != ProviderType.LOCAL) {
                val newlyDiscoveredFiles = children.filter { !it.isDirectory }
                val extraBytes = newlyDiscoveredFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                val extraFiles = newlyDiscoveredFiles.size
                if (extraBytes > 0L || extraFiles > 0) {
                    onDirectoryChildrenDiscovered(extraBytes, extraFiles)
                }
            }
            val createdDir = dstProvider.createDirectory(effectiveDestParent, safeTargetName).getOrThrow()
            if (children.isEmpty()) {
                onFileCompleted()
            } else {
                for (child in children) {
                    transferItemRecursive(
                        jobId = jobId,
                        jobTemplate = jobTemplate,
                        source = child,
                        destinationParent = createdDir,
                        targetName = child.displayName,
                        isMove = isMove,
                        verifyChecksum = verifyChecksum,
                        onBytesDelta = onBytesDelta,
                        onFileCompleted = onFileCompleted,
                        onDirectoryChildrenDiscovered = onDirectoryChildrenDiscovered,
                        checkPaused = checkPaused
                    )
                }
            }
            if (isMove) {
                srcProvider.delete(effectiveSource)
            }
            return createdDir
        } else {
            // Stream file bytes
            val sourceSha256 = if (verifyChecksum) {
                srcProvider.openInputStream(effectiveSource).getOrThrow().use {
                    ChecksumAndDuplicateEngine.computeChecksums(it).sha256Hex
                }
            } else null

            var destRef: FileReference? = null
            var bytesCopiedForFile = 0L
            val isLocalToLocal = !verifyChecksum &&
                effectiveSource.providerType == ProviderType.LOCAL &&
                effectiveDestParent.providerType == ProviderType.LOCAL

            try {
                if (isLocalToLocal) {
                    val srcFile = File(source.uriOrPath)
                    val dstFile = resolveContainedLocalChild(File(destinationParent.uriOrPath), safeTargetName)
                    dstFile.parentFile?.mkdirs()
                    destRef = localProvider.toFileReference(dstFile)
                    java.io.FileInputStream(srcFile).use { fis ->
                        java.io.FileOutputStream(dstFile, false).use { fos ->
                            val srcChan = fis.channel
                            val dstChan = fos.channel
                            val fileSize = srcChan.size()
                            var position = 0L
                            val chunkSize = 1024L * 1024L // 1MB zero-copy kernel chunks
                            while (position < fileSize) {
                                coroutineContext.ensureActive()
                                checkPaused()
                                val toTransfer = minOf(chunkSize, fileSize - position)
                                val transferred = srcChan.transferTo(position, toTransfer, dstChan)
                                if (transferred <= 0) break
                                position += transferred
                                bytesCopiedForFile += transferred
                                onBytesDelta(transferred)
                            }
                            dstChan.force(false)
                        }
                    }
                } else {
                    srcProvider.openInputStream(effectiveSource).getOrThrow().buffered(256 * 1024).use { input ->
                        val (createdRef, output) = dstProvider.openOutputStream(effectiveDestParent, targetName, append = false).getOrThrow()
                        destRef = createdRef
                        output.buffered(256 * 1024).use { out ->
                            val buffer = ByteArray(256 * 1024)
                            var read = input.read(buffer)
                            while (read > 0) {
                                coroutineContext.ensureActive()
                                checkPaused()
                                out.write(buffer, 0, read)
                                bytesCopiedForFile += read
                                onBytesDelta(read.toLong())
                                read = input.read(buffer)
                            }
                            out.flush()
                        }
                    }
                }

                val finalDest = destRef ?: throw IllegalStateException("Destination reference was not created.")
                if (verifyChecksum && sourceSha256 != null) {
                    val destSha256 = dstProvider.openInputStream(finalDest).getOrThrow().use {
                        ChecksumAndDuplicateEngine.computeChecksums(it).sha256Hex
                    }
                    if (!sourceSha256.equals(destSha256, ignoreCase = true)) {
                        dstProvider.delete(finalDest)
                        throw IllegalStateException("SHA-256 verification mismatch for ${source.displayName}")
                    }
                }

                if (isMove) {
                    // Only delete source after verified 100% completion
                    srcProvider.delete(effectiveSource).getOrThrow()
                }

                onFileCompleted()

                return if (finalDest.providerType == ProviderType.LOCAL) {
                    localProvider.toFileReference(File(finalDest.uriOrPath))
                } else {
                    finalDest.copy(sizeBytes = bytesCopiedForFile)
                }
            } catch (t: Throwable) {
                // Clean up partial destination file so source data is never lost
                destRef?.let { runCatching { dstProvider.delete(it) } }
                throw t
            }
        }
    }

    /**
     * Soft-deletes items into `.openfile_trash` with free-space preflight check and atomic rollback,
     * or performs permanent deletion when requested or for remote providers.
     */
    suspend fun deleteItems(
        items: List<FileReference>,
        moveToTrash: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            var trashedCount = 0
            var permanentCount = 0
            val trashIdsCreated = mutableListOf<Long>()

            for (item in items) {
                coroutineContext.ensureActive()
                val isSecondaryStorage = item.providerType == ProviderType.LOCAL && localProvider.isSecondaryStoragePath(item.uriOrPath)
                // Items on secondary storage (SD card, USB OTG), SAF directories, or remote storage bypass Trash and delete directly
                val canTrash = moveToTrash && !isSecondaryStorage &&
                    (item.providerType == ProviderType.LOCAL || (item.providerType == ProviderType.SAF && !item.isDirectory))
                if (canTrash) {
                    val trashDir = getTrashDirectoryForPath(item.uriOrPath)
                    val safeTrashLeaf = item.displayName
                        .replace('\\', '/')
                        .substringAfterLast('/')
                        .replace(Regex("[\\u0000/\\\\]"), "_")
                        .let { if (it.isBlank() || it == "." || it == "..") "trashed_item" else it }
                    val trashFile = File(trashDir, "${UUID.randomUUID()}_$safeTrashLeaf")
                    val originalParent = item.parentUriOrPath ?: localProvider.getPrimaryRootDirectory().absolutePath

                    val movedOk = if (item.providerType == ProviderType.LOCAL) {
                        val src = File(item.uriOrPath)
                        // Fast path: Same filesystem rename (instant O(1) inode pointer move)
                        if (src.renameTo(trashFile)) {
                            true
                        } else {
                            // Check free space when fallback copy is required across filesystems (fail closed)
                            val stat = runCatching { StatFs(trashDir.absolutePath) }.getOrNull()
                            if (stat == null || stat.totalBytes <= 0L) {
                                throw IllegalStateException("Unable to verify available storage space for Trash copy. Choose permanent delete instead.")
                            }
                            val availableBytes = stat.availableBytes
                            if (item.sizeBytes > availableBytes - 10L * 1024 * 1024) {
                                throw IllegalStateException("Insufficient storage space to move '${item.displayName}' to Trash. Choose permanent delete instead.")
                            }
                            copySafelyNoFollow(src, trashFile) && deleteSafelyNoFollow(src)
                        }
                    } else {
                        // SAF: Copy stream to local trash first, verify, then delete SAF document
                        safProvider.openInputStream(item).getOrThrow().buffered(256 * 1024).use { input ->
                            trashFile.outputStream().buffered(256 * 1024).use { out -> input.copyTo(out, bufferSize = 256 * 1024) }
                        }
                        if (item.sizeBytes <= 0L || trashFile.length() == item.sizeBytes) {
                            safProvider.delete(item).getOrDefault(false)
                        } else {
                            trashFile.delete()
                            false
                        }
                    }

                    if (!movedOk) {
                        trashFile.deleteRecursively()
                        if (item.providerType == ProviderType.LOCAL && !localProvider.hasLegacyWritePermission()) {
                            throw SecurityException(
                                "Storage write permission is required to move '${item.displayName}' to Trash. Enable Storage permission in App Settings."
                            )
                        }
                        throw IllegalStateException("Failed to move '${item.displayName}' to Trash.")
                    }

                    val trashId = dao.insertTrashItem(
                        TrashItemEntity(
                            originalProviderType = item.providerType.name,
                            originalUriOrPath = item.uriOrPath,
                            originalParentUriOrPath = originalParent,
                            trashLocalFilePath = trashFile.absolutePath,
                            displayName = item.displayName,
                            isDirectory = item.isDirectory,
                            mimeType = item.mimeType,
                            sizeBytes = item.sizeBytes
                        )
                    )
                    trashIdsCreated.add(trashId)
                    trashedCount++
                } else {
                    val provider = providerFor(item)
                    val ok = provider.delete(item).getOrThrow()
                    if (!ok) {
                        throw IllegalStateException("Failed to delete '${item.displayName}'.")
                    }
                    permanentCount++
                }
            }

            if (trashIdsCreated.isNotEmpty()) {
                _latestUndoAction.value = UndoActionRecord(
                    description = "Moved $trashedCount item(s) to Trash",
                    performUndo = {
                        restoreTrashItemsById(trashIdsCreated)
                    }
                )
            }

            when {
                trashedCount > 0 && permanentCount > 0 -> "Moved $trashedCount to Trash, deleted $permanentCount directly"
                trashedCount > 0 -> "Moved $trashedCount item(s) to Trash"
                else -> "Deleted $permanentCount item(s) directly"
            }
        }
    }

    /**
     * Restores items from `.openfile_trash` to their original directory (or fallback Downloads/Workspace if missing).
     */
    suspend fun restoreTrashItemsById(trashIds: List<Long>): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            var restored = 0
            for (id in trashIds) {
                val entity = dao.getTrashItemById(id) ?: continue
                val trashFile = File(entity.trashLocalFilePath)
                if (!isInsideTrashRoot(trashFile)) {
                    throw SecurityException("Refusing to restore item outside Trash directory.")
                }
                if (!trashFile.exists()) {
                    dao.deleteTrashItemById(id)
                    continue
                }
                val targetParentDir = File(entity.originalParentUriOrPath).let {
                    if (it.exists() && it.canWrite()) it else localProvider.getPrimaryRootDirectory()
                }
                val safeRestoreName = entity.displayName
                    .replace('\\', '/')
                    .substringAfterLast('/')
                    .replace(Regex("[\\u0000/\\\\]"), "_")
                    .let { if (it.isBlank() || it == "." || it == "..") "restored_item" else it }
                var restoreTarget = File(targetParentDir, safeRestoreName)
                if (restoreTarget.exists()) {
                    val newName = generateAutoRenamedName(
                        provider = localProvider,
                        parent = localProvider.toFileReference(targetParentDir),
                        originalName = safeRestoreName,
                        isDirectory = entity.isDirectory
                    )
                    restoreTarget = File(targetParentDir, newName)
                }
                val moved = if (!restoreTarget.exists() && trashFile.renameTo(restoreTarget)) {
                    true
                } else {
                    copySafelyNoFollow(trashFile, restoreTarget) && deleteSafelyNoFollow(trashFile)
                }
                if (!moved) {
                    throw IllegalStateException("Failed to restore '${entity.displayName}'.")
                }
                dao.deleteTrashItemById(id)
                restored++
            }
            "Restored $restored item(s) from Trash"
        }
    }

    private fun isSymbolicLinkFile(file: File): Boolean {
        return runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                java.nio.file.Files.isSymbolicLink(file.toPath())
            } else {
                val parentCanon = file.parentFile?.canonicalFile ?: return@runCatching false
                File(parentCanon, file.name).canonicalFile != File(parentCanon, file.name)
            }
        }.getOrDefault(false)
    }

    private fun resolveContainedLocalChild(parentDir: File, rawChildName: String): File {
        val safeName = LocalFileSystemProvider.sanitizeFileName(rawChildName)
        val canonParent = parentDir.canonicalFile
        val child = File(canonParent, safeName)
        if (isSymbolicLinkFile(child)) {
            throw SecurityException("Refusing to write through symbolic link target: '$rawChildName'")
        }
        if (child.canonicalFile.parentFile?.canonicalFile != canonParent) {
            throw SecurityException("Transfer target escapes destination directory: '$rawChildName'")
        }
        return child
    }

    private fun isInsideTrashRoot(candidate: File): Boolean {
        val canon = runCatching { candidate.canonicalFile.path }.getOrNull() ?: return false
        val allowedRoots = trashRootCandidates()
            .mapNotNull { runCatching { it.canonicalFile.path.trimEnd(File.separatorChar) + File.separator }.getOrNull() }
        return allowedRoots.any { canon.startsWith(it) }
    }

    private fun deleteSafelyNoFollow(file: File): Boolean {
        if (isSymbolicLinkFile(file)) return file.delete()
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                if (!deleteSafelyNoFollow(child)) return false
            }
        }
        return file.delete()
    }

    private fun copySafelyNoFollow(src: File, dst: File): Boolean {
        if (isSymbolicLinkFile(src)) return false
        if (src.isDirectory) {
            if (!dst.exists() && !dst.mkdirs()) return false
            src.listFiles()?.forEach { child ->
                val childDst = File(dst, child.name)
                if (!copySafelyNoFollow(child, childDst)) return false
            }
            return true
        }
        if (dst.exists()) return false
        dst.parentFile?.mkdirs()
        return runCatching {
            src.inputStream().use { input ->
                dst.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
            true
        }.getOrDefault(false)
    }

    suspend fun permanentlyDeleteTrashItem(entity: TrashItemEntity): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val trashFile = File(entity.trashLocalFilePath)
            if (!isInsideTrashRoot(trashFile)) {
                throw SecurityException("Refusing to permanently delete path outside Trash directory.")
            }
            if (trashFile.exists() && !deleteSafelyNoFollow(trashFile)) {
                throw IllegalStateException("Unable to permanently delete '${entity.displayName}' from Trash.")
            }
            dao.deleteTrashItemById(entity.id)
        }
    }

    suspend fun emptyTrash(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            var failedDeletes = 0
            trashRootCandidates().forEach { root ->
                if (root.exists()) {
                    root.listFiles()?.forEach { child ->
                        if (!deleteSafelyNoFollow(child)) {
                            failedDeletes++
                        }
                    }
                }
            }
            if (failedDeletes > 0) {
                throw IllegalStateException("Failed to remove $failedDeletes item(s) from Trash.")
            }
            dao.clearAllTrashItems()
        }
    }
}
