package com.example

import com.example.core.shizuku.ShizukuFileService
import com.example.core.shizuku.ShizukuState
import com.example.core.shizuku.ShizukuStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ShizukuFileServiceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun encodeAndDecodeEntry_preservesSpecialCharactersAndFlags() {
        val encoded = ShizukuFileService.encodeEntry(
            name = "main.1024.com.game title\t(v2).obb",
            isDirectory = false,
            sizeBytes = 1_548_291_072L,
            lastModifiedEpochMs = 1_765_800_000_000L,
            canRead = true,
            canWrite = false
        )
        val decoded = ShizukuFileService.decodeEntry(encoded)
        assertNotNull(decoded)
        assertEquals("main.1024.com.game title\t(v2).obb", decoded!!.name)
        assertFalse(decoded.isDirectory)
        assertEquals(1_548_291_072L, decoded.sizeBytes)
        assertEquals(1_765_800_000_000L, decoded.lastModifiedEpochMs)
        assertTrue(decoded.canRead)
        assertFalse(decoded.canWrite)
    }

    @Test
    fun decodeEntry_rejectsMalformedStrings() {
        assertNull(ShizukuFileService.decodeEntry(""))
        assertNull(ShizukuFileService.decodeEntry("only_name"))
        assertNull(ShizukuFileService.decodeEntry("\u00001\u00000\u00000\u00001\u00001"))
    }

    @Test
    fun fileService_crudOperationsWorkOnDirectoryTree() {
        val service = ShizukuFileService()
        val root = tempFolder.newFolder("obb_sim")
        val subDirPath = File(root, "com.example.game").absolutePath

        assertTrue(service.mkdirs(subDirPath))
        assertTrue(service.exists(subDirPath))
        assertTrue(service.isDirectory(subDirPath))

        val visibleFile = File(subDirPath, "main.1.com.example.game.obb")
        val hiddenFile = File(subDirPath, ".nomedia")
        assertTrue(service.createNewFile(visibleFile.absolutePath))
        assertTrue(service.createNewFile(hiddenFile.absolutePath))
        visibleFile.writeBytes(byteArrayOf(1, 2, 3, 4))

        assertEquals(4L, service.length(visibleFile.absolutePath))

        val visibleOnly = service.listEntries(subDirPath, showHidden = false)
            .mapNotNull { ShizukuFileService.decodeEntry(it)?.name }
        assertEquals(listOf("main.1.com.example.game.obb"), visibleOnly)

        val withHidden = service.listEntries(subDirPath, showHidden = true)
            .mapNotNull { ShizukuFileService.decodeEntry(it)?.name }
            .sorted()
        assertEquals(listOf(".nomedia", "main.1.com.example.game.obb"), withHidden)

        val renamedPath = File(subDirPath, "patch.1.com.example.game.obb").absolutePath
        assertTrue(service.renameTo(visibleFile.absolutePath, renamedPath))
        assertFalse(service.exists(visibleFile.absolutePath))
        assertTrue(service.exists(renamedPath))

        assertTrue(service.deleteRecursively(subDirPath))
        assertFalse(service.exists(subDirPath))
    }

    @Test
    fun shizukuState_labelsMatchPrivilegeUid() {
        assertEquals("ADB Shell (UID 2000)", ShizukuState(ShizukuStatus.READY, uid = 2000).privilegeLabel)
        assertEquals("Root (UID 0)", ShizukuState(ShizukuStatus.READY, uid = 0).privilegeLabel)
        assertTrue(ShizukuState(ShizukuStatus.READY, uid = 2000).isReady)
        assertFalse(ShizukuState(ShizukuStatus.PERMISSION_REQUIRED, uid = 2000).isReady)
    }
}
