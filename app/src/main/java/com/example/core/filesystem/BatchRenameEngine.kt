package com.example.core.filesystem

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/** Naming options for a batch rename. */
data class BatchRenameRequest(
    val baseName: String,
    val startNumber: Int = 1,
    val padding: Int = 2,
    val keepExtension: Boolean = true,
    /** Used only when [keepExtension] is false; without the dot. */
    val newExtension: String = "",
    /**
     * true: the originals are renamed in place. false: the originals are kept and
     * renamed copies are created next to them.
     */
    val replaceOriginal: Boolean = true
)

/** One planned rename (all paths absolute). */
data class BatchRenameItem(
    val source: File,
    val target: File
)

data class BatchRenameResult(
    val renamed: Int,
    val failures: List<String>
)

/**
 * Plans and executes multi-file renames with numbering, zero padding and optional
 * extension changes, safely handling collisions.
 */
object BatchRenameEngine {

    /**
     * Builds the rename plan for [files] (order preserved). Targets never collide with
     * each other or with existing files outside the batch - colliding names get a
     * ` (1)`, ` (2)` … suffix.
     */
    fun buildPlan(files: List<File>, request: BatchRenameRequest): List<BatchRenameItem> {
        if (files.isEmpty()) return emptyList()
        val base = request.baseName.trim().ifBlank { "file" }
        val padding = request.padding.coerceIn(1, 6)
        val sourcePaths = files.mapNotNull { runCatching { it.canonicalPath }.getOrNull() }.toSet()
        val usedTargets = HashSet<String>()
        val plan = ArrayList<BatchRenameItem>(files.size)

        files.forEachIndexed { index, source ->
            val number = request.startNumber + index
            val numbered = "$base${number.toString().padStart(padding, '0')}"
            val extension = if (request.keepExtension) {
                source.extension
            } else {
                request.newExtension.trim().removePrefix(".")
            }
            val fileName = if (extension.isBlank()) numbered else "$numbered.$extension"

            val parent = source.parentFile ?: File("/")
            var candidate = File(parent, fileName)
            var suffix = 1
            while (true) {
                val candidatePath = runCatching { candidate.canonicalPath }.getOrNull()
                val clashesWithBatch = candidatePath != null && candidatePath in usedTargets
                val isSelfTarget = candidatePath != null && candidatePath == source.canonicalPath
                val clashesWithExisting = if (request.replaceOriginal) {
                    // Renaming: a target may equal its own source (no-op) but must not
                    // clobber other files outside the batch.
                    candidate.exists() && !isSelfTarget && candidatePath !in sourcePaths
                } else {
                    // Copying: the originals stay in place, so any existing path is a clash.
                    candidate.exists()
                }
                val allowed = !clashesWithBatch && !clashesWithExisting &&
                    (request.replaceOriginal || !isSelfTarget)
                if (allowed) break
                candidate = File(parent, "${numbered}_$suffix" + if (extension.isBlank()) "" else ".$extension")
                suffix++
            }
            usedTargets += runCatching { candidate.canonicalPath }.getOrDefault(candidate.absolutePath)
            plan += BatchRenameItem(source, candidate)
        }
        return plan
    }

    /**
     * Executes [plan]. With [replaceOriginal] the originals are renamed (through temporary
     * names when targets overlap sources so chains (a→b, b→c) cannot clobber each other);
     * otherwise renamed copies are created and the originals are left untouched.
     */
    suspend fun execute(
        plan: List<BatchRenameItem>,
        replaceOriginal: Boolean = true
    ): BatchRenameResult = withContext(Dispatchers.IO) {
        val effective = plan.filter {
            runCatching { it.source.canonicalPath != it.target.canonicalPath }.getOrDefault(true)
        }
        if (effective.isEmpty()) return@withContext BatchRenameResult(0, emptyList())

        if (!replaceOriginal) {
            val failures = mutableListOf<String>()
            var copied = 0
            for (item in effective) {
                coroutineContext.ensureActive()
                val ok = runCatching {
                    if (item.target.exists()) {
                        false
                    } else {
                        item.source.copyTo(item.target)
                        true
                    }
                }.getOrDefault(false)
                if (ok) {
                    copied++
                } else {
                    failures += "${item.source.name}: copy failed"
                }
            }
            return@withContext BatchRenameResult(copied, failures)
        }

        val sourcePaths = effective.mapNotNull { runCatching { it.source.canonicalPath }.getOrNull() }.toSet()
        val needsStaging = effective.any {
            runCatching { it.target.canonicalPath in sourcePaths && it.target.canonicalPath != it.source.canonicalPath }
                .getOrDefault(false)
        }

        val failures = mutableListOf<String>()
        var renamed = 0

        if (needsStaging) {
            val staged = ArrayList<Pair<File, File>>(effective.size)
            for (item in effective) {
                coroutineContext.ensureActive()
                val temp = File(item.source.parentFile, ".openfile_rename_${System.nanoTime()}_${item.source.name}")
                if (runCatching { item.source.renameTo(temp) }.getOrDefault(false)) {
                    staged += temp to item.target
                } else {
                    failures += "${item.source.name}: could not stage"
                }
            }
            for ((temp, target) in staged) {
                coroutineContext.ensureActive()
                if (runCatching { temp.renameTo(target) }.getOrDefault(false)) renamed++ else failures += "${temp.name}: could not rename to ${target.name}"
            }
        } else {
            for (item in effective) {
                coroutineContext.ensureActive()
                if (runCatching { item.source.renameTo(item.target) }.getOrDefault(false)) {
                    renamed++
                } else {
                    failures += "${item.source.name}: rename failed"
                }
            }
        }
        BatchRenameResult(renamed, failures)
    }
}
