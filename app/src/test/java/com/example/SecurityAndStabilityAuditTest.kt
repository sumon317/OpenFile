package com.example

import com.example.core.archive.ArchiveEngine
import com.example.core.datastore.SettingsDataStore
import com.example.core.document.CbzPage
import com.example.core.document.DocumentFormatDetector
import com.example.core.document.DocumentReaderEngine
import com.example.core.document.Ole2DocumentReader
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.network.FtpServerConfig
import com.example.core.network.FtpServerEngine
import com.example.core.network.RemoteNetworkClients
import com.example.core.security.KeystoreCredentialVault
import com.example.core.storage.StorageAnalyzerEngine
import com.example.core.update.AppUpdateEngine
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.Base64
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndStabilityAuditTest {

    // ---------------------------------------------------------------------------------------------
    // 1. Incoming Intent Path Confinement & Cache Filename Sanitization
    // ---------------------------------------------------------------------------------------------

    @Test
    fun testIncomingFileIntentBlocksAppPrivateDirectories() {
        val tempAppData = Files.createTempDirectory("openfile_appdata").toFile()
        val tempExternal = Files.createTempDirectory("openfile_external").toFile()
        try {
            val privateFilesDir = File(tempAppData, "files").apply { mkdirs() }
            val secretVaultFile = File(privateFilesDir, "openfile_credential_vault.properties").apply {
                writeText("secret=1")
            }
            val siblingPrefixDir = File("${tempAppData.absolutePath}_sibling").apply { mkdirs() }
            val siblingFile = File(siblingPrefixDir, "allowed.txt").apply { writeText("ok") }
            val externalFile = File(tempExternal, "document.pdf").apply { writeText("%PDF-1.4") }

            val privateDirs = listOf(tempAppData, privateFilesDir)

            assertTrue(MainActivity.isPathInsideAppPrivateDir(secretVaultFile.absolutePath, privateDirs))
            assertTrue(MainActivity.isPathInsideAppPrivateDir(tempAppData.absolutePath, privateDirs))
            assertTrue(
                MainActivity.isPathInsideAppPrivateDir(
                    "${privateFilesDir.absolutePath}/../files/openfile_credential_vault.properties",
                    privateDirs
                )
            )
            assertFalse(MainActivity.isPathInsideAppPrivateDir(externalFile.absolutePath, privateDirs))
            assertFalse(MainActivity.isPathInsideAppPrivateDir(siblingFile.absolutePath, privateDirs))

            siblingPrefixDir.deleteRecursively()
        } finally {
            tempAppData.deleteRecursively()
            tempExternal.deleteRecursively()
        }
    }

    @Test
    fun testIncomingCacheFilenameSanitization() {
        val traversal = MainActivity.sanitizeIncomingCacheFilename("../../etc/passwd")
        assertFalse(traversal.contains("/"))
        assertFalse(traversal.contains("\\"))
        assertFalse(traversal.startsWith("."))
        assertFalse(traversal.contains(".."))

        val hidden = MainActivity.sanitizeIncomingCacheFilename("...hidden_file.txt")
        assertFalse(hidden.startsWith("."))
        assertTrue(hidden.endsWith("hidden_file.txt"))

        val blank = MainActivity.sanitizeIncomingCacheFilename("///...")
        assertEquals("opened_file", blank)
    }

    // ---------------------------------------------------------------------------------------------
    // 2. Credential Vault Integrity & Corrupted Ciphertext Handling
    // ---------------------------------------------------------------------------------------------

    @Test
    fun testKeystoreCredentialVaultRejectsTamperedAndTruncatedCiphertext() {
        val context = RuntimeEnvironment.getApplication()
        val vault = KeystoreCredentialVault(context)

        val alias = "audit_test_${System.nanoTime()}"
        vault.storeSecret(alias, "SuperSecretPassword!2026")
        assertEquals("SuperSecretPassword!2026", vault.retrieveSecret(alias))

        // Corrupt the stored base64 entry with an invalid IV length (e.g. 99 bytes) and truncated payload
        val vaultFile = File(context.filesDir, "openfile_credential_vault.properties")
        assertTrue(vaultFile.exists())

        val props = Properties()
        vaultFile.inputStream().use { props.load(it) }
        val malformedPayload = byteArrayOf(99, 1, 2, 3, 4)
        props.setProperty(alias, Base64.getEncoder().encodeToString(malformedPayload))
        vaultFile.outputStream().use { props.store(it, null) }

        // Must gracefully return null on fresh vault load rather than throwing IndexOutOfBoundsException
        assertNull(KeystoreCredentialVault(context).retrieveSecret(alias))

        // Also verify truncated payload with valid IV length (12) but missing GCM auth tag
        val truncatedTagPayload = ByteArray(1 + 12 + 4).apply { this[0] = 12 }
        props.setProperty(alias, Base64.getEncoder().encodeToString(truncatedTagPayload))
        vaultFile.outputStream().use { props.store(it, null) }
        assertNull(KeystoreCredentialVault(context).retrieveSecret(alias))

        KeystoreCredentialVault(context).deleteSecret(alias)
        assertNull(KeystoreCredentialVault(context).retrieveSecret(alias))
    }

    // ---------------------------------------------------------------------------------------------
    // 3. Remote Entry Name Validation & Updater URL Trust Allowlist
    // ---------------------------------------------------------------------------------------------

    @Test
    fun testRemoteEntryNameRejectsTraversalAndSeparators() {
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName(null))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName(""))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("   "))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("."))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName(".."))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("../secret.txt"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("sub/file.txt"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("sub\\file.txt"))
        assertFalse(RemoteNetworkClients.isSafeRemoteEntryName("file\u0000.txt"))

        assertTrue(RemoteNetworkClients.isSafeRemoteEntryName("quarterly_report_2026.pdf"))
        assertTrue(RemoteNetworkClients.isSafeRemoteEntryName("archive.tar.gz"))
    }

    @Test
    fun testAppUpdateEngineTrustsOnlyHttpsGitHubReleaseHosts() {
        assertTrue(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://github.com/sumon317/OpenFile/releases/download/v2.2.12/OpenFile-v2.2.12.apk"
            )
        )
        assertTrue(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-2e65be/OpenFile.apk"
            )
        )
        // Reject cleartext HTTP, arbitrary hosts, lookalike domains, and userinfo spoofing
        assertFalse(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "http://github.com/sumon317/OpenFile/releases/download/v2.2.12/OpenFile.apk"
            )
        )
        assertFalse(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://evil.example.com/OpenFile.apk"
            )
        )
        assertFalse(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://github.com.evil.example/OpenFile.apk"
            )
        )
        assertFalse(
            AppUpdateEngine.isTrustedReleaseDownloadUrl(
                "https://github.com@evil.example/OpenFile.apk"
            )
        )

        // Verify parseReleaseJson rejects a release pointing to an untrusted APK host
        val untrustedJson = """
            {
              "tag_name": "v9.9.9",
              "name": "Fake Release",
              "body": "Notes",
              "html_url": "https://github.com/dinkarkohli/openfile-manager/releases/tag/v9.9.9",
              "assets": [
                {
                  "name": "OpenFile-v9.9.9.apk",
                  "browser_download_url": "https://attacker.invalid/malicious.apk",
                  "size": 12345
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateEngine.parseReleaseJson(untrustedJson))

        // Verify path segment sanitization blocks traversal
        val sanitizedTag = AppUpdateEngine.sanitizeUpdatePathSegment("../../evil", "update")
        assertFalse(sanitizedTag.contains(".."))
        assertFalse(sanitizedTag.contains("/"))
    }

    // ---------------------------------------------------------------------------------------------
    // 4. Document Hyperlink Scheme Allowlist, Bounded CBZ & OLE2 Hardening
    // ---------------------------------------------------------------------------------------------

    @Test
    fun testSafeExternalLinkUrlBlocksDangerousSchemes() {
        assertTrue(DocumentFormatDetector.isSafeExternalLinkUrl("https://example.com/docs?id=1"))
        assertTrue(DocumentFormatDetector.isSafeExternalLinkUrl("http://example.org"))
        assertTrue(DocumentFormatDetector.isSafeExternalLinkUrl("mailto:support@example.com"))
        assertTrue(DocumentFormatDetector.isSafeExternalLinkUrl("  HTTPS://EXAMPLE.COM/page  "))

        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl(null))
        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl(""))
        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl("javascript:alert(1)"))
        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl("file:///data/data/com.openfile.manager/files/vault"))
        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl("content://com.openfile.manager.fileprovider/secret"))
        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl("tel:+15551234567"))
        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl("https://example.com/\nnewline"))
        assertFalse(DocumentFormatDetector.isSafeExternalLinkUrl("https://"))
    }

    @Test
    fun testOle2ReaderRejectsInvalidSectorShiftWithoutCrash() {
        val tempFile = Files.createTempFile("bad_ole2_", ".doc").toFile()
        try {
            val header = ByteArray(1024)
            // Write valid OLE2 magic
            val magic = byteArrayOf(
                0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
                0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
            )
            System.arraycopy(magic, 0, header, 0, magic.size)
            val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            // Invalid sectorShift = 41 (which in Kotlin/JVM '1 shl 41' wraps modulo 32 to '1 shl 9' = 512!)
            bb.putShort(30, 41)
            bb.putInt(44, 1) // numFatSectors
            bb.putInt(48, 0) // firstDirSector
            tempFile.writeBytes(header)

            assertTrue(Ole2DocumentReader.isOle2File(tempFile))
            assertNull(Ole2DocumentReader.extractStream(tempFile, "WordDocument"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testCbzExtractionRejectsZipSlipEntry() {
        val tempDir = Files.createTempDirectory("cbz_audit").toFile()
        try {
            val cbzFile = File(tempDir, "comic.cbz")
            ZipOutputStream(cbzFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("../escape.jpg"))
                zos.write(byteArrayOf(1, 2, 3, 4))
                zos.closeEntry()
            }
            val page = CbzPage(pageIndex = 0, entryName = "../escape.jpg", sizeBytes = 4)
            val extracted = DocumentReaderEngine.extractCbzPage(cbzFile, page, tempDir)
            assertNull(extracted)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 5. Archive Single-Entry Extraction Zip-Slip & Decompression Limit + Cleanup
    // ---------------------------------------------------------------------------------------------

    @Test
    fun testArchiveSingleEntryCacheBlocksZipSlipAndOversizedEntry() = runBlocking {
        val tempDir = Files.createTempDirectory("archive_single_audit").toFile()
        try {
            val cacheDir = File(tempDir, "cache").apply { mkdirs() }
            val zipFile = File(tempDir, "sample.zip")
            ZipOutputStream(zipFile.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("safe.txt"))
                zos.write("A".repeat(2048).toByteArray())
                zos.closeEntry()
            }

            // 1. Zip-Slip entry name must be rejected
            val slipResult = ArchiveEngine.extractSingleEntryToCache(
                archiveFile = zipFile,
                entryPath = "../../outside.txt",
                cacheDir = cacheDir
            )
            assertTrue(slipResult.isFailure)
            assertTrue(slipResult.exceptionOrNull() is SecurityException)

            // 2. Entry exceeding maxAllowedBytes must fail AND clean up partial target file
            val bombResult = ArchiveEngine.extractSingleEntryToCache(
                archiveFile = zipFile,
                entryPath = "safe.txt",
                cacheDir = cacheDir,
                maxAllowedBytes = 512L
            )
            assertTrue(bombResult.isFailure)
            val previewDir = File(cacheDir, "zip_entry_preview")
            assertTrue(previewDir.listFiles().orEmpty().isEmpty())

            // 3. Thumbnail extraction rejects suspicious traversal entry paths
            assertNull(ArchiveEngine.getOrExtractEntryThumbnail(zipFile, "../escape.jpg", cacheDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 6. SettingsDataStore FTP Passive Port Clamping Crash Fix
    // ---------------------------------------------------------------------------------------------

    @Test
    fun testSettingsDataStoreFtpPassivePortClampingDoesNotCrash() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val tempDir = Files.createTempDirectory("settings_ds_test").toFile()
        val dsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val isolatedDataStore = PreferenceDataStoreFactory.create(
                scope = dsScope,
                produceFile = { File(tempDir, "openfile_settings_test.preferences_pb") }
            )
            val store = SettingsDataStore(context, dataStoreOverride = isolatedDataStore)

            // Previously threw IllegalArgumentException when passiveStart >= 65535
            withTimeout(60_000) {
                store.updateFtpServerConfig(
                    port = 2121,
                    passiveStart = 65535,
                    passiveEnd = 65535,
                    username = "admin",
                    secretAlias = "ftp_secret",
                    anonymousAllowed = false,
                    allowWrite = true,
                    useTls = false,
                    idleTimeoutMinutes = 15,
                    rootPath = "/tmp"
                )
            }

            // Use an isolated PreferenceDataStoreFactory file so Robolectric's per-class
            // Application teardown cannot leave the process-wide preferencesDataStore singleton stuck.
            val state = withTimeout(60_000) { store.settingsFlow.first() }
            assertEquals(65500, state.ftpPassivePortStart)
            assertTrue(state.ftpPassivePortEnd > state.ftpPassivePortStart)
            assertEquals(65535, state.ftpPassivePortEnd)
        } finally {
            dsScope.cancel()
            tempDir.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 7. StorageAnalyzerEngine Circular Symlink Cycle Protection
    // ---------------------------------------------------------------------------------------------

    @Test
    fun testStorageAnalyzerHandlesCircularSymlinksSafely() = runBlocking {
        val tempRoot = Files.createTempDirectory("storage_cycle_audit").toFile()
        try {
            val subDir = File(tempRoot, "sub").apply { mkdirs() }
            File(subDir, "data.txt").writeText("hello world")
            // Create a circular symlink inside sub pointing back to tempRoot
            val loopLink = File(subDir, "loop_to_root").toPath()
            Files.createSymbolicLink(loopLink, tempRoot.toPath())

            val context = RuntimeEnvironment.getApplication()
            val analyzer = StorageAnalyzerEngine(LocalFileSystemProvider(context))
            val report = analyzer.analyzeDirectory(tempRoot, includeDuplicateScan = false).getOrThrow()

            assertEquals(1, report.scannedFilesCount)
            assertTrue(report.largestFiles.firstOrNull()?.sizeBytes == 11L)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 8. FTP Server Security & Protocol Correctness (Auth Reset, Lockout, Read-Only RNTO, Root Guard, REST)
    // ---------------------------------------------------------------------------------------------

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    @Test
    fun testFtpServerAuthResetBruteForceLockoutReadOnlyRntoAndRestResume() {
        val rootDir = Files.createTempDirectory("ftp_audit_root").toFile()
        val sampleFile = File(rootDir, "resume.txt").apply { writeText("0123456789ABCDEF") }
        val controlPort = findFreePort()
        val pasvStart = findFreePort().coerceIn(20000, 60000)

        try {
            val config = FtpServerConfig(
                bindAddress = "127.0.0.1",
                port = controlPort,
                passivePortStart = pasvStart,
                passivePortEnd = pasvStart + 20,
                rootDirectory = rootDir,
                username = "tester",
                password = "correct-password",
                allowAnonymous = false,
                allowWrite = false
            )
            assertTrue(FtpServerEngine.startServer(config).isSuccess)

            // Session 1: Login, verify read-only blocks RNTO and root RMD/DELE, verify USER resets auth, verify REST RETR
            Socket("127.0.0.1", controlPort).use { socket ->
                socket.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val writer = PrintWriter(socket.getOutputStream(), true)

                assertTrue(reader.readLine().startsWith("220"))

                writer.println("USER tester")
                assertTrue(reader.readLine().startsWith("331"))

                writer.println("PASS correct-password")
                assertTrue(reader.readLine().startsWith("230"))

                // Read-only mode must block RNFR and RNTO
                writer.println("RNFR resume.txt")
                assertTrue(reader.readLine().startsWith("550"))
                writer.println("RNTO renamed.txt")
                assertTrue(reader.readLine().startsWith("550"))

                // Verify REST + RETR actually resumes at byte offset 10 -> "ABCDEF"
                writer.println("PASV")
                val pasvReply = reader.readLine()
                assertTrue("Expected 227 PASV reply, got $pasvReply", pasvReply.startsWith("227"))
                val pasvPort = parsePasvPort(pasvReply)

                writer.println("REST 10")
                assertTrue(reader.readLine().startsWith("350"))

                Socket("127.0.0.1", pasvPort).use { dataSocket ->
                    dataSocket.soTimeout = 5000
                    writer.println("RETR resume.txt")
                    assertTrue(reader.readLine().startsWith("150"))
                    val resumedBytes = dataSocket.getInputStream().readBytes()
                    assertEquals("ABCDEF", String(resumedBytes))
                }
                assertTrue(reader.readLine().startsWith("226"))

                // Re-issuing USER must immediately reset authenticated state
                writer.println("USER otheruser")
                assertTrue(reader.readLine().startsWith("331"))
                writer.println("PWD")
                assertTrue(reader.readLine().startsWith("530"))

                writer.println("QUIT")
                reader.readLine()
            }

            // Session 2: Verify brute-force lockout after 5 failed PASS attempts (returns 421)
            Socket("127.0.0.1", controlPort).use { socket ->
                socket.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val writer = PrintWriter(socket.getOutputStream(), true)

                assertTrue(reader.readLine().startsWith("220"))
                var lastCode = ""
                for (attempt in 1..5) {
                    writer.println("USER tester")
                    assertTrue(reader.readLine().startsWith("331"))
                    writer.println("PASS wrong-$attempt")
                    val reply = reader.readLine()
                    lastCode = reply.take(3)
                    if (attempt < 5) {
                        assertEquals("530", lastCode)
                    }
                }
                assertEquals("421", lastCode)
            }

            // Restart with allowWrite = true and verify root directory deletion/rename is still blocked
            FtpServerEngine.stopServer()
            val rwPort = findFreePort()
            val rwConfig = config.copy(port = rwPort, allowWrite = true)
            assertTrue(FtpServerEngine.startServer(rwConfig).isSuccess)

            Socket("127.0.0.1", rwPort).use { socket ->
                socket.soTimeout = 5000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val writer = PrintWriter(socket.getOutputStream(), true)

                assertTrue(reader.readLine().startsWith("220"))
                writer.println("USER tester")
                assertTrue(reader.readLine().startsWith("331"))
                writer.println("PASS correct-password")
                assertTrue(reader.readLine().startsWith("230"))

                writer.println("RMD /")
                assertTrue(reader.readLine().startsWith("550"))
                writer.println("DELE /")
                assertTrue(reader.readLine().startsWith("550"))
                writer.println("RNFR /")
                assertTrue(reader.readLine().startsWith("550"))

                // Confirm sampleFile wasn't harmed
                assertTrue(sampleFile.exists())
                assertNotEquals(0L, sampleFile.length())

                writer.println("QUIT")
                reader.readLine()
            }
        } finally {
            FtpServerEngine.stopServer()
            rootDir.deleteRecursively()
        }
    }

    private fun parsePasvPort(pasvReply: String): Int {
        val inside = pasvReply.substringAfter('(').substringBefore(')')
        val parts = inside.split(',').map { it.trim().toInt() }
        return parts[4] * 256 + parts[5]
    }
}
