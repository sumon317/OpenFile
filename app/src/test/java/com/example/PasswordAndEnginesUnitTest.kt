package com.example

import com.example.core.archive.ArchiveCreationFormat
import com.example.core.archive.ArchiveEngine
import com.example.core.dictionary.DictionaryEngine
import com.example.core.document.DocumentOcrAndTextEngine
import com.example.core.document.DocumentWordBox
import com.example.core.document.PageTextContent
import com.example.core.document.TextExtractionSource
import com.example.core.security.FilePasswordEngine
import com.example.core.security.WrongPasswordException
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Pure JVM unit tests verifying password protection (PDF native encryption, .oflock files & folders,
 * encrypted ZIPs), PDF text search/hit-testing, dictionary URL & normalization,
 * and Print-to-PDF / extensionless external intent resolution.
 */
class PasswordAndEnginesUnitTest {

    private fun createSimplePdf(target: File): File {
        PDDocument().use { doc ->
            doc.addPage(PDPage())
            doc.save(target)
        }
        return target
    }

    @Test
    fun filePasswordEngine_singleFile_lockUnlockChangeRemove() = runBlocking {
        val tempDir = Files.createTempDirectory("oflock_jvm_file").toFile()
        try {
            val plain = File(tempDir, "notes.txt").apply {
                writeText("Confidential engineering notes 2026")
            }

            // Lock
            val locked = FilePasswordEngine.protectFileOrFolder(null, plain, "pass1234", deleteOriginal = true).getOrThrow()
            assertTrue(locked.exists())
            assertFalse(plain.exists())
            assertTrue(FilePasswordEngine.isLockedContainer(locked))
            val header = FilePasswordEngine.inspectLockedContainer(locked)
            assertNotNull(header)
            assertFalse(header!!.isDirectory)

            // Wrong password fails cleanly
            val wrongRes = FilePasswordEngine.unlockContainerToTemp(locked, "wrong", tempDir)
            assertTrue(wrongRes.isFailure)
            assertTrue(wrongRes.exceptionOrNull() is WrongPasswordException)

            // Correct password unlocks to temp
            val unlocked = FilePasswordEngine.unlockContainerToTemp(locked, "pass1234", tempDir).getOrThrow()
            assertEquals("notes.txt", unlocked.originalName)
            assertEquals("Confidential engineering notes 2026", unlocked.unlockedFile.readText())

            // Change password
            FilePasswordEngine.changePassword(null, locked, "pass1234", "newPass!99").getOrThrow()
            assertTrue(FilePasswordEngine.unlockContainerToTemp(locked, "pass1234", tempDir).isFailure)
            val unlockedAfterChange = FilePasswordEngine.unlockContainerToTemp(locked, "newPass!99", tempDir).getOrThrow()
            assertEquals("Confidential engineering notes 2026", unlockedAfterChange.unlockedFile.readText())

            // Remove password
            val restored = FilePasswordEngine.removePassword(null, locked, "newPass!99", deleteLockedContainer = true).getOrThrow()
            assertEquals("notes.txt", restored.name)
            assertFalse(locked.exists())
            assertEquals("Confidential engineering notes 2026", restored.readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun filePasswordEngine_folder_lockUnlockChangeRemove() = runBlocking {
        val tempDir = Files.createTempDirectory("oflock_jvm_folder").toFile()
        try {
            val folder = File(tempDir, "ProjectVault").apply { mkdirs() }
            File(folder, "readme.md").writeText("# Vault Root")
            val nested = File(folder, "sub/deep").apply { mkdirs() }
            File(nested, "data.json").writeText("""{"status":"protected"}""")

            val locked = FilePasswordEngine.protectFileOrFolder(null, folder, "dirSecret", deleteOriginal = true).getOrThrow()
            assertTrue(locked.exists())
            assertFalse(folder.exists())
            assertTrue(FilePasswordEngine.inspectLockedContainer(locked)!!.isDirectory)

            val tempUnlock = FilePasswordEngine.unlockContainerToTemp(locked, "dirSecret", tempDir).getOrThrow()
            assertTrue(tempUnlock.isDirectory)
            assertEquals("# Vault Root", File(tempUnlock.unlockedFile, "readme.md").readText())
            assertEquals("""{"status":"protected"}""", File(tempUnlock.unlockedFile, "sub/deep/data.json").readText())

            FilePasswordEngine.changePassword(null, locked, "dirSecret", "dirSecret2").getOrThrow()
            val restored = FilePasswordEngine.removePassword(null, locked, "dirSecret2", deleteLockedContainer = true).getOrThrow()
            assertTrue(restored.isDirectory)
            assertFalse(locked.exists())
            assertEquals("# Vault Root", File(restored, "readme.md").readText())
            assertEquals("""{"status":"protected"}""", File(restored, "sub/deep/data.json").readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun filePasswordEngine_pdfNativeEncryption_addUnlockChangeRemove() = runBlocking {
        val tempDir = Files.createTempDirectory("pdf_jvm_enc").toFile()
        try {
            val pdfFile = createSimplePdf(File(tempDir, "contract.pdf"))
            assertFalse(FilePasswordEngine.isPdfPasswordProtected(null, pdfFile))

            // Add password via native PDFBox encryption (verifies BouncyCastle compatibility too)
            FilePasswordEngine.addOrChangePdfPassword(null, pdfFile, currentPassword = null, newPassword = "pdfPass1").getOrThrow()
            assertTrue(FilePasswordEngine.isPdfPasswordProtected(null, pdfFile))
            assertTrue(FilePasswordEngine.isPdfEncrypted(null, pdfFile))

            // Wrong password rejected when changing
            val badChange = FilePasswordEngine.addOrChangePdfPassword(null, pdfFile, currentPassword = "nope", newPassword = "pdfPass2")
            assertTrue(badChange.isFailure)
            assertTrue(badChange.exceptionOrNull() is WrongPasswordException)

            // Change password
            FilePasswordEngine.addOrChangePdfPassword(null, pdfFile, currentPassword = "pdfPass1", newPassword = "pdfPass2").getOrThrow()
            assertTrue(FilePasswordEngine.isPdfPasswordProtected(null, pdfFile))
            assertTrue(FilePasswordEngine.addOrChangePdfPassword(null, pdfFile, "pdfPass1", "pdfPass3").isFailure)

            // Remove password
            FilePasswordEngine.removePdfPassword(null, pdfFile, "pdfPass2").getOrThrow()
            assertFalse(FilePasswordEngine.isPdfPasswordProtected(null, pdfFile))
            assertFalse(FilePasswordEngine.isPdfEncrypted(null, pdfFile))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun archiveEngine_encryptedZip_roundTrip() = runBlocking {
        val tempDir = Files.createTempDirectory("enc_zip_jvm").toFile()
        try {
            val src = File(tempDir, "secret.txt").apply { writeText("Encrypted archive body") }
            val zipOut = File(tempDir, "vault.zip")

            ArchiveEngine.createArchive(
                sourceFiles = listOf(src),
                outputArchiveFile = zipOut,
                format = ArchiveCreationFormat.ZIP,
                password = "zipPassword42"
            ).getOrThrow()

            assertTrue(ArchiveEngine.isZipPasswordProtected(zipOut))
            val entries = ArchiveEngine.listArchiveEntries(zipOut, "zipPassword42").getOrThrow()
            assertEquals(1, entries.size)
            assertEquals("secret.txt", entries.first().displayName)

            val wrongDir = File(tempDir, "wrong")
            assertTrue(ArchiveEngine.extractArchive(zipOut, wrongDir, password = "bad").isFailure)

            val okDir = File(tempDir, "ok")
            ArchiveEngine.extractArchive(zipOut, okDir, password = "zipPassword42").getOrThrow()
            assertEquals("Encrypted archive body", File(okDir, "secret.txt").readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun documentOcrAndTextEngine_searchAndHitTest() {
        val page0 = PageTextContent(
            pageIndex = 0,
            fullText = "OpenFile Quantum PDF Reader",
            words = listOf(
                DocumentWordBox("OpenFile", 0.1f, 0.1f, 0.25f, 0.14f),
                DocumentWordBox("Quantum", 0.27f, 0.1f, 0.45f, 0.14f),
                DocumentWordBox("PDF", 0.47f, 0.1f, 0.55f, 0.14f),
                DocumentWordBox("Reader", 0.57f, 0.1f, 0.72f, 0.14f)
            ),
            source = TextExtractionSource.EMBEDDED_PDF
        )
        val page1 = PageTextContent(
            pageIndex = 1,
            fullText = "Scanned OCR Quantum invoice",
            words = listOf(
                DocumentWordBox("Scanned", 0.1f, 0.2f, 0.25f, 0.24f),
                DocumentWordBox("OCR", 0.27f, 0.2f, 0.35f, 0.24f),
                DocumentWordBox("Quantum", 0.37f, 0.2f, 0.55f, 0.24f),
                DocumentWordBox("invoice", 0.57f, 0.2f, 0.72f, 0.24f)
            ),
            source = TextExtractionSource.MLKIT_OCR
        )

        val pages = mapOf(0 to page0, 1 to page1)
        val matches = DocumentOcrAndTextEngine.findMatches(pages, "quantum")
        assertEquals(2, matches.size)
        assertEquals(0, matches[0].pageIndex)
        assertEquals(1, matches[1].pageIndex)

        val phraseMatches = DocumentOcrAndTextEngine.findMatches(pages, "Quantum PDF")
        assertEquals(1, phraseMatches.size)
        assertEquals(0, phraseMatches.first().pageIndex)
        assertEquals(2, phraseMatches.first().wordBoxes.size)

        assertEquals("Quantum", DocumentOcrAndTextEngine.findWordAt(page0, 0.35f, 0.12f)?.text)
        assertNull(DocumentOcrAndTextEngine.findWordAt(page0, 0.9f, 0.9f))
    }

    @Test
    fun printToPdfAndExternalIntent_mimeAndMagicByteResolution() {
        val tempDir = Files.createTempDirectory("print_pdf_jvm").toFile()
        try {
            val printPdfFile = createSimplePdf(File(tempDir, "print_spool_output"))

            // Case 1: Print-to-PDF URI with no extension + application/pdf
            val (mime1, name1, ext1) = MainActivity.resolveIncomingMimeAndFilename(
                rawName = "Document",
                intentType = "application/pdf",
                resolverType = "application/pdf",
                backingFile = printPdfFile
            )
            assertEquals("application/pdf", mime1)
            assertEquals("pdf", ext1)
            assertTrue(name1.endsWith(".pdf"))

            // Case 2: Print-to-PDF with generic application/octet-stream (relies on %PDF- magic bytes)
            val (mime2, name2, ext2) = MainActivity.resolveIncomingMimeAndFilename(
                rawName = "42",
                intentType = "application/octet-stream",
                resolverType = null,
                backingFile = printPdfFile
            )
            assertEquals("application/pdf", mime2)
            assertEquals("pdf", ext2)
            assertTrue(name2.endsWith(".pdf"))

            // Case 3: application/x-pdf variant
            val (mime3, _, ext3) = MainActivity.resolveIncomingMimeAndFilename(
                rawName = "invoice",
                intentType = "application/x-pdf",
                resolverType = null,
                backingFile = printPdfFile
            )
            assertEquals("application/pdf", mime3)
            assertEquals("pdf", ext3)

            // Case 4: Dictionary web search URL
            val url = DictionaryEngine.buildWebSearchUrl("ephemeral")
            assertTrue(url.startsWith("https://") && url.contains("ephemeral"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun filePasswordEngine_sanitizesTraversalNamesAndRejectsTrailingData() = runBlocking {
        // Traversal & control-char sanitization
        assertEquals("unlocked_item", FilePasswordEngine.sanitizeSingleSegmentName(".."))
        assertEquals("unlocked_item", FilePasswordEngine.sanitizeSingleSegmentName("."))
        assertEquals("unlocked_item", FilePasswordEngine.sanitizeSingleSegmentName("..."))
        assertEquals("unlocked_item", FilePasswordEngine.sanitizeSingleSegmentName("   "))
        assertEquals("secret.txt", FilePasswordEngine.sanitizeSingleSegmentName("../../etc/secret.txt"))
        assertEquals("secret.txt", FilePasswordEngine.sanitizeSingleSegmentName("..\\..\\secret.txt"))
        assertFalse(FilePasswordEngine.sanitizeSingleSegmentName("file\u0000.pdf").contains('\u0000'))

        // Trailing unauthenticated bytes appended to an .oflock file MUST be rejected
        val tempDir = Files.createTempDirectory("oflk_tamper_jvm").toFile()
        try {
            val original = File(tempDir, "memo.txt").apply { writeText("Integrity check payload") }
            val locked = FilePasswordEngine.protectFileOrFolder(
                context = null,
                target = original,
                password = "strongPassword!1",
                deleteOriginal = true
            ).getOrThrow()

            // Append trailing garbage bytes after the final chunk
            locked.appendBytes(byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte()))

            val unlockResult = FilePasswordEngine.unlockContainerToTemp(
                lockedFile = locked,
                password = "strongPassword!1",
                cacheRoot = tempDir
            )
            assertTrue("Tampered container with trailing bytes must fail integrity check", unlockResult.isFailure)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
