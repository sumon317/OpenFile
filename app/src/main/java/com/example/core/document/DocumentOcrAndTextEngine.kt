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
                val count = document.numberOfPages
                for (i in 0 until count) {
                    coroutineContext.ensureActive()
                    val pageContent = extractPageFromOpenDocument(document, i)
                    result[i] = pageContent
                    onPageExtracted(pageContent)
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
        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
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
                        wordBuilder.append(unicode)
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
        stripper.writeText(document, writer)
        val fullText = writer.toString().trim()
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
            val width = bitmap.width.coerceAtLeast(1).toFloat()
            val height = bitmap.height.coerceAtLeast(1).toFloat()
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                val inputImage = InputImage.fromBitmap(bitmap, 0)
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
     * Finds the word box directly beneath normalized page coordinates `(normX, normY)`,
     * falling back to the nearest word within [hitTolerance].
     */
    fun findWordAt(
        pageContent: PageTextContent,
        normX: Float,
        normY: Float,
        hitTolerance: Float = 0.03f
    ): DocumentWordBox? {
        if (pageContent.words.isEmpty()) return null
        // Exact hit first (with a tiny vertical padding for easier thumb long-press)
        val exact = pageContent.words.firstOrNull { box ->
            normX in (box.left - 0.008f)..(box.right + 0.008f) &&
                normY in (box.top - 0.012f)..(box.bottom + 0.012f)
        }
        if (exact != null) return exact

        // Nearest box within hitTolerance
        var best: DocumentWordBox? = null
        var bestDist = Float.MAX_VALUE
        for (box in pageContent.words) {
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
                best = box
            }
        }
        return best
    }
}
