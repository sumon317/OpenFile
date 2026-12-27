package com.example.core.document

import android.content.Context
import android.util.LruCache
import com.example.core.security.FilePasswordEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.IdentityHashMap

data class PdfChapterItem(
    val title: String,
    val pageIndex: Int,
    val depth: Int
)

/**
 * Extracts PDF Table of Contents / outline bookmarks asynchronously via PDFBox (#60),
 * caching parsed results per document signature so reopening the Chapters sheet is instant.
 */
object PdfOutlineExtractor {
    private const val MAX_CACHE_ENTRIES = 32
    private const val MAX_DEPTH = 6

    private val cache = LruCache<String, List<PdfChapterItem>>(MAX_CACHE_ENTRIES)

    fun cacheKey(fileKey: String, lastModifiedMs: Long, sizeBytes: Long): String =
        "$fileKey|$lastModifiedMs|$sizeBytes"

    fun getCached(key: String): List<PdfChapterItem>? = synchronized(this) {
        cache.get(key)
    }

    fun clearCache() = synchronized(this) {
        cache.evictAll()
    }

    /**
     * Returns the index into [chapters] of the active chapter for [currentPageIndex]
     * (the last chapter whose starting page is `<= currentPageIndex`), or `-1` if none.
     */
    fun findActiveChapterIndex(chapters: List<PdfChapterItem>, currentPageIndex: Int): Int {
        if (chapters.isEmpty()) return -1
        var best = -1
        for (i in chapters.indices) {
            if (chapters[i].pageIndex <= currentPageIndex) {
                best = i
            }
        }
        return best
    }

    suspend fun extractChapters(
        context: Context?,
        pdfFile: File,
        cacheKey: String,
        password: String? = null,
        maxItems: Int = 500
    ): List<PdfChapterItem> = withContext(Dispatchers.IO) {
        getCached(cacheKey)?.let { return@withContext it }
        if (!pdfFile.exists() || !pdfFile.isFile) return@withContext emptyList()
        val parsed = runCatching {
            FilePasswordEngine.ensurePdfBoxInitialized(context)
            val doc = if (!password.isNullOrEmpty()) {
                PDDocument.load(pdfFile, password)
            } else {
                PDDocument.load(pdfFile)
            }
            doc.use { document ->
                extractFromDocument(document, maxItems = maxItems)
            }
        }.getOrDefault(emptyList())
        synchronized(this@PdfOutlineExtractor) {
            cache.put(cacheKey, parsed)
        }
        parsed
    }

    fun extractFromDocument(document: PDDocument, maxItems: Int = 500): List<PdfChapterItem> {
        val outline = runCatching { document.documentCatalog?.documentOutline }.getOrNull()
            ?: return emptyList()
        val out = mutableListOf<PdfChapterItem>()
        val visited = IdentityHashMap<PDOutlineNode, Boolean>()
        val pageCount = runCatching { document.numberOfPages }.getOrDefault(0)
        if (pageCount <= 0) return emptyList()

        fun resolvePageIndex(item: PDOutlineItem): Int? {
            val dest: PDDestination? = runCatching {
                item.destination ?: (item.action as? PDActionGoTo)?.destination
            }.getOrNull()
            val pageDest: PDPageDestination? = when (dest) {
                is PDPageDestination -> dest
                is PDNamedDestination -> runCatching {
                    document.documentCatalog.findNamedDestinationPage(dest)
                }.getOrNull()
                else -> null
            }
            if (pageDest != null) {
                val retrieved = runCatching { pageDest.retrievePageNumber() }.getOrDefault(-1)
                if (retrieved in 0 until pageCount) return retrieved
                val page = runCatching { pageDest.page }.getOrNull()
                if (page != null) {
                    val idx = runCatching { document.pages.indexOf(page) }.getOrDefault(-1)
                    if (idx in 0 until pageCount) return idx
                }
            }
            val direct = runCatching { item.findDestinationPage(document) }.getOrNull()
            if (direct != null) {
                val idx = runCatching { document.pages.indexOf(direct) }.getOrDefault(-1)
                if (idx in 0 until pageCount) return idx
            }
            return null
        }

        fun walk(node: PDOutlineNode, depth: Int) {
            if (out.size >= maxItems || depth > MAX_DEPTH) return
            if (visited.put(node, true) != null) return
            var child = runCatching { node.firstChild }.getOrNull()
            var siblingGuard = 0
            while (child != null && out.size < maxItems && siblingGuard++ < maxItems * 2) {
                if (visited.containsKey(child)) break
                val title = runCatching { child.title?.trim() }.getOrNull().orEmpty()
                val pageIdx = resolvePageIndex(child)
                if (title.isNotEmpty() && pageIdx != null) {
                    out.add(PdfChapterItem(title = title, pageIndex = pageIdx, depth = depth))
                }
                walk(child, depth + 1)
                child = runCatching { child.nextSibling }.getOrNull()
            }
        }

        walk(outline, 0)
        return out
    }
}
