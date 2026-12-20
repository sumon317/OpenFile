package com.example

import com.example.core.dictionary.parseWordNetLine
import com.example.core.filesystem.BatchRenameEngine
import com.example.core.filesystem.BatchRenameRequest
import com.example.core.filesystem.RootFileSystemProvider
import com.example.core.media.VideoResumeStore
import com.example.core.network.FtpServerConfig
import com.example.core.network.FtpServerEngine
import com.example.core.network.RemoteNetworkClients
import com.example.core.shizuku.ShizukuFileService
import com.example.core.update.AppUpdateEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SecurityRedTeamPass1Test {

    @Test
    fun mainActivity_blocksSelfFileProviderAuthority_andAllowsExternalProviders() {
        val ownPkg = "com.openfile.manager"
        assertTrue(MainActivity.isSelfFileProviderAuthority("content", "$ownPkg.fileprovider", ownPkg))
        assertTrue(MainActivity.isSelfFileProviderAuthority("CONTENT", "0@$ownPkg.fileprovider", ownPkg))
        assertFalse(MainActivity.isSelfFileProviderAuthority("content", "com.android.externalstorage.documents", ownPkg))
        assertFalse(MainActivity.isSelfFileProviderAuthority("file", "$ownPkg.fileprovider", ownPkg))
    }

    @Test
    fun appUpdateEngine_pinsGitHubRepoPath_andRejectsForeignReposOrHttp() {
        assertTrue(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://github.com/sumon317/OpenFile/releases/download/v2.2.17/OpenFile-v2.2.17-arm64-v8a-release.apk"
            )
        )
        assertTrue(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://api.github.com/repos/sumon317/OpenFile/releases/latest"
            )
        )
        assertTrue(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-2e65be/12345"
            )
        )
        assertFalse(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://github.com/attacker/evil/releases/download/v1/evil.apk"
            )
        )
        assertFalse(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://api.github.com/repos/attacker/evil/releases/latest"
            )
        )
        assertFalse(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "http://github.com/sumon317/OpenFile/releases/download/v2.2.17/app.apk"
            )
        )
    }

    @Test
    fun remoteEntryName_rejectsCrlfAndControlCharacters() {
        assertTrue(RemoteNetworkClients.isSafeRemoteEntryName("report_2026.pdf"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("foo\r\nDELE secret.txt"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("foo\nbar"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("foo\u0000bar"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("foo\u0007bar"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("../escape.txt"))
    }

    @Test
    fun rootPathNormalization_preventsRootDeleteBypass() {
        assertEquals("/", RootFileSystemProvider.normalizeRootPath("/"))
        assertEquals("/", RootFileSystemProvider.normalizeRootPath("/."))
        assertEquals("/", RootFileSystemProvider.normalizeRootPath("/data/.."))
        assertEquals("/", RootFileSystemProvider.normalizeRootPath("/a/b/../.."))
        assertEquals("/data/local/tmp", RootFileSystemProvider.normalizeRootPath("/data/./local//tmp/"))
    }

    @Test
    fun batchRename_sanitizesPathTraversalInBaseNameAndExtension() {
        val tempDir = Files.createTempDirectory("openfile_batch_rename_test").toFile()
        try {
            val src = File(tempDir, "sample.txt").apply { writeText("hello") }
            val plan = BatchRenameEngine.buildPlan(
                files = listOf(src),
                request = BatchRenameRequest(
                    baseName = "../../escaped",
                    startNumber = 1,
                    padding = 2,
                    keepExtension = false,
                    newExtension = "txt/../../pwn",
                    replaceOriginal = true
                )
            )
            assertEquals(1, plan.size)
            val target = plan.first().target
            assertEquals(tempDir.canonicalFile, target.canonicalFile.parentFile)
            assertFalse(target.name.contains(".."))
            assertFalse(target.name.contains("/"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun ftpServer_rejectsUnimplementedExplicitTlsInsteadOfServingCleartext() {
        val tempDir = Files.createTempDirectory("openfile_ftp_tls_test").toFile()
        try {
            val result = FtpServerEngine.startServer(
                FtpServerConfig(
                    bindAddress = "127.0.0.1",
                    port = 0,
                    rootDirectory = tempDir,
                    username = "user",
                    password = "secret",
                    allowAnonymous = false,
                    allowWrite = false,
                    useExplicitTls = true
                )
            )
            assertTrue("Expected failure when useExplicitTls=true", result.isFailure)
            assertTrue(result.exceptionOrNull() is UnsupportedOperationException)
        } finally {
            FtpServerEngine.stopServer()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun dictionaryWordNetParser_blocksHugeHexWordCountOom() {
        val maliciousLine = "00001740 03 n 7fffffff fake 0 000 | crafted definition"
        val entries = parseWordNetLine(maliciousLine)
        assertTrue(entries.isEmpty())

        val validLine = "00001740 03 n 01 entity 0 000 | that which is perceived to have its own existence"
        val validEntries = parseWordNetLine(validLine)
        assertEquals(1, validEntries.size)
        assertEquals("entity", validEntries.first().word)
    }

    @Test
    fun videoResumeStore_hashesRawPathsInsteadOfStoringPlaintextKeys() {
        val rawPath = "/storage/emulated/0/Private/secret_video.mp4"
        val key = VideoResumeStore.storageKeyFor(rawPath)
        assertTrue(key.startsWith("v2_"))
        assertFalse(key.contains("secret_video"))
        assertNotEquals(rawPath, key)
        assertEquals(key, VideoResumeStore.storageKeyFor(rawPath))
    }

    @Test
    fun shizukuEntryEncoding_sanitizesEmbeddedNulDelimiters() {
        val encoded = ShizukuFileService.encodeEntry(
            name = "evil\u00001\u0000999",
            isDirectory = false,
            sizeBytes = 42L,
            lastModifiedEpochMs = 1000L,
            canRead = true,
            canWrite = false
        )
        val decoded = ShizukuFileService.decodeEntry(encoded)
        assertEquals("evil_1_999", decoded?.name)
        assertEquals(false, decoded?.isDirectory)
        assertEquals(42L, decoded?.sizeBytes)
    }
}
