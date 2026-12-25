package com.example

import android.Manifest
import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.OpenFileDatabase
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.filesystem.SafDocumentProvider
import com.example.core.filesystem.TransferQueueEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/**
 * Regression tests for Android 10 (API 29) and older (e.g., Redmi 8A Dual / MIUI 12.5):
 * - READ_EXTERNAL_STORAGE alone is NOT sufficient for deleting or moving files to Trash.
 * - hasAllFilesAccess() must require WRITE_EXTERNAL_STORAGE as well on SDK <= 29.
 * - Trash lifecycle (move -> restore -> permanent delete -> empty) works cleanly on API 29.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class LegacyStorageDeleteAndTrashTest {

    private lateinit var app: Application
    private lateinit var db: OpenFileDatabase
    private lateinit var localProvider: LocalFileSystemProvider
    private lateinit var engine: TransferQueueEngine
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, OpenFileDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        localProvider = LocalFileSystemProvider(app)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        engine = TransferQueueEngine(
            context = app,
            dao = db.dao(),
            localProvider = localProvider,
            safProvider = SafDocumentProvider(app),
            appScope = scope
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    @Test
    fun hasAllFilesAccessRequiresWritePermissionOnAndroid10() {
        val shadowApp = shadowOf(app)

        shadowApp.denyPermissions(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
        assertFalse(localProvider.hasAllFilesAccess())
        assertFalse(localProvider.hasLegacyWritePermission())

        // Exact bug on Redmi 8A Dual / MIUI 12.5: only READ_EXTERNAL_STORAGE was requested previously.
        shadowApp.grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
        assertFalse(localProvider.hasAllFilesAccess())
        assertFalse(localProvider.hasLegacyWritePermission())

        shadowApp.grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        assertTrue(localProvider.hasAllFilesAccess())
        assertTrue(localProvider.hasLegacyWritePermission())
    }

    @Test
    fun trashLifecycleWorksEndToEndOnAndroid10() = runBlocking {
        shadowOf(app).grantPermissions(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )

        val tempDir = Files.createTempDirectory("legacy_trash_test").toFile()
        try {
            val target = File(tempDir, "sample.txt").apply { writeText("hello android 10") }
            val ref = localProvider.toFileReference(target)

            // Non-primary path falls back cleanly to a writable app-private .openfile_trash
            val trashDir = engine.getTrashDirectoryForPath(target.absolutePath)
            assertTrue(trashDir.exists() && trashDir.isDirectory && trashDir.canWrite())

            // 1. Move to Trash
            val trashRes = engine.deleteItems(listOf(ref), moveToTrash = true)
            assertTrue(trashRes.isSuccess)
            assertFalse(target.exists())
            val itemsAfterMove = db.dao().observeTrashItems().first()
            assertEquals(1, itemsAfterMove.size)
            assertTrue(File(itemsAfterMove[0].trashLocalFilePath).exists())

            // 2. Restore from Trash
            val restoreRes = engine.restoreTrashItemsById(listOf(itemsAfterMove[0].id))
            assertTrue(restoreRes.isSuccess)
            assertTrue(target.exists())
            assertEquals("hello android 10", target.readText())
            assertTrue(db.dao().observeTrashItems().first().isEmpty())

            // 3. Move to Trash again -> permanently delete single item
            assertTrue(engine.deleteItems(listOf(localProvider.toFileReference(target)), moveToTrash = true).isSuccess)
            val itemToPurge = db.dao().observeTrashItems().first().single()
            assertTrue(engine.permanentlyDeleteTrashItem(itemToPurge).isSuccess)
            assertFalse(File(itemToPurge.trashLocalFilePath).exists())
            assertTrue(db.dao().observeTrashItems().first().isEmpty())

            // 4. Move to Trash -> emptyTrash()
            val second = File(tempDir, "second.txt").apply { writeText("bye") }
            assertTrue(engine.deleteItems(listOf(localProvider.toFileReference(second)), moveToTrash = true).isSuccess)
            assertEquals(1, db.dao().observeTrashItems().first().size)
            assertTrue(engine.emptyTrash().isSuccess)
            assertTrue(db.dao().observeTrashItems().first().isEmpty())

            // 5. Direct permanent delete
            val third = File(tempDir, "direct.txt").apply { writeText("gone") }
            assertTrue(engine.deleteItems(listOf(localProvider.toFileReference(third)), moveToTrash = false).isSuccess)
            assertFalse(third.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
