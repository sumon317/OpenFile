package com.example

import com.example.core.security.BatchCryptoMode
import com.example.core.security.BatchCryptoProgressSnapshot
import com.example.core.security.BatchSelectionKind
import com.example.core.security.FilePasswordEngine
import com.example.core.security.WrongPasswordException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BatchPasswordProtectionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun classifyBatchTargets_distinguishesEmptyUnlockedLockedAndMixed() = runBlocking {
        assertEquals(BatchSelectionKind.EMPTY, FilePasswordEngine.classifyBatchTargets(emptyList()).kind)

        val plainA = tempFolder.newFile("notes.txt").apply { writeText("alpha") }
        val plainB = tempFolder.newFile("drivers.txt").apply { writeText("beta") }
        val subDir = tempFolder.newFolder("docs")

        val allUnlocked = FilePasswordEngine.classifyBatchTargets(listOf(plainA, plainB, subDir))
        assertEquals(BatchSelectionKind.ALL_UNLOCKED, allUnlocked.kind)
        assertEquals(3, allUnlocked.lockableCount)
        assertEquals(0, allUnlocked.unlockableCount)

        val lockedA = FilePasswordEngine.protectFileOrFolder(
            context = null,
            target = plainA,
            password = "secret",
            deleteOriginal = false
        ).getOrThrow()

        val allLocked = FilePasswordEngine.classifyBatchTargets(listOf(lockedA))
        assertEquals(BatchSelectionKind.ALL_LOCKED, allLocked.kind)
        assertEquals(0, allLocked.lockableCount)
        assertEquals(1, allLocked.unlockableCount)

        val mixed = FilePasswordEngine.classifyBatchTargets(listOf(lockedA, plainB))
        assertEquals(BatchSelectionKind.MIXED, mixed.kind)
        assertEquals(1, mixed.lockableCount)
        assertEquals(1, mixed.unlockableCount)
    }

    @Test
    fun computeRecursiveByteSize_sumsNestedDirectoryFiles() {
        val root = tempFolder.newFolder("bundle")
        File(root, "a.bin").writeBytes(ByteArray(1200) { 1 })
        val nested = File(root, "sub").apply { mkdirs() }
        File(nested, "b.bin").writeBytes(ByteArray(800) { 2 })

        assertEquals(2000L, FilePasswordEngine.computeRecursiveByteSize(root))
        assertEquals(1200L, FilePasswordEngine.computeRecursiveByteSize(File(root, "a.bin")))
    }

    @Test
    fun etaAndThroughputFormatting_handlesAllRanges() {
        assertNull(FilePasswordEngine.estimateEtaSeconds(processedBytes = 0L, totalBytes = 1000L, elapsedMillis = 500L))
        assertNull(FilePasswordEngine.estimateEtaSeconds(processedBytes = 500L, totalBytes = 1000L, elapsedMillis = 100L))
        assertEquals(0L, FilePasswordEngine.estimateEtaSeconds(processedBytes = 1000L, totalBytes = 1000L, elapsedMillis = 1000L))
        assertEquals(1L, FilePasswordEngine.estimateEtaSeconds(processedBytes = 500L, totalBytes = 1000L, elapsedMillis = 1000L))
        assertEquals(10L, FilePasswordEngine.estimateEtaSeconds(processedBytes = 1000L, totalBytes = 11_000L, elapsedMillis = 1000L))

        assertEquals("Calculating...", FilePasswordEngine.formatEtaDuration(null))
        assertEquals("< 1s", FilePasswordEngine.formatEtaDuration(0L))
        assertEquals("42s", FilePasswordEngine.formatEtaDuration(42L))
        assertEquals("2m 05s", FilePasswordEngine.formatEtaDuration(125L))
        assertEquals("1h 05m", FilePasswordEngine.formatEtaDuration(3900L))

        assertEquals("", FilePasswordEngine.formatThroughput(0L))
        assertEquals("512 B/s", FilePasswordEngine.formatThroughput(512L))
        assertEquals("256 KB/s", FilePasswordEngine.formatThroughput(256L * 1024L))
        assertEquals("12.5 MB/s", FilePasswordEngine.formatThroughput((12.5 * 1024.0 * 1024.0).toLong()))
    }

    @Test
    fun progressSnapshot_computesByteAccuratePercentage() {
        val mid = BatchCryptoProgressSnapshot(
            mode = BatchCryptoMode.LOCK,
            currentFileName = "video.mp4",
            currentIndex = 2,
            totalItems = 4,
            completedItems = 1,
            succeededItems = 1,
            failedItems = 0,
            skippedItems = 0,
            processedBytes = 250_000L,
            totalBytes = 1_000_000L,
            isRunning = true
        )
        assertEquals(25, mid.progressPercent)

        val done = mid.copy(isRunning = false, isCancelled = false, completedItems = 4, succeededItems = 4)
        assertEquals(100, done.progressPercent)
    }

    @Test
    fun batchRoundTrip_reportsMonotonicByteProgressAndIsolatesWrongPasswordErrors() = runBlocking {
        // Create a multi-chunk file (> 256 KB) and a folder to exercise streaming progress callbacks
        val largePayload = ByteArray(320 * 1024) { idx -> (idx % 251).toByte() }
        val largeFile = tempFolder.newFile("large.bin").apply { writeBytes(largePayload) }

        val folder = tempFolder.newFolder("project")
        File(folder, "readme.txt").writeText("hello batch oflock")

        val encryptUpdates = mutableListOf<Pair<Long, Long>>()
        val lockedLarge = FilePasswordEngine.protectFileOrFolder(
            context = null,
            target = largeFile,
            password = "batch-password",
            deleteOriginal = true,
            onBytesProcessed = { done, total -> encryptUpdates.add(done to total) }
        ).getOrThrow()

        assertTrue("Expected multiple streaming chunk progress callbacks", encryptUpdates.size >= 3)
        assertEquals(largePayload.size.toLong(), encryptUpdates.last().first)
        assertEquals(largePayload.size.toLong(), encryptUpdates.last().second)
        for (i in 1 until encryptUpdates.size) {
            assertTrue(encryptUpdates[i].first >= encryptUpdates[i - 1].first)
        }

        val lockedFolder = FilePasswordEngine.protectFileOrFolder(
            context = null,
            target = folder,
            password = "different-password",
            deleteOriginal = true
        ).getOrThrow()

        // Attempting batch unlock with "batch-password": large.bin.oflock succeeds, project.oflock fails with WrongPasswordException
        val decryptUpdates = mutableListOf<Pair<Long, Long>>()
        val restoredLarge = FilePasswordEngine.removePassword(
            context = null,
            target = lockedLarge,
            currentPassword = "batch-password",
            deleteLockedContainer = true,
            onBytesProcessed = { done, total -> decryptUpdates.add(done to total) }
        ).getOrThrow()

        assertTrue(decryptUpdates.size >= 3)
        assertEquals(decryptUpdates.last().second, decryptUpdates.last().first)
        assertTrue(largePayload.contentEquals(restoredLarge.readBytes()))

        val wrongPassResult = FilePasswordEngine.removePassword(
            context = null,
            target = lockedFolder,
            currentPassword = "batch-password",
            deleteLockedContainer = true
        )
        assertTrue(wrongPassResult.isFailure)
        assertTrue(wrongPassResult.exceptionOrNull() is WrongPasswordException)
        assertTrue("Container must remain intact after wrong password", lockedFolder.exists())

        // Now unlock folder with its real password
        val restoredFolder = FilePasswordEngine.removePassword(
            context = null,
            target = lockedFolder,
            currentPassword = "different-password",
            deleteLockedContainer = true
        ).getOrThrow()
        assertTrue(restoredFolder.isDirectory)
        assertEquals("hello batch oflock", File(restoredFolder, "readme.txt").readText())
    }
}
