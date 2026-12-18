package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.core.document.DocumentOcrAndTextEngine
import com.example.core.document.NormalizedSelectionRect
import com.example.core.document.PageTextContent
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Represents an active inline multi-word / multi-line text selection on a specific PDF page.
 */
data class PdfPageSelectionState(
    val pageIndex: Int,
    val startWordIndex: Int,
    val endWordIndex: Int
) {
    val normalizedStart: Int get() = minOf(startWordIndex, endWordIndex)
    val normalizedEnd: Int get() = maxOf(startWordIndex, endWordIndex)
}

internal fun pageNormToCardPx(
    normX: Float,
    normY: Float,
    cardWidthPx: Float,
    cardHeightPx: Float,
    isPageWiseZoom: Boolean,
    transform: PdfPageTransform
): Offset {
    val baseX = normX * cardWidthPx
    val baseY = normY * cardHeightPx
    if (!isPageWiseZoom) return Offset(baseX, baseY)
    val cx = cardWidthPx * 0.5f
    val cy = cardHeightPx * 0.5f
    return Offset(
        x = (baseX - cx) * transform.scale + cx + transform.offsetX,
        y = (baseY - cy) * transform.scale + cy + transform.offsetY
    )
}

internal fun cardPxToPageNorm(
    cardX: Float,
    cardY: Float,
    cardWidthPx: Float,
    cardHeightPx: Float,
    isPageWiseZoom: Boolean,
    transform: PdfPageTransform
): Offset {
    if (cardWidthPx <= 0f || cardHeightPx <= 0f) return Offset.Zero
    val unscaledX = if (isPageWiseZoom) {
        val cx = cardWidthPx * 0.5f
        ((cardX - cx - transform.offsetX) / transform.scale) + cx
    } else {
        cardX
    }
    val unscaledY = if (isPageWiseZoom) {
        val cy = cardHeightPx * 0.5f
        ((cardY - cy - transform.offsetY) / transform.scale) + cy
    } else {
        cardY
    }
    return Offset(
        x = (unscaledX / cardWidthPx).coerceIn(0f, 1f),
        y = (unscaledY / cardHeightPx).coerceIn(0f, 1f)
    )
}

/**
 * Draws the translucent multi-line selection highlight rects directly aligned to the PDF bitmap
 * inside the page's zoom transform layer.
 */
@Composable
internal fun PdfSelectionHighlightCanvas(
    selectionRects: List<NormalizedSelectionRect>,
    highlightColor: Color,
    modifier: Modifier = Modifier
) {
    if (selectionRects.isEmpty()) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val padX = 2.dp.toPx()
        val padY = 1.dp.toPx()
        selectionRects.forEach { rect ->
            drawRect(
                color = highlightColor,
                topLeft = Offset(
                    x = (rect.left * w - padX).coerceAtLeast(0f),
                    y = (rect.top * h - padY).coerceAtLeast(0f)
                ),
                size = Size(
                    width = ((rect.right - rect.left) * w + padX * 2f).coerceAtLeast(2f),
                    height = ((rect.bottom - rect.top) * h + padY * 2f).coerceAtLeast(2f)
                )
            )
        }
    }
}

/**
 * Native-style interactive overlay rendered on top of a PDF page card whenever text is selected
 * on that page. Provides:
 * - Crisp, unscaled Material 3 draggable teardrop start & end handles supporting multi-line drag
 * - Compact floating inline action pill (`Copy`, `Search`, `Select All`, `⋮` overflow menu)
 *   anchored cleanly above or below the selected text and clamped within the page card bounds.
 */
@Composable
internal fun PdfInlineSelectionOverlay(
    pageContent: PageTextContent,
    selection: PdfPageSelectionState,
    transform: PdfPageTransform,
    isPageWiseZoom: Boolean,
    isDraggingHandle: Boolean,
    onDraggingHandleChange: (Boolean) -> Unit,
    onSelectionRangeChange: (startIndex: Int, endIndex: Int) -> Unit,
    onCopy: () -> Unit,
    onSearch: () -> Unit,
    onSelectAll: () -> Unit,
    onFindInDocument: () -> Unit,
    onShare: () -> Unit,
    onSearchWeb: () -> Unit,
    onOpenPageTextSheet: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val words = pageContent.words
    if (words.isEmpty()) return

    val lo = selection.normalizedStart.coerceIn(0, words.lastIndex)
    val hi = selection.normalizedEnd.coerceIn(0, words.lastIndex)
    val startWord = words[lo]
    val endWord = words[hi]
    val selectionRects = remember(pageContent, lo, hi) {
        DocumentOcrAndTextEngine.computeSelectionLineRects(pageContent, lo, hi)
    }

    val latestSelection by rememberUpdatedState(selection)
    val latestTransform by rememberUpdatedState(transform)
    val latestIsPageWiseZoom by rememberUpdatedState(isPageWiseZoom)
    val latestOnRangeChange by rememberUpdatedState(onSelectionRangeChange)
    val latestOnDraggingChange by rememberUpdatedState(onDraggingHandleChange)

    val density = LocalDensity.current
    val handleSizeDp = 22.dp
    val handleSizePx = with(density) { handleSizeDp.toPx() }
    val hitRadiusPx = with(density) { 34.dp.toPx() }
    val fingerLiftOffsetPx = with(density) { 16.dp.toPx() }
    val handleColor = MaterialTheme.colorScheme.primary
    val handleOutlineColor = MaterialTheme.colorScheme.surface

    var toolbarSizePx by remember { mutableStateOf(IntSize.Zero) }

    // Drive initial spring entrance animation on first appearance + hide/show around handle drags
    val toolbarVisibleState = remember { MutableTransitionState(false) }
    LaunchedEffect(isDraggingHandle) {
        toolbarVisibleState.targetState = !isDraggingHandle
    }

    // Pop-in spring for teardrop handles on first appearance + subtle lift while dragging
    val handleEntranceScale = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) {
        handleEntranceScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
    }
    val dragLiftScale by animateFloatAsState(
        targetValue = if (isDraggingHandle) 1.16f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "handle_drag_scale"
    )
    val effectiveHandleScale = handleEntranceScale.value * dragLiftScale

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val cardWidthPx = with(density) { maxWidth.toPx() }
        val cardHeightPx = with(density) { maxHeight.toPx() }

        val startAnchorPx = pageNormToCardPx(
            normX = startWord.left,
            normY = startWord.bottom,
            cardWidthPx = cardWidthPx,
            cardHeightPx = cardHeightPx,
            isPageWiseZoom = isPageWiseZoom,
            transform = transform
        )
        val endAnchorPx = pageNormToCardPx(
            normX = endWord.right,
            normY = endWord.bottom,
            cardWidthPx = cardWidthPx,
            cardHeightPx = cardHeightPx,
            isPageWiseZoom = isPageWiseZoom,
            transform = transform
        )

        val startHandleCenterPx = Offset(
            x = startAnchorPx.x - handleSizePx * 0.5f,
            y = startAnchorPx.y + handleSizePx * 0.5f
        )
        val endHandleCenterPx = Offset(
            x = endAnchorPx.x + handleSizePx * 0.5f,
            y = endAnchorPx.y + handleSizePx * 0.5f
        )

        val latestStartCenter by rememberUpdatedState(startHandleCenterPx)
        val latestEndCenter by rememberUpdatedState(endHandleCenterPx)
        val latestCardW by rememberUpdatedState(cardWidthPx)
        val latestCardH by rememberUpdatedState(cardHeightPx)

        // Stationary full-card gesture detector that claims drag gestures ONLY when touching a handle
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(pageContent) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startDist = hypot(
                            down.position.x - latestStartCenter.x,
                            down.position.y - latestStartCenter.y
                        )
                        val endDist = hypot(
                            down.position.x - latestEndCenter.x,
                            down.position.y - latestEndCenter.y
                        )

                        val draggingStart = when {
                            startDist <= hitRadiusPx && endDist <= hitRadiusPx -> startDist <= endDist
                            startDist <= hitRadiusPx -> true
                            endDist <= hitRadiusPx -> false
                            else -> null
                        } ?: return@awaitEachGesture

                        // Claim touch so LazyColumn and page zoom/tap do not compete
                        down.consume()
                        latestOnDraggingChange(true)
                        val fixedAnchor = if (draggingStart) {
                            latestSelection.normalizedEnd
                        } else {
                            latestSelection.normalizedStart
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                change.consume()

                                // Lift pointer slightly upward so text above fingertip is targeted
                                val norm = cardPxToPageNorm(
                                    cardX = change.position.x,
                                    cardY = (change.position.y - fingerLiftOffsetPx).coerceAtLeast(0f),
                                    cardWidthPx = latestCardW,
                                    cardHeightPx = latestCardH,
                                    isPageWiseZoom = latestIsPageWiseZoom,
                                    transform = latestTransform
                                )
                                val targetIdx = DocumentOcrAndTextEngine.findNearestWordIndex(
                                    pageContent = pageContent,
                                    normX = norm.x,
                                    normY = norm.y
                                )
                                if (targetIdx >= 0) {
                                    latestOnRangeChange(
                                        minOf(fixedAnchor, targetIdx),
                                        maxOf(fixedAnchor, targetIdx)
                                    )
                                }
                            }
                        } finally {
                            latestOnDraggingChange(false)
                        }
                    }
                }
        )

        // Start Teardrop Handle (top-right corner points to bottom-left of start word)
        val startHandleShape = RoundedCornerShape(
            topStartPercent = 50,
            topEndPercent = 0,
            bottomStartPercent = 50,
            bottomEndPercent = 50
        )
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (startAnchorPx.x - handleSizePx).roundToInt(),
                        y = startAnchorPx.y.roundToInt()
                    )
                }
                .size(handleSizeDp)
                .graphicsLayer {
                    scaleX = effectiveHandleScale
                    scaleY = effectiveHandleScale
                    transformOrigin = TransformOrigin(1f, 0f)
                }
                .shadow(elevation = if (isDraggingHandle) 7.dp else 4.dp, shape = startHandleShape)
                .clip(startHandleShape)
                .background(handleColor)
                .semantics { contentDescription = "Selection start handle" }
                .testTag("pdf_selection_start_handle")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(1.5.dp)
                    .clip(startHandleShape)
                    .background(handleColor)
            )
            // Subtle inner highlight ring for visibility on both light and dark PDFs
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = handleOutlineColor.copy(alpha = 0.35f),
                    radius = size.minDimension * 0.22f,
                    center = Offset(size.width * 0.5f, size.height * 0.5f)
                )
            }
        }

        // End Teardrop Handle (top-left corner points to bottom-right of end word)
        val endHandleShape = RoundedCornerShape(
            topStartPercent = 0,
            topEndPercent = 50,
            bottomStartPercent = 50,
            bottomEndPercent = 50
        )
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = endAnchorPx.x.roundToInt(),
                        y = endAnchorPx.y.roundToInt()
                    )
                }
                .size(handleSizeDp)
                .graphicsLayer {
                    scaleX = effectiveHandleScale
                    scaleY = effectiveHandleScale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .shadow(elevation = if (isDraggingHandle) 7.dp else 4.dp, shape = endHandleShape)
                .clip(endHandleShape)
                .background(handleColor)
                .semantics { contentDescription = "Selection end handle" }
                .testTag("pdf_selection_end_handle")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = handleOutlineColor.copy(alpha = 0.35f),
                    radius = size.minDimension * 0.22f,
                    center = Offset(size.width * 0.5f, size.height * 0.5f)
                )
            }
        }

        // Compute floating inline pill position cleanly clamped inside the page card bounds
        val minNormLeft = selectionRects.minOf { it.left }
        val maxNormRight = selectionRects.maxOf { it.right }
        val minNormTop = selectionRects.minOf { it.top }
        val maxNormBottom = selectionRects.maxOf { it.bottom }

        val selTopLeftPx = pageNormToCardPx(
            normX = minNormLeft,
            normY = minNormTop,
            cardWidthPx = cardWidthPx,
            cardHeightPx = cardHeightPx,
            isPageWiseZoom = isPageWiseZoom,
            transform = transform
        )
        val selBottomRightPx = pageNormToCardPx(
            normX = maxNormRight,
            normY = maxNormBottom,
            cardWidthPx = cardWidthPx,
            cardHeightPx = cardHeightPx,
            isPageWiseZoom = isPageWiseZoom,
            transform = transform
        )

        val marginPx = with(density) { 8.dp.toPx() }
        val gapAbovePx = with(density) { 10.dp.toPx() }
        val gapBelowHandlesPx = with(density) { 32.dp.toPx() }
        val estToolbarW = if (toolbarSizePx.width > 0) toolbarSizePx.width.toFloat() else with(density) { 260.dp.toPx() }
        val estToolbarH = if (toolbarSizePx.height > 0) toolbarSizePx.height.toFloat() else with(density) { 48.dp.toPx() }

        val centerX = (selTopLeftPx.x + selBottomRightPx.x) * 0.5f
        val maxAllowedX = (cardWidthPx - estToolbarW - marginPx).coerceAtLeast(marginPx)
        val toolbarX = (centerX - estToolbarW * 0.5f).coerceIn(marginPx, maxAllowedX)

        val preferredAboveY = selTopLeftPx.y - estToolbarH - gapAbovePx
        val preferredBelowY = selBottomRightPx.y + gapBelowHandlesPx
        val maxAllowedY = (cardHeightPx - estToolbarH - marginPx).coerceAtLeast(marginPx)

        val isPlacedAbove = preferredAboveY >= marginPx
        val toolbarY = when {
            isPlacedAbove -> preferredAboveY
            preferredBelowY <= maxAllowedY -> preferredBelowY
            else -> marginPx
        }.coerceIn(marginPx, maxAllowedY)

        AnimatedVisibility(
            visibleState = toolbarVisibleState,
            enter = fadeIn(animationSpec = tween(durationMillis = 180)) +
                scaleIn(
                    initialScale = 0.84f,
                    transformOrigin = TransformOrigin(0.5f, if (isPlacedAbove) 1f else 0f),
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMedium
                    )
                ) +
                slideInVertically(
                    initialOffsetY = { height -> if (isPlacedAbove) height / 3 else -height / 3 },
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMedium
                    )
                ),
            exit = fadeOut(animationSpec = tween(durationMillis = 120)) +
                scaleOut(
                    targetScale = 0.88f,
                    transformOrigin = TransformOrigin(0.5f, if (isPlacedAbove) 1f else 0f),
                    animationSpec = tween(durationMillis = 120)
                ) +
                slideOutVertically(
                    targetOffsetY = { height -> if (isPlacedAbove) height / 4 else -height / 4 },
                    animationSpec = tween(durationMillis = 120)
                ),
            modifier = Modifier
                .offset { IntOffset(toolbarX.roundToInt(), toolbarY.roundToInt()) }
                .zIndex(20f)
                .onSizeChanged { toolbarSizePx = it }
        ) {
            PdfInlineSelectionToolbar(
                onCopy = onCopy,
                onSearch = onSearch,
                onSelectAll = onSelectAll,
                onFindInDocument = onFindInDocument,
                onShare = onShare,
                onSearchWeb = onSearchWeb,
                onOpenPageTextSheet = onOpenPageTextSheet,
                onClearSelection = onClearSelection
            )
        }
    }
}

@Composable
private fun PdfInlineSelectionToolbar(
    onCopy: () -> Unit,
    onSearch: () -> Unit,
    onSelectAll: () -> Unit,
    onFindInDocument: () -> Unit,
    onShare: () -> Unit,
    onSearchWeb: () -> Unit,
    onOpenPageTextSheet: () -> Unit,
    onClearSelection: () -> Unit
) {
    var overflowExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 10.dp,
        tonalElevation = 6.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.12f)
        ),
        modifier = Modifier.testTag("pdf_inline_selection_toolbar")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier.padding(start = 6.dp, end = 2.dp)
        ) {
            InlineToolbarActionText(
                label = "Copy",
                onClick = onCopy,
                testTag = "pdf_inline_copy"
            )
            InlineToolbarActionText(
                label = "Search",
                onClick = onSearch,
                testTag = "pdf_inline_search"
            )
            InlineToolbarActionText(
                label = "Select All",
                onClick = onSelectAll,
                testTag = "pdf_inline_select_all"
            )

            Box {
                IconButton(
                    onClick = { overflowExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pdf_inline_more")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "More text selection actions",
                        tint = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = overflowExpanded,
                    onDismissRequest = { overflowExpanded = false },
                    modifier = Modifier.testTag("pdf_inline_overflow_menu")
                ) {
                    DropdownMenuItem(
                        text = { Text("Find in Document") },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            overflowExpanded = false
                            onFindInDocument()
                        },
                        modifier = Modifier.testTag("pdf_inline_menu_find")
                    )
                    DropdownMenuItem(
                        text = { Text("Share") },
                        leadingIcon = {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            overflowExpanded = false
                            onShare()
                        },
                        modifier = Modifier.testTag("pdf_inline_menu_share")
                    )
                    DropdownMenuItem(
                        text = { Text("Search Web") },
                        leadingIcon = {
                            Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            overflowExpanded = false
                            onSearchWeb()
                        },
                        modifier = Modifier.testTag("pdf_inline_menu_web")
                    )
                    DropdownMenuItem(
                        text = { Text("Page Text View") },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Filled.Article,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            overflowExpanded = false
                            onOpenPageTextSheet()
                        },
                        modifier = Modifier.testTag("pdf_inline_menu_page_text")
                    )
                    DropdownMenuItem(
                        text = { Text("Clear Selection") },
                        leadingIcon = {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = {
                            overflowExpanded = false
                            onClearSelection()
                        },
                        modifier = Modifier.testTag("pdf_inline_menu_clear")
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineToolbarActionText(
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            maxLines = 1
        )
    }
}
