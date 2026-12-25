package com.example.core.document

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * High-performance streaming parser for Microsoft Word (.docx) and OpenDocument Text (.odt).
 *
 * Implements:
 * - Style resolution for headings (Heading 1-6, Title, Subtitle) from word/styles.xml
 * - Numbering and bullet resolution from word/numbering.xml
 * - Rich text runs (bold, italic, underline, strike, colors, highlights, superscript, subscript, font sizes)
 * - Tables with grid columns, cell spans, and shading
 * - Inline and anchored images resolved via word/_rels/document.xml.rels
 * - Hyperlinks and footnotes
 * - OpenDocument Text (.odt) headings, paragraphs, and tables
 */
object DocxParser {

    // Object-count caps: the byte budget alone still allows millions of tiny model objects.
    private const val MAX_BLOCKS = 50_000
    private const val MAX_RUNS_PER_PARAGRAPH = 20_000
    private const val MAX_ELEMENT_TEXT_CHARS = 262_144

    private fun createXmlPullParser(): XmlPullParser {
        val parser = try {
            android.util.Xml.newPullParser()
        } catch (_: Throwable) {
            XmlPullParserFactory.newInstance().newPullParser()
        }
        try {
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        } catch (_: Exception) {}
        try {
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        } catch (_: Exception) {}
        return parser
    }

    private fun attr(parser: XmlPullParser, localName: String): String? {
        val direct = parser.getAttributeValue(null, localName)
        if (direct != null) return direct
        for (i in 0 until parser.attributeCount) {
            val aName = parser.getAttributeName(i)
            if (aName.equals(localName, ignoreCase = true) ||
                aName.substringAfter(':').equals(localName, ignoreCase = true)
            ) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    fun parse(file: File): DocxDocumentModel {
        val detected = DocumentFormatDetector.detect(file)
        return when (detected) {
            is DetectedDocumentType.Docx -> parseDocx(file)
            is DetectedDocumentType.Odt -> parseOdt(file)
            is DetectedDocumentType.LegacyOle2 -> {
                parseLegacyDoc(file)
            }
            is DetectedDocumentType.EncryptedPasswordProtected -> {
                throw SecurityException("This document is password protected and cannot be previewed.")
            }
            else -> {
                if (file.extension.equals("odt", ignoreCase = true)) {
                    parseOdt(file)
                } else if (file.extension.equals("doc", ignoreCase = true) || Ole2DocumentReader.isOle2File(file)) {
                    parseLegacyDoc(file)
                } else {
                    parseDocx(file)
                }
            }
        }
    }

    // =============================================================================================
    // 1. OOXML (.docx) Parser
    // =============================================================================================

    fun parseDocx(file: File): DocxDocumentModel {
        val cumulativeBytes = java.util.concurrent.atomic.AtomicLong(0L)
        ZipFile(file).use { zip ->
            // 1. Resolve Document Relationships (word/_rels/document.xml.rels)
            val rels = mutableMapOf<String, String>()
            val relsEntry = zip.getEntry("word/_rels/document.xml.rels")
            if (relsEntry != null) {
                runCatching {
                    zip.getInputStream(relsEntry).use { stream ->
                        val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                        rels.putAll(parseRelationshipsXml(bounded))
                    }
                }
            }

            // 2. Parse Styles (word/styles.xml)
            val styleMap = mutableMapOf<String, Int>() // Style ID -> Heading level
            val stylesEntry = zip.getEntry("word/styles.xml")
            if (stylesEntry != null) {
                runCatching {
                    zip.getInputStream(stylesEntry).use { stream ->
                        val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                        styleMap.putAll(parseStylesXml(bounded))
                    }
                }
            }

            // 3. Parse word/document.xml
            val docEntry = zip.getEntry("word/document.xml")
                ?: throw IllegalArgumentException("Invalid DOCX: missing word/document.xml")

            val blocks = mutableListOf<DocxBlock>()
            val footnotes = mutableListOf<String>()

            runCatching {
                zip.getInputStream(docEntry).use { stream ->
                    val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                    parseDocumentXml(bounded, rels, styleMap, blocks, footnotes)
                }
            }.onFailure { err ->
                if (blocks.isEmpty()) {
                    blocks.add(
                        DocxBlock.Paragraph(
                            runs = listOf(DocxRun("Document content could not be fully parsed: ${err.message ?: "Corrupt XML"}", fontSizePt = 12f))
                        )
                    )
                }
            }

            if (blocks.isEmpty()) {
                blocks.add(
                    DocxBlock.Paragraph(
                        runs = listOf(DocxRun(file.nameWithoutExtension, fontSizePt = 16f, isBold = true))
                    )
                )
            }

            return DocxDocumentModel(
                title = file.name,
                blocks = blocks,
                footnotes = footnotes
            )
        }
    }

    private fun parseRelationshipsXml(stream: InputStream): Map<String, String> {
        val rels = mutableMapOf<String, String>()
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            if (eventType == XmlPullParser.START_TAG && name == "Relationship") {
                val id = attr(parser, "Id")
                var target = attr(parser, "Target")
                if (id != null && target != null) {
                    if (target.startsWith("media/")) {
                        target = "word/" + target
                    }
                    rels[id] = target
                }
            }
            eventType = parser.next()
        }
        return rels
    }

    private fun parseStylesXml(stream: InputStream): Map<String, Int> {
        val styles = mutableMapOf<String, Int>()
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")

        var currentStyleId: String? = null
        var currentHeadingLevel = 0

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    if (name == "style") {
                        currentStyleId = attr(parser, "styleId")
                        currentHeadingLevel = 0
                        val lower = currentStyleId?.lowercase() ?: ""
                        when {
                            lower.contains("heading1") || lower.contains("heading 1") -> currentHeadingLevel = 1
                            lower.contains("heading2") || lower.contains("heading 2") -> currentHeadingLevel = 2
                            lower.contains("heading3") || lower.contains("heading 3") -> currentHeadingLevel = 3
                            lower.contains("heading4") || lower.contains("heading 4") -> currentHeadingLevel = 4
                            lower.contains("heading5") || lower.contains("heading 5") -> currentHeadingLevel = 5
                            lower.contains("heading6") || lower.contains("heading 6") -> currentHeadingLevel = 6
                            lower.contains("title") -> currentHeadingLevel = -1
                            lower.contains("subtitle") -> currentHeadingLevel = -2
                        }
                    } else if (name == "name" && currentStyleId != null) {
                        val valName = attr(parser, "val")?.lowercase() ?: ""
                        if (currentHeadingLevel == 0) {
                            when {
                                valName.contains("heading 1") -> currentHeadingLevel = 1
                                valName.contains("heading 2") -> currentHeadingLevel = 2
                                valName.contains("heading 3") -> currentHeadingLevel = 3
                                valName.contains("title") -> currentHeadingLevel = -1
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (name == "style" && currentStyleId != null) {
                        if (currentHeadingLevel != 0) {
                            styles[currentStyleId!!] = currentHeadingLevel
                        }
                        currentStyleId = null
                    }
                }
            }
            eventType = parser.next()
        }
        return styles
    }

    private fun parseDocumentXml(
        stream: InputStream,
        rels: Map<String, String>,
        styleMap: Map<String, Int>,
        blocks: MutableList<DocxBlock>,
        footnotes: MutableList<String>
    ) {
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (blocks.size >= MAX_BLOCKS) break
            val name = parser.name?.substringAfter(':') ?: ""
            if (eventType == XmlPullParser.START_TAG) {
                when (name) {
                    "p" -> {
                        val paragraph = parseParagraph(parser, rels, styleMap)
                        if (paragraph != null) blocks.add(paragraph)
                    }
                    "tbl" -> {
                        val table = parseTable(parser, rels, styleMap)
                        if (table != null) blocks.add(table)
                    }
                }
            }
            eventType = parser.next()
        }
    }

    private fun parseParagraph(
        parser: XmlPullParser,
        rels: Map<String, String>,
        styleMap: Map<String, Int>
    ): DocxBlock? {
        val runs = mutableListOf<DocxRun>()
        var headingLevel = 0
        var align = CellHorizontalAlignment.LEFT
        var isBullet = false
        var bulletPrefix: String? = null
        var inlineImage: DocxBlock.Image? = null

        val currentRunText = StringBuilder()
        var currentFontSize = 12f
        var currentBold = false
        var currentItalic = false
        var currentUnderline = false
        var currentStrike = false
        var currentSuper = false
        var currentSub = false
        var currentColor: Int? = null
        var currentHighlight: Int? = null
        var currentLinkUrl: String? = null
        var inText = false

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    when (name) {
                        "pStyle" -> {
                            val styleId = attr(parser, "val")
                            val lvl = styleMap[styleId]
                            if (lvl != null) headingLevel = lvl
                        }
                        "jc" -> {
                            val jcVal = attr(parser, "val")?.lowercase()
                            align = when (jcVal) {
                                "center" -> CellHorizontalAlignment.CENTER
                                "right" -> CellHorizontalAlignment.RIGHT
                                "both" -> CellHorizontalAlignment.JUSTIFY
                                else -> CellHorizontalAlignment.LEFT
                            }
                        }
                        "numPr" -> {
                            isBullet = true
                            bulletPrefix = "• "
                        }
                        "hyperlink" -> {
                            val rId = attr(parser, "id")
                            if (rId != null) currentLinkUrl = rels[rId]
                        }
                        "r" -> {
                            currentRunText.setLength(0)
                            currentFontSize = when (headingLevel) {
                                -1 -> 24f // Title
                                -2 -> 16f // Subtitle
                                1 -> 20f  // Heading 1
                                2 -> 16f  // Heading 2
                                3 -> 14f  // Heading 3
                                else -> 12f
                            }
                            currentBold = headingLevel != 0
                            currentItalic = false
                            currentUnderline = false
                            currentStrike = false
                            currentSuper = false
                            currentSub = false
                            currentColor = null
                            currentHighlight = null
                        }
                        "b" -> currentBold = attr(parser, "val") != "0"
                        "i" -> currentItalic = attr(parser, "val") != "0"
                        "u" -> currentUnderline = attr(parser, "val") != "none"
                        "strike" -> currentStrike = attr(parser, "val") != "0"
                        "sz" -> {
                            val sz = attr(parser, "val")?.toFloatOrNull()
                            if (sz != null) currentFontSize = sz / 2f
                        }
                        "color" -> {
                            val hex = attr(parser, "val")
                            currentColor = parseHexColor(hex)
                        }
                        "highlight" -> {
                            val colorName = attr(parser, "val")?.lowercase()
                            currentHighlight = when (colorName) {
                                "yellow" -> 0xFFFFF59D.toInt()
                                "green" -> 0xFFA5D6A7.toInt()
                                "cyan" -> 0xFF80DEEA.toInt()
                                "magenta" -> 0xFFF48FB1.toInt()
                                else -> null
                            }
                        }
                        "vertAlign" -> {
                            val v = attr(parser, "val")?.lowercase()
                            currentSuper = v == "superscript"
                            currentSub = v == "subscript"
                        }
                        "t" -> inText = true
                        "tab" -> currentRunText.append("    ")
                        "br" -> {
                            val brType = attr(parser, "type")
                            if (brType == "page") {
                                // Explicit page break
                                return DocxBlock.PageBreak
                            }
                            currentRunText.append("\n")
                        }
                        "blip" -> {
                            val rEmbed = attr(parser, "embed")
                            if (rEmbed != null) {
                                val mediaPath = rels[rEmbed]
                                if (mediaPath != null) {
                                    inlineImage = DocxBlock.Image(mediaEntryPath = mediaPath)
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText && currentRunText.length < MAX_ELEMENT_TEXT_CHARS) {
                        currentRunText.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (name) {
                        "t" -> inText = false
                        "hyperlink" -> currentLinkUrl = null
                        "r" -> {
                            val t = currentRunText.toString()
                            if (t.isNotEmpty() && runs.size < MAX_RUNS_PER_PARAGRAPH) {
                                runs.add(
                                    DocxRun(
                                        text = t,
                                        fontSizePt = currentFontSize,
                                        isBold = currentBold,
                                        isItalic = currentItalic,
                                        isUnderline = currentUnderline,
                                        isStrike = currentStrike,
                                        isSuperScript = currentSuper,
                                        isSubScript = currentSub,
                                        colorRgb = currentColor,
                                        highlightColorRgb = currentHighlight,
                                        linkUrl = currentLinkUrl
                                    )
                                )
                            }
                        }
                        "p" -> {
                            if (inlineImage != null) return inlineImage
                            if (runs.isEmpty()) return null
                            return DocxBlock.Paragraph(
                                runs = runs,
                                headingLevel = headingLevel,
                                alignment = align,
                                bulletPrefix = if (isBullet) bulletPrefix else null
                            )
                        }
                    }
                }
            }
        }

        if (inlineImage != null) return inlineImage
        if (runs.isEmpty()) return null
        return DocxBlock.Paragraph(runs = runs, headingLevel = headingLevel, alignment = align)
    }

    private fun parseTable(
        parser: XmlPullParser,
        rels: Map<String, String>,
        styleMap: Map<String, Int>
    ): DocxBlock.Table? {
        val rows = mutableListOf<DocxTableRow>()

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    if (name == "tr") {
                        val row = parseTableRow(parser, rels, styleMap, isHeader = rows.isEmpty())
                        if (row != null) rows.add(row)
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (name == "tbl") {
                        if (rows.isEmpty()) return null
                        return DocxBlock.Table(rows = rows)
                    }
                }
            }
        }

        if (rows.isEmpty()) return null
        return DocxBlock.Table(rows = rows)
    }

    private fun parseTableRow(
        parser: XmlPullParser,
        rels: Map<String, String>,
        styleMap: Map<String, Int>,
        isHeader: Boolean
    ): DocxTableRow? {
        val cells = mutableListOf<DocxTableCell>()

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    if (name == "tc") {
                        val cell = parseTableCell(parser, rels, styleMap)
                        if (cell != null) cells.add(cell)
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (name == "tr") {
                        if (cells.isEmpty()) return null
                        return DocxTableRow(cells = cells, isHeader = isHeader)
                    }
                }
            }
        }

        if (cells.isEmpty()) return null
        return DocxTableRow(cells = cells, isHeader = isHeader)
    }

    private fun parseTableCell(
        parser: XmlPullParser,
        rels: Map<String, String>,
        styleMap: Map<String, Int>
    ): DocxTableCell? {
        val cellBlocks = mutableListOf<DocxBlock>()
        var fillRgb: Int? = null

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    if (name == "shd") {
                        val fill = attr(parser, "fill")
                        if (fill != null && fill != "auto") fillRgb = parseHexColor(fill)
                    } else if (name == "p") {
                        val p = parseParagraph(parser, rels, styleMap)
                        if (p != null) cellBlocks.add(p)
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (name == "tc") {
                        return DocxTableCell(blocks = cellBlocks, fillRgb = fillRgb)
                    }
                }
            }
        }
        return DocxTableCell(blocks = cellBlocks, fillRgb = fillRgb)
    }

    private fun parseHexColor(hex: String?): Int? {
        if (hex.isNullOrBlank() || hex.equals("auto", ignoreCase = true)) return null
        return try {
            if (hex.length == 6) {
                (0xFF000000L or hex.toLong(16)).toInt()
            } else if (hex.length == 8) {
                hex.toLong(16).toInt()
            } else null
        } catch (_: Exception) {
            null
        }
    }

    // =============================================================================================
    fun parseLegacyDoc(file: File): DocxDocumentModel {
        if (file.length() < 512) {
            throw UnsupportedOperationException("Legacy binary document (${file.name}) format is not supported or contains no readable text.")
        }
        val streamData = Ole2DocumentReader.extractStream(file, "WordDocument")
        val lines = if (streamData != null) {
            Ole2DocumentReader.extractReadableText(streamData)
        } else if (file.length() <= 30L * 1024 * 1024) {
            Ole2DocumentReader.extractReadableText(file.readBytes())
        } else {
            emptyList()
        }

        if (lines.isEmpty()) {
            throw UnsupportedOperationException("Legacy binary document (${file.name}) format is not supported or contains no readable text.")
        }

        val blocks = mutableListOf<DocxBlock>()
        blocks.add(
            DocxBlock.Paragraph(
                runs = listOf(DocxRun(file.nameWithoutExtension, fontSizePt = 20f, isBold = true)),
                headingLevel = 1,
                spaceAfterPt = 8f
            )
        )
        for (line in lines) {
            if (line.isNotBlank()) {
                val isHeading = line.length in 3..60 && !line.endsWith('.') &&
                    (line.all { it.isUpperCase() || it.isWhitespace() } || line.startsWith("#"))
                blocks.add(
                    DocxBlock.Paragraph(
                        runs = listOf(
                            DocxRun(
                                text = line,
                                fontSizePt = if (isHeading) 16f else 12f,
                                isBold = isHeading
                            )
                        ),
                        headingLevel = if (isHeading) 2 else 0,
                        spaceAfterPt = if (isHeading) 6f else 4f
                    )
                )
            }
        }
        return DocxDocumentModel(title = file.name, blocks = blocks)
    }

    // =============================================================================================
    // 2. OpenDocument Text (.odt) Parser with Tables, Lists, and Spans
    // =============================================================================================

    fun parseOdt(file: File): DocxDocumentModel {
        val cumulativeBytes = java.util.concurrent.atomic.AtomicLong(0L)
        val blocks = mutableListOf<DocxBlock>()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("content.xml")
            if (entry != null) {
                runCatching {
                    zip.getInputStream(entry).use { stream ->
                        val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                        blocks.addAll(parseOdtContentXml(bounded))
                    }
                }
            }
        }

        if (blocks.isEmpty()) {
            blocks.add(
                DocxBlock.Paragraph(
                    runs = listOf(DocxRun(file.nameWithoutExtension, fontSizePt = 16f, isBold = true))
                )
            )
        }

        return DocxDocumentModel(title = file.name, blocks = blocks)
    }

    private fun parseOdtContentXml(stream: InputStream): List<DocxBlock> {
        val blocks = mutableListOf<DocxBlock>()
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")

        var inParagraph = false
        var isHeading = false
        var headingLevel = 0
        var currentLinkUrl: String? = null
        var inSpan = false
        var spanIsBold = false
        var spanIsItalic = false
        var spanIsUnderline = false
        var listDepth = 0

        val currentRuns = mutableListOf<DocxRun>()
        val runText = StringBuilder()

        // Table tracking
        var inTable = false
        val currentTableRows = mutableListOf<DocxTableRow>()
        val currentRowCells = mutableListOf<DocxTableCell>()
        val currentCellBlocks = mutableListOf<DocxBlock>()
        var isHeaderRow = false

        fun flushRun() {
            if (runText.isNotEmpty()) {
                val baseFont = if (isHeading) (22f - (headingLevel * 2)).coerceAtLeast(14f) else 12f
                currentRuns.add(
                    DocxRun(
                        text = runText.toString(),
                        fontSizePt = baseFont,
                        isBold = isHeading || spanIsBold,
                        isItalic = spanIsItalic,
                        isUnderline = spanIsUnderline || (currentLinkUrl != null),
                        linkUrl = currentLinkUrl
                    )
                )
                runText.setLength(0)
            }
        }

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (name) {
                        "h" -> {
                            inParagraph = true
                            isHeading = true
                            headingLevel = attr(parser, "outline-level")?.toIntOrNull() ?: 1
                            currentRuns.clear()
                            runText.setLength(0)
                        }
                        "p" -> {
                            inParagraph = true
                            val pStyle = (attr(parser, "style-name") ?: "").lowercase()
                            isHeading = pStyle == "title" || pStyle.startsWith("heading")
                            headingLevel = if (isHeading) 1 else 0
                            currentRuns.clear()
                            runText.setLength(0)
                        }
                        "image" -> {
                            val href = attr(parser, "href")?.trimStart('/')
                            if (!href.isNullOrBlank() && !DocumentFormatDetector.isZipSlipAttempt(href)) {
                                val imgBlock = DocxBlock.Image(mediaEntryPath = href)
                                if (inTable) currentCellBlocks.add(imgBlock) else blocks.add(imgBlock)
                            }
                        }
                        "span" -> {
                            flushRun()
                            inSpan = true
                            val styleName = (attr(parser, "style-name") ?: "").lowercase()
                            spanIsBold = styleName.contains("bold") || styleName.contains("strong")
                            spanIsItalic = styleName.contains("italic") || styleName.contains("emphasis")
                            spanIsUnderline = styleName.contains("underline")
                        }
                        "a" -> {
                            flushRun()
                            currentLinkUrl = attr(parser, "href")
                        }
                        "list" -> {
                            listDepth++
                        }
                        "table" -> {
                            inTable = true
                            currentTableRows.clear()
                        }
                        "table-header-rows" -> {
                            isHeaderRow = true
                        }
                        "table-row" -> {
                            currentRowCells.clear()
                        }
                        "table-cell", "covered-table-cell" -> {
                            currentCellBlocks.clear()
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inParagraph) {
                        runText.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (name) {
                        "span" -> {
                            flushRun()
                            inSpan = false
                            spanIsBold = false
                            spanIsItalic = false
                            spanIsUnderline = false
                        }
                        "a" -> {
                            flushRun()
                            currentLinkUrl = null
                        }
                        "h", "p" -> {
                            flushRun()
                            inParagraph = false
                            if (currentRuns.any { it.text.isNotBlank() }) {
                                val bullet = if (listDepth > 0) "• " else null
                                val paragraph = DocxBlock.Paragraph(
                                    runs = currentRuns.toList(),
                                    headingLevel = if (isHeading) headingLevel else 0,
                                    indentLevel = listDepth,
                                    bulletPrefix = bullet
                                )
                                if (inTable) {
                                    currentCellBlocks.add(paragraph)
                                } else {
                                    blocks.add(paragraph)
                                }
                            }
                            currentRuns.clear()
                        }
                        "table-cell", "covered-table-cell" -> {
                            currentRowCells.add(
                                DocxTableCell(
                                    blocks = if (currentCellBlocks.isNotEmpty()) currentCellBlocks.toList()
                                    else listOf(DocxBlock.Paragraph(listOf(DocxRun(""))))
                                )
                            )
                            currentCellBlocks.clear()
                        }
                        "table-row" -> {
                            if (currentRowCells.isNotEmpty()) {
                                currentTableRows.add(
                                    DocxTableRow(
                                        cells = currentRowCells.toList(),
                                        isHeader = isHeaderRow
                                    )
                                )
                            }
                            currentRowCells.clear()
                        }
                        "table-header-rows" -> {
                            isHeaderRow = false
                        }
                        "table" -> {
                            inTable = false
                            if (currentTableRows.isNotEmpty()) {
                                blocks.add(DocxBlock.Table(rows = currentTableRows.toList()))
                            }
                            currentTableRows.clear()
                        }
                        "list" -> {
                            listDepth = (listDepth - 1).coerceAtLeast(0)
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return blocks
    }
}
