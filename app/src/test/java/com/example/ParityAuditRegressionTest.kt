package com.example

import com.example.core.filesystem.BatchRenameEngine
import com.example.core.filesystem.BatchRenameItem
import com.example.core.media.AudioResumeStore
import com.example.core.media.AudioTagEditor
import com.example.core.media.AudioTagPatch
import com.example.core.media.FolderCollageCache
import com.example.core.media.normalizeLocalMediaPath
import com.example.core.model.ConflictResolution
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.formatPlural
import com.example.core.security.FilePasswordEngine
import com.example.core.security.WrongPasswordException
import com.example.core.storage.AppCacheManager
import com.example.ui.components.validateWritableDestinationDir
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ParityAuditRegressionTest {

    @Test
    fun oflockV2_removePasswordRestoresSingleFileAndFolderAndRejectsTempUnlock() = runBlocking {
        val root = createTempDirectory("oflock_v2_remove_").toFile()
        try {
            // 1. Single-file v2 container
            val singleSrc = File(root, "report.txt").apply { writeText("Quarterly Report v2") }
            val singleContainer = File(root, "report.oflock")
            FilePasswordEngine.createMultiEntryContainer(
                sources = listOf(singleSrc),
                outputFile = singleContainer,
                password = "pw1",
                iterations = 10_000
            ).getOrThrow()
            singleSrc.delete()

            val tempUnlock = FilePasswordEngine.unlockContainerToTemp(singleContainer, "pw1", root)
            assertTrue(tempUnlock.isFailure)
            assertFalse(tempUnlock.exceptionOrNull() is WrongPasswordException)

            val restoredSingle = FilePasswordEngine.removePassword(
                context = null,
                target = singleContainer,
                currentPassword = "pw1",
                deleteLockedContainer = true
            ).getOrThrow()
            assertEquals("report.txt", restoredSingle.name)
            assertEquals("Quarterly Report v2", restoredSingle.readText())
            assertFalse(singleContainer.exists())

            // 2. Multi-entry v2 container (nested folder + file)
            val subDir = File(root, "docs").apply { mkdirs() }
            val nestedFile = File(subDir, "note.md").apply { writeText("# Nested") }
            val rootFile = File(root, "index.txt").apply { writeText("Root") }
            val multiContainer = File(root, "bundle.oflock")
            FilePasswordEngine.createMultiEntryContainer(
                sources = listOf(subDir, rootFile),
                outputFile = multiContainer,
                password = "pw2",
                iterations = 10_000
            ).getOrThrow()
            subDir.deleteRecursively()
            rootFile.delete()

            val restoredFolder = FilePasswordEngine.removePassword(
                context = null,
                target = multiContainer,
                currentPassword = "pw2",
                deleteLockedContainer = true
            ).getOrThrow()
            assertTrue(restoredFolder.isDirectory)
            assertEquals("bundle", restoredFolder.name)
            assertEquals("# Nested", File(restoredFolder, "docs/note.md").readText())
            assertEquals("Root", File(restoredFolder, "index.txt").readText())
            assertFalse(multiContainer.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun oflockV2_extractManifestEntriesDetailed_reportsSkippedAndRejectsInvalidDest() = runBlocking {
        val root = createTempDirectory("oflock_v2_detail_").toFile()
        try {
            val src = File(root, "alpha.txt").apply { writeText("Alpha payload") }
            val container = File(root, "alpha.oflock")
            FilePasswordEngine.createMultiEntryContainer(
                sources = listOf(src),
                outputFile = container,
                password = "pass",
                iterations = 10_000
            ).getOrThrow()
            val session = FilePasswordEngine.openMultiEntryManifest(container, "pass").getOrThrow()
            val destDir = File(root, "out")

            val first = FilePasswordEngine.extractManifestEntriesDetailed(
                manifestSession = session,
                entries = session.entries,
                destDir = destDir,
                conflictResolution = ConflictResolution.SKIP
            ).getOrThrow()
            assertEquals(1, first.createdCount)
            assertEquals(0, first.skippedCount)

            val second = FilePasswordEngine.extractManifestEntriesDetailed(
                manifestSession = session,
                entries = session.entries,
                destDir = destDir,
                conflictResolution = ConflictResolution.SKIP
            ).getOrThrow()
            assertEquals(0, second.createdCount)
            assertEquals(1, second.skippedCount)

            val fileAsDest = File(root, "not_a_dir.txt").apply { writeText("block") }
            val badResult = FilePasswordEngine.extractManifestEntriesDetailed(
                manifestSession = session,
                entries = session.entries,
                destDir = fileAsDest
            )
            assertTrue(badResult.isFailure)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun appCacheManager_pruneExcludesCoilProtectsActiveSessionAndRemovesEmptySubdirs() {
        val cacheDir = createTempDirectory("cache_mgr_test_").toFile()
        try {
            val coilDir = File(cacheDir, AppCacheManager.COIL_DISK_CACHE_DIR).apply { mkdirs() }
            val coilJournal = File(coilDir, "journal").apply { writeBytes(ByteArray(200)) }

            val activeDir = File(cacheDir, "oflock_unlocked/active_123").apply { mkdirs() }
            val activeSecret = File(activeDir, "open.pdf").apply { writeBytes(ByteArray(200)) }
            AppCacheManager.registerActiveDir(activeDir)

            val staleNested = File(cacheDir, "stale_root/inner").apply { mkdirs() }
            val staleFile = File(staleNested, "old.bin").apply {
                writeBytes(ByteArray(200))
                setLastModified(System.currentTimeMillis() - 3_600_000L)
            }

            try {
                AppCacheManager.prune(cacheDir, limitBytes = 10L)
                assertTrue("Coil journal must survive raw prune", coilJournal.exists())
                assertTrue("Active unlocked session file must survive prune", activeSecret.exists())
                assertFalse("Stale file must be pruned", staleFile.exists())
                assertFalse("Empty nested subdir must be removed", staleNested.exists())
                assertFalse("Empty root subdir must be removed", File(cacheDir, "stale_root").exists())
            } finally {
                AppCacheManager.unregisterActiveDir(activeDir)
            }
        } finally {
            cacheDir.deleteRecursively()
        }
    }

    @Test
    fun appCacheManager_pruneSubdirEnforcesMaxFiles() {
        val subdir = createTempDirectory("subdir_cap_").toFile()
        try {
            val now = System.currentTimeMillis()
            for (i in 1..5) {
                File(subdir, "cover_$i.jpg").apply {
                    writeBytes(ByteArray(100))
                    setLastModified(now + i * 1_000L)
                }
            }
            AppCacheManager.pruneSubdir(subdir, maxBytes = 10_000L, maxFiles = 2)
            val remaining = subdir.listFiles()?.map { it.name }?.sorted().orEmpty()
            assertEquals(listOf("cover_4.jpg", "cover_5.jpg"), remaining)
        } finally {
            subdir.deleteRecursively()
        }
    }

    @Test
    fun mediaHelpers_normalizeFileUriAndCollageHiddenKey() {
        assertEquals(
            "/storage/emulated/0/Music/song.mp3",
            normalizeLocalMediaPath("file:///storage/emulated/0/Music/song.mp3")
        )
        assertEquals(
            AudioResumeStore.storageKeyFor("/storage/emulated/0/Music/song.mp3"),
            AudioResumeStore.storageKeyFor("file:///storage/emulated/0/Music/song.mp3")
        )
        val folder = FileReference(
            providerType = ProviderType.LOCAL,
            uriOrPath = "/storage/emulated/0/Music",
            displayName = "Music",
            parentUriOrPath = "/storage/emulated/0",
            isDirectory = true,
            sizeBytes = 0L,
            lastModifiedEpochMs = 1L,
            mimeType = "inode/directory"
        )
        assertNotEquals(
            FolderCollageCache.keyFor(folder, showHiddenFiles = false),
            FolderCollageCache.keyFor(folder, showHiddenFiles = true)
        )
    }

    @Test
    fun formatPlural_andValidateWritableDestinationDir() {
        assertEquals("0 files", formatPlural(0, "file"))
        assertEquals("1 item", formatPlural(1, "item"))
        assertEquals("2 items", formatPlural(2, "item"))
        assertEquals("1 redundant copy", formatPlural(1, "redundant copy", "redundant copies"))
        assertEquals("3 redundant copies", formatPlural(3, "redundant copy", "redundant copies"))

        val root = createTempDirectory("dest_val_").toFile()
        try {
            assertNotNull(validateWritableDestinationDir(""))
            val blockingFile = File(root, "file.txt").apply { writeText("x") }
            assertNotNull(validateWritableDestinationDir(blockingFile.absolutePath))
            assertNull(validateWritableDestinationDir(root.absolutePath))
            assertNull(validateWritableDestinationDir(File(root, "nested/new_dir").absolutePath))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun batchRenameEngine_copyModePreservesExistingTarget() = runBlocking {
        val root = createTempDirectory("batch_copy_").toFile()
        try {
            val src = File(root, "a.txt").apply { writeText("source") }
            val existing = File(root, "b.txt").apply { writeText("keep-me") }
            val res = BatchRenameEngine.execute(
                plan = listOf(BatchRenameItem(src, existing)),
                replaceOriginal = false
            )
            assertEquals(0, res.renamed)
            assertEquals(1, res.failures.size)
            assertEquals("keep-me", existing.readText())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun audioTagEditor_applyBatchPatchSupportsCancellation() {
        val root = createTempDirectory("tag_cancel_").toFile()
        try {
            val f1 = File(root, "one.txt").apply { writeText("1") }
            val f2 = File(root, "two.txt").apply { writeText("2") }
            var calls = 0
            val res = AudioTagEditor.applyBatchPatch(
                files = listOf(f1, f2),
                patch = AudioTagPatch(artist = "Test"),
                onProgress = { _, _, _ -> calls++ },
                isCancelled = { calls >= 1 }
            )
            assertEquals(1, calls)
            assertEquals(1, res.skippedUnsupported)
        } finally {
            root.deleteRecursively()
        }
    }
}
