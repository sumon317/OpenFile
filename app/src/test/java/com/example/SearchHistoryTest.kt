package com.example

import androidx.room.Room
import com.example.core.database.OpenFileDatabase
import com.example.core.database.SearchHistoryHelper
import com.example.core.database.SearchQueryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SearchHistoryTest {

    private lateinit var database: OpenFileDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            OpenFileDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun normalizesWhitespaceAndRejectsSingleCharacterQueries() {
        assertNull(SearchHistoryHelper.normalizeForStorage(""))
        assertNull(SearchHistoryHelper.normalizeForStorage("   a   "))
        assertEquals("summer video", SearchHistoryHelper.normalizeForStorage("  summer    video  "))
        assertEquals("mp4", SearchHistoryHelper.normalizeForStorage("mp4"))
    }

    @Test
    fun filtersAndRanksPrefixSuggestionsBeforeContainsAndExcludesExactMatch() {
        val history = listOf(
            SearchQueryEntity("vacation video 2026", searchedAt = 5000L),
            SearchQueryEntity("video tutorials", searchedAt = 4000L),
            SearchQueryEntity("VIDEO", searchedAt = 3000L),
            SearchQueryEntity("video_clip", searchedAt = 2000L),
            SearchQueryEntity("invoice pdf", searchedAt = 1000L)
        )

        // Empty query returns recent entries deduplicated case-insensitively
        val allRecent = SearchHistoryHelper.filterSuggestions(history, currentQuery = "")
        assertEquals(
            listOf("vacation video 2026", "video tutorials", "VIDEO", "video_clip", "invoice pdf"),
            allRecent.map { it.query }
        )

        // Typing "video" excludes exact match ("VIDEO"), puts prefix matches before substring matches
        val matchingVideo = SearchHistoryHelper.filterSuggestions(history, currentQuery = "video")
        assertEquals(
            listOf("video tutorials", "video_clip", "vacation video 2026"),
            matchingVideo.map { it.query }
        )
    }

    @Test
    fun roomDaoSupportsCaseInsensitiveUpsertDeleteTrimAndClear() = runBlocking {
        val dao = database.dao()

        dao.insertSearchQuery(SearchQueryEntity("kotlin video", searchedAt = 1000L))
        dao.insertSearchQuery(SearchQueryEntity("invoice 2026", searchedAt = 2000L))

        // Re-searching with different casing replaces older duplicate and moves to top
        dao.deleteSearchQueryIgnoreCase("Kotlin Video")
        dao.insertSearchQuery(SearchQueryEntity("Kotlin Video", searchedAt = 3000L))

        val afterUpsert = dao.observeSearchHistory().first()
        assertEquals(listOf("Kotlin Video", "invoice 2026"), afterUpsert.map { it.query })

        // Single-item removal (case-insensitive)
        dao.deleteSearchQueryIgnoreCase("invoice 2026")
        assertEquals(listOf("Kotlin Video"), dao.observeSearchHistory().first().map { it.query })

        // Trimming caps stored history size keeping newest entries
        for (i in 1..25) {
            dao.insertSearchQuery(SearchQueryEntity("query_$i", searchedAt = 4000L + i))
        }
        dao.trimSearchHistory(maxEntries = SearchHistoryHelper.MAX_HISTORY_ENTRIES)
        val trimmed = dao.observeSearchHistory().first()
        assertEquals(SearchHistoryHelper.MAX_HISTORY_ENTRIES, trimmed.size)
        assertEquals("query_25", trimmed.first().query)

        // Clear all removes every entry
        dao.clearSearchHistory()
        assertTrue(dao.observeSearchHistory().first().isEmpty())
    }
}
