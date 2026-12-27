package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.core.apps.AppManagerEngine
import com.example.core.dictionary.DictionaryEngine
import com.example.core.document.CellHorizontalAlignment
import com.example.core.document.DocumentFormatDetector
import com.example.core.document.DocxBlock
import com.example.core.document.DocxDocumentModel
import com.example.core.document.DocxParser
import com.example.core.document.DocxRun
import com.example.core.document.DocxTableCell
import com.example.core.document.DocxTableRow
import com.example.core.model.FileReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Desktop-grade Word Document (.docx) & OpenDocument Text (.odt) viewer.
 *
 * Implements:
 * - Reflowable paper document view with customizable typography scaling (80% to 200%)
 * - Full styling fidelity: Title, Subtitle, Headings (H1-H6), body, bold, italic, underline,
 *   strikethrough, superscript, subscript, highlight, and text colors
 * - Multi-column tables with borders, header shading, cell fills, and horizontal scroll
 * - Embedded inline/anchored images with memory-bounded LRU decoding and full-screen preview
 * - In-document search with match navigation, highlighting, and auto-scroll
 * - Document outline / table-of-contents jump list
 * - Word & reading time statistics
 * - Dark-mode intelligent contrast adaptation
 * - Copy and selection support via SelectionContainer
 */

enum class DocxReadingTheme(
    val displayName: String,
    val backgroundColor: Color,
    val surfaceColor: Color,
    val textColor: Color,
    val headingColor: Color,
    val secondaryTextColor: Color,
    val borderColor: Color,
    val isDark: Boolean
) {
    DAY(
        displayName = "Day",
        backgroundColor = Color(0xFFF1F3F4),
        surfaceColor = Color.White,
        textColor = Color(0xFF1F1F1F),
        headingColor = Color(0xFF0B57D0),
        secondaryTextColor = Color(0xFF5E5E5E),
        borderColor = Color(0xFFE0E0E0),
        isDark = false
    ),
    NIGHT(
        displayName = "Night",
        backgroundColor = Color(0xFF121212),
        surfaceColor = Color(0xFF1E1E1E),
        textColor = Color(0xFFE2E2E2),
        headingColor = Color(0xFF90CAF9),
        secondaryTextColor = Color(0xFFA0A0A0),
        borderColor = Color(0xFF333333),
        isDark = true
    ),
    SEPIA(
        displayName = "Sepia",
        backgroundColor = Color(0xFFF4ECD8),
        surfaceColor = Color(0xFFFDF8EE),
        textColor = Color(0xFF433422),
        headingColor = Color(0xFF8D532D),
        secondaryTextColor = Color(0xFF6E5D4B),
        borderColor = Color(0xFFDCCDB7),
        isDark = false
    )
}

data class DocxPage(
    val pageIndex: Int,
    val blocks: List<Pair<Int, DocxBlock>> // Pair of original block index to DocxBlock
)

fun paginateDocxBlocks(blocks: List<DocxBlock>): List<DocxPage> {
    if (blocks.isEmpty()) {
        return listOf(DocxPage(0, emptyList()))
    }
    val pages = mutableListOf<DocxPage>()
    var currentBlocks = mutableListOf<Pair<Int, DocxBlock>>()
    var currentWeight = 0
    val maxPageWeight = 10

    for ((index, block) in blocks.withIndex()) {
        if (block is DocxBlock.PageBreak) {
            if (currentBlocks.isNotEmpty()) {
                pages.add(DocxPage(pages.size, currentBlocks.toList()))
                currentBlocks = mutableListOf()
                currentWeight = 0
            }
            continue
        }

        val blockWeight = when (block) {
            is DocxBlock.Paragraph -> {
                if ((block.headingLevel == 1 || block.headingLevel == -1) && currentWeight >= 5) {
                    pages.add(DocxPage(pages.size, currentBlocks.toList()))
                    currentBlocks = mutableListOf()
                    currentWeight = 0
                }
                val charCount = block.fullText.length
                (charCount / 350 + 1).coerceIn(1, 5)
            }
            is DocxBlock.Table -> {
                (block.rows.size * 2).coerceIn(3, 8)
            }
            is DocxBlock.Image -> 4
            else -> 1
        }

        if (currentBlocks.isNotEmpty() && (currentWeight + blockWeight > maxPageWeight)) {
            pages.add(DocxPage(pages.size, currentBlocks.toList()))
            currentBlocks = mutableListOf()
            currentWeight = 0
        }

        currentBlocks.add(Pair(index, block))
        currentWeight += blockWeight
    }

    if (currentBlocks.isNotEmpty()) {
        pages.add(DocxPage(pages.size, currentBlocks.toList()))
    }

    return if (pages.isEmpty()) listOf(DocxPage(0, emptyList())) else pages
}

@Composable
fun DocxViewer(
    file: FileReference,
    modifier: Modifier = Modifier,
    dictionaryEngine: DictionaryEngine? = null,
    isBarsVisible: Boolean = true,
    onToggleImmersive: (() -> Unit)? = null,
    showSearchBar: Boolean? = null,
    onShowSearchBarChange: ((Boolean) -> Unit)? = null,
    onSelectionActiveChange: ((Boolean) -> Unit)? = null,
    onReadingProgressChanged: ((currentPage: Int, totalPages: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    var lookupWordText by remember(file.uriOrPath) { mutableStateOf<String?>(null) }
    var isSelectionActive by remember(file.uriOrPath) { mutableStateOf(false) }
    var selectionResetNonce by remember(file.uriOrPath) { mutableIntStateOf(0) }

    var localFileRef by remember { mutableStateOf<File?>(null) }
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var readingTheme by remember { mutableStateOf(DocxReadingTheme.DAY) }
    var showOutlineDialog by remember { mutableStateOf(false) }
    var fullImagePreview by remember { mutableStateOf<Bitmap?>(null) }

    // Search state
    var internalSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val isSearchActive = showSearchBar ?: internalSearchActive
    val setSearchActive: (Boolean) -> Unit = { active ->
        if (onShowSearchBarChange != null) onShowSearchBarChange(active)
        else internalSearchActive = active
        if (!active) searchQuery = ""
    }
    var searchMatches by remember { mutableStateOf<List<Int>>(emptyList()) } // Block indices
    var currentMatchIndex by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    val docxPrefs = remember(context) {
        context.getSharedPreferences("openfile_docx_prefs", android.content.Context.MODE_PRIVATE)
    }
    val docxPosKey = remember(file.uriOrPath) {
        "pos_${file.uriOrPath.hashCode().toUInt().toString(16)}"
    }
    var restoredDocxPos by remember(file.uriOrPath) { mutableStateOf(false) }

    // Load Document
    val docResult by produceState<Result<DocxDocumentModel>?>(initialValue = null, key1 = file.uriOrPath) {
        value = withContext(Dispatchers.IO) {
            val local = resolveOrCacheLocalFile(file, context)
            localFileRef = local
            if (local != null) {
                try {
                    Result.success(DocxParser.parse(local))
                } catch (e: Exception) {
                    Result.failure(e)
                }
            } else {
                Result.failure(IllegalStateException("File could not be opened."))
            }
        }
    }

    if (docResult == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
            modifier = modifier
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
                            isLegacy -> "Legacy Format (.doc) Not Supported"
                            else -> "Could Not Preview Document"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when {
                            isPassword -> "This document is encrypted or password-protected and cannot be previewed."
                            isLegacy -> "Legacy binary Word (.doc) files are not supported by the built-in desktop renderer. Please convert to .docx or .odt, or open in an external office app."
                            else -> error?.message ?: "An unexpected error occurred while parsing the document."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = {
                                runCatching {
                                    val resolvedUri = localFileRef?.let {
                                        AppManagerEngine.resolveShareableUri(context, it)
                                    } ?: file.uriOrPath.takeIf { it.startsWith("content://", ignoreCase = true) }?.let {
                                        Uri.parse(it)
                                    } ?: return@Button
                                    AppManagerEngine.launchExternalOpenIntent(
                                        context = context,
                                        uri = resolvedUri,
                                        mimeType = file.mimeType.ifBlank { "application/msword" },
                                        displayName = file.displayName,
                                        forceChooser = true,
                                        excludeSelf = true
                                    )
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open in External App")
                        }
                    }
                }
            }
        }
        return
    }

    val doc = result.getOrThrow()
    LaunchedEffect(doc.blocks.size, file.uriOrPath) {
        if (!restoredDocxPos && doc.blocks.isNotEmpty()) {
            restoredDocxPos = true
            val savedIdx = docxPrefs.getInt(docxPosKey, 0).coerceIn(0, (doc.blocks.size - 1).coerceAtLeast(0))
            if (savedIdx > 0) {
                listState.scrollToItem(savedIdx)
            }
        }
    }
    val estimatedTotalPages = remember(doc.blocks.size) {
        if (doc.blocks.isEmpty()) 1 else ((doc.blocks.size + 11) / 12).coerceAtLeast(1)
    }
    LaunchedEffect(listState, doc.blocks.size, estimatedTotalPages, file.uriOrPath) {
        if (doc.blocks.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .collect { firstIdx ->
                docxPrefs.edit().putInt(docxPosKey, firstIdx).apply()
                val estPage = if (!listState.canScrollForward && listState.firstVisibleItemIndex > 0) {
                    estimatedTotalPages
                } else {
                    ((firstIdx / 12) + 1).coerceIn(1, estimatedTotalPages)
                }
                onReadingProgressChanged?.invoke(estPage, estimatedTotalPages)
            }
    }

    // Update search matches when query or document changes
    LaunchedEffect(searchQuery, doc) {
        if (searchQuery.isBlank()) {
            searchMatches = emptyList()
            currentMatchIndex = 0
        } else {
            val q = searchQuery.trim().lowercase()
            val matches = mutableListOf<Int>()
            doc.blocks.forEachIndexed { index, block ->
                val text = when (block) {
                    is DocxBlock.Paragraph -> block.fullText
                    is DocxBlock.Table -> block.rows.joinToString(" ") { r -> r.cells.joinToString(" ") { it.fullText } }
                    else -> ""
                }
                if (text.lowercase().contains(q)) {
                    matches.add(index)
                }
            }
            searchMatches = matches
            currentMatchIndex = 0
            if (matches.isNotEmpty()) {
                listState.animateScrollToItem(matches[0])
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("docx_document_preview")
    ) {
        // -----------------------------------------------------------------------------------------
        // 1. Desktop Document Toolbar
        // -----------------------------------------------------------------------------------------
        AnimatedVisibility(
            visible = isBarsVisible,
            enter = slideInVertically(initialOffsetY = { -it }),
            exit = slideOutVertically(targetOffsetY = { -it })
        ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Surface(
            tonalElevation = 2.dp,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val wordCount = remember(doc) {
                        doc.plainTextSummary.split(Regex("\\s+")).count { it.isNotBlank() }
                    }
                    val readTimeMin = remember(wordCount) { maxOf(1, (wordCount + 199) / 200) }
                    Text(
                        text = "$wordCount words • $readTimeMin min read • ${(zoomScale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    )

                    // Reading Theme Switcher
                    IconButton(
                        onClick = {
                            readingTheme = when (readingTheme) {
                                DocxReadingTheme.DAY -> DocxReadingTheme.SEPIA
                                DocxReadingTheme.SEPIA -> DocxReadingTheme.NIGHT
                                DocxReadingTheme.NIGHT -> DocxReadingTheme.DAY
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = when (readingTheme) {
                                DocxReadingTheme.DAY -> Icons.Default.LightMode
                                DocxReadingTheme.SEPIA -> Icons.Default.Contrast
                                DocxReadingTheme.NIGHT -> Icons.Default.DarkMode
                            },
                            contentDescription = "Theme: ${readingTheme.displayName}",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Zoom Out
                    IconButton(
                        onClick = { zoomScale = (zoomScale - 0.15f).coerceAtLeast(0.70f) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", modifier = Modifier.size(20.dp))
                    }

                    // Zoom In
                    IconButton(
                        onClick = { zoomScale = (zoomScale + 0.15f).coerceAtMost(2.0f) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", modifier = Modifier.size(20.dp))
                    }

                    // Table of Contents / Outline
                    IconButton(
                        onClick = { showOutlineDialog = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Table of Contents", modifier = Modifier.size(20.dp))
                    }

                    // Copy Text
                    IconButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(doc.plainTextSummary))
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy text", modifier = Modifier.size(20.dp))
                    }
                }

                // In-document Search Bar
                AnimatedVisibility(
                    visible = isSearchActive,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Find in document...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        )

                        Text(
                            text = if (searchMatches.isEmpty()) {
                                if (searchQuery.isBlank()) "" else "0 of 0"
                            } else {
                                "${currentMatchIndex + 1} of ${searchMatches.size}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        IconButton(
                            onClick = {
                                if (searchMatches.isNotEmpty()) {
                                    currentMatchIndex = if (currentMatchIndex > 0) currentMatchIndex - 1 else searchMatches.size - 1
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(searchMatches[currentMatchIndex])
                                    }
                                }
                            },
                            enabled = searchMatches.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous")
                        }

                        IconButton(
                            onClick = {
                                if (searchMatches.isNotEmpty()) {
                                    currentMatchIndex = if (currentMatchIndex < searchMatches.size - 1) currentMatchIndex + 1 else 0
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(searchMatches[currentMatchIndex])
                                    }
                                }
                            },
                            enabled = searchMatches.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next")
                        }
                    }
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
        }

        // -----------------------------------------------------------------------------------------
        // 2. Document Paper Viewport (Vertical Scroll)
        // -----------------------------------------------------------------------------------------
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(readingTheme.backgroundColor)
                .pointerInput(onToggleImmersive, isSelectionActive) {
                    detectTapGestures(
                        onTap = {
                            if (isSelectionActive) {
                                isSelectionActive = false
                                selectionResetNonce++
                                onSelectionActiveChange?.invoke(false)
                            } else {
                                onToggleImmersive?.invoke()
                            }
                        }
                    )
                },
            contentAlignment = Alignment.TopCenter
        ) {
            WordLookupTextToolbarProvider(
                onLookupSelectedText = { text -> lookupWordText = text },
                onSearchInDocument = { query ->
                    searchQuery = query
                    setSearchActive(true)
                },
                onSelectionActiveChange = { active ->
                    isSelectionActive = active
                    onSelectionActiveChange?.invoke(active)
                },
                onClearSelection = {
                    isSelectionActive = false
                    selectionResetNonce++
                }
            ) {
                androidx.compose.runtime.key(selectionResetNonce) {
                SelectionContainer {
                    LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp) // Professional desktop reading margin
                        .background(readingTheme.surfaceColor),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = doc.blocks,
                        key = { index, _ -> index }
                    ) { index, block ->
                        val isHighlighted = isSearchActive && searchMatches.getOrNull(currentMatchIndex) == index

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isHighlighted) {
                                        Modifier
                                            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                                            .padding(4.dp)
                                    } else Modifier
                                )
                        ) {
                            when (block) {
                                is DocxBlock.Paragraph -> {
                                    DocxParagraphView(
                                        paragraph = block,
                                        zoomScale = zoomScale,
                                        searchHighlight = if (isSearchActive) searchQuery else null,
                                        readingTheme = readingTheme,
                                        context = context
                                    )
                                }
                                is DocxBlock.Table -> {
                                    DocxTableView(
                                        table = block,
                                        zoomScale = zoomScale,
                                        searchHighlight = if (isSearchActive) searchQuery else null,
                                        readingTheme = readingTheme
                                    )
                                }
                                is DocxBlock.Image -> {
                                    DocxImageView(
                                        image = block,
                                        localFile = localFileRef,
                                        onImageClick = { bmp -> fullImagePreview = bmp }
                                    )
                                }
                                is DocxBlock.PageBreak -> {
                                    DocxPageBreakView()
                                }
                                is DocxBlock.Placeholder -> {
                                    Text(
                                        text = block.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = readingTheme.secondaryTextColor
                                    )
                                }
                            }
                        }
                    }

                    // Footnotes
                    if (doc.footnotes.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(24.dp))
                            HorizontalDivider(thickness = 1.dp, color = readingTheme.borderColor)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Footnotes",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = readingTheme.headingColor
                            )
                            doc.footnotes.forEachIndexed { fIdx, note ->
                                Text(
                                    text = "[${fIdx + 1}] $note",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = readingTheme.secondaryTextColor,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            }
            }

            if (lookupWordText != null && dictionaryEngine != null) {
                WordActionPopupSheet(
                    selectedText = lookupWordText!!,
                    dictionaryEngine = dictionaryEngine,
                    onDismiss = { lookupWordText = null },
                    onSearchInDocument = { query ->
                        lookupWordText = null
                        searchQuery = query
                        setSearchActive(true)
                    }
                )
            }

            // Floating Quick Jump Navigation Buttons (hidden during text selection to prevent overlap)
            androidx.compose.animation.AnimatedVisibility(
                visible = !isSelectionActive && (listState.firstVisibleItemIndex > 2 || listState.canScrollForward),
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    tonalElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (listState.firstVisibleItemIndex > 2) {
                            IconButton(
                                onClick = {
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(0)
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = "Jump to Top",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (listState.canScrollForward) {
                            IconButton(
                                onClick = {
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(maxOf(0, doc.blocks.size - 1))
                                    }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Jump to Bottom",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Outline / Table of Contents Dialog
    // ---------------------------------------------------------------------------------------------
    if (showOutlineDialog) {
        val headings = remember(doc) {
            doc.blocks.mapIndexedNotNull { index, b ->
                if (b is DocxBlock.Paragraph && (b.headingLevel != 0 || b.runs.any { it.fontSizePt >= 16f && it.isBold })) {
                    Triple(index, b.headingLevel, b.fullText)
                } else null
            }
        }

        AlertDialog(
            onDismissRequest = { showOutlineDialog = false },
            containerColor = readingTheme.surfaceColor,
            titleContentColor = readingTheme.textColor,
            textContentColor = readingTheme.secondaryTextColor,
            title = {
                Text("Table of Contents", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            },
            text = {
                if (headings.isEmpty()) {
                    Text("No headings found in this document.", color = readingTheme.secondaryTextColor)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(headings) { _, (blockIndex, level, text) ->
                            val indent = when (level) {
                                -1, 1 -> 0.dp
                                2 -> 16.dp
                                3 -> 32.dp
                                else -> 40.dp
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showOutlineDialog = false
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(blockIndex)
                                        }
                                    }
                                    .padding(start = indent, top = 8.dp, bottom = 8.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = text.ifBlank { "Untitled Section" },
                                    style = if (level <= 1) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall,
                                    color = if (level <= 1) readingTheme.headingColor else readingTheme.textColor
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOutlineDialog = false }) {
                    Text("Close", color = readingTheme.headingColor)
                }
            }
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Full Image Preview Dialog
    // ---------------------------------------------------------------------------------------------
    fullImagePreview?.let { bitmap ->
        Dialog(onDismissRequest = { fullImagePreview = null }) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = readingTheme.surfaceColor,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Full Image Preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { fullImagePreview = null },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = readingTheme.headingColor,
                            contentColor = if (readingTheme.isDark) Color(0xFF0E1B2A) else Color.White
                        )
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

// =================================================================================================
// Sub-composables for Document Blocks
// =================================================================================================

@Composable
private fun DocxParagraphView(
    paragraph: DocxBlock.Paragraph,
    zoomScale: Float,
    searchHighlight: String?,
    readingTheme: DocxReadingTheme,
    context: Context
) {
    val isDark = readingTheme.isDark

    val baseFontSize = when (paragraph.headingLevel) {
        -1 -> 24f // Title
        -2 -> 16f // Subtitle
        1 -> 20f  // Heading 1
        2 -> 17f  // Heading 2
        3 -> 15f  // Heading 3
        4 -> 14f  // Heading 4
        else -> 13.5f // Normal body
    } * zoomScale

    val textAlign = when (paragraph.alignment) {
        CellHorizontalAlignment.CENTER -> TextAlign.Center
        CellHorizontalAlignment.RIGHT -> TextAlign.Right
        CellHorizontalAlignment.JUSTIFY -> TextAlign.Justify
        else -> TextAlign.Start
    }

    val annotated = remember(paragraph, zoomScale, searchHighlight, readingTheme) {
        buildAnnotatedString {
            paragraph.runs.forEach { run ->
                val runFontPt = if (paragraph.headingLevel != 0) baseFontSize else (run.fontSizePt * zoomScale)
                var spanColor = if (run.colorRgb != null) Color(run.colorRgb) else Color.Unspecified
                if (spanColor != Color.Unspecified && isDark && isColorTooDark(spanColor)) {
                    spanColor = readingTheme.textColor
                }

                val bg = if (run.highlightColorRgb != null) Color(run.highlightColorRgb) else Color.Transparent

                val startIdx = length
                withStyle(
                    SpanStyle(
                        fontSize = runFontPt.sp,
                        fontWeight = if (run.isBold || paragraph.headingLevel != 0) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (run.isItalic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = when {
                            run.isUnderline && run.isStrike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                            run.isUnderline -> TextDecoration.Underline
                            run.isStrike -> TextDecoration.LineThrough
                            else -> TextDecoration.None
                        },
                        baselineShift = when {
                            run.isSuperScript -> androidx.compose.ui.text.style.BaselineShift.Superscript
                            run.isSubScript -> androidx.compose.ui.text.style.BaselineShift.Subscript
                            else -> androidx.compose.ui.text.style.BaselineShift.None
                        },
                        color = if (run.linkUrl != null) Color(0xFF1976D2) else spanColor,
                        background = bg
                    )
                ) {
                    append(run.text)
                }

                if (run.linkUrl != null) {
                    try {
                        addLink(
                            LinkAnnotation.Url(
                                url = run.linkUrl,
                                linkInteractionListener = { link ->
                                    try {
                                        val targetUrl = (link as? LinkAnnotation.Url)?.url ?: run.linkUrl
                                        if (DocumentFormatDetector.isSafeExternalLinkUrl(targetUrl)) {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl.trim())))
                                        }
                                    } catch (_: Exception) {}
                                }
                            ),
                            start = startIdx,
                            end = length
                        )
                    } catch (_: Throwable) {
                        addStringAnnotation(
                            tag = "URL",
                            annotation = run.linkUrl,
                            start = startIdx,
                            end = length
                        )
                    }
                }
            }

            // Apply search query highlight
            if (!searchHighlight.isNullOrBlank()) {
                val fullStr = this.toAnnotatedString().text
                var matchIdx = fullStr.indexOf(searchHighlight, ignoreCase = true)
                while (matchIdx >= 0) {
                    addStyle(
                        style = SpanStyle(
                            background = Color(0xFFFFEB3B),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        ),
                        start = matchIdx,
                        end = matchIdx + searchHighlight.length
                    )
                    matchIdx = fullStr.indexOf(searchHighlight, matchIdx + searchHighlight.length, ignoreCase = true)
                }
            }
        }
    }

    val topPadding = when (paragraph.headingLevel) {
        -1, 1 -> 14.dp
        2 -> 10.dp
        3 -> 8.dp
        else -> 2.dp
    }

    val bottomPadding = when (paragraph.headingLevel) {
        -1, 1 -> 6.dp
        2, 3 -> 4.dp
        else -> 2.dp
    }

    val textColor = when {
        paragraph.headingLevel in 1..6 || paragraph.headingLevel == -1 -> readingTheme.headingColor
        else -> readingTheme.textColor
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = bottomPadding)
    ) {
        if (paragraph.bulletPrefix != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (paragraph.indentLevel * 18).dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = paragraph.bulletPrefix,
                    style = TextStyle(
                        fontSize = baseFontSize.sp,
                        fontWeight = FontWeight.Bold,
                        color = readingTheme.headingColor
                    ),
                    modifier = Modifier.padding(end = 6.dp)
                )
                Text(
                    text = annotated,
                    style = TextStyle(
                        fontSize = baseFontSize.sp,
                        textAlign = textAlign,
                        lineHeight = (baseFontSize * 1.35f).sp,
                        color = textColor
                    )
                )
            }
        } else {
            Text(
                text = annotated,
                style = TextStyle(
                    fontSize = baseFontSize.sp,
                    textAlign = textAlign,
                    lineHeight = (baseFontSize * 1.35f).sp,
                    color = textColor
                )
            )
        }
    }
}

@Composable
private fun DocxTableView(
    table: DocxBlock.Table,
    zoomScale: Float,
    searchHighlight: String?,
    readingTheme: DocxReadingTheme
) {
    val scrollState = rememberScrollState()
    val maxCols = remember(table) { table.rows.maxOfOrNull { it.cells.size } ?: 0 }
    val colWidthsDp = remember(table, zoomScale, maxCols) {
        List(maxCols) { cIdx ->
            val maxChars = table.rows.maxOfOrNull { row ->
                row.cells.getOrNull(cIdx)?.fullText?.length ?: 0
            } ?: 6
            (maxChars * 7.5f + 24f).coerceIn(84f, 260f) * zoomScale
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = readingTheme.surfaceColor),
        border = BorderStroke(1.dp, readingTheme.borderColor),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(4.dp)
        ) {
            table.rows.forEachIndexed { rIdx, row ->
                val isHeader = row.isHeader || rIdx == 0
                val rowBg = if (isHeader) {
                    if (readingTheme.isDark) Color(0xFF2C2C2C) else readingTheme.borderColor.copy(alpha = 0.4f)
                } else if (rIdx % 2 == 1) {
                    if (readingTheme.isDark) Color(0xFF242424) else readingTheme.backgroundColor.copy(alpha = 0.5f)
                } else Color.Transparent

                Row(
                    modifier = Modifier
                        .background(rowBg)
                        .border(0.5.dp, readingTheme.borderColor)
                ) {
                    row.cells.forEachIndexed { cIdx, cell ->
                        val cellBg = if (cell.fillRgb != null) Color(cell.fillRgb) else Color.Transparent
                        val effectiveBg = if (cell.fillRgb != null) cellBg else if (rowBg != Color.Transparent) rowBg else readingTheme.surfaceColor
                        val bgLuma = 0.299f * effectiveBg.red + 0.587f * effectiveBg.green + 0.114f * effectiveBg.blue
                        val fgColor = if (kotlin.math.abs((0.299f * readingTheme.textColor.red + 0.587f * readingTheme.textColor.green + 0.114f * readingTheme.textColor.blue) - bgLuma) < 0.30f) {
                            if (bgLuma > 0.5f) Color(0xFF1F1F1F) else Color.White
                        } else {
                            readingTheme.textColor
                        }
                        val colWidth = colWidthsDp.getOrElse(cIdx) { 120f * zoomScale }.dp

                        Box(
                            modifier = Modifier
                                .width(colWidth)
                                .border(0.5.dp, readingTheme.borderColor)
                                .background(cellBg)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            val cellText = cell.fullText
                            val isHighlighted = !searchHighlight.isNullOrBlank() && cellText.contains(searchHighlight, ignoreCase = true)

                            Text(
                                text = cellText,
                                style = TextStyle(
                                    fontSize = (12f * zoomScale).sp,
                                    fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isHighlighted) Color.Black else fgColor,
                                    background = if (isHighlighted) Color(0xFFFFEB3B) else Color.Transparent
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocxImageView(
    image: DocxBlock.Image,
    localFile: File?,
    onImageClick: (Bitmap) -> Unit
) {
    if (localFile == null) return

    val bitmapState by produceState<Bitmap?>(initialValue = null, key1 = image.mediaEntryPath) {
        value = withContext(Dispatchers.IO) {
            SlideMediaCache.getOrDecode(
                zipFile = localFile,
                entryPath = image.mediaEntryPath,
                targetWidth = 1080,
                targetHeight = 800
            )
        }
    }

    bitmapState?.let { bitmap ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val aspect = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.3f, 4.0f)
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = image.caption ?: "Document Image",
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .heightIn(max = 360.dp)
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .clickable { onImageClick(bitmap) }
            )
            if (!image.caption.isNullOrBlank()) {
                Text(
                    text = image.caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DocxPageBreakView() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = "  Page Break  ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline
        )
        HorizontalDivider(modifier = Modifier.weight(1f), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

// =================================================================================================
// Color Utilities
// =================================================================================================

private fun Color.isDark(): Boolean {
    val luminance = 0.299f * red + 0.587f * green + 0.114f * blue
    return luminance < 0.5f
}

private fun isColorTooDark(color: Color): Boolean {
    val luminance = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    return luminance < 0.35f
}
