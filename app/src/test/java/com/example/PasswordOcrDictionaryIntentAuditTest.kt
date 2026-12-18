package com.example

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.archive.ArchiveCreationFormat
import com.example.core.archive.ArchiveEngine
import com.example.core.datastore.FileOpenAction
import com.example.core.dictionary.DictionaryEngine
import com.example.core.document.DocumentOcrAndTextEngine
import com.example.core.document.DocumentWordBox
import com.example.core.document.PageTextContent
import com.example.core.document.TextExtractionSource
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.security.FilePasswordEngine
import com.example.core.security.WrongPasswordException
import com.example.ui.OpenFileViewModel
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PasswordOcrDictionaryIntentAuditTest {

    private fun createSamplePdf(target: File, text: String = "OpenFile quantum search dictionary test"): File {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FilePasswordEngine.ensurePdfBoxInitialized(context)
        PDDocument().use { doc ->
            val page = PDPage()
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 14f)
                cs.newLineAtOffset(72f, 700f)
                cs.showText(text)
                cs.endText()
            }
            doc.save(target)
        }
        return target
    }

    @Test
    fun filePasswordEngine_lockUnlockChangeRemove_singleFileAndFolder() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = Files.createTempDirectory("oflock_audit").toFile()
        try {
            // 1. Single arbitrary file
            val secretFile = File(tempDir, "notes.txt").apply {
                writeText("Top secret project roadmap 2026")
            }
            val lockedFile = FilePasswordEngine.protectFileOrFolder(
                context = context,
                target = secretFile,
                password = "alpha-password",
                deleteOriginal = true
            ).getOrThrow()

            assertFalse("Original file should be deleted when deleteOriginal=true", secretFile.exists())
            assertTrue("Locked container should exist", lockedFile.exists())
            assertTrue("Should detect .oflock magic", FilePasswordEngine.isLockedContainer(lockedFile))
            val header = FilePasswordEngine.inspectLockedContainer(lockedFile)
            assertNotNull(header)
            assertFalse("Single file container must not be marked as directory", header!!.isDirectory)

            // Wrong password must fail with WrongPasswordException
            val badUnlock = FilePasswordEngine.unlockContainerToTemp(lockedFile, "wrong-pwd", tempDir)
            assertTrue(badUnlock.isFailure)
            assertTrue(badUnlock.exceptionOrNull() is WrongPasswordException)

            // Correct password unlocks to temp
            val unlocked = FilePasswordEngine.unlockContainerToTemp(lockedFile, "alpha-password", tempDir).getOrThrow()
            assertFalse(unlocked.isDirectory)
            assertEquals("notes.txt", unlocked.originalName)
            assertEquals("Top secret project roadmap 2026", unlocked.unlockedFile.readText())

            // Change password
            FilePasswordEngine.changePassword(context, lockedFile, "alpha-password", "beta-password").getOrThrow()
            assertTrue(FilePasswordEngine.unlockContainerToTemp(lockedFile, "alpha-password", tempDir).isFailure)
            val unlockedAfterChange = FilePasswordEngine.unlockContainerToTemp(lockedFile, "beta-password", tempDir).getOrThrow()
            assertEquals("Top secret project roadmap 2026", unlockedAfterChange.unlockedFile.readText())

            // Remove password permanently
            val restored = FilePasswordEngine.removePassword(context, lockedFile, "beta-password", deleteLockedContainer = true).getOrThrow()
            assertFalse(lockedFile.exists())
            assertTrue(restored.exists())
            assertEquals("Top secret project roadmap 2026", restored.readText())

            // 2. Entire folder with nested subfolders
            val secretFolder = File(tempDir, "private_docs").apply { mkdirs() }
            File(secretFolder, "a.txt").writeText("Alpha content")
            val nestedDir = File(secretFolder, "sub").apply { mkdirs() }
            File(nestedDir, "b.txt").writeText("Beta nested content")

            val lockedFolder = FilePasswordEngine.protectFileOrFolder(
                context = context,
                target = secretFolder,
                password = "folder-pass",
                deleteOriginal = true
            ).getOrThrow()

            assertFalse(secretFolder.exists())
            assertTrue(FilePasswordEngine.inspectLockedContainer(lockedFolder)?.isDirectory == true)

            val unlockedFolder = FilePasswordEngine.unlockContainerToTemp(lockedFolder, "folder-pass", tempDir).getOrThrow()
            assertTrue(unlockedFolder.isDirectory)
            assertEquals("Alpha content", File(unlockedFolder.unlockedFile, "a.txt").readText())
            assertEquals("Beta nested content", File(unlockedFolder.unlockedFile, "sub/b.txt").readText())

            val restoredFolder = FilePasswordEngine.removePassword(context, lockedFolder, "folder-pass", deleteLockedContainer = true).getOrThrow()
            assertTrue(restoredFolder.isDirectory)
            assertEquals("Beta nested content", File(restoredFolder, "sub/b.txt").readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun filePasswordEngine_nativePdfEncryptDecryptChangeRemove() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = Files.createTempDirectory("pdf_pwd_audit").toFile()
        try {
            val pdfFile = createSamplePdf(File(tempDir, "contract.pdf"), "Confidential PDF Content")
            assertFalse(FilePasswordEngine.isPdfPasswordProtected(context, pdfFile))

            // Add password natively to PDF
            FilePasswordEngine.protectFileOrFolder(context, pdfFile, "pdf123", deleteOriginal = true).getOrThrow()
            assertTrue(FilePasswordEngine.isPdfPasswordProtected(context, pdfFile))
            assertTrue(FilePasswordEngine.isPdfEncrypted(context, pdfFile))

            // Wrong password fails
            val wrongRes = FilePasswordEngine.decryptPdfToTempFile(context, pdfFile, "wrong")
            assertTrue(wrongRes.isFailure)
            assertTrue(wrongRes.exceptionOrNull() is WrongPasswordException)

            // Correct password decrypts to temp PDF
            val decryptedTemp = FilePasswordEngine.decryptPdfToTempFile(context, pdfFile, "pdf123").getOrThrow()
            assertTrue(decryptedTemp.exists() && decryptedTemp.length() > 0L)
            assertFalse(FilePasswordEngine.isPdfPasswordProtected(context, decryptedTemp))

            // Change PDF password
            FilePasswordEngine.changePassword(context, pdfFile, "pdf123", "pdf456").getOrThrow()
            assertTrue(FilePasswordEngine.decryptPdfToTempFile(context, pdfFile, "pdf123").isFailure)
            assertTrue(FilePasswordEngine.decryptPdfToTempFile(context, pdfFile, "pdf456").isSuccess)

            // Remove PDF password
            FilePasswordEngine.removePassword(context, pdfFile, "pdf456").getOrThrow()
            assertFalse(FilePasswordEngine.isPdfPasswordProtected(context, pdfFile))
            assertFalse(FilePasswordEngine.isPdfEncrypted(context, pdfFile))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun archiveEngine_encryptedZipCreateInspectAndExtract() = runBlocking {
        val tempDir = Files.createTempDirectory("enc_zip_audit").toFile()
        try {
            val src = File(tempDir, "report.txt").apply { writeText("Quarterly earnings data") }
            val zipOut = File(tempDir, "vault.zip")

            ArchiveEngine.createArchive(
                sourceFiles = listOf(src),
                outputArchiveFile = zipOut,
                format = ArchiveCreationFormat.ZIP,
                password = "zip-secret"
            ).getOrThrow()

            assertTrue(ArchiveEngine.isZipPasswordProtected(zipOut))
            val entries = ArchiveEngine.listArchiveEntries(zipOut, "zip-secret").getOrThrow()
            assertEquals(1, entries.size)
            assertEquals("report.txt", entries.first().displayName)

            val wrongExtractDir = File(tempDir, "bad_out")
            assertTrue(ArchiveEngine.extractArchive(zipOut, wrongExtractDir, password = "wrong").isFailure)

            val goodExtractDir = File(tempDir, "good_out")
            val count = ArchiveEngine.extractArchive(zipOut, goodExtractDir, password = "zip-secret").getOrThrow()
            assertEquals(1, count)
            assertEquals("Quarterly earnings data", File(goodExtractDir, "report.txt").readText())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun dictionaryEngine_offlineIndexLookupStemmingAndDelete() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = DictionaryEngine(context)
        engine.deleteOfflineDictionary()

        val sampleJson = """
            {
              "ephemeral": "Lasting for a very short time; transitory.",
              "algorithm": "A step-by-step procedure for solving a problem or accomplishing some end.",
              "compile": "To translate a program written in a high-level language into machine code."
            }
        """.trimIndent()

        val count = engine.indexFromJsonStream(ByteArrayInputStream(sampleJson.toByteArray()))
        assertEquals(3, count)
        engine.refreshStatus()
        val status = engine.status.value
        assertTrue(status.isDownloaded)
        assertEquals(3, status.wordCount)

        // Exact & case-insensitive lookup
        val exact = engine.lookupOffline("Ephemeral")
        assertNotNull(exact)
        assertEquals("ephemeral", exact!!.matchedWord)
        assertTrue(exact.senses.first().definitions.first().contains("short time"))

        // Plural stemming ("algorithms" -> "algorithm")
        val stemmedPlural = engine.lookupOffline("algorithms")
        assertNotNull(stemmedPlural)
        assertEquals("algorithm", stemmedPlural!!.matchedWord)

        // Past tense stemming ("compiled" -> "compile")
        val stemmedPast = engine.lookupOffline("compiled")
        assertNotNull(stemmedPast)
        assertEquals("compile", stemmedPast!!.matchedWord)

        // Web search URL helper
        val webUrl = DictionaryEngine.buildWebSearchUrl("ephemeral")
        assertTrue(webUrl.contains("ephemeral") && webUrl.startsWith("https://"))

        // Delete removes offline DB cleanly
        assertTrue(engine.deleteOfflineDictionary())
        assertNull(engine.lookupOffline("ephemeral"))
    }

    @Test
    fun dictionaryEngine_wordNetIndexingGroupsSensesAndSuggests() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = DictionaryEngine(context)
        engine.deleteOfflineDictionary()

        val nounData = """
            00002684 03 n 02 object 0 physical_object 0 039 @ 00001930 n 0000 | a tangible and visible entity; "it was full of rackets"
            00001740 03 n 01 entity 0 003 ~ 00001930 n 0000 | that which is perceived or known
        """.trimIndent()
        val verbData = "00002325 29 v 01 respire 1 005 ${'$'} 00001740 v 0000 | breathe easily again"

        val count = engine.indexFromWordNetStreams(
            listOf(
                ByteArrayInputStream(nounData.toByteArray()),
                ByteArrayInputStream(verbData.toByteArray())
            )
        )
        assertTrue(count >= 4)
        engine.refreshStatus()
        assertTrue(engine.status.value.isDownloaded)

        // Plural stems back to the WordNet lemma, with part of speech and example.
        val plural = engine.lookupOffline("objects")
        assertNotNull(plural)
        assertEquals("object", plural!!.matchedWord)
        assertEquals("noun", plural.senses.first().partOfSpeech)
        assertTrue(plural.senses.first().examples.isNotEmpty())

        // A typo still gets nearby headwords as suggestions.
        val suggestions = engine.suggestOffline("objekts")
        assertTrue(suggestions.any { it.startsWith("obj") })

        assertTrue(engine.deleteOfflineDictionary())
    }

    @Test
    fun documentOcrAndTextEngine_extractPdfTextSearchAndHitTest() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = Files.createTempDirectory("pdf_text_audit").toFile()
        try {
            val pdfFile = createSamplePdf(File(tempDir, "searchable.pdf"), "Hello OpenFile Quantum Viewer")
            val pageText = DocumentOcrAndTextEngine.extractPdfPageText(context, pdfFile, 0).getOrThrow()
            assertEquals(TextExtractionSource.EMBEDDED_PDF, pageText.source)
            assertTrue("Expected extracted PDF text to contain 'Quantum'", pageText.fullText.contains("Quantum", ignoreCase = true))

            val singleMatches = DocumentOcrAndTextEngine.findMatches(mapOf(0 to pageText), "quantum")
            assertEquals(1, singleMatches.size)
            assertEquals(0, singleMatches.first().pageIndex)

            val phraseMatches = DocumentOcrAndTextEngine.findMatches(mapOf(0 to pageText), "OpenFile Quantum")
            assertEquals(1, phraseMatches.size)

            // Hit test synthetic word box
            val syntheticPage = PageTextContent(
                pageIndex = 0,
                fullText = "Alpha Beta",
                words = listOf(
                    DocumentWordBox("Alpha", 0.1f, 0.1f, 0.3f, 0.15f),
                    DocumentWordBox("Beta", 0.4f, 0.1f, 0.6f, 0.15f)
                ),
                source = TextExtractionSource.MLKIT_OCR
            )
            assertEquals("Alpha", DocumentOcrAndTextEngine.findWordAt(syntheticPage, 0.2f, 0.12f)?.text)
            assertEquals("Beta", DocumentOcrAndTextEngine.findWordAt(syntheticPage, 0.5f, 0.12f)?.text)
            assertNull(DocumentOcrAndTextEngine.findWordAt(syntheticPage, 0.9f, 0.9f))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun printToPdfAndExternalIntents_resolveWithoutExtensionAndOpenBuiltInViewer() {
        val tempDir = Files.createTempDirectory("print_pdf_audit").toFile()
        try {
            val printPdfFile = createSamplePdf(File(tempDir, "print_spool_output"), "Printed Receipt")

            // Case 1: Print-to-PDF content URI named "Document" with application/pdf
            val (mime1, name1, ext1) = MainActivity.resolveIncomingMimeAndFilename(
                rawName = "Document",
                intentType = "application/pdf",
                resolverType = "application/pdf",
                backingFile = printPdfFile
            )
            assertEquals("application/pdf", mime1)
            assertEquals("Document.pdf", name1)
            assertEquals("pdf", ext1)

            // Case 2: Generic "*/*" MIME with no extension -> detected via %PDF- magic bytes
            val (mime2, name2, ext2) = MainActivity.resolveIncomingMimeAndFilename(
                rawName = "msf_9821",
                intentType = "*/*",
                resolverType = "application/octet-stream",
                backingFile = printPdfFile
            )
            assertEquals("application/pdf", mime2)
            assertEquals("msf_9821.pdf", name2)
            assertEquals("pdf", ext2)

            // Case 3: OpenFileViewModel.openIncomingExternalFile opens Print-to-PDF directly even if
            // ALWAYS_EXTERNAL is set or multi-select is active
            val app = ApplicationProvider.getApplicationContext<Application>()
            val vm = OpenFileViewModel(app)
            vm.setFileOpenAction(FileOpenAction.ALWAYS_EXTERNAL)

            val externalRef = FileReference(
                providerType = ProviderType.SAF,
                uriOrPath = "content://com.android.printspooler.documents/document/42",
                displayName = "Document",
                parentUriOrPath = null,
                isDirectory = false,
                sizeBytes = printPdfFile.length(),
                mimeType = "application/pdf",
                metadata = mapOf("localBackingPath" to printPdfFile.absolutePath)
            )

            vm.openIncomingExternalFile(externalRef)
            val preview = vm.previewState.value
            assertNotNull("Print-to-PDF external intent must open built-in preview", preview)
            assertEquals("application/pdf", preview!!.currentFile.mimeType)
            assertEquals(printPdfFile.absolutePath, preview.currentFile.metadata["localBackingPath"])
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
