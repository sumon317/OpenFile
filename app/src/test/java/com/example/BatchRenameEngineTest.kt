package com.example

import com.example.core.filesystem.BatchRenameEngine
import com.example.core.filesystem.BatchRenameRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class BatchRenameEngineTest {

    private fun tempDir(): File = Files.createTempDirectory("batch_rename").toFile()

    @Test
    fun planNumbersFilesWithPaddingAndKeepsExtensions() {
        val dir = tempDir()
        try {
            val files = listOf("a.jpg", "b.jpg", "c.png").map { File(dir, it).apply { writeText(it) } }
            val plan = BatchRenameEngine.buildPlan(
                files,
                BatchRenameRequest(baseName = "holiday", startNumber = 3, padding = 3)
            )
            assertEquals(3, plan.size)
            assertEquals("holiday003.jpg", plan[0].target.name)
            assertEquals("holiday004.jpg", plan[1].target.name)
            assertEquals("holiday005.png", plan[2].target.name)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun planCanChangeExtension() {
        val dir = tempDir()
        try {
            val files = listOf("photo.heic", "other.heic").map { File(dir, it).apply { writeText(it) } }
            val plan = BatchRenameEngine.buildPlan(
                files,
                BatchRenameRequest(baseName = "img", padding = 2, keepExtension = false, newExtension = "jpg")
            )
            assertEquals("img01.jpg", plan[0].target.name)
            assertEquals("img02.jpg", plan[1].target.name)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun planAvoidsCollisionsWithExistingFiles() {
        val dir = tempDir()
        try {
            File(dir, "img01.jpg").writeText("existing")
            val files = listOf(File(dir, "x.jpg").apply { writeText("x") })
            val plan = BatchRenameEngine.buildPlan(files, BatchRenameRequest(baseName = "img"))
            assertTrue(plan[0].target.name != "img01.jpg")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun executeRenamesSwappedNamesWithoutClobbering() = runBlocking {
        val dir = tempDir()
        try {
            val a = File(dir, "a.txt").apply { writeText("A") }
            val b = File(dir, "b.txt").apply { writeText("B") }
            // Swap the two names: both targets overlap sources -> staged rename
            val plan = listOf(
                com.example.core.filesystem.BatchRenameItem(a, File(dir, "b.txt")),
                com.example.core.filesystem.BatchRenameItem(b, File(dir, "a.txt"))
            )
            val result = BatchRenameEngine.execute(plan)
            assertEquals(2, result.renamed)
            assertTrue(result.failures.isEmpty())
            assertEquals("B", File(dir, "a.txt").readText())
            assertEquals("A", File(dir, "b.txt").readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
