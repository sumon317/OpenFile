package com.example

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.core.filesystem.FileSortAndFilterEngine
import com.example.core.filesystem.LocalFileSystemProvider
import com.example.core.filesystem.RecursiveFileSearchEngine
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.ui.components.buildSearchHighlightedText
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecursiveFileSearchTest {

    private lateinit var tempRoot: File
    private lateinit var localProvider: LocalFileSystemProvider

    @Before
    fun setUp() {
        RecursiveFileSearchEngine.invalidateCache()
        tempRoot = Files.createTempDirectory("openfile_recursive_search_test").toFile()
        localProvider = LocalFileSystemProvider(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() {
        RecursiveFileSearchEngine.invalidateCache()
        tempRoot.deleteRecursively()
    }

    private fun createFile(relativePath: String, content: String = "data"): File {
        val file = File(tempRoot, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content)
        return file
    }

    @Test
    fun findsNestedVideosAndFilesInsideSubfolders() = runBlocking {
        createFile("Youtube/Tutorials/kotlin_coroutines_video.mp4")
        createFile("Movies/Vacation/summer_trip_2026.mp4")
        createFile("Recordings/meeting_notes.m4a")
        createFile("Others/archive/random_clip.mkv")

        val results = RecursiveFileSearchEngine.searchLocalDirectory(
            context = RuntimeEnvironment.getApplication(),
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "coroutines",
            showHidden = false
        )

        assertEquals(1, results.size)
        assertEquals("kotlin_coroutines_video.mp4", results.first().displayName)
        assertTrue(results.first().parentUriOrPath?.endsWith("Youtube/Tutorials") == true)
    }

    @Test
    fun supportsMultiTokenMatchingAcrossFolderAndFileName() = runBlocking {
        createFile("Youtube/android_tutorial.mp4")
        createFile("Downloads/android_tutorial.pdf")
        createFile("Movies/Summer_Trip_2026.mp4")

        val youtubeVideo = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "youtube tutorial",
            showHidden = false
        )
        assertEquals(1, youtubeVideo.size)
        assertEquals("android_tutorial.mp4", youtubeVideo.first().displayName)

        val summerMp4 = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "trip 2026 mp4",
            showHidden = false
        )
        assertEquals(1, summerMp4.size)
        assertEquals("Summer_Trip_2026.mp4", summerMp4.first().displayName)
    }

    @Test
    fun ranksExactAndPrefixMatchesAboveLooseAndPathMatches() = runBlocking {
        createFile("a/b/c/video.mp4")
        createFile("Movies/video_clip.mp4")
        createFile("Movies/my_video_edit.mp4")
        createFile("Movies/supervideofile.mp4")
        createFile("video_folder/unrelated_note.txt")

        val results = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "video",
            showHidden = false
        )

        val names = results.map { it.displayName }
        val exactIdx = names.indexOf("video.mp4")
        val prefixIdx = names.indexOf("video_clip.mp4")
        val boundaryIdx = names.indexOf("my_video_edit.mp4")
        val substringIdx = names.indexOf("supervideofile.mp4")
        val pathOnlyIdx = names.indexOf("unrelated_note.txt")

        assertTrue("Expected all 5 matches, got $names", exactIdx >= 0 && prefixIdx >= 0 && boundaryIdx >= 0 && substringIdx >= 0 && pathOnlyIdx >= 0)
        assertTrue("Exact match should rank above prefix match: $names", exactIdx < prefixIdx)
        assertTrue("Prefix match should rank above word-boundary match: $names", prefixIdx < boundaryIdx)
        assertTrue("Word-boundary match should rank above mid-word substring match: $names", boundaryIdx < substringIdx)
        assertTrue("Filename match should rank above path-only match: $names", substringIdx < pathOnlyIdx)
    }

    @Test
    fun skipsTrashAlwaysAndRespectsHiddenToggle() = runBlocking {
        createFile(".openfile_trash/deleted_secret_video.mp4")
        createFile(".hidden_folder/secret_clip.mp4")
        createFile("DCIM/.secret_dotfile.mp4")
        createFile("DCIM/public_secret.mp4")

        val visibleOnly = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "secret",
            showHidden = false
        )
        assertEquals(listOf("public_secret.mp4"), visibleOnly.map { it.displayName })

        val includingHidden = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "secret",
            showHidden = true
        )
        val hiddenNames = includingHidden.map { it.displayName }.toSet()
        assertTrue("public_secret.mp4" in hiddenNames)
        assertTrue("secret_clip.mp4" in hiddenNames)
        assertTrue(".secret_dotfile.mp4" in hiddenNames)
        assertFalse(".openfile_trash must always be excluded", "deleted_secret_video.mp4" in hiddenNames)
    }

    @Test
    fun terminatesCleanlyOnCircularSymlinks() = runBlocking {
        val nestedDir = File(tempRoot, "FolderA/FolderB").apply { mkdirs() }
        createFile("FolderA/FolderB/target_movie.mp4")
        val loopLink = File(nestedDir, "loop_to_root").toPath()
        runCatching { Files.createSymbolicLink(loopLink, tempRoot.toPath()) }

        val results = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "target_movie",
            showHidden = false
        )

        assertEquals(1, results.size)
        assertEquals("target_movie.mp4", results.first().displayName)
    }

    @Test
    fun reusesTreeSnapshotCacheForSubfolderQueriesAndRespectsInvalidation() = runBlocking {
        val youtubeDir = File(tempRoot, "Youtube").apply { mkdirs() }
        createFile("Youtube/first_clip.mp4")
        createFile("Movies/other_clip.mp4")

        // First search populates the 30s snapshot for tempRoot
        val initial = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "clip",
            showHidden = false
        )
        assertEquals(2, initial.size)
        assertTrue(RecursiveFileSearchEngine.hasFreshCache(tempRoot.absolutePath, showHidden = false))
        assertTrue(
            "Ancestor cache should cover child folder queries",
            RecursiveFileSearchEngine.hasFreshCache(youtubeDir.absolutePath, showHidden = false)
        )

        // Subfolder search hits ancestor cache and returns only files under Youtube
        val subResults = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = youtubeDir,
            query = "clip",
            showHidden = false
        )
        assertEquals(listOf("first_clip.mp4"), subResults.map { it.displayName })

        // Add a new file on disk, invalidate cache, and confirm it is discovered
        createFile("Youtube/brand_new_clip.mp4")
        RecursiveFileSearchEngine.invalidateCache(youtubeDir.absolutePath)
        assertFalse(RecursiveFileSearchEngine.hasFreshCache(tempRoot.absolutePath, showHidden = false))

        val afterInvalidation = RecursiveFileSearchEngine.searchLocalDirectory(
            context = null,
            localProvider = localProvider,
            rootDir = tempRoot,
            query = "brand_new",
            showHidden = false
        )
        assertEquals(1, afterInvalidation.size)
        assertEquals("brand_new_clip.mp4", afterInvalidation.first().displayName)
    }

    @Test
    fun fileSortAndFilterEngineSupportsMultiTokenFiltering() {
        val items = listOf(
            FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/storage/emulated/0/Youtube/Kotlin_Tutorial_2026.mp4",
                displayName = "Kotlin_Tutorial_2026.mp4",
                parentUriOrPath = "/storage/emulated/0/Youtube",
                isDirectory = false,
                extension = "mp4"
            ),
            FileReference(
                providerType = ProviderType.LOCAL,
                uriOrPath = "/storage/emulated/0/Downloads/Invoice_2026.pdf",
                displayName = "Invoice_2026.pdf",
                parentUriOrPath = "/storage/emulated/0/Downloads",
                isDirectory = false,
                extension = "pdf"
            )
        )

        val matched = FileSortAndFilterEngine.filterFiles(
            files = items,
            query = "youtube 2026"
        )
        assertEquals(1, matched.size)
        assertEquals("Kotlin_Tutorial_2026.mp4", matched.first().displayName)
    }

    @Test
    fun findHighlightRangesHandlesMultiTokenOverlappingAndCaseInsensitiveMatches() {
        // Multi-token across filename
        val multi = RecursiveFileSearchEngine.findHighlightRanges(
            text = "Kotlin_Tutorial_2026.mp4",
            query = "tutorial 2026"
        )
        assertEquals(listOf(7..14, 16..19), multi)

        // Overlapping / adjacent tokens merge cleanly into one span
        val overlapping = RecursiveFileSearchEngine.findHighlightRanges(
            text = "VideoClip_video.mp4",
            query = "vid video clip"
        )
        assertEquals(listOf(0..8, 10..14), overlapping)

        // Empty query or non-matching text yields no ranges
        assertTrue(RecursiveFileSearchEngine.findHighlightRanges("sample.txt", "   ").isEmpty())
        assertTrue(RecursiveFileSearchEngine.findHighlightRanges("sample.txt", "xyz").isEmpty())
    }

    @Test
    fun buildSearchHighlightedTextAppliesSpanStylesToMatchedSubstrings() {
        val style = SpanStyle(fontWeight = FontWeight.Bold)
        val annotated = buildSearchHighlightedText(
            text = "Internal Storage › Youtube › Tutorial_2026.mp4",
            query = "youtube 2026",
            highlightStyle = style
        )

        assertEquals("Internal Storage › Youtube › Tutorial_2026.mp4", annotated.text)
        assertEquals(2, annotated.spanStyles.size)
        assertEquals("Youtube", annotated.text.substring(annotated.spanStyles[0].start, annotated.spanStyles[0].end))
        assertEquals("2026", annotated.text.substring(annotated.spanStyles[1].start, annotated.spanStyles[1].end))
        assertEquals(FontWeight.Bold, annotated.spanStyles[0].item.fontWeight)
    }
}
