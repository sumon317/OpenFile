package com.example

import com.example.core.model.FileModifiedRangeBucket
import com.example.core.model.FileReference
import com.example.core.model.FileSizeRangeBucket
import com.example.core.model.ProviderType
import com.example.core.storage.StorageAnalyzerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageBreakdownUnitTest {

    @Test
    fun fileSizeRangeBucket_classifiesBoundariesAccurately() {
        assertEquals(FileSizeRangeBucket.TINY, FileSizeRangeBucket.classify(0L))
        assertEquals(FileSizeRangeBucket.TINY, FileSizeRangeBucket.classify(100L * 1024L - 1L))
        assertEquals(FileSizeRangeBucket.SMALL, FileSizeRangeBucket.classify(100L * 1024L))
        assertEquals(FileSizeRangeBucket.MEDIUM, FileSizeRangeBucket.classify(1024L * 1024L))
        assertEquals(FileSizeRangeBucket.LARGE, FileSizeRangeBucket.classify(10L * 1024L * 1024L))
        assertEquals(FileSizeRangeBucket.HUGE, FileSizeRangeBucket.classify(100L * 1024L * 1024L))
        assertEquals(FileSizeRangeBucket.MASSIVE, FileSizeRangeBucket.classify(1024L * 1024L * 1024L))
        assertTrue(FileSizeRangeBucket.LARGE.matches(50L * 1024L * 1024L))
    }

    @Test
    fun fileModifiedRangeBucket_classifiesRecencyTiersAccurately() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_750_000_000_000L

        assertEquals(FileModifiedRangeBucket.TODAY, FileModifiedRangeBucket.classify(now - 2L * 3_600_000L, now))
        assertEquals(FileModifiedRangeBucket.TODAY, FileModifiedRangeBucket.classify(now + 60_000L, now))
        assertEquals(FileModifiedRangeBucket.THIS_WEEK, FileModifiedRangeBucket.classify(now - 3L * dayMs, now))
        assertEquals(FileModifiedRangeBucket.THIS_MONTH, FileModifiedRangeBucket.classify(now - 20L * dayMs, now))
        assertEquals(FileModifiedRangeBucket.LAST_90_DAYS, FileModifiedRangeBucket.classify(now - 60L * dayMs, now))
        assertEquals(FileModifiedRangeBucket.THIS_YEAR, FileModifiedRangeBucket.classify(now - 200L * dayMs, now))
        assertEquals(FileModifiedRangeBucket.OLDER, FileModifiedRangeBucket.classify(now - 500L * dayMs, now))
        assertEquals(FileModifiedRangeBucket.OLDER, FileModifiedRangeBucket.classify(0L, now))
    }

    @Test
    fun buildBreakdownBuckets_aggregatesTypeSizeAndModifiedDateCorrectly() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_750_000_000_000L

        val files = listOf(
            sampleFile("photo.jpg", 2L * 1024L * 1024L, now - 1_000_000L), // Images, MEDIUM, TODAY
            sampleFile("movie.mp4", 200L * 1024L * 1024L, now - 15L * dayMs), // Videos, HUGE, THIS_MONTH
            sampleFile("notes.txt", 4L * 1024L, now - 400L * dayMs), // Documents, TINY, OLDER
            sampleFile("dir", 999_999L, now, isDirectory = true) // Ignored directory
        )

        val breakdown = StorageAnalyzerEngine.buildBreakdownBuckets(files, now)

        assertEquals(3, breakdown.categoryBuckets.size)
        assertEquals("Videos", breakdown.categoryBuckets.first().categoryName)
        assertEquals(200L * 1024L * 1024L, breakdown.categoryBuckets.first().bytesUsed)

        val hugeBucket = breakdown.sizeBuckets.first { it.range == FileSizeRangeBucket.HUGE }
        val mediumBucket = breakdown.sizeBuckets.first { it.range == FileSizeRangeBucket.MEDIUM }
        val tinyBucket = breakdown.sizeBuckets.first { it.range == FileSizeRangeBucket.TINY }
        assertEquals(1, hugeBucket.fileCount)
        assertEquals(1, mediumBucket.fileCount)
        assertEquals(1, tinyBucket.fileCount)
        assertEquals(0, breakdown.sizeBuckets.first { it.range == FileSizeRangeBucket.MASSIVE }.fileCount)

        val todayBucket = breakdown.modifiedDateBuckets.first { it.range == FileModifiedRangeBucket.TODAY }
        val monthBucket = breakdown.modifiedDateBuckets.first { it.range == FileModifiedRangeBucket.THIS_MONTH }
        val olderBucket = breakdown.modifiedDateBuckets.first { it.range == FileModifiedRangeBucket.OLDER }
        assertEquals(1, todayBucket.fileCount)
        assertEquals(1, monthBucket.fileCount)
        assertEquals(1, olderBucket.fileCount)

        val sumSizeFractions = breakdown.sizeBuckets.sumOf { it.fractionOfBytes.toDouble() }
        val sumDateFractions = breakdown.modifiedDateBuckets.sumOf { it.fractionOfBytes.toDouble() }
        assertEquals(1.0, sumSizeFractions, 0.01)
        assertEquals(1.0, sumDateFractions, 0.01)
    }

    private fun sampleFile(
        name: String,
        size: Long,
        lastModifiedMs: Long,
        isDirectory: Boolean = false
    ): FileReference = FileReference(
        providerType = ProviderType.LOCAL,
        uriOrPath = "/storage/emulated/0/$name",
        displayName = name,
        parentUriOrPath = "/storage/emulated/0",
        isDirectory = isDirectory,
        sizeBytes = size,
        lastModifiedEpochMs = lastModifiedMs
    )
}
