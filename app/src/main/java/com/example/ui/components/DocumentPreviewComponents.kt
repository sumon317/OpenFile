package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.shadow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.core.apps.AppManagerEngine
import com.example.core.document.CellRange
import com.example.core.document.CbzDocument
import com.example.core.document.CbzPage
import com.example.core.document.DocBlock
import com.example.core.document.DocumentFormatDetector
import com.example.core.document.DocxDocument
import com.example.core.document.DocumentReaderEngine
import com.example.core.document.MarkdownDocument
import com.example.core.document.MarkdownInline
import com.example.core.document.MarkdownNode
import com.example.core.document.PptSlide
import com.example.core.document.PptxDocument
import com.example.core.document.SelectionStats
import com.example.core.document.SpreadsheetCell
import com.example.core.document.SpreadsheetDocument
import com.example.core.document.SpreadsheetParser
import com.example.core.document.SpreadsheetSheet
import com.example.core.document.SpreadsheetSheetModel
import com.example.core.document.SpreadsheetWorkbookModel
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Warning
import com.example.core.dictionary.DictionaryEngine
import com.example.core.document.DocumentOcrAndTextEngine
import com.example.core.document.PdfChapterItem
import com.example.core.document.PdfOutlineExtractor
import com.example.core.document.PdfReadingThemeStore
import com.example.core.document.PdfSmartDarkProcessor
import com.example.core.document.DocumentWordBox
import com.example.core.document.PageTextContent
import com.example.core.document.TextSearchMatch
import com.example.core.security.FilePasswordEngine
import com.example.core.security.WrongPasswordException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import java.io.File

// ---------------------------------------------------------------------------------------------
// Helper: Resolve local File or extract from ContentResolver
// ---------------------------------------------------------------------------------------------

fun resolveOrCacheLocalFile(file: FileReference, context: Context): File? {
    file.metadata["localBackingPath"]?.takeIf { it.isNotBlank() }?.let { path ->
        val clean = if (path.startsWith("file://", ignoreCase = true)) {
            Uri.parse(path).path ?: path.removePrefix("file://")
        } else path
        val f = File(clean)
        if (f.exists() && f.isFile) return f
    }
    if (file.providerType == ProviderType.LOCAL) {
        val clean = if (file.uriOrPath.startsWith("file://", ignoreCase = true)) {
            Uri.parse(file.uriOrPath).path ?: file.uriOrPath.removePrefix("file://")
        } else file.uriOrPath
        val f = File(clean)
        if (f.exists() && f.isFile) return f
    }
    if (file.providerType.isRemote && !file.uriOrPath.startsWith("content://", ignoreCase = true)) {
        return null
    }
    return try {
        val uri = Uri.parse(file.uriOrPath)
        val safeName = file.displayName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trimStart('.')
            .ifBlank { "document" }
            .take(80)
        val keyHash = "${file.uriOrPath}|${file.sizeBytes}|${file.lastModifiedEpochMs}".hashCode()
        val cacheFile = File(context.cacheDir, "preview_${keyHash}_$safeName")
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            return cacheFile
        }
        com.example.core.storage.AppCacheManager.prune(context.cacheDir)
        val maxPreviewCacheBytes = 256L * 1024L * 1024L
        var totalCopied = 0L
        val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            ?: runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.let { pfd ->
                    ParcelFileDescriptor.AutoCloseInputStream(pfd)
                }
            }.getOrNull()
        stream?.use { input ->
            cacheFile.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    totalCopied += read
                    if (totalCopied > maxPreviewCacheBytes) {
                        throw IllegalStateException("Preview file exceeds safe cache limit")
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
        if (cacheFile.exists() && cacheFile.length() > 0L) cacheFile else null
    } catch (_: Exception) {
        runCatching {
            val safeName = file.displayName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trimStart('.')
                .ifBlank { "document" }
                .take(80)
            val keyHash = "${file.uriOrPath}|${file.sizeBytes}|${file.lastModifiedEpochMs}".hashCode()
            File(context.cacheDir, "preview_${keyHash}_$safeName").delete()
        }
        null
    }
}

// =============================================================================================
// 1. DOCX & ODT Document Previewer
// =============================================================================================

@Composable
fun DocxDocumentPreview(
    file: FileReference,
    dictionaryEngine: DictionaryEngine? = null,
    isBarsVisible: Boolean = true,
    onToggleImmersive: (() -> Unit)? = null,
    showSearchBar: Boolean? = null,
    onShowSearchBarChange: ((Boolean) -> Unit)? = null,
    onSelectionActiveChange: ((Boolean) -> Unit)? = null,
    onReadingProgressChanged: ((currentPage: Int, totalPages: Int) -> Unit)? = null
) {
    DocxViewer(
        file = file,
        dictionaryEngine = dictionaryEngine,
        isBarsVisible = isBarsVisible,
        onToggleImmersive = onToggleImmersive,
        showSearchBar = showSearchBar,
        onShowSearchBarChange = onShowSearchBarChange,
        onSelectionActiveChange = onSelectionActiveChange,
        onReadingProgressChanged = onReadingProgressChanged
    )
}

// =============================================================================================
// 2. PPTX & ODP Presentation Previewer
// =============================================================================================

@Composable
fun PptxDocumentPreview(
    file: FileReference,
    dictionaryEngine: DictionaryEngine? = null,
    onSelectionActiveChange: ((Boolean) -> Unit)? = null
) {
    PresentationViewer(
        file = file,
        dictionaryEngine = dictionaryEngine,
        onSelectionActiveChange = onSelectionActiveChange
    )
}

// =============================================================================================
// 3. Spreadsheet (XLSX, ODS, CSV) Previewer
// =============================================================================================

@Composable
fun SpreadsheetPreview(file: FileReference) {
    val context = LocalContext.current
    var reloadTrigger by remember { mutableIntStateOf(0) }

    val docResult by produceState<Result<SpreadsheetWorkbookModel>?>(initialValue = null, key1 = file.uriOrPath, key2 = reloadTrigger) {
        value = withContext(Dispatchers.IO) {
            val localFile = resolveOrCacheLocalFile(file, context)
            if (localFile != null) {
                try {
                    Result.success(SpreadsheetParser.parse(localFile))
                } catch (e: Exception) {
                    Result.failure(e)
                }
            } else {
                Result.failure(IllegalStateException("File could not be opened."))
            }
        }
    }

    if (docResult == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(36.dp))
        }
        return
    }

    val result = docResult!!
    if (result.isFailure) {
        val error = result.exceptionOrNull()
        val isLegacy = error is UnsupportedOperationException
        val isPassword = error is SecurityException

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isPassword) Icons.Default.Lock else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (isPassword) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = when {
                            isPassword -> "Password Protected"
                            isLegacy -> "Legacy Format (.xls) Not Supported"
                            else -> "Could Not Preview Spreadsheet"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when {
                            isPassword -> "This spreadsheet is encrypted or password-protected and cannot be previewed."
                            isLegacy -> "Legacy binary Excel (.xls) files are not supported by the built-in desktop renderer. Please convert to .xlsx or .ods, or open in an external office app."
                            else -> error?.message ?: "An unexpected error occurred while parsing the spreadsheet."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val resolvedUri = resolveOrCacheLocalFile(file, context)?.let {
                                        AppManagerEngine.resolveShareableUri(context, it)
                                    } ?: file.uriOrPath.takeIf { it.startsWith("content://", ignoreCase = true) }?.let {
                                        Uri.parse(it)
                                    } ?: return@OutlinedButton
                                    AppManagerEngine.launchExternalOpenIntent(
                                        context = context,
                                        uri = resolvedUri,
                                        mimeType = file.mimeType.ifBlank { "application/vnd.ms-excel" },
                                        displayName = file.displayName,
                                        forceChooser = true,
                                        excludeSelf = true
                                    )
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open in External App")
                        }
                        if (!isLegacy && !isPassword) {
                            OutlinedButton(onClick = { reloadTrigger++ }) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }
        return
    }

    val workbook = result.getOrThrow()
    val visibleSheets = remember(workbook) {
        workbook.sheets.filter { !it.view.isHidden }.ifEmpty { workbook.sheets }
    }
    var selectedSheetIndex by remember { mutableIntStateOf(0) }
    val currentSheet = visibleSheets.getOrNull(selectedSheetIndex) ?: visibleSheets.first()

    var selectedCellCoords by remember { mutableStateOf<Pair<Int, Int>?>(0 to 0) }
    var selectedRange by remember { mutableStateOf<CellRange?>(null) }
    var inspectCellDialog by remember { mutableStateOf<SpreadsheetCell?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val activeCell = remember(currentSheet, selectedCellCoords) {
        selectedCellCoords?.let { (r, c) -> currentSheet.getCell(r, c) }
    }

    // Compute live selection statistics asynchronously
    var stats by remember { mutableStateOf<SelectionStats?>(null) }
    LaunchedEffect(currentSheet, selectedCellCoords, selectedRange) {
        withContext(Dispatchers.Default) {
            val cellsToStat = mutableListOf<SpreadsheetCell>()
            if (selectedRange != null) {
                val r = selectedRange!!
                val rowLimit = (r.lastRow - r.firstRow + 1).coerceAtMost(500)
                val colLimit = (r.lastCol - r.firstCol + 1).coerceAtMost(50)
                for (row in r.firstRow until (r.firstRow + rowLimit)) {
                    for (col in r.firstCol until (r.firstCol + colLimit)) {
                        currentSheet.getCell(row, col)?.let { cellsToStat.add(it) }
                    }
                }
            } else if (selectedCellCoords != null) {
                currentSheet.getCell(selectedCellCoords!!.first, selectedCellCoords!!.second)?.let {
                    cellsToStat.add(it)
                }
            }

            if (cellsToStat.isNotEmpty()) {
                val numbers = cellsToStat.mapNotNull { it.rawValue?.toDoubleOrNull() ?: it.displayValue.toDoubleOrNull() }
                val count = cellsToStat.size
                val numCount = numbers.size
                val sum = if (numCount > 0) numbers.sum() else null
                val avg = if (numCount > 0) sum!! / numCount else null
                val min = if (numCount > 0) numbers.minOrNull() else null
                val max = if (numCount > 0) numbers.maxOrNull() else null
                stats = SelectionStats(count, numCount, sum, avg, min, max)
            } else {
                stats = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("spreadsheet_preview")
    ) {
        // 1. Multiple Sheets Tab Row
        if (visibleSheets.size > 1) {
            ScrollableTabRow(
                selectedTabIndex = selectedSheetIndex.coerceIn(0, visibleSheets.size - 1),
                edgePadding = 12.dp
            ) {
                visibleSheets.forEachIndexed { index, sheet ->
                    Tab(
                        selected = selectedSheetIndex == index,
                        onClick = {
                            selectedSheetIndex = index
                            selectedCellCoords = 0 to 0
                            selectedRange = null
                        },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (sheet.view.tabColorRgb != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(Color(sheet.view.tabColorRgb), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(sheet.name, maxLines = 1)
                            }
                        }
                    )
                }
            }
        }

        // 2. Formula Bar & Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Document Format Indicator Badge
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Text(
                    text = file.extension.uppercase().ifBlank { "SHEET" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }

            // Formula / Cell Reference Box
            val cellCoordText = selectedCellCoords?.let { (r, c) ->
                "${SpreadsheetParser.indexToColumnLetter(c)}${r + 1}"
            } ?: "A1"

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .weight(1f)
                    .clickable { inspectCellDialog = activeCell ?: SpreadsheetCell(selectedCellCoords?.first ?: 0, selectedCellCoords?.second ?: 0) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = cellCoordText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "fx",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = activeCell?.formula?.let { "=$it" }
                            ?: activeCell?.displayValue?.ifBlank { activeCell.rawValue }
                            ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val screenConfig = LocalConfiguration.current
            val isSmallScreen = screenConfig.screenWidthDp < 360
            val searchInputWidth = if (isSmallScreen) 100.dp else 125.dp

            Spacer(modifier = Modifier.width(6.dp))

            // Search input
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Find...", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier
                    .width(searchInputWidth)
                    .height(44.dp)
            )

            // Copy Range Button (when range is selected)
            if (selectedRange != null) {
                val clipMgr = LocalClipboardManager.current
                IconButton(
                    onClick = {
                        val r = selectedRange!!
                        val tsv = buildString {
                            val rLimit = minOf(r.lastRow, r.firstRow + 500)
                            val cLimit = minOf(r.lastCol, r.firstCol + 100)
                            for (row in r.firstRow..rLimit) {
                                val rowValues = (r.firstCol..cLimit).map { col ->
                                    currentSheet.getCell(row, col)?.displayValue ?: ""
                                }
                                append(rowValues.joinToString("\t")).append("\n")
                            }
                        }
                        clipMgr.setText(AnnotatedString(tsv.trimEnd()))
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy Selected Range",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 3. High-Performance Virtualized Canvas Grid
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            SpreadsheetCanvasGrid(
                sheet = currentSheet,
                selectedCell = selectedCellCoords,
                selectedRange = selectedRange,
                searchQuery = searchQuery,
                onCellClick = { row, col, _ ->
                    selectedCellCoords = row to col
                    selectedRange = null
                },
                onRangeSelected = { range ->
                    selectedRange = range
                }
            )
        }

        // 4. Quick Statistics Bar
        if (stats != null && stats!!.numericCount > 0) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Count: ${stats!!.totalCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (stats!!.sum != null) {
                        Text(
                            text = "Sum: ${String.format(java.util.Locale.US, "%,.2f", stats!!.sum)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (stats!!.average != null) {
                        Text(
                            text = "Average: ${String.format(java.util.Locale.US, "%,.2f", stats!!.average)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (stats!!.min != null && stats!!.max != null && stats!!.numericCount > 1) {
                        Text(
                            text = "Min: ${String.format(java.util.Locale.US, "%,.2f", stats!!.min)} | Max: ${String.format(java.util.Locale.US, "%,.2f", stats!!.max)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // Cell Inspection & Copy Dialog
    if (inspectCellDialog != null) {
        val cell = inspectCellDialog!!
        val clipMgr = LocalClipboardManager.current
        val coordText = "${SpreadsheetParser.indexToColumnLetter(cell.colIndex)}${cell.rowIndex + 1}"

        AlertDialog(
            onDismissRequest = { inspectCellDialog = null },
            title = { Text("Cell $coordText") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!cell.formula.isNullOrBlank()) {
                        Text("Formula:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        SelectionContainer {
                            Text("=${cell.formula}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        HorizontalDivider()
                    }
                    Text("Display Value:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    SelectionContainer {
                        Text(cell.displayValue.ifBlank { "(empty)" }, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!cell.rawValue.isNullOrBlank() && cell.rawValue != cell.displayValue) {
                        HorizontalDivider()
                        Text("Raw Value:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SelectionContainer {
                            Text(cell.rawValue, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val toCopy = cell.formula?.let { "=$it" } ?: cell.displayValue.ifBlank { cell.rawValue ?: "" }
                    clipMgr.setText(AnnotatedString(toCopy))
                    inspectCellDialog = null
                }) {
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectCellDialog = null }) {
                    Text("Close")
                }
            }
        )
    }
}

// =============================================================================================
// 4. Comic Book Reader (CBZ, CBR) Previewer
// =============================================================================================

@Composable
fun CbzComicPreview(
    file: FileReference,
    onToggleImmersive: (() -> Unit)? = null,
    onSwipeDownDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val cbzState by produceState<CbzDocument?>(initialValue = null, key1 = file.uriOrPath) {
        value = withContext(Dispatchers.IO) {
            val localFile = resolveOrCacheLocalFile(file, context)
            if (localFile != null) {
                DocumentReaderEngine.readCbz(localFile)
            } else null
        }
    }

    if (cbzState == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(36.dp))
        }
        return
    }

    val cbz = cbzState!!
    if (cbz.pages.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No comic images found inside archive.", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    val pagerState = rememberPagerState(initialPage = 0) { cbz.pages.size }
    val coroutineScope = rememberCoroutineScope()
    var isCurrentPageZoomed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("cbz_comic_preview")
    ) {
        HorizontalPager(
            state = pagerState,
            key = { cbz.pages[it].entryName },
            userScrollEnabled = !isCurrentPageZoomed,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { pageIdx ->
            val page = cbz.pages[pageIdx]
            val pageFileState by produceState<File?>(initialValue = null, key1 = page.entryName) {
                value = withContext(Dispatchers.IO) {
                    val localArchive = resolveOrCacheLocalFile(file, context)
                    if (localArchive != null) {
                        DocumentReaderEngine.extractCbzPage(localArchive, page, context.cacheDir)
                    } else null
                }
            }

            if (pageFileState != null) {
                ZoomableComicImage(
                    imageFile = pageFileState!!,
                    onZoomChanged = { isZoomed ->
                        if (pagerState.currentPage == pageIdx) {
                            isCurrentPageZoomed = isZoomed
                        }
                    },
                    onSingleTap = onToggleImmersive,
                    onSwipeDownDismiss = onSwipeDownDismiss
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(36.dp))
                }
            }
        }

        // Top Page Badge (e.g. Page 1 of 40)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
        ) {
            Text(
                text = "Page ${pagerState.currentPage + 1} / ${cbz.pages.size}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        // Left Navigation Button
        if (pagerState.currentPage > 0) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .size(44.dp)
            ) {
                IconButton(
                    onClick = {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                        }
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous Page",
                        tint = Color.White
                    )
                }
            }
        }

        // Right Navigation Button
        if (pagerState.currentPage < cbz.pages.size - 1) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp)
                    .size(44.dp)
            ) {
                IconButton(
                    onClick = {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next Page",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomableComicImage(
    imageFile: File,
    onZoomChanged: (Boolean) -> Unit,
    onSingleTap: (() -> Unit)? = null,
    onSwipeDownDismiss: (() -> Unit)? = null
) {
    var scale by remember(imageFile) { mutableFloatStateOf(1f) }
    var offsetX by remember(imageFile) { mutableFloatStateOf(0f) }
    var offsetY by remember(imageFile) { mutableFloatStateOf(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val latestDismiss by rememberUpdatedState(onSwipeDownDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(imageFile, onSingleTap) {
                detectTapGestures(
                    onTap = { onSingleTap?.invoke() },
                    onDoubleTap = { tapOffset ->
                        if (scale > 1.05f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                            onZoomChanged(false)
                        } else {
                            val newScale = 2.5f
                            val cx = tapOffset.x - size.width / 2f
                            val cy = tapOffset.y - size.height / 2f
                            val maxOffsetX = (size.width.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                            val maxOffsetY = (size.height.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                            scale = newScale
                            offsetX = (cx * (1f - newScale)).coerceIn(-maxOffsetX, maxOffsetX)
                            offsetY = (cy * (1f - newScale)).coerceIn(-maxOffsetY, maxOffsetY)
                            onZoomChanged(true)
                        }
                    }
                )
            }
            .pointerInput(imageFile, dismissThresholdPx) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var swipeDy = 0f
                    var swipeDx = 0f
                    var dismissed = false
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }

                        if (scale > 1.05f) {
                            val oldScale = scale
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                            scale = newScale
                            if (newScale > 1.05f) {
                                val scaleRatio = newScale / oldScale
                                val cx = if (centroid != Offset.Unspecified) centroid.x - size.width / 2f else 0f
                                val cy = if (centroid != Offset.Unspecified) centroid.y - size.height / 2f else 0f
                                val maxOffsetX = (size.width.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                val maxOffsetY = (size.height.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                offsetX = (offsetX * scaleRatio + cx * (1f - scaleRatio) + panChange.x)
                                    .coerceIn(-maxOffsetX, maxOffsetX)
                                offsetY = (offsetY * scaleRatio + cy * (1f - scaleRatio) + panChange.y)
                                    .coerceIn(-maxOffsetY, maxOffsetY)
                                onZoomChanged(true)
                            } else {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                                onZoomChanged(false)
                            }
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        } else {
                            if (pointerCount >= 2) {
                                val oldScale = scale
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                                if (newScale > 1.05f) {
                                    scale = newScale
                                    val scaleRatio = newScale / oldScale
                                    val cx = if (centroid != Offset.Unspecified) centroid.x - size.width / 2f else 0f
                                    val cy = if (centroid != Offset.Unspecified) centroid.y - size.height / 2f else 0f
                                    val maxOffsetX = (size.width.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                    val maxOffsetY = (size.height.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                    offsetX = (offsetX * scaleRatio + cx * (1f - scaleRatio) + panChange.x)
                                        .coerceIn(-maxOffsetX, maxOffsetX)
                                    offsetY = (offsetY * scaleRatio + cy * (1f - scaleRatio) + panChange.y)
                                        .coerceIn(-maxOffsetY, maxOffsetY)
                                    onZoomChanged(true)
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            } else if (pointerCount == 1 && latestDismiss != null && !dismissed) {
                                val delta = event.calculatePan()
                                swipeDx += delta.x
                                swipeDy += delta.y
                                if (swipeDy > dismissThresholdPx &&
                                    kotlin.math.abs(swipeDy) > kotlin.math.abs(swipeDx) * 1.4f
                                ) {
                                    dismissed = true
                                    event.changes.forEach { it.consume() }
                                    latestDismiss?.invoke()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = imageFile,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
        )
    }
}

// =============================================================================================
// 5. Markdown Previewer & Editor
// =============================================================================================

@Composable
fun MarkdownDocumentPreview(
    file: FileReference,
    onSaveText: ((FileReference, String) -> Unit)? = null,
    dictionaryEngine: DictionaryEngine? = null,
    showSearchBar: Boolean = false,
    onShowSearchBarChange: (Boolean) -> Unit = {},
    isEditing: Boolean = false,
    onEditingChange: (Boolean) -> Unit = {},
    onCanEditChange: (Boolean) -> Unit = {},
    saveTriggerNonce: Int = 0,
    cancelTriggerNonce: Int = 0,
    onSelectionActiveChange: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    var rawText by remember(file) { mutableStateOf("") }
    var editText by remember(file) { mutableStateOf("") }
    var canEditFile by remember(file) { mutableStateOf(false) }
    var searchQuery by remember(file) { mutableStateOf("") }
    var selectedLookupText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(canEditFile, onSaveText) {
        onCanEditChange(canEditFile && onSaveText != null)
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            editText = rawText
        }
    }

    LaunchedEffect(saveTriggerNonce) {
        if (saveTriggerNonce > 0 && canEditFile && onSaveText != null) {
            rawText = editText
            onSaveText(file, editText)
            onEditingChange(false)
        }
    }

    LaunchedEffect(cancelTriggerNonce) {
        if (cancelTriggerNonce > 0) {
            editText = rawText
        }
    }

    LaunchedEffect(file) {
        withContext(Dispatchers.IO) {
            val localFile = resolveOrCacheLocalFile(file, context)
            val maxBytes = 2 * 1024 * 1024
            val content = if (localFile != null && localFile.exists()) {
                runCatching {
                    val truncated = localFile.length() > maxBytes
                    val text = localFile.inputStream().use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var total = 0
                        while (total < maxBytes) {
                            val toRead = minOf(buf.size, maxBytes - total)
                            val n = input.read(buf, 0, toRead)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            total += n
                        }
                        out.toString("UTF-8")
                    }
                    if (truncated) "$text\n\n---\n*(Preview truncated at 2 MB for memory safety)*" else text
                }.getOrDefault("")
            } else {
                ""
            }
            rawText = content
            editText = content
            canEditFile = resolveLocalBackingFile(file) != null
        }
    }

    val markdownDoc = remember(rawText) {
        DocumentReaderEngine.parseMarkdown(rawText, file.displayName)
    }

    val displayedNodes = remember(markdownDoc.nodes, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            markdownDoc.nodes
        } else {
            markdownDoc.nodes.filter { node ->
                when (node) {
                    is MarkdownNode.Header -> node.text.contains(q, ignoreCase = true) ||
                        node.inlines.any { it.text.contains(q, ignoreCase = true) }
                    is MarkdownNode.Paragraph -> node.inlines.any { it.text.contains(q, ignoreCase = true) }
                    is MarkdownNode.CodeBlock -> node.code.contains(q, ignoreCase = true)
                    is MarkdownNode.Blockquote -> node.text.contains(q, ignoreCase = true) ||
                        node.inlines.any { it.text.contains(q, ignoreCase = true) }
                    is MarkdownNode.ChecklistItem -> node.text.contains(q, ignoreCase = true) ||
                        node.inlines.any { it.text.contains(q, ignoreCase = true) }
                    is MarkdownNode.ListItem -> node.text.contains(q, ignoreCase = true) ||
                        node.inlines.any { it.text.contains(q, ignoreCase = true) }
                    is MarkdownNode.Table -> node.headers.any { it.contains(q, ignoreCase = true) } ||
                        node.rows.any { row -> row.any { it.contains(q, ignoreCase = true) } }
                    is MarkdownNode.Image -> node.alt.contains(q, ignoreCase = true)
                    MarkdownNode.HorizontalRule -> false
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("markdown_document_preview")
    ) {
        if (showSearchBar && !isEditing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search in Markdown...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (searchQuery.isNotBlank()) {
                    Text(
                        text = "${displayedNodes.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = {
                    searchQuery = ""
                    onShowSearchBarChange(false)
                }) {
                    Icon(Icons.Filled.Close, contentDescription = "Close search")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        if (isEditing) {
            OutlinedTextField(
                value = editText,
                onValueChange = { editText = it },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .testTag("markdown_editor_field"),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            )
        } else {
            WordLookupTextToolbarProvider(
                onLookupSelectedText = { text -> selectedLookupText = text },
                onSearchInDocument = { q ->
                    searchQuery = q
                    onShowSearchBarChange(true)
                },
                onSelectionActiveChange = onSelectionActiveChange,
                modifier = Modifier.weight(1f)
            ) {
                SelectionContainer {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(
                            items = displayedNodes,
                            key = { index, _ -> index },
                            contentType = { _, node -> node::class.java.simpleName }
                        ) { _, node ->
                        when (node) {
                            is MarkdownNode.Header -> {
                                val (fontSize, weight) = when (node.level) {
                                    1 -> 24.sp to FontWeight.Bold
                                    2 -> 20.sp to FontWeight.Bold
                                    3 -> 18.sp to FontWeight.SemiBold
                                    4 -> 16.sp to FontWeight.SemiBold
                                    else -> 15.sp to FontWeight.Medium
                                }
                                MarkdownInlinesText(
                                    inlines = node.inlines.ifEmpty { listOf(MarkdownInline(node.text, isBold = true)) },
                                    style = MaterialTheme.typography.titleLarge.copy(fontSize = fontSize, fontWeight = weight),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = weight,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                                )
                            }
                            is MarkdownNode.CodeBlock -> {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val clipMgr = LocalClipboardManager.current
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        if (node.language.isNotBlank()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = node.language,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                IconButton(
                                                    onClick = { clipMgr.setText(AnnotatedString(node.code)) },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy code", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                        }
                                        Text(
                                            text = node.code,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                            is MarkdownNode.Blockquote -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(24.dp)
                                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    MarkdownInlinesText(
                                        inlines = node.inlines.ifEmpty { listOf(MarkdownInline(node.text, isItalic = true)) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = FontStyle.Italic
                                    )
                                }
                            }
                            is MarkdownNode.ChecklistItem -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = if (node.isChecked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (node.isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    MarkdownInlinesText(
                                        inlines = node.inlines.ifEmpty { listOf(MarkdownInline(node.text, isStrikethrough = node.isChecked)) },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            is MarkdownNode.ListItem -> {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.padding(start = (8 + node.level * 16).dp, top = 2.dp, bottom = 2.dp)
                                ) {
                                    Text(
                                        text = if (node.isOrdered) "${node.orderNumber}. " else "• ",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    MarkdownInlinesText(
                                        inlines = node.inlines.ifEmpty { listOf(MarkdownInline(node.text)) },
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            is MarkdownNode.HorizontalRule -> {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                            is MarkdownNode.Table -> {
                                MarkdownTableView(node)
                            }
                            is MarkdownNode.Image -> {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        val safeImageUrl = node.url.takeIf {
                                            DocumentFormatDetector.isSafeExternalLinkUrl(it) &&
                                                (it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true))
                                        }
                                        if (safeImageUrl != null) {
                                        AsyncImage(
                                            model = safeImageUrl,
                                            contentDescription = node.alt,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 300.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Fit
                                        )
                                        }
                                        if (node.alt.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = node.alt,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            is MarkdownNode.Paragraph -> {
                                MarkdownInlinesText(
                                    inlines = node.inlines,
                                    style = MaterialTheme.typography.bodyMedium,
                                    lineHeight = 22.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (selectedLookupText != null && dictionaryEngine != null) {
        WordActionPopupSheet(
            selectedText = selectedLookupText!!,
            dictionaryEngine = dictionaryEngine,
            onDismiss = { selectedLookupText = null },
            onSearchInDocument = { q ->
                selectedLookupText = null
                searchQuery = q
                onShowSearchBarChange(true)
            }
        )
    }
}

@Composable
fun MarkdownInlinesText(
    inlines: List<MarkdownInline>,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    fontStyle: FontStyle? = null
) {
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val linkColor = MaterialTheme.colorScheme.primary
    val highlightColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
    val uriHandler = LocalUriHandler.current

    val annotated = remember(inlines, codeBackground, codeTextColor, linkColor, highlightColor) {
        buildAnnotatedString {
            inlines.forEach { inline ->
                val spanStyle = SpanStyle(
                    fontWeight = if (inline.isBold) FontWeight.Bold else (fontWeight ?: FontWeight.Normal),
                    fontStyle = if (inline.isItalic) FontStyle.Italic else (fontStyle ?: FontStyle.Normal),
                    fontFamily = if (inline.isCode) FontFamily.Monospace else FontFamily.Default,
                    background = when {
                        inline.isCode -> codeBackground
                        inline.isHighlight -> highlightColor
                        else -> Color.Transparent
                    },
                    color = when {
                        inline.linkUrl != null -> linkColor
                        inline.isCode -> codeTextColor
                        color != Color.Unspecified -> color
                        else -> Color.Unspecified
                    },
                    textDecoration = when {
                        inline.isStrikethrough && (inline.isUnderline || inline.linkUrl != null) ->
                            TextDecoration.combine(listOf(TextDecoration.LineThrough, TextDecoration.Underline))
                        inline.isStrikethrough -> TextDecoration.LineThrough
                        inline.isUnderline || inline.linkUrl != null -> TextDecoration.Underline
                        else -> TextDecoration.None
                    }
                )

                val start = length
                append(inline.text)
                val end = length
                addStyle(spanStyle, start, end)

                if (inline.linkUrl != null) {
                    addLink(
                        LinkAnnotation.Url(
                            url = inline.linkUrl,
                            linkInteractionListener = {
                                if (DocumentFormatDetector.isSafeExternalLinkUrl(inline.linkUrl)) {
                                    runCatching { uriHandler.openUri(inline.linkUrl.trim()) }
                                }
                            }
                        ),
                        start,
                        end
                    )
                }
            }
        }
    }

    Text(
        text = annotated,
        style = style,
        lineHeight = lineHeight,
        modifier = modifier
    )
}

@Composable
private fun MarkdownTableView(table: MarkdownNode.Table) {
    val scrollState = rememberScrollState()
    val maxCols = remember(table) {
        maxOf(table.headers.size, table.rows.maxOfOrNull { it.size } ?: 0)
    }
    val colWidthsDp = remember(table, maxCols) {
        List(maxCols) { colIdx ->
            val headerLen = table.headers.getOrNull(colIdx)?.length ?: 0
            val maxBodyLen = table.rows.maxOfOrNull { row ->
                row.getOrNull(colIdx)?.length ?: 0
            } ?: 0
            val maxChars = maxOf(headerLen, maxBodyLen)
            (maxChars * 7.5f + 24f).coerceIn(88f, 240f)
        }
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(6.dp)
        ) {
            // Headers
            if (table.headers.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .height(IntrinsicSize.Min)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    for (colIdx in 0 until maxCols) {
                        val header = table.headers.getOrNull(colIdx).orEmpty()
                        val cellInlines = table.headerInlines.getOrNull(colIdx)
                            ?: listOf(MarkdownInline(header, isBold = true))
                        Box(
                            modifier = Modifier
                                .width(colWidthsDp.getOrElse(colIdx) { 120f }.dp)
                                .fillMaxHeight()
                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            MarkdownInlinesText(
                                inlines = cellInlines,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
            // Rows
            table.rows.forEachIndexed { rowIdx, row ->
                val rowInlinesList = table.rowInlines.getOrNull(rowIdx)
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    for (colIdx in 0 until maxCols) {
                        val cell = row.getOrNull(colIdx).orEmpty()
                        val cellInlines = rowInlinesList?.getOrNull(colIdx)
                            ?: listOf(MarkdownInline(cell))
                        Box(
                            modifier = Modifier
                                .width(colWidthsDp.getOrElse(colIdx) { 120f }.dp)
                                .fillMaxHeight()
                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            MarkdownInlinesText(
                                inlines = cellInlines,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================================
// 6. High-Performance Multi-Page PDF Viewer (60/120fps Zero-Jank Architecture)
// =============================================================================================

data class PdfPageDimension(val width: Int, val height: Int) {
    val aspectRatio: Float
        get() = if (height > 0) (width.toFloat() / height.toFloat()).coerceIn(0.2f, 5.0f) else (1f / 1.414f)
}

enum class PdfReadingTheme(val label: String) {
    DAY("Day"),
    NIGHT("Night"),
    SEPIA("Warm"),
    SMART_DARK("Smart Dark")
}

private val NightInvertColorMatrix = ColorMatrix(floatArrayOf(
    -1f,  0f,  0f, 0f, 255f,
     0f, -1f,  0f, 0f, 255f,
     0f,  0f, -1f, 0f, 255f,
     0f,  0f,  0f, 1f,   0f
))

// Gentle warm paper tint: lowers blue light without desaturating colors or clipping white.
// Maps pure white (#FFFFFF) -> cozy cream paper (#F5E6C7) while keeping text crisp.
private val SepiaColorMatrix = ColorMatrix(floatArrayOf(
    0.96f, 0f,    0f,    0f, 0f,
    0f,    0.90f, 0f,    0f, 0f,
    0f,    0f,    0.78f, 0f, 0f,
    0f,    0f,    0f,    1f, 0f
))

object PdfPageCache {
    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
    private val cacheSizeKb = (maxMemoryKb / 5).coerceAtLeast(16 * 1024)

    private val lruCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return (bitmap.byteCount / 1024).coerceAtLeast(1)
        }
    }

    fun get(key: String): Bitmap? = synchronized(this) {
        val bmp = lruCache.get(key)
        if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun put(key: String, bitmap: Bitmap) = synchronized(this) {
        if (!bitmap.isRecycled) {
            lruCache.put(key, bitmap)
        }
    }

    fun evictFile(fileKey: String) = synchronized(this) {
        val prefix = "$fileKey::"
        val snapshot = lruCache.snapshot()
        for (k in snapshot.keys) {
            if (k == fileKey || k.startsWith(prefix)) {
                lruCache.remove(k)
            }
        }
    }

    fun clear() = synchronized(this) {
        lruCache.evictAll()
    }
}

internal object PdfReadingPositionMemory {
    private val cache = object : LruCache<String, Int>(64) {}

    fun get(key: String): Int = synchronized(this) { cache.get(key) ?: 0 }

    fun put(key: String, pageIndex: Int) = synchronized(this) {
        if (pageIndex >= 0) cache.put(key, pageIndex)
    }
}

class PdfPasswordRequiredException(
    val localPdfFile: File?
) : SecurityException("Password-protected PDF requires a password to open.")

class PdfDocumentSession(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    val pageDimensions: List<PdfPageDimension>,
    val sessionKey: String,
    val backingPdfFile: File? = null,
    private val tempDecryptedFileToDelete: File? = null
) : AutoCloseable {
    val pageCount: Int get() = pageDimensions.size
    private val renderMutex = Mutex()
    private val isClosed = AtomicBoolean(false)
    private val isNativeClosed = AtomicBoolean(false)
    private val resolvedDimensions = mutableStateMapOf<Int, PdfPageDimension>()

    fun dimensionFor(pageIndex: Int): PdfPageDimension {
        return resolvedDimensions[pageIndex] ?: pageDimensions.getOrElse(pageIndex) { PdfPageDimension(595, 842) }
    }

    private fun closeNativeResources() {
        if (isNativeClosed.compareAndSet(false, true)) {
            runCatching { renderer.close() }
            runCatching { descriptor.close() }
            runCatching { tempDecryptedFileToDelete?.delete() }
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        if (isClosed.get() || pageIndex !in 0 until pageCount) return@withContext null
        val cacheKey = "$sessionKey::$pageIndex::$targetWidthPx"
        PdfPageCache.get(cacheKey)?.let { return@withContext it }

        renderMutex.withLock {
            if (isClosed.get()) {
                closeNativeResources()
                return@withLock null
            }
            PdfPageCache.get(cacheKey)?.let { return@withLock it }
            try {
                renderer.openPage(pageIndex).use { page ->
                    val actualDim = PdfPageDimension(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1))
                    if (resolvedDimensions[pageIndex] != actualDim) {
                        resolvedDimensions[pageIndex] = actualDim
                    }
                    val clampedW = targetWidthPx.coerceIn(64, 2400)
                    val rawH = (clampedW / actualDim.aspectRatio).toInt().coerceIn(100, 4096)
                    val maxPixels = 4_000_000L
                    val scale = if (clampedW.toLong() * rawH.toLong() > maxPixels) {
                        kotlin.math.sqrt(maxPixels.toDouble() / (clampedW.toDouble() * rawH.toDouble()))
                    } else 1.0
                    val finalW = (clampedW * scale).toInt().coerceAtLeast(64)
                    val finalH = (rawH * scale).toInt().coerceAtLeast(64)
                    val bmp = Bitmap.createBitmap(finalW, finalH, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    if (!isClosed.get()) {
                        PdfPageCache.put(cacheKey, bmp)
                        bmp
                    } else {
                        bmp.recycle()
                        null
                    }
                }
            } catch (_: Throwable) {
                null
            } finally {
                if (isClosed.get()) {
                    closeNativeResources()
                }
            }
        }
    }

    fun prefetchAdjacent(currentPage: Int, targetWidthPx: Int, scope: CoroutineScope) {
        if (isClosed.get()) return
        val candidates = listOf(currentPage + 1, currentPage - 1, currentPage + 2)
            .filter { it in 0 until pageCount }
        for (pageIdx in candidates) {
            if (isClosed.get()) break
            val cacheKey = "$sessionKey::$pageIdx::$targetWidthPx"
            if (PdfPageCache.get(cacheKey) == null) {
                scope.launch(Dispatchers.IO) {
                    if (!isClosed.get()) {
                        renderPage(pageIdx, targetWidthPx)
                    }
                }
            }
        }
    }

    override fun close() {
        isClosed.set(true)
        PdfPageCache.evictFile(sessionKey)
        if (renderMutex.tryLock()) {
            try {
                closeNativeResources()
            } finally {
                renderMutex.unlock()
            }
        }
        // If renderMutex is currently held by an in-flight renderPage, its finally block will close native resources safely.
    }

    companion object {
        private const val UPFRONT_DIMENSION_LIMIT = 60

        suspend fun open(
            file: FileReference,
            context: Context,
            password: String? = null
        ): Result<PdfDocumentSession> = withContext(Dispatchers.IO) {
            runCatching {
                if (file.providerType.isRemote && file.metadata["localBackingPath"].isNullOrBlank() &&
                    !file.uriOrPath.startsWith("content://", ignoreCase = true)
                ) {
                    throw IllegalStateException("Remote PDF must be downloaded first or opened with an external app.")
                }

                val localFile = resolveOrCacheLocalFile(file, context)
                var tempDecrypted: File? = null
                val pdfToRender: File? = if (!password.isNullOrEmpty()) {
                    val source = localFile
                        ?: throw IllegalStateException("Cannot decrypt password-protected PDF without local cache.")
                    val unlocked = FilePasswordEngine.decryptPdfToTempFile(context, source, password).getOrThrow()
                    tempDecrypted = unlocked
                    unlocked
                } else {
                    localFile
                }

                val pfd = if (pdfToRender != null) {
                    ParcelFileDescriptor.open(pdfToRender, ParcelFileDescriptor.MODE_READ_ONLY)
                } else {
                    context.contentResolver.openFileDescriptor(Uri.parse(file.uriOrPath), "r")
                } ?: throw IllegalStateException("Cannot open PDF file: ${file.displayName}")

                var renderer: PdfRenderer? = null
                try {
                    renderer = PdfRenderer(pfd)
                    val count = renderer.pageCount
                    val dims = ArrayList<PdfPageDimension>(count)
                    val sampleCount = minOf(count, UPFRONT_DIMENSION_LIMIT)
                    for (i in 0 until sampleCount) {
                        ensureActive()
                        renderer.openPage(i).use { page ->
                            dims.add(PdfPageDimension(page.width.coerceAtLeast(1), page.height.coerceAtLeast(1)))
                        }
                    }
                    if (count > sampleCount) {
                        val fallbackDim = dims.firstOrNull() ?: PdfPageDimension(595, 842)
                        for (i in sampleCount until count) {
                            dims.add(fallbackDim)
                        }
                    }
                    PdfDocumentSession(
                        descriptor = pfd,
                        renderer = renderer,
                        pageDimensions = dims,
                        sessionKey = if (password.isNullOrEmpty()) file.uriOrPath else "${file.uriOrPath}::unlocked",
                        backingPdfFile = pdfToRender,
                        tempDecryptedFileToDelete = tempDecrypted
                    )
                } catch (sec: SecurityException) {
                    runCatching { renderer?.close() }
                    runCatching { pfd.close() }
                    runCatching { tempDecrypted?.delete() }
                    if (localFile != null && password.isNullOrEmpty()) {
                        throw PdfPasswordRequiredException(localFile)
                    }
                    throw IllegalStateException("Password-protected or restricted PDF cannot be opened in built-in viewer.", sec)
                } catch (t: Throwable) {
                    runCatching { renderer?.close() }
                    runCatching { pfd.close() }
                    runCatching { tempDecrypted?.delete() }
                    throw t
                }
            }
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun PdfDocumentViewer(
    file: FileReference,
    isBarsVisible: Boolean = true,
    onToggleImmersive: () -> Unit = {},
    onOpenExternal: (() -> Unit)? = null,
    isPageWiseZoom: Boolean = true,
    dictionaryEngine: DictionaryEngine? = null,
    showSearchBar: Boolean = false,
    onShowSearchBarChange: (Boolean) -> Unit = {},
    ocrTriggerNonce: Int = 0,
    selectTextTriggerNonce: Int = 0,
    onOpenMore: (() -> Unit)? = null,
    onOpenDictionary: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onReadingThemeChanged: ((PdfReadingTheme) -> Unit)? = null,
    onReadingProgressChanged: ((currentPage: Int, totalPages: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val activeSessionHolder = remember(file.uriOrPath) { arrayOfNulls<PdfDocumentSession>(1) }
    var session by remember(file.uriOrPath) { mutableStateOf<PdfDocumentSession?>(null) }
    var isLoading by remember(file.uriOrPath) { mutableStateOf(true) }
    var errorText by remember(file.uriOrPath) { mutableStateOf<String?>(null) }
    var requiresPassword by remember(file.uriOrPath) { mutableStateOf(false) }
    var unlockError by remember(file.uriOrPath) { mutableStateOf<String?>(null) }
    var isUnlocking by remember(file.uriOrPath) { mutableStateOf(false) }
    var submittedPassword by remember(file.uriOrPath) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(file.uriOrPath) { mutableIntStateOf(0) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showChaptersSheet by remember(file.uriOrPath) { mutableStateOf(false) }
    var readingTheme by remember {
        val savedName = PdfReadingThemeStore.loadThemeName(context)
        val initial = PdfReadingTheme.entries.firstOrNull { it.name.equals(savedName, ignoreCase = true) }
            ?: PdfReadingTheme.DAY
        mutableStateOf(initial)
    }
    LaunchedEffect(readingTheme) {
        PdfReadingThemeStore.saveThemeName(context, readingTheme.name)
        onReadingThemeChanged?.invoke(readingTheme)
    }
    val outlineCacheKey = remember(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes) {
        PdfOutlineExtractor.cacheKey(file.uriOrPath, file.lastModifiedEpochMs, file.sizeBytes)
    }
    var chapters by remember(outlineCacheKey) {
        mutableStateOf(PdfOutlineExtractor.getCached(outlineCacheKey).orEmpty())
    }
    var chaptersLoaded by remember(outlineCacheKey) {
        mutableStateOf(PdfOutlineExtractor.getCached(outlineCacheKey) != null)
    }

    // Page-wise zoom (PGZ ON) vs Whole-PDF zoom (PGZ OFF)
    val pageTransforms = remember(file.uriOrPath) { mutableStateMapOf<Int, PdfPageTransform>() }
    var documentScale by remember(file.uriOrPath) { mutableFloatStateOf(1f) }
    val isAnyPageZoomed by remember {
        derivedStateOf {
            if (isPageWiseZoom) pageTransforms.values.any { it.scale > 1.05f } else documentScale > 1.05f
        }
    }

    // Clear opposing zoom state cleanly when toggling PGZ mode
    LaunchedEffect(isPageWiseZoom) {
        if (isPageWiseZoom) {
            documentScale = 1f
        } else {
            pageTransforms.clear()
        }
    }

    // Extracted embedded + OCR text state
    val extractedPages = remember(file.uriOrPath) { mutableStateMapOf<Int, PageTextContent>() }
    var hasIndexedEmbeddedText by remember(file.uriOrPath) { mutableStateOf(false) }
    var isIndexingText by remember(file.uriOrPath) { mutableStateOf(false) }
    var isRunningOcr by remember(file.uriOrPath) { mutableStateOf(false) }
    var ocrProgressText by remember(file.uriOrPath) { mutableStateOf<String?>(null) }

    // Search state
    var searchQuery by remember(file.uriOrPath) { mutableStateOf("") }
    var activeMatchIndex by remember(file.uriOrPath) { mutableIntStateOf(0) }
    val searchMatches by remember {
        derivedStateOf {
            if (searchQuery.isBlank()) emptyList()
            else DocumentOcrAndTextEngine.findMatches(extractedPages, searchQuery)
        }
    }

    val clipboardManager = LocalClipboardManager.current

    // Inline multi-line text selection & Dictionary Search / Selectable Page Text Sheet state
    var activePdfSelection by remember(file.uriOrPath) { mutableStateOf<PdfPageSelectionState?>(null) }
    var isDraggingSelectionHandle by remember(file.uriOrPath) { mutableStateOf(false) }
    var lookupWordText by remember(file.uriOrPath) { mutableStateOf<String?>(null) }
    var showPageTextSheet by remember(file.uriOrPath) { mutableStateOf(false) }
    var pageTextSheetPageIndex by remember(file.uriOrPath) { mutableIntStateOf(0) }

    BackHandler(enabled = activePdfSelection != null) {
        activePdfSelection = null
        isDraggingSelectionHandle = false
    }

    DisposableEffect(file.uriOrPath) {
        onDispose {
            activeSessionHolder[0]?.close()
            activeSessionHolder[0] = null
        }
    }

    LaunchedEffect(file.uriOrPath, reloadNonce, submittedPassword) {
        isLoading = submittedPassword == null
        isUnlocking = submittedPassword != null
        errorText = null
        unlockError = null
        activeSessionHolder[0]?.close()
        activeSessionHolder[0] = null
        session = null
        extractedPages.clear()
        hasIndexedEmbeddedText = false

        val result = PdfDocumentSession.open(file, context, password = submittedPassword)
        result.onSuccess { newSession ->
            if (!isActive) {
                newSession.close()
                return@LaunchedEffect
            }
            requiresPassword = false
            activeSessionHolder[0] = newSession
            session = newSession
        }.onFailure { err ->
            if (err !is kotlinx.coroutines.CancellationException) {
                when (err) {
                    is PdfPasswordRequiredException -> {
                        requiresPassword = true
                    }
                    is WrongPasswordException -> {
                        requiresPassword = true
                        unlockError = err.message ?: "Incorrect password. Please try again."
                    }
                    else -> {
                        if (requiresPassword) {
                            unlockError = err.message ?: "Unable to unlock PDF."
                        } else {
                            errorText = err.message ?: "Unable to read PDF document"
                        }
                    }
                }
            }
        }
        isLoading = false
        isUnlocking = false
    }

    // Automatically index embedded text when search bar opens
    LaunchedEffect(showSearchBar, session) {
        val docSession = session ?: return@LaunchedEffect
        val backing = docSession.backingPdfFile ?: return@LaunchedEffect
        if (showSearchBar && !hasIndexedEmbeddedText && !isIndexingText) {
            isIndexingText = true
            DocumentOcrAndTextEngine.extractAllPdfText(
                context = context,
                pdfFile = backing,
                onPageExtracted = { pageContent ->
                    extractedPages[pageContent.pageIndex] = pageContent
                }
            )
            hasIndexedEmbeddedText = true
            isIndexingText = false
        }
    }

    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenWidthPx = with(density) { config.screenWidthDp.dp.roundToPx() }
    val targetWidthPx = (screenWidthPx * 1.5f).toInt().coerceIn(600, 1600)

    val viewportBg = when (readingTheme) {
        PdfReadingTheme.DAY -> MaterialTheme.colorScheme.surfaceContainerLowest
        PdfReadingTheme.NIGHT -> Color(0xFF121212)
        PdfReadingTheme.SMART_DARK -> Color(0xFF14161A)
        PdfReadingTheme.SEPIA -> Color(0xFFECE0C8)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(viewportBg)
            .testTag("pdf_document_viewer"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (requiresPassword) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                PdfPasswordUnlockCard(
                    fileName = file.displayName,
                    errorMessage = unlockError,
                    isUnlocking = isUnlocking,
                    onUnlock = { enteredPassword ->
                        submittedPassword = enteredPassword
                        reloadNonce++
                    },
                    onOpenExternal = onOpenExternal
                )
            }
        } else if (errorText != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Unable to Open PDF",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when (readingTheme) {
                            PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color.White
                            PdfReadingTheme.SEPIA -> Color(0xFF3A2B1D)
                            PdfReadingTheme.DAY -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = errorText!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { reloadNonce++ }) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                        if (onOpenExternal != null) {
                            OutlinedButton(onClick = onOpenExternal) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open External")
                            }
                        }
                    }
                }
            }
        } else if (session != null && session!!.pageCount > 0) {
            val docSession = session!!
            val pageCount = docSession.pageCount
            val initialSavedPage = remember(file.uriOrPath, pageCount) {
                val mem = PdfReadingPositionMemory.get(file.uriOrPath)
                val saved = if (mem > 0) mem else PdfReadingThemeStore.loadPageIndex(context, file.uriOrPath)
                saved.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            }
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialSavedPage)
            val mostVisibleIndex by remember {
                derivedStateOf {
                    val info = listState.layoutInfo
                    val visible = info.visibleItemsInfo
                    if (visible.isEmpty()) {
                        listState.firstVisibleItemIndex
                    } else {
                        val vpStart = info.viewportStartOffset
                        val vpEnd = info.viewportEndOffset
                        visible.maxByOrNull { item ->
                            val overlapStart = maxOf(item.offset, vpStart)
                            val overlapEnd = minOf(item.offset + item.size, vpEnd)
                            (overlapEnd - overlapStart).coerceAtLeast(0)
                        }?.index ?: listState.firstVisibleItemIndex
                    }
                }
            }
            val currentPage = (mostVisibleIndex + 1).coerceIn(1, pageCount)

            LaunchedEffect(mostVisibleIndex, pageCount, file.uriOrPath) {
                PdfReadingPositionMemory.put(file.uriOrPath, mostVisibleIndex)
                PdfReadingThemeStore.savePageIndex(context, file.uriOrPath, mostVisibleIndex)
                if (pageCount > 0) {
                    onReadingProgressChanged?.invoke(currentPage, pageCount)
                }
            }

            // Extract PDF outline / chapters asynchronously off the UI thread (#60)
            LaunchedEffect(docSession, outlineCacheKey, submittedPassword) {
                val pdfFile = docSession.backingPdfFile
                if (pdfFile != null) {
                    val extracted = PdfOutlineExtractor.extractChapters(
                        context = context,
                        pdfFile = pdfFile,
                        cacheKey = outlineCacheKey,
                        password = submittedPassword
                    )
                    chapters = extracted
                }
                chaptersLoaded = true
            }

            // Trigger proactive lookahead prefetching whenever current visible page changes
            LaunchedEffect(mostVisibleIndex, targetWidthPx) {
                docSession.prefetchAdjacent(mostVisibleIndex, targetWidthPx, this)
            }

            // Helper: run OCR on one page or across pages for search
            fun runOcrForPage(pageIdx: Int) {
                if (isRunningOcr) return
                coroutineScope.launch {
                    isRunningOcr = true
                    ocrProgressText = "Running OCR on page ${pageIdx + 1}..."
                    val bmp = docSession.renderPage(pageIdx, 1400)
                    if (bmp != null) {
                        DocumentOcrAndTextEngine.runOcrOnBitmap(bmp, pageIdx)
                            .onSuccess { extractedPages[pageIdx] = it }
                    }
                    ocrProgressText = null
                    isRunningOcr = false
                }
            }

            fun runOcrForDocument() {
                if (isRunningOcr) return
                coroutineScope.launch {
                    isRunningOcr = true
                    val maxOcrPages = minOf(pageCount, 25)
                    for (idx in 0 until maxOcrPages) {
                        val existing = extractedPages[idx]
                        if (existing != null && existing.fullText.length >= 20) continue
                        ocrProgressText = "OCR scanning page ${idx + 1} of $maxOcrPages..."
                        val bmp = docSession.renderPage(idx, 1300)
                        if (bmp != null) {
                            DocumentOcrAndTextEngine.runOcrOnBitmap(bmp, idx)
                                .onSuccess { extractedPages[idx] = it }
                        }
                    }
                    ocrProgressText = null
                    isRunningOcr = false
                }
            }

            // Helper: open the selectable page text sheet (embedded text first, OCR fallback)
            fun openSelectTextForCurrentPage() {
                pageTextSheetPageIndex = mostVisibleIndex
                showPageTextSheet = true
                val existing = extractedPages[mostVisibleIndex]
                if (existing == null || existing.fullText.isBlank()) {
                    isRunningOcr = true
                    coroutineScope.launch {
                        val backing = docSession.backingPdfFile
                        val embedded = if (backing != null) {
                            DocumentOcrAndTextEngine.extractPdfPageText(context, backing, mostVisibleIndex).getOrNull()
                        } else null
                        if (embedded != null && embedded.fullText.isNotBlank()) {
                            extractedPages[mostVisibleIndex] = embedded
                        } else {
                            val bmp = docSession.renderPage(mostVisibleIndex, 1400)
                            if (bmp != null) {
                                DocumentOcrAndTextEngine.runOcrOnBitmap(bmp, mostVisibleIndex)
                                    .onSuccess { extractedPages[mostVisibleIndex] = it }
                            }
                        }
                        isRunningOcr = false
                    }
                }
            }

            // External triggers from the drop-up More sheet
            LaunchedEffect(ocrTriggerNonce) {
                if (ocrTriggerNonce > 0) {
                    pageTextSheetPageIndex = mostVisibleIndex
                    showPageTextSheet = true
                    runOcrForPage(mostVisibleIndex)
                }
            }

            LaunchedEffect(selectTextTriggerNonce) {
                if (selectTextTriggerNonce > 0) {
                    openSelectTextForCurrentPage()
                }
            }

            // Keep activeMatchIndex valid and scroll to the matched page
            LaunchedEffect(searchMatches) {
                if (searchMatches.isEmpty()) {
                    activeMatchIndex = 0
                } else {
                    val safeIdx = activeMatchIndex.coerceIn(0, searchMatches.lastIndex)
                    activeMatchIndex = safeIdx
                    listState.animateScrollToItem(searchMatches[safeIdx].pageIndex)
                }
            }

            // Collapsible Search Bar at Top of PDF
            if (showSearchBar) {
                PdfSearchBar(
                    query = searchQuery,
                    onQueryChange = {
                        searchQuery = it
                        activeMatchIndex = 0
                    },
                    matchCount = searchMatches.size,
                    activeMatchIndex = activeMatchIndex,
                    isIndexing = isIndexingText,
                    isRunningOcr = isRunningOcr,
                    ocrProgressText = ocrProgressText,
                    onPrevMatch = {
                        if (searchMatches.isNotEmpty()) {
                            activeMatchIndex = if (activeMatchIndex <= 0) searchMatches.lastIndex else activeMatchIndex - 1
                            coroutineScope.launch {
                                listState.animateScrollToItem(searchMatches[activeMatchIndex].pageIndex)
                            }
                        }
                    },
                    onNextMatch = {
                        if (searchMatches.isNotEmpty()) {
                            activeMatchIndex = (activeMatchIndex + 1) % searchMatches.size
                            coroutineScope.launch {
                                listState.animateScrollToItem(searchMatches[activeMatchIndex].pageIndex)
                            }
                        }
                    },
                    onRunOcr = { runOcrForDocument() },
                    onClose = {
                        searchQuery = ""
                        onShowSearchBarChange(false)
                    }
                )
            }

            var isDraggingSlider by remember { mutableStateOf(false) }
            var sliderPosition by remember { mutableFloatStateOf(currentPage.toFloat()) }
            LaunchedEffect(currentPage, isDraggingSlider) {
                if (!isDraggingSlider) {
                    sliderPosition = currentPage.toFloat()
                }
            }

            val activeMatch = searchMatches.getOrNull(activeMatchIndex)

            fun currentSelectedText(): String {
                val sel = activePdfSelection ?: return ""
                val content = extractedPages[sel.pageIndex] ?: return ""
                return DocumentOcrAndTextEngine.extractSelectedText(
                    pageContent = content,
                    startIndex = sel.normalizedStart,
                    endIndex = sel.normalizedEnd
                )
            }

            // Vertical Continuous Scrollable Viewport (supports both PGZ ON and PGZ OFF!) with Haze glass floating bar
            val pdfHazeState = remember { HazeState() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
            PdfScrollableViewport(
                pageCount = pageCount,
                sessionKey = docSession.sessionKey,
                listState = listState,
                targetWidthPx = targetWidthPx,
                readingTheme = readingTheme,
                pageTransforms = pageTransforms,
                isAnyPageZoomed = isAnyPageZoomed,
                isDraggingSlider = isDraggingSlider,
                sliderPosition = sliderPosition,
                dimensionFor = docSession::dimensionFor,
                renderPage = docSession::renderPage,
                onToggleImmersive = onToggleImmersive,
                isPageWiseZoom = isPageWiseZoom,
                documentScale = documentScale,
                onDocumentScaleChange = { newScale ->
                    documentScale = newScale.coerceIn(1f, 4.0f)
                },
                searchMatches = searchMatches,
                activeSearchMatch = activeMatch,
                extractedPages = extractedPages,
                activeSelection = activePdfSelection,
                isDraggingSelectionHandle = isDraggingSelectionHandle,
                onDraggingSelectionHandleChange = { isDraggingSelectionHandle = it },
                onSelectionRangeChange = { pageIdx, startIdx, endIdx ->
                    activePdfSelection = PdfPageSelectionState(
                        pageIndex = pageIdx,
                        startWordIndex = startIdx,
                        endWordIndex = endIdx
                    )
                },
                onSelectionCopy = {
                    val text = currentSelectedText()
                    if (text.isNotBlank()) {
                        clipboardManager.setText(AnnotatedString(text))
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    }
                    activePdfSelection = null
                },
                onSelectionSearch = {
                    val text = currentSelectedText()
                    if (text.isNotBlank()) {
                        if (dictionaryEngine != null) {
                            lookupWordText = text
                        } else {
                            searchQuery = text
                            onShowSearchBarChange(true)
                            activePdfSelection = null
                        }
                    }
                },
                onSelectionSelectAll = { pageIdx ->
                    val content = extractedPages[pageIdx]
                    if (content != null && content.words.isNotEmpty()) {
                        activePdfSelection = PdfPageSelectionState(
                            pageIndex = pageIdx,
                            startWordIndex = 0,
                            endWordIndex = content.words.lastIndex
                        )
                    }
                },
                onSelectionFindInDoc = {
                    val text = currentSelectedText()
                    activePdfSelection = null
                    if (text.isNotBlank()) {
                        searchQuery = text.lineSequence().firstOrNull()?.trim().orEmpty().ifBlank { text }
                        onShowSearchBarChange(true)
                    }
                },
                onSelectionShare = {
                    val text = currentSelectedText()
                    activePdfSelection = null
                    if (text.isNotBlank()) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share text"))
                        }
                    }
                },
                onSelectionSearchWeb = {
                    val text = currentSelectedText()
                    activePdfSelection = null
                    if (text.isNotBlank()) {
                        val url = DictionaryEngine.buildWebSearchUrl(text)
                        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        runCatching { context.startActivity(webIntent) }.onFailure {
                            Toast.makeText(context, "No browser app available", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onSelectionOpenPageText = { pageIdx ->
                    activePdfSelection = null
                    pageTextSheetPageIndex = pageIdx
                    showPageTextSheet = true
                },
                onClearSelection = {
                    activePdfSelection = null
                    isDraggingSelectionHandle = false
                },
                onPageLongPress = { pageIdx, normX, normY ->
                    coroutineScope.launch {
                        var pageText = extractedPages[pageIdx]
                        if (pageText == null || pageText.words.isEmpty()) {
                            val backing = docSession.backingPdfFile
                            val embedded = if (backing != null) {
                                DocumentOcrAndTextEngine.extractPdfPageText(context, backing, pageIdx).getOrNull()
                            } else null
                            if (embedded != null && embedded.words.isNotEmpty()) {
                                extractedPages[pageIdx] = embedded
                                pageText = embedded
                            } else {
                                isRunningOcr = true
                                ocrProgressText = "Recognizing text on page ${pageIdx + 1}..."
                                val bmp = docSession.renderPage(pageIdx, 1400)
                                if (bmp != null) {
                                    DocumentOcrAndTextEngine.runOcrOnBitmap(bmp, pageIdx)
                                        .onSuccess {
                                            extractedPages[pageIdx] = it
                                            pageText = it
                                        }
                                }
                                ocrProgressText = null
                                isRunningOcr = false
                            }
                        }
                        val foundIndex = pageText?.let {
                            DocumentOcrAndTextEngine.findWordIndexAt(it, normX, normY)
                        } ?: -1
                        if (foundIndex >= 0) {
                            activePdfSelection = PdfPageSelectionState(
                                pageIndex = pageIdx,
                                startWordIndex = foundIndex,
                                endWordIndex = foundIndex
                            )
                        } else if (pageText != null && pageText.fullText.isNotBlank()) {
                            // Open selectable page text sheet if long-press missed a specific word
                            pageTextSheetPageIndex = pageIdx
                            showPageTextSheet = true
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(pdfHazeState)
            )

            // Frosted-glass Floating Orbs + Pill matching the Image Viewer aesthetic
            val barBgColor = when (readingTheme) {
                PdfReadingTheme.DAY -> Color.White.copy(alpha = 0.88f)
                PdfReadingTheme.NIGHT -> Color(0xFF14161B).copy(alpha = 0.88f)
                PdfReadingTheme.SMART_DARK -> Color(0xFF181B22).copy(alpha = 0.88f)
                PdfReadingTheme.SEPIA -> Color(0xFFE6D6BA).copy(alpha = 0.90f)
            }
            val barBorderColor = when (readingTheme) {
                PdfReadingTheme.DAY -> Color.Black.copy(alpha = 0.14f)
                PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color.White.copy(alpha = 0.20f)
                PdfReadingTheme.SEPIA -> Color(0xFF3A2B1D).copy(alpha = 0.22f)
            }
            val barContentColor = when (readingTheme) {
                PdfReadingTheme.DAY -> Color(0xFF1C1C1E)
                PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color.White
                PdfReadingTheme.SEPIA -> Color(0xFF3A2B1D)
            }
            val pdfGlassStyle = HazeMaterials.ultraThin(containerColor = barBgColor)
            val pdfGlassModifier = Modifier
                .shadow(elevation = 10.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .hazeEffect(state = pdfHazeState, style = pdfGlassStyle)
                .border(0.5.dp, barBorderColor, CircleShape)

            androidx.compose.animation.AnimatedVisibility(
                visible = isBarsVisible && activePdfSelection == null,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 16.dp)
                    .barSwipeUpGesture(onOpenMore)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Left detached orb: Search
                    Box(
                        modifier = pdfGlassModifier
                            .size(50.dp)
                            .clickable { onShowSearchBarChange(!showSearchBar) }
                            .testTag("pdf_bar_search"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Search in document",
                            tint = if (showSearchBar) MaterialTheme.colorScheme.primary else barContentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Central frosted-glass pill: Chapters | Share | Page Counter | More
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = pdfGlassModifier
                            .height(58.dp)
                            .padding(horizontal = 14.dp)
                    ) {
                        val hasChapters = chapters.isNotEmpty()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showChaptersSheet = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("pdf_bar_chapters")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = if (hasChapters) "Chapters (${chapters.size})" else "No chapters found",
                                tint = barContentColor.copy(alpha = if (hasChapters || !chaptersLoaded) 1f else 0.42f),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Chapters",
                                color = barContentColor.copy(alpha = if (hasChapters || !chaptersLoaded) 0.92f else 0.42f),
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }

                        if (onShare != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onShare)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("pdf_bar_share")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share",
                                    tint = barContentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Share",
                                    color = barContentColor.copy(alpha = 0.92f),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        // Current page / total - tap to jump to a page
                        TextButton(
                            onClick = { showJumpDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("pdf_bar_page_indicator")
                        ) {
                            Text(
                                text = "$currentPage of $pageCount",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = barContentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (onOpenMore != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onOpenMore)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                    .testTag("pdf_bar_more")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreHoriz,
                                    contentDescription = "More actions",
                                    tint = barContentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "More",
                                    color = barContentColor.copy(alpha = 0.92f),
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Right detached orb: Reading Theme (Day / Smart Dark / Night / Warm)
                    val (themeIcon, themeDesc) = when (readingTheme) {
                        PdfReadingTheme.DAY -> Icons.Filled.LightMode to "Day Mode (Switch to Smart Dark)"
                        PdfReadingTheme.SMART_DARK -> Icons.Filled.Contrast to "Smart Dark Mode (Switch to Night Invert)"
                        PdfReadingTheme.NIGHT -> Icons.Filled.DarkMode to "Night Mode (Switch to Warm)"
                        PdfReadingTheme.SEPIA -> Icons.Filled.WbTwilight to "Warm Mode (Switch to Day)"
                    }
                    Box(
                        modifier = pdfGlassModifier
                            .size(50.dp)
                            .clickable {
                                readingTheme = when (readingTheme) {
                                    PdfReadingTheme.DAY -> PdfReadingTheme.SMART_DARK
                                    PdfReadingTheme.SMART_DARK -> PdfReadingTheme.NIGHT
                                    PdfReadingTheme.NIGHT -> PdfReadingTheme.SEPIA
                                    PdfReadingTheme.SEPIA -> PdfReadingTheme.DAY
                                }
                            }
                            .testTag("pdf_bar_theme"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = themeDesc,
                            tint = barContentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            } // end AnimatedVisibility (bottom bar)
            } // end Box (PDF viewport + floating glass bar)

            // Word Action & Dictionary Meaning Popup (launched from inline "Search" pill with auto online + offline lookup)
            if (lookupWordText != null && dictionaryEngine != null) {
                WordActionPopupSheet(
                    selectedText = lookupWordText!!,
                    dictionaryEngine = dictionaryEngine,
                    autoLookupBoth = true,
                    onDismiss = {
                        lookupWordText = null
                        activePdfSelection = null
                    },
                    onSearchInDocument = { q ->
                        lookupWordText = null
                        activePdfSelection = null
                        searchQuery = q
                        onShowSearchBarChange(true)
                    }
                )
            }

            // Selectable Page Text & OCR Sheet
            if (showPageTextSheet) {
                SelectablePageTextSheet(
                    title = "Page ${pageTextSheetPageIndex + 1} Text",
                    pageText = extractedPages[pageTextSheetPageIndex],
                    isProcessing = isRunningOcr,
                    dictionaryEngine = dictionaryEngine,
                    onRunOcr = { runOcrForPage(pageTextSheetPageIndex) },
                    onSearchInDocument = { q ->
                        searchQuery = q
                        onShowSearchBarChange(true)
                    },
                    onDismiss = { showPageTextSheet = false }
                )
            }

            // Jump to Page Dialog
            if (showJumpDialog) {
                var jumpInput by remember { mutableStateOf("$currentPage") }
                val parsedPage = jumpInput.trim().toIntOrNull()
                val isInputValid = parsedPage != null && parsedPage in 1..pageCount
                val executeJump: () -> Unit = {
                    if (isInputValid) {
                        val safeTarget = (parsedPage!! - 1).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                        coroutineScope.launch {
                            listState.scrollToItem(safeTarget)
                        }
                        showJumpDialog = false
                    }
                }
                val jumpBg = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFFFCFDFE)
                    PdfReadingTheme.NIGHT -> Color(0xFF1C202B)
                    PdfReadingTheme.SMART_DARK -> Color(0xFF1B1E26)
                    PdfReadingTheme.SEPIA -> Color(0xFFF3E6CE)
                }
                val jumpTitle = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFF1F2329)
                    PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFFE6E9F0)
                    PdfReadingTheme.SEPIA -> Color(0xFF3A2B1D)
                }
                val jumpBody = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFF525866)
                    PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFFB0B7C6)
                    PdfReadingTheme.SEPIA -> Color(0xFF5A4530)
                }
                val jumpAccent = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFF1F5BB0)
                    PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFF90CAF9)
                    PdfReadingTheme.SEPIA -> Color(0xFF8D532D)
                }
                val jumpChipBg = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFFEDF1F7)
                    PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFF252A38)
                    PdfReadingTheme.SEPIA -> Color(0xFFE6D6BA)
                }
                val jumpOutline = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFF8A92A6)
                    PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFF4A5164)
                    PdfReadingTheme.SEPIA -> Color(0xFF8B735A)
                }
                AlertDialog(
                    onDismissRequest = { showJumpDialog = false },
                    containerColor = jumpBg,
                    titleContentColor = jumpTitle,
                    textContentColor = jumpBody,
                    title = { Text("Jump to Page", fontWeight = FontWeight.Bold) },
                    text = {
                        Column {
                            OutlinedTextField(
                                value = jumpInput,
                                onValueChange = { jumpInput = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Page number (1 to $pageCount)") },
                                isError = jumpInput.isNotEmpty() && !isInputValid,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = jumpTitle,
                                    unfocusedTextColor = jumpTitle,
                                    focusedBorderColor = jumpAccent,
                                    unfocusedBorderColor = jumpOutline,
                                    focusedLabelColor = jumpAccent,
                                    unfocusedLabelColor = jumpBody,
                                    cursorColor = jumpAccent
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(onGo = { executeJump() }),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        coroutineScope.launch { listState.scrollToItem(0) }
                                        showJumpDialog = false
                                    },
                                    label = { Text("First (1)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = jumpChipBg,
                                        labelColor = jumpTitle
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = false,
                                        borderColor = jumpOutline.copy(alpha = 0.45f)
                                    )
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        coroutineScope.launch { listState.scrollToItem(pageCount - 1) }
                                        showJumpDialog = false
                                    },
                                    label = { Text("Last ($pageCount)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = jumpChipBg,
                                        labelColor = jumpTitle
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = false,
                                        borderColor = jumpOutline.copy(alpha = 0.45f)
                                    )
                                )
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = executeJump,
                            enabled = isInputValid
                        ) {
                            Text("Go", color = if (isInputValid) jumpAccent else jumpBody.copy(alpha = 0.45f))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showJumpDialog = false }) {
                            Text("Cancel", color = jumpAccent)
                        }
                    }
                )
            }

            // PDF Chapters / Table of Contents Modal Bottom Sheet (#60)
            if (showChaptersSheet) {
                @OptIn(ExperimentalMaterial3Api::class)
                val tocSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                val tocBg = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFFFCFDFE)
                    PdfReadingTheme.NIGHT -> Color(0xFF1C202B)
                    PdfReadingTheme.SMART_DARK -> Color(0xFF1B1E26)
                    PdfReadingTheme.SEPIA -> Color(0xFFF3E6CE)
                }
                val tocFg = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFF1F2329)
                    PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFFE6E9F0)
                    PdfReadingTheme.SEPIA -> Color(0xFF3A2B1D)
                }
                val tocMuted = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFF525866)
                    PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFFB0B7C6)
                    PdfReadingTheme.SEPIA -> Color(0xFF5A4530)
                }
                val tocAccent = when (readingTheme) {
                    PdfReadingTheme.DAY -> Color(0xFF1F5BB0)
                    PdfReadingTheme.NIGHT, PdfReadingTheme.SMART_DARK -> Color(0xFF90CAF9)
                    PdfReadingTheme.SEPIA -> Color(0xFF8D532D)
                }
                val activeChapterIdx = PdfOutlineExtractor.findActiveChapterIndex(chapters, mostVisibleIndex)

                @OptIn(ExperimentalMaterial3Api::class)
                ModalBottomSheet(
                    onDismissRequest = { showChaptersSheet = false },
                    sheetState = tocSheetState,
                    containerColor = tocBg,
                    contentColor = tocFg,
                    modifier = Modifier.testTag("pdf_chapters_sheet")
                ) {
                    com.example.ui.theme.ForceSheetLightStatusBarIcons(
                        isDarkSheet = readingTheme == PdfReadingTheme.NIGHT || readingTheme == PdfReadingTheme.SMART_DARK
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = null,
                                tint = tocAccent,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Chapters",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = tocFg,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = tocAccent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "${chapters.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tocAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = tocFg.copy(alpha = 0.12f))

                        if (!chaptersLoaded) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = tocAccent, modifier = Modifier.size(28.dp))
                            }
                        } else if (chapters.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = null,
                                    tint = tocMuted.copy(alpha = 0.7f),
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "No table of contents found",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tocFg
                                )
                                Text(
                                    text = "This PDF does not include embedded chapter bookmarks. Use the page counter or Search to navigate.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tocMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 420.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(chapters) { idx, chapter ->
                                    val isCurrent = idx == activeChapterIdx
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isCurrent) tocAccent.copy(alpha = 0.14f) else Color.Transparent,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                val target = chapter.pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                                                coroutineScope.launch { listState.scrollToItem(target) }
                                                showChaptersSheet = false
                                            }
                                            .testTag("pdf_chapter_row_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    start = (12 + chapter.depth * 14).dp,
                                                    end = 12.dp,
                                                    top = 10.dp,
                                                    bottom = 10.dp
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = chapter.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isCurrent) FontWeight.Bold else if (chapter.depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isCurrent) tocAccent else tocFg,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "p. ${chapter.pageIndex + 1}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isCurrent) tocAccent else tocMuted,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp))
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("This PDF document contains no pages.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

internal data class PdfPageTransform(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

internal fun applyPdfPanZoom(
    current: PdfPageTransform,
    zoomChange: Float,
    panX: Float,
    panY: Float,
    viewportWidth: Int,
    viewportHeight: Int,
    centroidX: Float = viewportWidth / 2f,
    centroidY: Float = viewportHeight / 2f
): PdfPageTransform {
    val newScale = (current.scale * zoomChange).coerceIn(1f, 4.5f)
    if (newScale <= 1.05f) return PdfPageTransform()
    val scaleRatio = newScale / current.scale
    val cx = centroidX - viewportWidth / 2f
    val cy = centroidY - viewportHeight / 2f
    val maxOffsetX = (viewportWidth.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
    val maxOffsetY = (viewportHeight.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
    return PdfPageTransform(
        scale = newScale,
        offsetX = (current.offsetX * scaleRatio + cx * (1f - scaleRatio) + panX).coerceIn(-maxOffsetX, maxOffsetX),
        offsetY = (current.offsetY * scaleRatio + cy * (1f - scaleRatio) + panY).coerceIn(-maxOffsetY, maxOffsetY)
    )
}

@Composable
internal fun PdfScrollableViewport(
    pageCount: Int,
    sessionKey: String,
    listState: LazyListState,
    targetWidthPx: Int,
    readingTheme: PdfReadingTheme,
    pageTransforms: MutableMap<Int, PdfPageTransform>,
    isAnyPageZoomed: Boolean,
    isDraggingSlider: Boolean,
    sliderPosition: Float,
    dimensionFor: (Int) -> PdfPageDimension,
    renderPage: suspend (Int, Int) -> Bitmap?,
    onToggleImmersive: () -> Unit,
    modifier: Modifier = Modifier,
    isPageWiseZoom: Boolean = true,
    documentScale: Float = 1f,
    onDocumentScaleChange: (Float) -> Unit = {},
    searchMatches: List<TextSearchMatch> = emptyList(),
    activeSearchMatch: TextSearchMatch? = null,
    selectedWordHighlight: Pair<Int, DocumentWordBox>? = null,
    extractedPages: Map<Int, PageTextContent> = emptyMap(),
    activeSelection: PdfPageSelectionState? = null,
    isDraggingSelectionHandle: Boolean = false,
    onDraggingSelectionHandleChange: (Boolean) -> Unit = {},
    onSelectionRangeChange: (pageIndex: Int, startIndex: Int, endIndex: Int) -> Unit = { _, _, _ -> },
    onSelectionCopy: () -> Unit = {},
    onSelectionSearch: () -> Unit = {},
    onSelectionSelectAll: (pageIndex: Int) -> Unit = {},
    onSelectionFindInDoc: () -> Unit = {},
    onSelectionShare: () -> Unit = {},
    onSelectionSearchWeb: () -> Unit = {},
    onSelectionOpenPageText: (pageIndex: Int) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onPageLongPress: ((pageIndex: Int, normX: Float, normY: Float) -> Unit)? = null
) {
    val latestDocScale by rememberUpdatedState(documentScale)
    val latestOnDocScaleChange by rememberUpdatedState(onDocumentScaleChange)
    val latestHasSelection by rememberUpdatedState(activeSelection != null)
    val latestOnClearSelection by rememberUpdatedState(onClearSelection)
    val horizontalScrollState = rememberScrollState()

    BoxWithConstraints(
        modifier = modifier
            .pointerInput(isPageWiseZoom) {
                if (!isPageWiseZoom) {
                    // Whole-PDF pinch zoom: consumes ONLY multi-touch pinch so 1-finger scrolling works continuously across all pages
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (zoomChange != 1f) {
                                    val oldScale = latestDocScale
                                    val rawNext = (oldScale * zoomChange).coerceIn(1f, 4.0f)
                                    val next = if (rawNext <= 1.05f) 1f else rawNext
                                    latestOnDocScaleChange(next)
                                    if (next > 1.02f && centroid != Offset.Unspecified) {
                                        val ratio = next / oldScale
                                        val deltaX = (horizontalScrollState.value + centroid.x) * (ratio - 1f) - panChange.x
                                        horizontalScrollState.dispatchRawDelta(deltaX)
                                        // Anchor vertically too: pages keep their aspect ratio, so the
                                        // scroll offset scales with the same ratio as the width.
                                        val visible = listState.layoutInfo.visibleItemsInfo
                                        if (visible.isNotEmpty()) {
                                            val avgItemHeight = visible.sumOf { it.size } / visible.size
                                            val approxScrollY =
                                                visible.first().index * avgItemHeight + listState.firstVisibleItemScrollOffset
                                            val deltaY = (approxScrollY + centroid.y) * (ratio - 1f) - panChange.y
                                            listState.dispatchRawDelta(deltaY)
                                        }
                                    }
                                    event.changes.forEach { ch ->
                                        if (ch.positionChanged()) ch.consume()
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
            }
            .pointerInput(onToggleImmersive) {
                detectTapGestures(
                    onTap = {
                        if (latestHasSelection) {
                            latestOnClearSelection()
                        } else {
                            onToggleImmersive()
                        }
                    }
                )
            }
    ) {
        val viewportWidthDp = maxWidth
        val contentWidthModifier = if (!isPageWiseZoom && documentScale > 1.02f) {
            Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScrollState)
        } else {
            Modifier.fillMaxSize()
        }

        Box(modifier = contentWidthModifier) {
            LazyColumn(
                state = listState,
                // Freeze vertical scrolling while actively dragging a text-selection handle so line selection stays smooth.
                // In page-wise mode, also disable vertical scroll while a page is zoomed so user can pan the page.
                userScrollEnabled = !isDraggingSelectionHandle && (if (isPageWiseZoom) !isAnyPageZoomed else true),
                modifier = if (!isPageWiseZoom && documentScale > 1.02f) {
                    Modifier
                        .width(viewportWidthDp * documentScale)
                        .testTag("pdf_vertical_scroll")
                } else {
                    Modifier
                        .fillMaxSize()
                        .testTag("pdf_vertical_scroll")
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(pageCount, key = { it }) { pageIndex ->
                    val dimension = dimensionFor(pageIndex)
                    val pageTransform = if (isPageWiseZoom) {
                        pageTransforms[pageIndex] ?: PdfPageTransform()
                    } else {
                        PdfPageTransform(scale = 1f)
                    }
                    val pageMatches = remember(searchMatches, pageIndex) {
                        searchMatches.filter { it.pageIndex == pageIndex }
                    }
                    val activeBoxesOnPage = remember(activeSearchMatch, pageIndex) {
                        if (activeSearchMatch?.pageIndex == pageIndex) activeSearchMatch.wordBoxes else emptyList()
                    }
                    val selectedBoxOnPage = if (selectedWordHighlight?.first == pageIndex) {
                        selectedWordHighlight.second
                    } else null
                    val selectionOnPage = if (activeSelection?.pageIndex == pageIndex) {
                        activeSelection
                    } else null
                    val pageTextContent = extractedPages[pageIndex]

                    PdfPageItem(
                        sessionKey = sessionKey,
                        pageIndex = pageIndex,
                        dimension = dimension,
                        targetWidthPx = targetWidthPx,
                        readingTheme = readingTheme,
                        transform = pageTransform,
                        isPageWiseZoom = isPageWiseZoom,
                        wholeDocumentScale = documentScale,
                        renderPage = renderPage,
                        highlightBoxes = pageMatches.flatMap { it.wordBoxes },
                        activeHighlightBoxes = activeBoxesOnPage,
                        selectedWordBox = selectedBoxOnPage,
                        pageTextContent = pageTextContent,
                        pageSelection = selectionOnPage,
                        isDraggingSelectionHandle = isDraggingSelectionHandle,
                        onDraggingSelectionHandleChange = onDraggingSelectionHandleChange,
                        onSelectionRangeChange = { startIdx, endIdx ->
                            onSelectionRangeChange(pageIndex, startIdx, endIdx)
                        },
                        onSelectionCopy = onSelectionCopy,
                        onSelectionSearch = onSelectionSearch,
                        onSelectionSelectAll = { onSelectionSelectAll(pageIndex) },
                        onSelectionFindInDoc = onSelectionFindInDoc,
                        onSelectionShare = onSelectionShare,
                        onSelectionSearchWeb = onSelectionSearchWeb,
                        onSelectionOpenPageText = { onSelectionOpenPageText(pageIndex) },
                        onClearSelection = onClearSelection,
                        onTransformUpdate = { reducer ->
                            val current = pageTransforms[pageIndex] ?: PdfPageTransform()
                            val next = reducer(current)
                            if (next.scale > 1.05f) {
                                pageTransforms[pageIndex] = next
                            } else {
                                pageTransforms.remove(pageIndex)
                            }
                        },
                        onWholeDocDoubleTap = {
                            latestOnDocScaleChange(if (latestDocScale > 1.05f) 1f else 2.2f)
                        },
                        onSingleTap = {
                            if (latestHasSelection) {
                                latestOnClearSelection()
                            } else {
                                onToggleImmersive()
                            }
                        },
                        onLongPressNormalized = onPageLongPress?.let { cb ->
                            { nx, ny -> cb(pageIndex, nx, ny) }
                        }
                    )
                }
            }
        }

        // Floating Reset Zoom Badge (appears when zoomed in either PGZ ON or PGZ OFF mode)
        if (isAnyPageZoomed) {
            val resetLabel = if (isPageWiseZoom) {
                "Reset Zoom"
            } else {
                "Reset Zoom (${(documentScale * 100).roundToInt()}%)"
            }
            Surface(
                onClick = {
                    pageTransforms.clear()
                    onDocumentScaleChange(1f)
                },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .zIndex(10f)
                    .testTag("pdf_reset_zoom_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.ZoomOut,
                        contentDescription = "Reset Zoom",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = resetLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Floating Live Page Scrubber Badge while dragging slider
        if (isDraggingSlider && pageCount > 1) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            ) {
                Text(
                    text = "Page ${sliderPosition.roundToInt().coerceIn(1, pageCount)} of $pageCount",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun PdfPageItem(
    sessionKey: String,
    pageIndex: Int,
    dimension: PdfPageDimension,
    targetWidthPx: Int,
    readingTheme: PdfReadingTheme,
    transform: PdfPageTransform,
    isPageWiseZoom: Boolean = true,
    wholeDocumentScale: Float = 1f,
    renderPage: suspend (Int, Int) -> Bitmap?,
    highlightBoxes: List<DocumentWordBox> = emptyList(),
    activeHighlightBoxes: List<DocumentWordBox> = emptyList(),
    selectedWordBox: DocumentWordBox? = null,
    pageTextContent: PageTextContent? = null,
    pageSelection: PdfPageSelectionState? = null,
    isDraggingSelectionHandle: Boolean = false,
    onDraggingSelectionHandleChange: (Boolean) -> Unit = {},
    onSelectionRangeChange: (startIndex: Int, endIndex: Int) -> Unit = { _, _ -> },
    onSelectionCopy: () -> Unit = {},
    onSelectionSearch: () -> Unit = {},
    onSelectionSelectAll: () -> Unit = {},
    onSelectionFindInDoc: () -> Unit = {},
    onSelectionShare: () -> Unit = {},
    onSelectionSearchWeb: () -> Unit = {},
    onSelectionOpenPageText: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onTransformUpdate: ((PdfPageTransform) -> PdfPageTransform) -> Unit,
    onWholeDocDoubleTap: () -> Unit = {},
    onSingleTap: () -> Unit = {},
    onLongPressNormalized: ((normX: Float, normY: Float) -> Unit)? = null
) {
    val currentTransform by rememberUpdatedState(transform)
    val latestOnTransformUpdate by rememberUpdatedState(onTransformUpdate)
    val latestOnWholeDocDoubleTap by rememberUpdatedState(onWholeDocDoubleTap)
    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnLongPress by rememberUpdatedState(onLongPressNormalized)
    val latestIsDraggingHandle by rememberUpdatedState(isDraggingSelectionHandle)
    val scale = transform.scale
    val offsetX = transform.offsetX
    val offsetY = transform.offsetY
    val effectiveReportedScale = if (isPageWiseZoom) scale else wholeDocumentScale

    val effectiveWidthPx = if (effectiveReportedScale > 1.5f) {
        (targetWidthPx * 1.5f).toInt().coerceAtMost(2400)
    } else {
        targetWidthPx
    }
    val cacheKey = "$sessionKey::$pageIndex::$effectiveWidthPx"
    val baseCacheKey = "$sessionKey::$pageIndex::$targetWidthPx"

    val pageBitmap by produceState<Bitmap?>(
        initialValue = PdfPageCache.get(cacheKey) ?: PdfPageCache.get(baseCacheKey),
        key1 = cacheKey
    ) {
        val existing = PdfPageCache.get(cacheKey)
        if (existing != null) {
            value = existing
            return@produceState
        }
        val rendered = renderPage(pageIndex, effectiveWidthPx)
        if (rendered != null) {
            value = rendered
        }
    }

    val smartDarkCacheKey = "$cacheKey::smartdark"
    val smartDarkBitmap by produceState<Bitmap?>(
        initialValue = if (readingTheme == PdfReadingTheme.SMART_DARK) PdfPageCache.get(smartDarkCacheKey) else null,
        key1 = smartDarkCacheKey,
        key2 = pageBitmap,
        key3 = readingTheme
    ) {
        if (readingTheme != PdfReadingTheme.SMART_DARK) {
            value = null
            return@produceState
        }
        val existing = PdfPageCache.get(smartDarkCacheKey)
        if (existing != null) {
            value = existing
            return@produceState
        }
        val src = pageBitmap ?: return@produceState
        val processed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { PdfSmartDarkProcessor.createSmartDarkBitmap(src) }.getOrNull()
        }
        if (processed != null) {
            PdfPageCache.put(smartDarkCacheKey, processed)
            value = processed
        }
    }

    val displayedBitmap = if (readingTheme == PdfReadingTheme.SMART_DARK && smartDarkBitmap != null) {
        smartDarkBitmap
    } else {
        pageBitmap
    }

    val colorFilter = when (readingTheme) {
        PdfReadingTheme.DAY -> null
        PdfReadingTheme.NIGHT -> ColorFilter.colorMatrix(NightInvertColorMatrix)
        PdfReadingTheme.SMART_DARK -> if (smartDarkBitmap != null) null else ColorFilter.colorMatrix(NightInvertColorMatrix)
        PdfReadingTheme.SEPIA -> ColorFilter.colorMatrix(SepiaColorMatrix)
    }

    val cardBg = when (readingTheme) {
        PdfReadingTheme.DAY -> Color.White
        PdfReadingTheme.NIGHT -> Color(0xFF1E1E1E)
        PdfReadingTheme.SMART_DARK -> Color(0xFF1A1C20)
        PdfReadingTheme.SEPIA -> Color(0xFFF5E6C7)
    }

    val cardSizeModifier = if (isPageWiseZoom) {
        Modifier
            .fillMaxWidth()
            .widthIn(max = 840.dp)
            .aspectRatio(dimension.aspectRatio)
    } else {
        Modifier
            .fillMaxWidth()
            .aspectRatio(dimension.aspectRatio)
    }

    val selectionLineRects = remember(pageTextContent, pageSelection) {
        if (pageTextContent != null && pageSelection != null) {
            DocumentOcrAndTextEngine.computeSelectionLineRects(
                pageContent = pageTextContent,
                startIndex = pageSelection.normalizedStart,
                endIndex = pageSelection.normalizedEnd
            )
        } else {
            emptyList()
        }
    }

    Card(
        modifier = cardSizeModifier
            .testTag("pdf_page_$pageIndex")
            .semantics { stateDescription = "${(effectiveReportedScale * 100).roundToInt()}%" }
            .pointerInput(pageIndex, isPageWiseZoom) {
                detectTapGestures(
                    onTap = { latestOnSingleTap() },
                    onLongPress = { tapOffset ->
                        val cb = latestOnLongPress ?: return@detectTapGestures
                        if (size.width > 0 && size.height > 0) {
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val cx = w / 2f
                            val cy = h / 2f
                            val t = currentTransform
                            val unscaledX = if (isPageWiseZoom) {
                                ((tapOffset.x - cx - t.offsetX) / t.scale) + cx
                            } else tapOffset.x
                            val unscaledY = if (isPageWiseZoom) {
                                ((tapOffset.y - cy - t.offsetY) / t.scale) + cy
                            } else tapOffset.y
                            cb((unscaledX / w).coerceIn(0f, 1f), (unscaledY / h).coerceIn(0f, 1f))
                        }
                    },
                    onDoubleTap = { tapOffset ->
                        if (isPageWiseZoom) {
                            latestOnTransformUpdate { current ->
                                if (current.scale > 1.05f) {
                                    PdfPageTransform()
                                } else {
                                    val newScale = 2.2f
                                    val centerX = size.width / 2f
                                    val centerY = size.height / 2f
                                    val maxOffsetX = (size.width.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                    val maxOffsetY = (size.height.toFloat() * (newScale - 1f) / 2f).coerceAtLeast(0f)
                                    PdfPageTransform(
                                        scale = newScale,
                                        offsetX = ((centerX - tapOffset.x) * (newScale - 1f)).coerceIn(-maxOffsetX, maxOffsetX),
                                        offsetY = ((centerY - tapOffset.y) * (newScale - 1f)).coerceIn(-maxOffsetY, maxOffsetY)
                                    )
                                }
                            }
                        } else {
                            latestOnWholeDocDoubleTap()
                        }
                    }
                )
            }
            .pointerInput(pageIndex, isPageWiseZoom) {
                if (isPageWiseZoom) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            if (latestIsDraggingHandle || event.changes.any { it.isConsumed }) {
                                continue
                            }
                            val pointerCount = event.changes.count { it.pressed }
                            val shouldTransform = currentTransform.scale > 1.05f || pointerCount >= 2
                            if (shouldTransform) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val cx = if (centroid != Offset.Unspecified) centroid.x else size.width / 2f
                                val cy = if (centroid != Offset.Unspecified) centroid.y else size.height / 2f
                                val wasZoomed = currentTransform.scale > 1.05f
                                val nextTentative = applyPdfPanZoom(
                                    current = currentTransform,
                                    zoomChange = zoomChange,
                                    panX = panChange.x,
                                    panY = panChange.y,
                                    viewportWidth = size.width,
                                    viewportHeight = size.height,
                                    centroidX = cx,
                                    centroidY = cy
                                )
                                if (wasZoomed || nextTentative.scale > 1.05f) {
                                    latestOnTransformUpdate { current ->
                                        applyPdfPanZoom(
                                            current = current,
                                            zoomChange = zoomChange,
                                            panX = panChange.x,
                                            panY = panChange.y,
                                            viewportWidth = size.width,
                                            viewportHeight = size.height,
                                            centroidX = cx,
                                            centroidY = cy
                                        )
                                    }
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
            },
        shape = RoundedCornerShape(4.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg)
    ) {
        if (pageBitmap != null) {
            val primaryColor = MaterialTheme.colorScheme.primary
            Box(modifier = Modifier.fillMaxSize()) {
                // Transformed PDF page layer (image + search highlights + continuous selection highlights)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (isPageWiseZoom) {
                                scaleX = scale
                                scaleY = scale
                                translationX = offsetX
                                translationY = offsetY
                            }
                        }
                ) {
                    Image(
                        bitmap = displayedBitmap!!.asImageBitmap(),
                        contentDescription = "PDF Page ${pageIndex + 1}",
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )

                    // Draw search match highlights & legacy selected word box aligned to the page
                    if (highlightBoxes.isNotEmpty() || activeHighlightBoxes.isNotEmpty() || selectedWordBox != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            highlightBoxes.forEach { box ->
                                drawRect(
                                    color = Color(0x66FFEB3B),
                                    topLeft = Offset(box.left * w, box.top * h),
                                    size = Size((box.right - box.left) * w, (box.bottom - box.top) * h)
                                )
                            }
                            activeHighlightBoxes.forEach { box ->
                                drawRect(
                                    color = Color(0x88FF9800),
                                    topLeft = Offset(box.left * w, box.top * h),
                                    size = Size((box.right - box.left) * w, (box.bottom - box.top) * h)
                                )
                            }
                            selectedWordBox?.let { box ->
                                drawRect(
                                    color = primaryColor.copy(alpha = 0.28f),
                                    topLeft = Offset(box.left * w, box.top * h),
                                    size = Size((box.right - box.left) * w, (box.bottom - box.top) * h)
                                )
                                drawRect(
                                    color = primaryColor,
                                    topLeft = Offset(box.left * w, box.top * h),
                                    size = Size((box.right - box.left) * w, (box.bottom - box.top) * h),
                                    style = Stroke(width = 2.5f)
                                )
                            }
                        }
                    }

                    // Continuous multi-line selection highlight rects aligned 1:1 with the page bitmap
                    if (selectionLineRects.isNotEmpty()) {
                        PdfSelectionHighlightCanvas(
                            selectionRects = selectionLineRects,
                            highlightColor = primaryColor.copy(alpha = 0.30f)
                        )
                    }
                }

                // Unscaled crisp teardrop handles + floating inline toolbar overlay
                if (pageSelection != null && pageTextContent != null && pageTextContent.words.isNotEmpty()) {
                    PdfInlineSelectionOverlay(
                        pageContent = pageTextContent,
                        selection = pageSelection,
                        transform = transform,
                        isPageWiseZoom = isPageWiseZoom,
                        isDraggingHandle = isDraggingSelectionHandle,
                        onDraggingHandleChange = onDraggingSelectionHandleChange,
                        onSelectionRangeChange = onSelectionRangeChange,
                        onCopy = onSelectionCopy,
                        onSearch = onSelectionSearch,
                        onSelectAll = onSelectionSelectAll,
                        onFindInDocument = onSelectionFindInDoc,
                        onShare = onSelectionShare,
                        onSearchWeb = onSelectionSearchWeb,
                        onOpenPageTextSheet = onSelectionOpenPageText,
                        onClearSelection = onClearSelection
                    )
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            }
        }
    }
}
