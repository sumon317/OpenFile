package com.example

import com.example.core.document.DocumentOcrAndTextEngine
import com.example.core.document.DocumentWordBox
import com.example.core.document.PageTextContent
import com.example.core.document.TextExtractionSource
import com.example.ui.components.PdfPageSelectionState
import com.example.ui.components.PdfPageTransform
import com.example.ui.components.cardPxToPageNorm
import com.example.ui.components.pageNormToCardPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfInlineSelectionUnitTest {

    private fun sampleMultiLinePage(): PageTextContent {
        val words = listOf(
            // Line 1 (y: 0.10..0.13)
            DocumentWordBox("Cloud", 0.10f, 0.10f, 0.22f, 0.13f),
            DocumentWordBox("computing", 0.24f, 0.10f, 0.44f, 0.13f),
            DocumentWordBox("enables", 0.46f, 0.10f, 0.60f, 0.13f),
            // Line 2 (y: 0.16..0.19)
            DocumentWordBox("scalable", 0.10f, 0.16f, 0.26f, 0.19f),
            DocumentWordBox("storage", 0.28f, 0.16f, 0.42f, 0.19f),
            DocumentWordBox("worldwide.", 0.44f, 0.16f, 0.62f, 0.19f),
            // Line 3 (y: 0.22..0.25)
            DocumentWordBox("Fast", 0.10f, 0.22f, 0.19f, 0.25f),
            DocumentWordBox("access.", 0.21f, 0.22f, 0.35f, 0.25f)
        )
        return PageTextContent(
            pageIndex = 0,
            fullText = "Cloud computing enables\nscalable storage worldwide.\nFast access.",
            words = words,
            source = TextExtractionSource.EMBEDDED_PDF
        )
    }

    @Test
    fun findWordIndexAt_exactAndMiss() {
        val page = sampleMultiLinePage()
        assertEquals(1, DocumentOcrAndTextEngine.findWordIndexAt(page, 0.30f, 0.115f))
        assertEquals(4, DocumentOcrAndTextEngine.findWordIndexAt(page, 0.35f, 0.175f))
        assertEquals(-1, DocumentOcrAndTextEngine.findWordIndexAt(page, 0.90f, 0.90f))
    }

    @Test
    fun findNearestWordIndex_snapsAcrossLinesAndMargins() {
        val page = sampleMultiLinePage()
        // Far right margin of Line 1 should snap to last word on Line 1 ("enables", index 2)
        assertEquals(2, DocumentOcrAndTextEngine.findNearestWordIndex(page, 0.95f, 0.115f))
        // Dragging down to Line 2 middle snaps to "storage" (index 4)
        assertEquals(4, DocumentOcrAndTextEngine.findNearestWordIndex(page, 0.36f, 0.175f))
        // Dragging below all text snaps to Line 3 word based on horizontal proximity
        assertEquals(7, DocumentOcrAndTextEngine.findNearestWordIndex(page, 0.32f, 0.50f))
    }

    @Test
    fun extractSelectedText_handlesSingleMultiWordMultiLineAndReversed() {
        val page = sampleMultiLinePage()
        // Single word
        assertEquals("computing", DocumentOcrAndTextEngine.extractSelectedText(page, 1, 1))
        // Same-line multi-word
        assertEquals("Cloud computing enables", DocumentOcrAndTextEngine.extractSelectedText(page, 0, 2))
        // Multi-line selection across lines 1..3
        assertEquals(
            "computing enables\nscalable storage worldwide.\nFast",
            DocumentOcrAndTextEngine.extractSelectedText(page, 1, 6)
        )
        // Reversed indices normalize identically
        assertEquals(
            "enables\nscalable storage",
            DocumentOcrAndTextEngine.extractSelectedText(page, 4, 2)
        )
    }

    @Test
    fun computeSelectionLineRects_mergesSameLineAndSplitsMultipleLines() {
        val page = sampleMultiLinePage()
        val rects = DocumentOcrAndTextEngine.computeSelectionLineRects(page, 1, 6)
        assertEquals(3, rects.size)
        // Line 1 merged: "computing" .. "enables"
        assertEquals(0.24f, rects[0].left, 0.0001f)
        assertEquals(0.60f, rects[0].right, 0.0001f)
        // Line 2 merged: "scalable" .. "worldwide."
        assertEquals(0.10f, rects[1].left, 0.0001f)
        assertEquals(0.62f, rects[1].right, 0.0001f)
        // Line 3 single word: "Fast"
        assertEquals(0.10f, rects[2].left, 0.0001f)
        assertEquals(0.19f, rects[2].right, 0.0001f)
    }

    @Test
    fun selectionState_andTransformCoordinateRoundTrip() {
        val state = PdfPageSelectionState(pageIndex = 2, startWordIndex = 9, endWordIndex = 3)
        assertEquals(3, state.normalizedStart)
        assertEquals(9, state.normalizedEnd)

        val transform = PdfPageTransform(scale = 2.5f, offsetX = -48f, offsetY = 64f)
        val cardW = 1000f
        val cardH = 1400f
        val origNormX = 0.37f
        val origNormY = 0.62f

        val cardPos = pageNormToCardPx(origNormX, origNormY, cardW, cardH, isPageWiseZoom = true, transform = transform)
        val roundTrip = cardPxToPageNorm(cardPos.x, cardPos.y, cardW, cardH, isPageWiseZoom = true, transform = transform)

        assertTrue(kotlin.math.abs(roundTrip.x - origNormX) < 0.001f)
        assertTrue(kotlin.math.abs(roundTrip.y - origNormY) < 0.001f)
    }
}
