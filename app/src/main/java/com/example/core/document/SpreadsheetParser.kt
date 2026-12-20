package com.example.core.document

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * High-performance, streaming spreadsheet parser for OOXML (.xlsx), OpenDocument (.ods),
 * and Delimited text (.csv, .tsv).
 *
 * Implements zip safety checks, sparse storage (preventing dense matrix allocations),
 * full styles.xml resolution (fonts, colors, fills, borders, alignments, and number formats),
 * frozen pane detection, merged cell resolution, and formula preservation.
 */
object SpreadsheetParser {

    private const val MAX_SHEET_ROWS = 200_000
    private const val MAX_SHEET_COLS = 1_000
    // Object-count/text caps: decompressed bytes alone still allow huge model graphs.
    private const val MAX_SHEET_CELLS = 200_000
    private const val MAX_CELL_TEXT_CHARS = 65_536
    private const val MAX_REPEATED_CELLS = 1_000

    private val STANDARD_THEME_COLORS = intArrayOf(
        0xFFFFFFFF.toInt(), // 0: lt1 (white)
        0xFF000000.toInt(), // 1: dk1 (black)
        0xFFE7E6E6.toInt(), // 2: lt2
        0xFF44546A.toInt(), // 3: dk2
        0xFF5B9BD5.toInt(), // 4: accent1
        0xFFED7D31.toInt(), // 5: accent2
        0xFFA5A5A5.toInt(), // 6: accent3
        0xFFFFC000.toInt(), // 7: accent4
        0xFF4472C4.toInt(), // 8: accent5
        0xFF70AD47.toInt()  // 9: accent6
    )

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

    // =============================================================================================
    // Entry Point: Parse any Spreadsheet File (XLSX, ODS, CSV, TSV)
    // =============================================================================================

    fun parse(file: File): SpreadsheetWorkbookModel {
        val detected = DocumentFormatDetector.detect(file)
        return when (detected) {
            is DetectedDocumentType.Xlsx -> parseXlsx(file)
            is DetectedDocumentType.Ods -> parseOds(file)
            is DetectedDocumentType.Csv -> parseDelimited(file, defaultDelimiter = ',')
            is DetectedDocumentType.Tsv -> parseDelimited(file, defaultDelimiter = '\t')
            is DetectedDocumentType.LegacyOle2 -> {
                parseLegacyXls(file)
            }
            is DetectedDocumentType.EncryptedPasswordProtected -> {
                throw SecurityException("This spreadsheet is password protected and cannot be previewed.")
            }
            else -> {
                // Fallback attempt based on extension or CSV
                if (file.extension.equals("xlsx", ignoreCase = true)) {
                    parseXlsx(file)
                } else if (file.extension.equals("ods", ignoreCase = true)) {
                    parseOds(file)
                } else if (file.extension.equals("xls", ignoreCase = true) || Ole2DocumentReader.isOle2File(file)) {
                    parseLegacyXls(file)
                } else {
                    parseDelimited(file, defaultDelimiter = ',')
                }
            }
        }
    }

    // =============================================================================================
    // Legacy Excel (.xls) BIFF8 Parser
    // =============================================================================================

    fun parseLegacyXls(file: File): SpreadsheetWorkbookModel {
        if (file.length() < 512) {
            throw UnsupportedOperationException("Legacy binary spreadsheet (${file.name}) format is not supported or contains no readable sheets.")
        }
        val streamData = Ole2DocumentReader.extractStream(file, "Workbook")
            ?: Ole2DocumentReader.extractStream(file, "Book")

        if (streamData != null) {
            val model = parseBiffWorkbook(file.name, streamData)
            if (model != null && model.sheets.isNotEmpty() && model.sheets.any { it.rows.isNotEmpty() }) {
                return model
            }
        }

        // Fallback: extract readable strings into a single sheet
        val lines = if (streamData != null) {
            Ole2DocumentReader.extractReadableText(streamData)
        } else if (file.length() <= 30L * 1024 * 1024) {
            Ole2DocumentReader.extractReadableText(file.readBytes())
        } else {
            emptyList()
        }

        if (lines.isEmpty()) {
            throw UnsupportedOperationException("Legacy binary spreadsheet (${file.name}) contains no readable sheets.")
        }

        val sparseRows = mutableMapOf<Int, MutableMap<Int, SpreadsheetCell>>()
        var rowIdx = 0
        for (line in lines) {
            if (line.isNotBlank()) {
                val parts = if (line.contains('\t')) line.split('\t') else listOf(line)
                val rowMap = mutableMapOf<Int, SpreadsheetCell>()
                for ((colIdx, part) in parts.withIndex()) {
                    rowMap[colIdx] = SpreadsheetCell(
                        rowIndex = rowIdx,
                        colIndex = colIdx,
                        displayValue = part.trim()
                    )
                }
                sparseRows[rowIdx] = rowMap
                rowIdx++
                if (rowIdx >= 5000) break
            }
        }

        val sheet = SpreadsheetSheetModel(
            name = "Sheet 1",
            rowCount = rowIdx.coerceAtLeast(1),
            colCount = (sparseRows.values.maxOfOrNull { it.keys.maxOrNull() ?: 0 } ?: 0) + 1,
            rows = sparseRows
        )
        return SpreadsheetWorkbookModel(title = file.name, sheets = listOf(sheet))
    }

    private fun parseBiffWorkbook(fileName: String, data: ByteArray): SpreadsheetWorkbookModel? {
        return try {
            val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val sheetNames = mutableListOf<String>()
            val sstStrings = mutableListOf<String>()

            // First pass: extract BOUNDSHEET (sheet names) and SST (shared strings)
            var pos = 0
            while (pos + 4 <= data.size) {
                val recType = bb.getShort(pos).toInt() and 0xFFFF
                val recLen = bb.getShort(pos + 2).toInt() and 0xFFFF
                pos += 4
                if (pos + recLen > data.size) break

                when (recType) {
                    0x0085 -> { // BOUNDSHEET
                        if (recLen >= 8) {
                            val cch = data[pos + 6].toInt() and 0xFF
                            val flags = data[pos + 7].toInt() and 0xFF
                            val is16Bit = (flags and 1) != 0
                            val nameBytesLen = if (is16Bit) cch * 2 else cch
                            if (pos + 8 + nameBytesLen <= data.size) {
                                val name = if (is16Bit) {
                                    String(data, pos + 8, nameBytesLen, Charsets.UTF_16LE)
                                } else {
                                    String(data, pos + 8, nameBytesLen, Charsets.ISO_8859_1)
                                }
                                if (name.isNotBlank()) sheetNames.add(name.trim())
                            }
                        }
                    }
                    0x00FC -> { // SST (Shared String Table)
                        parseBiffSst(data, pos, recLen, sstStrings)
                    }
                }
                pos += recLen
            }

            // Second pass: extract cells (LABELSST, LABEL, NUMBER, RK, MULRK)
            val sparseRows = mutableMapOf<Int, MutableMap<Int, SpreadsheetCell>>()
            var maxRow = 0
            var maxCol = 0
            pos = 0

            while (pos + 4 <= data.size) {
                val recType = bb.getShort(pos).toInt() and 0xFFFF
                val recLen = bb.getShort(pos + 2).toInt() and 0xFFFF
                pos += 4
                if (pos + recLen > data.size) break

                when (recType) {
                    0x00FD -> { // LABELSST
                        if (recLen >= 10) {
                            val r = bb.getShort(pos).toInt() and 0xFFFF
                            val c = bb.getShort(pos + 2).toInt() and 0xFFFF
                            val sstIdx = bb.getInt(pos + 6)
                            if (sstIdx in sstStrings.indices && r < MAX_SHEET_ROWS && c < MAX_SHEET_COLS) {
                                val str = sstStrings[sstIdx]
                                val rowMap = sparseRows.getOrPut(r) { mutableMapOf() }
                                rowMap[c] = SpreadsheetCell(r, c, displayValue = str, rawValue = str)
                                if (r > maxRow) maxRow = r
                                if (c > maxCol) maxCol = c
                            }
                        }
                    }
                    0x0204 -> { // LABEL
                        if (recLen >= 8) {
                            val r = bb.getShort(pos).toInt() and 0xFFFF
                            val c = bb.getShort(pos + 2).toInt() and 0xFFFF
                            val cch = bb.getShort(pos + 6).toInt() and 0xFFFF
                            if (cch in 1..256 && pos + 8 + cch <= data.size && r < MAX_SHEET_ROWS && c < MAX_SHEET_COLS) {
                                val str = String(data, pos + 8, cch, Charsets.ISO_8859_1).trim()
                                val rowMap = sparseRows.getOrPut(r) { mutableMapOf() }
                                rowMap[c] = SpreadsheetCell(r, c, displayValue = str, rawValue = str)
                                if (r > maxRow) maxRow = r
                                if (c > maxCol) maxCol = c
                            }
                        }
                    }
                    0x0203 -> { // NUMBER
                        if (recLen >= 14) {
                            val r = bb.getShort(pos).toInt() and 0xFFFF
                            val c = bb.getShort(pos + 2).toInt() and 0xFFFF
                            val num = bb.getDouble(pos + 6)
                            if (r < MAX_SHEET_ROWS && c < MAX_SHEET_COLS) {
                                val display = if (num % 1.0 == 0.0 && kotlin.math.abs(num) < 1e9) {
                                    num.toLong().toString()
                                } else {
                                    String.format(java.util.Locale.US, "%.2f", num)
                                }
                                val rowMap = sparseRows.getOrPut(r) { mutableMapOf() }
                                rowMap[c] = SpreadsheetCell(r, c, displayValue = display, rawValue = num.toString())
                                if (r > maxRow) maxRow = r
                                if (c > maxCol) maxCol = c
                            }
                        }
                    }
                    0x027E -> { // RK
                        if (recLen >= 10) {
                            val r = bb.getShort(pos).toInt() and 0xFFFF
                            val c = bb.getShort(pos + 2).toInt() and 0xFFFF
                            val rkVal = bb.getInt(pos + 6)
                            val num = decodeRk(rkVal)
                            if (r < MAX_SHEET_ROWS && c < MAX_SHEET_COLS) {
                                val display = if (num % 1.0 == 0.0 && kotlin.math.abs(num) < 1e9) {
                                    num.toLong().toString()
                                } else {
                                    String.format(java.util.Locale.US, "%.2f", num)
                                }
                                val rowMap = sparseRows.getOrPut(r) { mutableMapOf() }
                                rowMap[c] = SpreadsheetCell(r, c, displayValue = display, rawValue = num.toString())
                                if (r > maxRow) maxRow = r
                                if (c > maxCol) maxCol = c
                            }
                        }
                    }
                    0x00BD -> { // MULRK
                        if (recLen >= 6) {
                            val r = bb.getShort(pos).toInt() and 0xFFFF
                            val colFirst = bb.getShort(pos + 2).toInt() and 0xFFFF
                            val colLast = bb.getShort(pos + recLen - 2).toInt() and 0xFFFF
                            val numCols = colLast - colFirst + 1
                            if (numCols in 1..256 && r < MAX_SHEET_ROWS) {
                                for (k in 0 until numCols) {
                                    val rkOffset = pos + 4 + (k * 6) + 2
                                    if (rkOffset + 4 <= pos + recLen) {
                                        val c = colFirst + k
                                        val rkVal = bb.getInt(rkOffset)
                                        val num = decodeRk(rkVal)
                                        val display = if (num % 1.0 == 0.0 && kotlin.math.abs(num) < 1e9) {
                                            num.toLong().toString()
                                        } else {
                                            String.format(java.util.Locale.US, "%.2f", num)
                                        }
                                        val rowMap = sparseRows.getOrPut(r) { mutableMapOf() }
                                        rowMap[c] = SpreadsheetCell(r, c, displayValue = display, rawValue = num.toString())
                                        if (r > maxRow) maxRow = r
                                        if (c > maxCol) maxCol = c
                                    }
                                }
                            }
                        }
                    }
                }
                pos += recLen
            }

            val sheetName = sheetNames.firstOrNull() ?: "Sheet 1"
            val sheet = SpreadsheetSheetModel(
                name = sheetName,
                rowCount = maxRow + 1,
                colCount = maxCol + 1,
                rows = sparseRows
            )
            SpreadsheetWorkbookModel(title = fileName, sheets = listOf(sheet))
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeRk(rk: Int): Double {
        return if ((rk and 2) != 0) {
            val v = (rk shr 2).toDouble()
            if ((rk and 1) != 0) v / 100.0 else v
        } else {
            val raw = (rk.toLong() and 0xFFFF_FFFCL) shl 32
            val v = java.lang.Double.longBitsToDouble(raw)
            if ((rk and 1) != 0) v / 100.0 else v
        }
    }

    private fun parseBiffSst(data: ByteArray, startPos: Int, len: Int, outStrings: MutableList<String>) {
        if (len < 8) return
        val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val cstUnique = bb.getInt(startPos + 4)
        var p = startPos + 8
        val end = startPos + len

        var count = 0
        while (p + 3 <= end && count < cstUnique && count < 50_000) {
            val cch = bb.getShort(p).toInt() and 0xFFFF
            val flags = data[p + 2].toInt() and 0xFF
            p += 3
            val is16Bit = (flags and 1) != 0
            val byteLen = if (is16Bit) cch * 2 else cch

            if (p + byteLen <= end) {
                val str = if (is16Bit) {
                    String(data, p, byteLen, Charsets.UTF_16LE)
                } else {
                    String(data, p, byteLen, Charsets.ISO_8859_1)
                }
                outStrings.add(str)
                p += byteLen
                count++
            } else {
                break
            }
        }
    }

    // =============================================================================================
    // 1. OOXML (.xlsx) Parser
    // =============================================================================================

    fun parseXlsx(file: File): SpreadsheetWorkbookModel {
        var date1904 = false
        val sheets = mutableListOf<SpreadsheetSheetModel>()

        val cumulativeBytes = java.util.concurrent.atomic.AtomicLong(0L)
        ZipFile(file).use { zip ->
            // 1. Parse Workbook metadata (xl/workbook.xml)
            val sheetInfoList = mutableListOf<Triple<String, String, Boolean>>() // Name, RelId/Path, isHidden
            val wbEntry = zip.getEntry("xl/workbook.xml")
            if (wbEntry != null) {
                runCatching {
                    zip.getInputStream(wbEntry).use { stream ->
                        val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                        val (info, is1904) = parseWorkbookXml(bounded)
                        sheetInfoList.addAll(info)
                        date1904 = is1904
                    }
                }
            }

            // 2. Parse Shared Strings (xl/sharedStrings.xml)
            val sharedStrings = mutableListOf<String>()
            val sstEntry = zip.getEntry("xl/sharedStrings.xml")
            if (sstEntry != null) {
                runCatching {
                    zip.getInputStream(sstEntry).use { stream ->
                        val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                        parseSharedStrings(bounded, sharedStrings)
                    }
                }
            }

            // 3. Parse Styles (xl/styles.xml)
            val styles = mutableListOf<CellStyle>()
            val stylesEntry = zip.getEntry("xl/styles.xml")
            if (stylesEntry != null) {
                runCatching {
                    zip.getInputStream(stylesEntry).use { stream ->
                        val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                        parseStyles(bounded, styles)
                    }
                }
            }

            // 4. Discover Worksheet entries
            val worksheetEntries = zip.entries().asSequence()
                .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                .sortedWith { a, b -> DocumentReaderEngine.naturalCompare(a.name, b.name) }
                .take(100)
                .toList()

            worksheetEntries.forEachIndexed { index, entry ->
                val meta = sheetInfoList.getOrNull(index)
                val sheetName = meta?.first ?: "Sheet ${index + 1}"
                val isHidden = meta?.third ?: false

                runCatching {
                    zip.getInputStream(entry).use { stream ->
                        val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                        val sheetModel = parseWorksheetXml(
                            stream = bounded,
                            sheetName = sheetName,
                            isHidden = isHidden,
                            sharedStrings = sharedStrings,
                            styles = styles,
                            date1904 = date1904
                        )
                        sheets.add(sheetModel)
                    }
                }.onFailure {
                    sheets.add(
                        SpreadsheetSheetModel(
                            name = sheetName,
                            rowCount = 1,
                            colCount = 1,
                            rows = mapOf(0 to mapOf(0 to SpreadsheetCell(0, 0, displayValue = "Error displaying sheet")))
                        )
                    )
                }
            }
        }

        if (sheets.isEmpty()) {
            sheets.add(
                SpreadsheetSheetModel(
                    name = "Sheet 1",
                    rowCount = 1,
                    colCount = 1,
                    rows = mapOf(0 to mapOf(0 to SpreadsheetCell(0, 0, displayValue = "Empty spreadsheet")))
                )
            )
        }

        return SpreadsheetWorkbookModel(
            title = file.name,
            sheets = sheets,
            date1904 = date1904
        )
    }

    private fun parseWorkbookXml(stream: InputStream): Pair<List<Triple<String, String, Boolean>>, Boolean> {
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")
        val sheets = mutableListOf<Triple<String, String, Boolean>>()
        var date1904 = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            if (eventType == XmlPullParser.START_TAG) {
                if (name == "workbookPr") {
                    val d1904 = parser.getAttributeValue(null, "date1904")
                    date1904 = d1904 == "1" || d1904.equals("true", ignoreCase = true)
                } else if (name == "sheet") {
                    val sName = parser.getAttributeValue(null, "name") ?: "Sheet"
                    val state = parser.getAttributeValue(null, "state")
                    val isHidden = state.equals("hidden", ignoreCase = true) || state.equals("veryHidden", ignoreCase = true)
                    sheets.add(Triple(sName, "", isHidden))
                }
            }
            eventType = parser.next()
        }
        return sheets to date1904
    }

    private fun parseSharedStrings(stream: InputStream, sink: MutableList<String>) {
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")
        val currentText = StringBuilder()
        var inText = false
        var inPhonetic = false
        var totalChars = 0L
        val maxSingleStringChars = 65_536
        val maxTotalSharedChars = 16_000_000L

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    if (name == "si") {
                        currentText.setLength(0)
                    } else if (name == "rPh") {
                        inPhonetic = true
                    } else if (name == "t" && !inPhonetic) {
                        inText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText && !inPhonetic && currentText.length < maxSingleStringChars) {
                        val chunk = parser.text ?: ""
                        val remaining = (maxSingleStringChars - currentText.length).coerceAtLeast(0)
                        if (remaining > 0) {
                            currentText.append(if (chunk.length > remaining) chunk.substring(0, remaining) else chunk)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (name == "t") {
                        inText = false
                    } else if (name == "rPh") {
                        inPhonetic = false
                    } else if (name == "si") {
                        if (sink.size >= 100_000 || totalChars >= maxTotalSharedChars) return
                        val s = currentText.toString()
                        totalChars += s.length
                        sink.add(s)
                    }
                }
            }
            eventType = parser.next()
        }
    }

    private fun parseStyles(stream: InputStream, sink: MutableList<CellStyle>) {
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")

        val numFmts = mutableMapOf<Int, String>()
        val fonts = mutableListOf<CellFont>()
        val fills = mutableListOf<CellFill>()
        val borders = mutableListOf<CellBorders>()

        var inFonts = false
        var inFills = false
        var inBorders = false
        var inCellXfs = false

        var curFont = CellFont()
        var curFill = CellFill()
        var curBorders = CellBorders()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (name) {
                        "numFmt" -> {
                            if (numFmts.size < 10_000) {
                                val id = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull()
                                val code = parser.getAttributeValue(null, "formatCode")?.take(256)
                                if (id != null && code != null) {
                                    numFmts[id] = code
                                }
                            }
                        }
                        "fonts" -> inFonts = true
                        "font" -> if (inFonts) curFont = CellFont()
                        "b" -> if (inFonts) curFont = curFont.copy(isBold = true)
                        "i" -> if (inFonts) curFont = curFont.copy(isItalic = true)
                        "u" -> if (inFonts) curFont = curFont.copy(isUnderline = true)
                        "strike" -> if (inFonts) curFont = curFont.copy(isStrike = true)
                        "sz" -> {
                            if (inFonts) {
                                val sz = parser.getAttributeValue(null, "val")?.toFloatOrNull() ?: 11f
                                curFont = curFont.copy(sizePt = sz)
                            }
                        }
                        "name" -> {
                            if (inFonts) {
                                val fontName = parser.getAttributeValue(null, "val")
                                curFont = curFont.copy(name = fontName)
                            }
                        }
                        "color" -> {
                            if (inFonts) {
                                val color = parseColor(parser)
                                if (color != null) curFont = curFont.copy(colorRgb = color)
                            }
                        }
                        "fills" -> inFills = true
                        "fill" -> if (inFills) curFill = CellFill()
                        "patternFill" -> {
                            if (inFills) {
                                val pattern = parser.getAttributeValue(null, "patternType")
                                curFill = curFill.copy(pattern = pattern)
                            }
                        }
                        "fgColor" -> {
                            if (inFills) {
                                val color = parseColor(parser)
                                if (color != null) curFill = curFill.copy(fgColorRgb = color)
                            }
                        }
                        "bgColor" -> {
                            if (inFills) {
                                val color = parseColor(parser)
                                if (color != null) curFill = curFill.copy(bgColorRgb = color)
                            }
                        }
                        "borders" -> inBorders = true
                        "border" -> if (inBorders) curBorders = CellBorders()
                        "left" -> if (inBorders) curBorders = curBorders.copy(left = parseBorder(parser))
                        "right" -> if (inBorders) curBorders = curBorders.copy(right = parseBorder(parser))
                        "top" -> if (inBorders) curBorders = curBorders.copy(top = parseBorder(parser))
                        "bottom" -> if (inBorders) curBorders = curBorders.copy(bottom = parseBorder(parser))
                        "cellXfs" -> inCellXfs = true
                        "xf" -> {
                            if (inCellXfs && sink.size < 50_000) {
                                val numFmtId = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull() ?: 0
                                val fontId = parser.getAttributeValue(null, "fontId")?.toIntOrNull() ?: 0
                                val fillId = parser.getAttributeValue(null, "fillId")?.toIntOrNull() ?: 0
                                val borderId = parser.getAttributeValue(null, "borderId")?.toIntOrNull() ?: 0

                                val font = fonts.getOrNull(fontId) ?: CellFont()
                                val fill = fills.getOrNull(fillId) ?: CellFill()
                                val border = borders.getOrNull(borderId) ?: CellBorders()
                                val formatCode = numFmts[numFmtId]

                                sink.add(
                                    CellStyle(
                                        id = sink.size,
                                        numFmtId = numFmtId,
                                        formatCode = formatCode,
                                        font = font,
                                        fill = fill,
                                        borders = border
                                    )
                                )
                            }
                        }
                        "alignment" -> {
                            if (inCellXfs && sink.isNotEmpty()) {
                                val lastIdx = sink.size - 1
                                val hAlignStr = parser.getAttributeValue(null, "horizontal")
                                val vAlignStr = parser.getAttributeValue(null, "vertical")
                                val wrap = parser.getAttributeValue(null, "wrapText")
                                val indentStr = parser.getAttributeValue(null, "indent")

                                val hAlign = when (hAlignStr?.lowercase()) {
                                    "left" -> CellHorizontalAlignment.LEFT
                                    "center" -> CellHorizontalAlignment.CENTER
                                    "right" -> CellHorizontalAlignment.RIGHT
                                    "justify" -> CellHorizontalAlignment.JUSTIFY
                                    else -> CellHorizontalAlignment.GENERAL
                                }
                                val vAlign = when (vAlignStr?.lowercase()) {
                                    "top" -> CellVerticalAlignment.TOP
                                    "bottom" -> CellVerticalAlignment.BOTTOM
                                    else -> CellVerticalAlignment.CENTER
                                }

                                sink[lastIdx] = sink[lastIdx].copy(
                                    horizontalAlign = hAlign,
                                    verticalAlign = vAlign,
                                    wrapText = wrap == "1" || wrap.equals("true", ignoreCase = true),
                                    indent = indentStr?.toIntOrNull() ?: 0
                                )
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (name) {
                        "fonts" -> inFonts = false
                        "font" -> if (inFonts && fonts.size < 10_000) fonts.add(curFont)
                        "fills" -> inFills = false
                        "fill" -> if (inFills && fills.size < 10_000) fills.add(curFill)
                        "borders" -> inBorders = false
                        "border" -> if (inBorders && borders.size < 10_000) borders.add(curBorders)
                        "cellXfs" -> inCellXfs = false
                    }
                }
            }
            eventType = parser.next()
        }

        if (sink.isEmpty()) {
            sink.add(CellStyle())
        }
    }

    private fun parseColor(parser: XmlPullParser): Int? {
        val rgb = parser.getAttributeValue(null, "rgb")
        if (!rgb.isNullOrBlank()) {
            return try {
                if (rgb.length == 8) {
                    rgb.toLong(16).toInt()
                } else if (rgb.length == 6) {
                    (0xFF000000L or rgb.toLong(16)).toInt()
                } else null
            } catch (_: Exception) {
                null
            }
        }
        val theme = parser.getAttributeValue(null, "theme")?.toIntOrNull()
        if (theme != null && theme in STANDARD_THEME_COLORS.indices) {
            return STANDARD_THEME_COLORS[theme]
        }
        return null
    }

    private fun parseBorder(parser: XmlPullParser): CellBorder {
        val styleStr = parser.getAttributeValue(null, "style")
        val style = when (styleStr?.lowercase()) {
            "thin" -> BorderStyle.THIN
            "medium" -> BorderStyle.MEDIUM
            "thick" -> BorderStyle.THICK
            "dashed" -> BorderStyle.DASHED
            "dotted" -> BorderStyle.DOTTED
            "double" -> BorderStyle.DOUBLE
            else -> BorderStyle.NONE
        }
        return CellBorder(style = style)
    }

    private fun parseWorksheetXml(
        stream: InputStream,
        sheetName: String,
        isHidden: Boolean,
        sharedStrings: List<String>,
        styles: List<CellStyle>,
        date1904: Boolean
    ): SpreadsheetSheetModel {
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")

        val sparseRows = mutableMapOf<Int, MutableMap<Int, SpreadsheetCell>>()
        val columns = mutableMapOf<Int, ColumnPr>()
        val rowsMeta = mutableMapOf<Int, RowPr>()
        val mergedRanges = mutableListOf<CellRange>()

        var frozenRows = 0
        var frozenCols = 0
        var showGridLines = true
        var tabColor: Int? = null

        var currentRowIdx = 0
        var currentColIdx = 0
        var currentCellType: String? = null
        var currentCellStyleIdx = 0
        var inValue = false
        var inFormula = false
        var inInlineStr = false
        val cellValText = StringBuilder()
        val formulaText = StringBuilder()

        var maxColIndexEncountered = 0
        var maxRowIndexEncountered = 0
        var totalCellCount = 0

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (name) {
                        "sheetView" -> {
                            val gridLines = parser.getAttributeValue(null, "showGridLines")
                            if (gridLines != null) {
                                showGridLines = gridLines == "1" || gridLines.equals("true", ignoreCase = true)
                            }
                        }
                        "pane" -> {
                            val xSplit = parser.getAttributeValue(null, "xSplit")?.toIntOrNull() ?: 0
                            val ySplit = parser.getAttributeValue(null, "ySplit")?.toIntOrNull() ?: 0
                            val state = parser.getAttributeValue(null, "state")
                            if (state.equals("frozen", ignoreCase = true) || state == null) {
                                frozenCols = xSplit
                                frozenRows = ySplit
                            }
                        }
                        "tabColor" -> {
                            tabColor = parseColor(parser)
                        }
                        "col" -> {
                            val min = parser.getAttributeValue(null, "min")?.toIntOrNull() ?: 1
                            val max = parser.getAttributeValue(null, "max")?.toIntOrNull() ?: min
                            val width = parser.getAttributeValue(null, "width")?.toFloatOrNull()
                            val colHidden = parser.getAttributeValue(null, "hidden") == "1"
                            val startCol = (min - 1).coerceAtLeast(0)
                            val endCol = (max - 1).coerceAtMost(MAX_SHEET_COLS - 1)
                            if (startCol <= endCol) {
                                for (c in startCol..endCol) {
                                    columns[c] = ColumnPr(c, widthChars = width, isHidden = colHidden)
                                }
                            }
                        }
                        "row" -> {
                            val r = parser.getAttributeValue(null, "r")?.toIntOrNull()
                            currentRowIdx = if (r != null) r - 1 else currentRowIdx + 1
                            val ht = parser.getAttributeValue(null, "ht")?.toFloatOrNull()
                            val rowHidden = parser.getAttributeValue(null, "hidden") == "1"
                            if (currentRowIdx in 0 until MAX_SHEET_ROWS) {
                                rowsMeta[currentRowIdx] = RowPr(currentRowIdx, heightPt = ht, isHidden = rowHidden)
                                maxRowIndexEncountered = maxOf(maxRowIndexEncountered, currentRowIdx)
                            }
                        }
                        "c" -> {
                            val ref = parser.getAttributeValue(null, "r")
                            if (ref != null) {
                                val (cIdx, rIdx) = parseCellRef(ref)
                                if (rIdx != null) currentRowIdx = rIdx
                                if (cIdx != null) currentColIdx = cIdx
                            }
                            currentCellType = parser.getAttributeValue(null, "t")
                            currentCellStyleIdx = parser.getAttributeValue(null, "s")?.toIntOrNull() ?: 0
                            cellValText.setLength(0)
                            formulaText.setLength(0)
                        }
                        "v" -> inValue = true
                        "f" -> inFormula = true
                        "is" -> inInlineStr = true
                        "t" -> if (inInlineStr) inValue = true
                        "mergeCell" -> {
                            val ref = parser.getAttributeValue(null, "ref")
                            if (ref != null) {
                                val range = parseRangeRef(ref)
                                if (range != null && mergedRanges.size < 10_000) mergedRanges.add(range)
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValue) {
                        if (cellValText.length < MAX_CELL_TEXT_CHARS) cellValText.append(parser.text ?: "")
                    } else if (inFormula) {
                        if (formulaText.length < MAX_CELL_TEXT_CHARS) formulaText.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (name) {
                        "v", "t" -> inValue = false
                        "f" -> inFormula = false
                        "is" -> inInlineStr = false
                        "c" -> {
                            if (currentRowIdx < MAX_SHEET_ROWS && currentColIdx < MAX_SHEET_COLS) {
                                val raw = cellValText.toString().trim()
                                val formula = formulaText.toString().takeIf { it.isNotBlank() }
                                val style = styles.getOrNull(currentCellStyleIdx) ?: CellStyle()

                                val cellTypeEnum = when (currentCellType) {
                                    "s" -> CellType.STRING
                                    "b" -> CellType.BOOLEAN
                                    "e" -> CellType.ERROR
                                    "str" -> CellType.FORMULA_STRING
                                    "d" -> CellType.DATE
                                    else -> CellType.NUMBER
                                }

                                val resolvedRaw = if (currentCellType == "s") {
                                    val idx = raw.toIntOrNull() ?: -1
                                    if (idx in sharedStrings.indices) sharedStrings[idx] else raw
                                } else {
                                    raw
                                }

                                val formatResult = CellFormatter.format(
                                    rawValue = resolvedRaw,
                                    numFmtId = style.numFmtId,
                                    explicitCode = style.formatCode,
                                    date1904 = date1904,
                                    cellType = cellTypeEnum
                                )

                                val cell = SpreadsheetCell(
                                    rowIndex = currentRowIdx,
                                    colIndex = currentColIdx,
                                    rawValue = resolvedRaw,
                                    displayValue = formatResult.text,
                                    formula = formula,
                                    cellType = if (formatResult.isDate) CellType.DATE else cellTypeEnum,
                                    style = if (formatResult.textColorRgb != null) {
                                        style.copy(font = style.font.copy(colorRgb = formatResult.textColorRgb))
                                    } else {
                                        style
                                    }
                                )

                                val rowMap = sparseRows.getOrPut(currentRowIdx) { mutableMapOf() }
                                if (totalCellCount < MAX_SHEET_CELLS) {
                                    rowMap[currentColIdx] = cell
                                    totalCellCount++
                                }
                                maxColIndexEncountered = maxOf(maxColIndexEncountered, currentColIdx)
                            }
                            currentColIdx++
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return SpreadsheetSheetModel(
            name = sheetName,
            rowCount = (maxRowIndexEncountered + 1).coerceAtLeast(1),
            colCount = (maxColIndexEncountered + 1).coerceAtLeast(1),
            rows = sparseRows,
            mergedRanges = mergedRanges,
            columns = columns,
            rowsMeta = rowsMeta,
            view = SheetViewPr(
                frozenRows = frozenRows,
                frozenCols = frozenCols,
                showGridLines = showGridLines,
                tabColorRgb = tabColor,
                isHidden = isHidden
            )
        )
    }

    /**
     * Converts coordinate reference like "B14" to Pair(colIndex=1, rowIndex=13).
     */
    fun parseCellRef(ref: String): Pair<Int?, Int?> {
        var colPart = ""
        var rowPart = ""
        for (ch in ref) {
            if (ch.isLetter()) colPart += ch
            else if (ch.isDigit()) rowPart += ch
        }
        val col = if (colPart.isNotEmpty()) columnLetterToIndex(colPart) else null
        val row = rowPart.toIntOrNull()?.let { it - 1 }
        return col to row
    }

    /**
     * Converts a range reference like "A1:C5" into a CellRange.
     */
    fun parseRangeRef(ref: String): CellRange? {
        val parts = ref.split(':')
        if (parts.isEmpty()) return null
        val (firstCol, firstRow) = parseCellRef(parts[0])
        if (firstCol == null || firstRow == null) return null
        if (parts.size == 1) {
            return CellRange(firstRow, firstRow, firstCol, firstCol)
        }
        val (lastCol, lastRow) = parseCellRef(parts[1])
        return CellRange(
            firstRow = firstRow,
            lastRow = lastRow ?: firstRow,
            firstCol = firstCol,
            lastCol = lastCol ?: firstCol
        )
    }

    fun columnLetterToIndex(colStr: String): Int {
        var index = 0
        for (ch in colStr.uppercase()) {
            if (ch in 'A'..'Z') {
                index = index * 26 + (ch - 'A' + 1)
            }
        }
        return (index - 1).coerceAtLeast(0)
    }

    fun indexToColumnLetter(index: Int): String {
        var num = index + 1
        val sb = StringBuilder()
        while (num > 0) {
            val rem = (num - 1) % 26
            sb.append(('A'.code + rem).toChar())
            num = (num - 1) / 26
        }
        return sb.reverse().toString()
    }

    // =============================================================================================
    // 2. OpenDocument Spreadsheet (.ods) Parser
    // =============================================================================================

    fun parseOds(file: File): SpreadsheetWorkbookModel {
        val cumulativeBytes = java.util.concurrent.atomic.AtomicLong(0L)
        val sheets = mutableListOf<SpreadsheetSheetModel>()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("content.xml")
            if (entry != null) {
                runCatching {
                    zip.getInputStream(entry).use { stream ->
                        val bounded = DocumentFormatDetector.createSafeBoundedStream(stream, cumulativeCounter = cumulativeBytes)
                        sheets.addAll(parseOdsContentXml(bounded))
                    }
                }
            }
        }

        if (sheets.isEmpty()) {
            sheets.add(
                SpreadsheetSheetModel(
                    name = "Sheet 1",
                    rowCount = 1,
                    colCount = 1,
                    rows = mapOf(0 to mapOf(0 to SpreadsheetCell(0, 0, displayValue = "Empty ODS spreadsheet")))
                )
            )
        }

        return SpreadsheetWorkbookModel(title = file.name, sheets = sheets)
    }

    private fun getOdsAttribute(parser: XmlPullParser, localName: String): String? {
        val count = parser.attributeCount
        for (i in 0 until count) {
            val attr = parser.getAttributeName(i)
            if (attr == localName || attr.endsWith(":$localName")) {
                return parser.getAttributeValue(i)
            }
        }
        return parser.getAttributeValue(null, localName)
    }

    private fun parseOdsContentXml(stream: InputStream): List<SpreadsheetSheetModel> {
        val parser = createXmlPullParser()
        parser.setInput(stream, "UTF-8")

        val sheets = mutableListOf<SpreadsheetSheetModel>()
        var currentSheetName = "Sheet 1"
        var sparseRows = mutableMapOf<Int, MutableMap<Int, SpreadsheetCell>>()
        var mergedRanges = mutableListOf<CellRange>()
        var currentRowIdx = 0
        var currentColIdx = 0
        var maxCols = 0

        var inCell = false
        var cellType: String? = null
        var cellValue: String? = null
        var formula: String? = null
        var colsSpanned = 1
        var rowsSpanned = 1
        var repeatedCols = 1
        val cellText = StringBuilder()

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (name) {
                        "table" -> {
                            currentSheetName = getOdsAttribute(parser, "name") ?: "Sheet ${sheets.size + 1}"
                            sparseRows = mutableMapOf()
                            mergedRanges = mutableListOf()
                            currentRowIdx = 0
                            maxCols = 0
                        }
                        "table-row" -> {
                            currentColIdx = 0
                        }
                        "table-cell", "covered-table-cell" -> {
                            inCell = true
                            cellType = getOdsAttribute(parser, "value-type")
                            cellValue = getOdsAttribute(parser, "value")
                                ?: getOdsAttribute(parser, "date-value")
                                ?: getOdsAttribute(parser, "time-value")
                            formula = getOdsAttribute(parser, "formula")
                            colsSpanned = (getOdsAttribute(parser, "number-columns-spanned")?.toIntOrNull() ?: 1)
                                .coerceIn(1, MAX_SHEET_COLS)
                            rowsSpanned = (getOdsAttribute(parser, "number-rows-spanned")?.toIntOrNull() ?: 1)
                                .coerceIn(1, MAX_SHEET_ROWS)
                            repeatedCols = (getOdsAttribute(parser, "number-columns-repeated")?.toIntOrNull() ?: 1)
                                .coerceIn(1, MAX_REPEATED_CELLS)
                            cellText.setLength(0)
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inCell) {
                        cellText.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (name) {
                        "table-cell", "covered-table-cell" -> {
                            inCell = false
                            val displayText = cellText.toString().trim().ifBlank { cellValue ?: "" }

                            if ((displayText.isNotBlank() || formula != null) &&
                                currentRowIdx < MAX_SHEET_ROWS && currentColIdx < MAX_SHEET_COLS
                            ) {
                                val cell = SpreadsheetCell(
                                    rowIndex = currentRowIdx,
                                    colIndex = currentColIdx,
                                    rawValue = cellValue ?: displayText,
                                    displayValue = displayText,
                                    formula = formula,
                                    cellType = when (cellType?.lowercase()) {
                                        "float", "percentage", "currency" -> CellType.NUMBER
                                        "date", "time" -> CellType.DATE
                                        "boolean" -> CellType.BOOLEAN
                                        else -> CellType.STRING
                                    }
                                )
                                val rMap = sparseRows.getOrPut(currentRowIdx) { mutableMapOf() }
                                rMap[currentColIdx] = cell

                                if (colsSpanned > 1 || rowsSpanned > 1) {
                                    mergedRanges.add(
                                        CellRange(
                                            firstRow = currentRowIdx,
                                            lastRow = currentRowIdx + rowsSpanned - 1,
                                            firstCol = currentColIdx,
                                            lastCol = currentColIdx + colsSpanned - 1
                                        )
                                    )
                                }
                            }
                            currentColIdx += repeatedCols
                            maxCols = maxOf(maxCols, currentColIdx).coerceAtMost(MAX_SHEET_COLS)
                        }
                        "table-row" -> {
                            val repeatedRows = (parser.getAttributeValue(null, "number-rows-repeated")?.toIntOrNull() ?: 1)
                                .coerceIn(1, MAX_REPEATED_CELLS)
                            currentRowIdx = (currentRowIdx + repeatedRows).coerceAtMost(MAX_SHEET_ROWS)
                        }
                        "table" -> {
                            if (sparseRows.isNotEmpty()) {
                                sheets.add(
                                    SpreadsheetSheetModel(
                                        name = currentSheetName,
                                        rowCount = currentRowIdx.coerceAtLeast(1).coerceAtMost(MAX_SHEET_ROWS),
                                        colCount = maxCols.coerceAtLeast(1).coerceAtMost(MAX_SHEET_COLS),
                                        rows = sparseRows,
                                        mergedRanges = mergedRanges
                                    )
                                )
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        return sheets
    }

    // =============================================================================================
    // 3. Delimited Text (.csv, .tsv, semicolon, pipe) Parser
    // =============================================================================================

    fun parseDelimited(file: File, defaultDelimiter: Char = ','): SpreadsheetWorkbookModel {
        val delimiter = autoDetectDelimiter(file, defaultDelimiter)
        val sparseRows = mutableMapOf<Int, MutableMap<Int, SpreadsheetCell>>()
        var rowCount = 0
        var maxCols = 0

        detectEncodingAndCreateReader(file).use { br ->
            val rows = parseCsvRows(br, delimiter)
            for ((rIdx, row) in rows.withIndex()) {
                if (rIdx >= MAX_SHEET_ROWS) break
                val rowMap = mutableMapOf<Int, SpreadsheetCell>()
                for ((cIdx, cellVal) in row.withIndex()) {
                    if (cIdx >= MAX_SHEET_COLS) break
                    rowMap[cIdx] = SpreadsheetCell(
                        rowIndex = rIdx,
                        colIndex = cIdx,
                        rawValue = cellVal,
                        displayValue = cellVal,
                        cellType = CellType.STRING
                    )
                }
                sparseRows[rIdx] = rowMap
                maxCols = maxOf(maxCols, row.size)
                rowCount++
            }
        }

        val sheet = SpreadsheetSheetModel(
            name = file.nameWithoutExtension.ifBlank { "Sheet 1" },
            rowCount = rowCount.coerceAtLeast(1),
            colCount = maxCols.coerceAtLeast(1),
            rows = sparseRows
        )

        return SpreadsheetWorkbookModel(title = file.name, sheets = listOf(sheet))
    }

    private fun autoDetectDelimiter(file: File, defaultDelimiter: Char): Char {
        return try {
            file.bufferedReader().use { br ->
                val sampleBuf = CharArray(8192)
                val readChars = br.read(sampleBuf)
                if (readChars <= 0) return defaultDelimiter
                val sampleLines = String(sampleBuf, 0, readChars)
                    .lineSequence()
                    .take(10)
                    .filter { it.isNotBlank() }
                    .toList()
                if (sampleLines.isEmpty()) return defaultDelimiter

                val delimiters = listOf(',', '\t', ';', '|')
                val scores = delimiters.associateWith { delim ->
                    val counts = sampleLines.map { line -> countCharOutsideQuotes(line, delim) }
                    val firstCount = counts.firstOrNull() ?: 0
                    val isConsistent = firstCount > 0 && counts.all { it == firstCount }
                    if (isConsistent) firstCount * 10 else firstCount
                }
                scores.maxByOrNull { it.value }?.key ?: defaultDelimiter
            }
        } catch (_: Exception) {
            defaultDelimiter
        }
    }

    private fun countCharOutsideQuotes(line: String, target: Char): Int {
        var count = 0
        var inQuotes = false
        for (ch in line) {
            if (ch == '"') inQuotes = !inQuotes
            else if (!inQuotes && ch == target) count++
        }
        return count
    }

    private fun detectEncodingAndCreateReader(file: File): BufferedReader {
        val fis = file.inputStream()
        val bis = DocumentFormatDetector.createSafeBoundedStream(fis)

        // Inspect BOM
        bis.mark(4)
        val bom = ByteArray(4)
        val read = bis.read(bom)
        bis.reset()

        val charset = if (read >= 3 && bom[0] == 0xEF.toByte() && bom[1] == 0xBB.toByte() && bom[2] == 0xBF.toByte()) {
            bis.skip(3)
            Charsets.UTF_8
        } else if (read >= 2 && bom[0] == 0xFE.toByte() && bom[1] == 0xFF.toByte()) {
            bis.skip(2)
            Charsets.UTF_16BE
        } else if (read >= 2 && bom[0] == 0xFF.toByte() && bom[1] == 0xFE.toByte()) {
            bis.skip(2)
            Charsets.UTF_16LE
        } else {
            Charsets.UTF_8
        }

        return BufferedReader(InputStreamReader(bis, charset))
    }

    /**
     * RFC 4180 compliant CSV state machine supporting multiline quoted strings and escaped quotes ("").
     */
    private fun parseCsvRows(reader: BufferedReader, delimiter: Char): List<List<String>> {
        val maxFieldChars = 65_536
        val result = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false

        var intChar = reader.read()
        while (intChar != -1 && result.size < MAX_SHEET_ROWS) {
            val ch = intChar.toChar()

            if (ch == '"') {
                if (inQuotes) {
                    reader.mark(1)
                    val nextChar = reader.read()
                    if (nextChar != -1 && nextChar.toChar() == '"') {
                        // Escaped quote "" -> single quote
                        if (currentField.length < maxFieldChars) currentField.append('"')
                    } else {
                        reader.reset()
                        inQuotes = false
                    }
                } else {
                    inQuotes = true
                }
            } else if (ch == delimiter && !inQuotes) {
                if (currentRow.size < MAX_SHEET_COLS) {
                    currentRow.add(currentField.toString())
                }
                currentField.setLength(0)
            } else if ((ch == '\r' || ch == '\n') && !inQuotes) {
                if (ch == '\r') {
                    reader.mark(1)
                    val nextChar = reader.read()
                    if (nextChar != -1 && nextChar.toChar() != '\n') {
                        reader.reset()
                    }
                }
                if (currentRow.size < MAX_SHEET_COLS) {
                    currentRow.add(currentField.toString())
                }
                currentField.setLength(0)
                result.add(currentRow)
                currentRow = mutableListOf()
            } else {
                if (currentField.length < maxFieldChars) currentField.append(ch)
            }

            intChar = reader.read()
        }

        if (result.size < MAX_SHEET_ROWS && (currentField.isNotEmpty() || currentRow.isNotEmpty())) {
            if (currentRow.size < MAX_SHEET_COLS) {
                currentRow.add(currentField.toString())
            }
            result.add(currentRow)
        }

        return result
    }
}
