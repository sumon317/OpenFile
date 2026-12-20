package com.example.core.document

import android.content.Context
import android.graphics.Bitmap
import com.example.core.security.FilePasswordEngine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.StringWriter
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

enum class TextExtractionSource {
    EMBEDDED_PDF,
    MLKIT_OCR
}

/**
 * A single word on a page or image, with coordinates normalized to `[0f, 1f]`.
 */
data class DocumentWordBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Extracted text & word-level bounding boxes for a single PDF page or image.
 */
data class PageTextContent(
    val pageIndex: Int,
    val fullText: String,
    val words: List<DocumentWordBox>,
    val source: TextExtractionSource
)

/**
 * A single text search hit inside a document page, including normalized highlight boxes.
 */
data class TextSearchMatch(
    val pageIndex: Int,
    val query: String,
    val snippet: String,
    val wordBoxes: List<DocumentWordBox>,
    val charStart: Int
)

/**
 * Provides embedded PDF text extraction (with exact word coordinates via PDFBox-Android),
 * on-device ML Kit OCR for scanned PDFs and images, word hit-testing, and text search.
 */
object DocumentOcrAndTextEngine {

    // Per-page budgets enforced *during* stripper output, before text is materialized.
    private const val MAX_PAGE_TEXT_CHARS = 1_000_000L
    private const val MAX_PAGE_WORDS = 20_000
    private const val MAX_WORD_CHARS = 256

    private class PageTextBudgetExceededException : RuntimeException()

    /**
     * Extracts embedded selectable text and word-level normalized bounding boxes from a single
     * 0-indexed [pageIndex] of a PDF file.
     */
    suspend fun extractPdfPageText(
        context: Context?,
        pdfFile: File,
        pageIndex: Int,
        password: String = ""
    ): Result<PageTextContent> = withContext(Dispatchers.IO) {
        runCatching {
            FilePasswordEngine.ensurePdfBoxInitialized(context)
            val doc = if (password.isEmpty()) PDDocument.load(pdfFile) else PDDocument.load(pdfFile, password)
            doc.use { document ->
                extractPageFromOpenDocument(document, pageIndex)
            }
        }
    }

    /**
     * Extracts embedded selectable text from all pages of a PDF in a single open [PDDocument] pass.
     */
    suspend fun extractAllPdfText(
        context: Context?,
        pdfFile: File,
        password: String = "",
        onPageExtracted: (PageTextContent) -> Unit = {}
    ): Result<Map<Int, PageTextContent>> = withContext(Dispatchers.IO) {
        runCatching {
            FilePasswordEngine.ensurePdfBoxInitialized(context)
            val result = LinkedHashMap<Int, PageTextContent>()
            val doc = if (password.isEmpty()) PDDocument.load(pdfFile) else PDDocument.load(pdfFile, password)
            doc.use { document ->
                val count = document.numberOfPages.coerceAtMost(500)
                var totalChars = 0L
                val maxTotalChars = 4_000_000L
                for (i in 0 until count) {
                    coroutineContext.ensureActive()
                    val pageContent = extractPageFromOpenDocument(document, i)
                    result[i] = pageContent
                    onPageExtracted(pageContent)
                    totalChars += pageContent.fullText.length
                    if (totalChars >= maxTotalChars) break
                }
            }
            result
        }
    }

    private fun extractPageFromOpenDocument(document: PDDocument, pageIndex: Int): PageTextContent {
        if (pageIndex !in 0 until document.numberOfPages) {
            return PageTextContent(
                pageIndex = pageIndex,
                fullText = "",
                words = emptyList(),
                source = TextExtractionSource.EMBEDDED_PDF
            )
        }
        val page = document.getPage(pageIndex)
        val box = page.cropBox ?: page.mediaBox
        val pageWidth = box.width.coerceAtLeast(1f)
        val pageHeight = box.height.coerceAtLeast(1f)
        val rotation = ((page.rotation % 360) + 360) % 360
        val effectiveWidth = if (rotation == 90 || rotation == 270) pageHeight else pageWidth
        val effectiveHeight = if (rotation == 90 || rotation == 270) pageWidth else pageHeight

        val capturedWords = mutableListOf<DocumentWordBox>()
        var pageChars = 0L
        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                if (pageChars >= MAX_PAGE_TEXT_CHARS || capturedWords.size >= MAX_PAGE_WORDS) {
                    // Abort the stripper instead of materializing an unbounded page.
                    throw PageTextBudgetExceededException()
                }
                pageChars += (text?.length ?: 0).toLong()
                super.writeString(text, textPositions)
                if (text.isNullOrBlank() || textPositions.isNullOrEmpty()) return
                val wordBuilder = StringBuilder()
                var minX = Float.MAX_VALUE
                var minY = Float.MAX_VALUE
                var maxX = Float.MIN_VALUE
                var maxY = Float.MIN_VALUE

                fun flushWord() {
                    val w = wordBuilder.toString().trim()
                    if (w.isNotEmpty() && minX < maxX && minY < maxY) {
                        val normL = (minX / effectiveWidth).coerceIn(0f, 0.996f)
                        val normT = (minY / effectiveHeight).coerceIn(0f, 0.996f)
                        val normR = (maxX / effectiveWidth).coerceIn((normL + 0.004f).coerceAtMost(1f), 1f)
                        val normB = (maxY / effectiveHeight).coerceIn((normT + 0.004f).coerceAtMost(1f), 1f)
                        if (capturedWords.size < MAX_PAGE_WORDS) {
                            capturedWords.add(
                                DocumentWordBox(
                                    text = w,
                                    left = normL,
                                    top = normT,
                                    right = normR,
                                    bottom = normB
                                )
                            )
                        }
                    }
                    wordBuilder.clear()
                    minX = Float.MAX_VALUE
                    minY = Float.MAX_VALUE
                    maxX = Float.MIN_VALUE
                    maxY = Float.MIN_VALUE
                }

                for (tp in textPositions) {
                    val unicode = tp.unicode ?: continue
                    if (unicode.isBlank()) {
                        flushWord()
                    } else {
                        if (wordBuilder.length < MAX_WORD_CHARS) wordBuilder.append(unicode)
                        val x = tp.xDirAdj
                        val w = tp.widthDirAdj.coerceAtLeast(1f)
                        val h = tp.heightDir.coerceAtLeast(tp.fontSizeInPt.coerceAtLeast(6f))
                        val yBottom = tp.yDirAdj
                        val yTop = (yBottom - h).coerceAtLeast(0f)
                        if (x < minX) minX = x
                        if (x + w > maxX) maxX = x + w
                        if (yTop < minY) minY = yTop
                        if (yBottom > maxY) maxY = yBottom
                    }
                }
                flushWord()
            }
        }
        stripper.sortByPosition = true
        stripper.startPage = pageIndex + 1
        stripper.endPage = pageIndex + 1
        val writer = StringWriter()
        try {
            stripper.writeText(document, writer)
        } catch (_: PageTextBudgetExceededException) {
            // Keep the bounded partial page rather than failing the whole document.
        }
        val fullText = writer.toString().trim().take(MAX_PAGE_TEXT_CHARS.toInt())
        return PageTextContent(
            pageIndex = pageIndex,
            fullText = fullText,
            words = capturedWords,
            source = TextExtractionSource.EMBEDDED_PDF
        )
    }

    /**
     * Runs bundled on-device ML Kit Text Recognition (OCR) on [bitmap] and returns word-level
     * normalized bounding boxes plus the recognized full text.
     */
    suspend fun runOcrOnBitmap(
        bitmap: Bitmap,
        pageIndex: Int = 0
    ): Result<PageTextContent> = withContext(Dispatchers.Default) {
        runCatching {
            require(!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
                "Bitmap is unavailable for OCR"
            }
            val maxOcrDim = 2048
            val maxDim = maxOf(bitmap.width, bitmap.height)
            val ocrBitmap = if (maxDim > maxOcrDim) {
                val scale = maxOcrDim.toFloat() / maxDim.toFloat()
                val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
                val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            } else {
                bitmap
            }
            val width = ocrBitmap.width.coerceAtLeast(1).toFloat()
            val height = ocrBitmap.height.coerceAtLeast(1).toFloat()
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                val inputImage = InputImage.fromBitmap(ocrBitmap, 0)
                val visionText = suspendCancellableCoroutine { cont ->
                    recognizer.process(inputImage)
                        .addOnSuccessListener { result ->
                            if (cont.isActive) cont.resume(result)
                        }
                        .addOnFailureListener { e ->
                            if (cont.isActive) cont.resumeWithException(e)
                        }
                }
                val wordBoxes = mutableListOf<DocumentWordBox>()
                for (block in visionText.textBlocks) {
                    for (line in block.lines) {
                        for (element in line.elements) {
                            val rect = element.boundingBox ?: continue
                            val wordText = element.text.trim()
                            if (wordText.isEmpty()) continue
                            val normL = (rect.left / width).coerceIn(0f, 0.996f)
                            val normT = (rect.top / height).coerceIn(0f, 0.996f)
                            val normR = (rect.right / width).coerceIn((normL + 0.004f).coerceAtMost(1f), 1f)
                            val normB = (rect.bottom / height).coerceIn((normT + 0.004f).coerceAtMost(1f), 1f)
                            wordBoxes.add(
                                DocumentWordBox(
                                    text = wordText,
                                    left = normL,
                                    top = normT,
                                    right = normR,
                                    bottom = normB
                                )
                            )
                        }
                    }
                }
                PageTextContent(
                    pageIndex = pageIndex,
                    fullText = visionText.text.trim(),
                    words = wordBoxes,
                    source = TextExtractionSource.MLKIT_OCR
                )
            } finally {
                runCatching { recognizer.close() }
                if (ocrBitmap !== bitmap && !ocrBitmap.isRecycled) {
                    runCatching { ocrBitmap.recycle() }
                }
            }
        }
    }

    /**
     * Searches across extracted [pages] for case-insensitive occurrences of [query],
     * matching both single words and multi-word phrases with highlight bounding boxes.
     */
    fun findMatches(
        pages: Map<Int, PageTextContent>,
        query: String
    ): List<TextSearchMatch> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val queryTokens = trimmed.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) return emptyList()

        val matches = mutableListOf<TextSearchMatch>()
        for (pageIndex in pages.keys.sorted()) {
            val content = pages[pageIndex] ?: continue
            val words = content.words
            if (words.isNotEmpty()) {
                if (queryTokens.size == 1) {
                    val needle = queryTokens.first()
                    words.forEachIndexed { idx, box ->
                        if (box.text.lowercase().contains(needle)) {
                            val snippetStart = (idx - 4).coerceAtLeast(0)
                            val snippetEnd = (idx + 6).coerceAtMost(words.size)
                            val snippet = words.subList(snippetStart, snippetEnd).joinToString(" ") { it.text }
                            matches.add(
                                TextSearchMatch(
                                    pageIndex = pageIndex,
                                    query = trimmed,
                                    snippet = snippet,
                                    wordBoxes = listOf(box),
                                    charStart = idx
                                )
                            )
                        }
                    }
                } else {
                    val maxStart = words.size - queryTokens.size
                    for (start in 0..maxStart) {
                        var allMatch = true
                        for (offset in queryTokens.indices) {
                            val token = queryTokens[offset]
                            val candidate = words[start + offset].text.lowercase()
                            val ok = when (offset) {
                                0 -> candidate.endsWith(token) || candidate.contains(token)
                                queryTokens.lastIndex -> candidate.startsWith(token) || candidate.contains(token)
                                else -> candidate == token || candidate.trim { !it.isLetterOrDigit() } == token
                            }
                            if (!ok) {
                                allMatch = false
                                break
                            }
                        }
                        if (allMatch) {
                            val matchedBoxes = words.subList(start, start + queryTokens.size)
                            val snippetStart = (start - 3).coerceAtLeast(0)
                            val snippetEnd = (start + queryTokens.size + 4).coerceAtMost(words.size)
                            val snippet = words.subList(snippetStart, snippetEnd).joinToString(" ") { it.text }
                            matches.add(
                                TextSearchMatch(
                                    pageIndex = pageIndex,
                                    query = trimmed,
                                    snippet = snippet,
                                    wordBoxes = matchedBoxes,
                                    charStart = start
                                )
                            )
                        }
                    }
                }
            } else if (content.fullText.isNotBlank()) {
                val lowerText = content.fullText.lowercase()
                val lowerQuery = trimmed.lowercase()
                var pos = lowerText.indexOf(lowerQuery, 0)
                while (pos >= 0) {
                    val snippetStart = (pos - 24).coerceAtLeast(0)
                    val snippetEnd = (pos + lowerQuery.length + 36).coerceAtMost(content.fullText.length)
                    val snippet = content.fullText.substring(snippetStart, snippetEnd).replace('\n', ' ')
                    matches.add(
                        TextSearchMatch(
                            pageIndex = pageIndex,
                            query = trimmed,
                            snippet = snippet,
                            wordBoxes = emptyList(),
                            charStart = pos
                        )
                    )
                    pos = lowerText.indexOf(lowerQuery, pos + lowerQuery.length)
                }
            }
        }
        return matches
    }

    /**
     * Finds the index of the word box directly beneath normalized page coordinates `(normX, normY)`,
     * falling back to the nearest word within [hitTolerance], or `-1` if none matches.
     */
    fun findWordIndexAt(
        pageContent: PageTextContent,
        normX: Float,
        normY: Float,
        hitTolerance: Float = 0.035f
    ): Int {
        if (pageContent.words.isEmpty()) return -1
        // Exact hit first (with a tiny vertical padding for easier thumb long-press)
        val exactIndex = pageContent.words.indexOfFirst { box ->
            normX in (box.left - 0.008f)..(box.right + 0.008f) &&
                normY in (box.top - 0.012f)..(box.bottom + 0.012f)
        }
        if (exactIndex >= 0) return exactIndex

        // Nearest box within hitTolerance
        var bestIndex = -1
        var bestDist = Float.MAX_VALUE
        pageContent.words.forEachIndexed { index, box ->
            val dx = when {
                normX < box.left -> box.left - normX
                normX > box.right -> normX - box.right
                else -> 0f
            }
            val dy = when {
                normY < box.top -> box.top - normY
                normY > box.bottom -> normY - box.bottom
                else -> 0f
            }
            val dist = dx + dy
            if (dist <= hitTolerance && dist < bestDist) {
                bestDist = dist
                bestIndex = index
            }
        }
        return bestIndex
    }

    /**
     * Finds the word box directly beneath normalized page coordinates `(normX, normY)`,
     * falling back to the nearest word within [hitTolerance].
     */
    fun findWordAt(
        pageContent: PageTextContent,
        normX: Float,
        normY: Float,
        hitTolerance: Float = 0.035f
    ): DocumentWordBox? {
        val index = findWordIndexAt(pageContent, normX, normY, hitTolerance)
        return pageContent.words.getOrNull(index)
    }

    /**
     * Line-aware nearest word lookup used while dragging inline text-selection handles.
     * Always returns a valid index in `0..words.lastIndex` when `words` is non-empty, or `-1` if empty.
     * Heavily favors words on the same horizontal line before snapping to adjacent lines.
     */
    fun findNearestWordIndex(
        pageContent: PageTextContent,
        normX: Float,
        normY: Float
    ): Int {
        val words = pageContent.words
        if (words.isEmpty()) return -1

        // 1. Prefer words whose vertical span contains normY (dragging along a line)
        var bestSameLineIdx = -1
        var bestSameLineDx = Float.MAX_VALUE
        words.forEachIndexed { index, box ->
            val verticalPad = ((box.bottom - box.top) * 0.35f).coerceAtLeast(0.006f)
            if (normY in (box.top - verticalPad)..(box.bottom + verticalPad)) {
                val dx = when {
                    normX < box.left -> box.left - normX
                    normX > box.right -> normX - box.right
                    else -> 0f
                }
                if (dx < bestSameLineDx) {
                    bestSameLineDx = dx
                    bestSameLineIdx = index
                }
            }
        }
        if (bestSameLineIdx >= 0) return bestSameLineIdx

        // 2. Otherwise pick the word with minimal line-weighted distance (dy weighted 5x over dx)
        var bestIdx = 0
        var bestScore = Float.MAX_VALUE
        words.forEachIndexed { index, box ->
            val dx = when {
                normX < box.left -> box.left - normX
                normX > box.right -> normX - box.right
                else -> 0f
            }
            val dy = when {
                normY < box.top -> box.top - normY
                normY > box.bottom -> normY - box.bottom
                else -> 0f
            }
            val score = dy * 5f + dx
            if (score < bestScore) {
                bestScore = score
                bestIdx = index
            }
        }
        return bestIdx
    }

    private fun isSameVisualLine(prev: DocumentWordBox, curr: DocumentWordBox): Boolean {
        val prevMidY = (prev.top + prev.bottom) * 0.5f
        val currMidY = (curr.top + curr.bottom) * 0.5f
        val avgHeight = ((prev.bottom - prev.top) + (curr.bottom - curr.top)) * 0.5f
        val verticalThreshold = maxOf(avgHeight * 0.6f, 0.008f)
        val verticallyAligned = kotlin.math.abs(currMidY - prevMidY) <= verticalThreshold
        val progressesRight = curr.left >= prev.left - 0.015f
        return verticallyAligned && progressesRight
    }

    /**
     * Reconstructs clean multi-word / multi-line text for the inclusive range `[startIndex, endIndex]`,
     * joining words on the same line with spaces and distinct lines with newlines.
     */
    fun extractSelectedText(
        pageContent: PageTextContent,
        startIndex: Int,
        endIndex: Int
    ): String {
        val words = pageContent.words
        if (words.isEmpty()) return ""
        val lo = minOf(startIndex, endIndex).coerceIn(0, words.lastIndex)
        val hi = maxOf(startIndex, endIndex).coerceIn(0, words.lastIndex)
        val sb = StringBuilder()
        for (i in lo..hi) {
            val curr = words[i]
            if (i > lo) {
                val prev = words[i - 1]
                if (isSameVisualLine(prev, curr)) {
                    sb.append(' ')
                } else {
                    sb.append('\n')
                }
            }
            sb.append(curr.text)
        }
        return sb.toString().trim()
    }

    /**
     * Merges consecutive selected word boxes on the same visual line into continuous
     * highlight rectangles for smooth native-style PDF text selection rendering.
     */
    fun computeSelectionLineRects(
        pageContent: PageTextContent,
        startIndex: Int,
        endIndex: Int
    ): List<NormalizedSelectionRect> {
        val words = pageContent.words
        if (words.isEmpty()) return emptyList()
        val lo = minOf(startIndex, endIndex).coerceIn(0, words.lastIndex)
        val hi = maxOf(startIndex, endIndex).coerceIn(0, words.lastIndex)

        val rects = mutableListOf<NormalizedSelectionRect>()
        var curLeft = words[lo].left
        var curTop = words[lo].top
        var curRight = words[lo].right
        var curBottom = words[lo].bottom
        var prevWord = words[lo]

        for (i in (lo + 1)..hi) {
            val curr = words[i]
            val sameLine = isSameVisualLine(prevWord, curr) && (curr.left - prevWord.right) <= 0.14f
            if (sameLine) {
                curLeft = minOf(curLeft, curr.left)
                curTop = minOf(curTop, curr.top)
                curRight = maxOf(curRight, curr.right)
                curBottom = maxOf(curBottom, curr.bottom)
            } else {
                rects.add(NormalizedSelectionRect(curLeft, curTop, curRight, curBottom))
                curLeft = curr.left
                curTop = curr.top
                curRight = curr.right
                curBottom = curr.bottom
            }
            prevWord = curr
        }
        rects.add(NormalizedSelectionRect(curLeft, curTop, curRight, curBottom))
        return rects
    }
}

data class NormalizedSelectionRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

