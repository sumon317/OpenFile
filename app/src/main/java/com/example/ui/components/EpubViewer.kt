package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color as AndroidColor
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.document.EpubBookMetadata
import com.example.core.document.EpubBookReader
import com.example.core.document.EpubReaderTheme
import com.example.core.model.FileReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.security.MessageDigest

private data class EpubReadingPosition(
    val spineIndex: Int,
    val scrollRatio: Float,
    val fontSizeSp: Int,
    val theme: EpubReaderTheme
)

private object EpubReadingPositionStore {
    private const val PREFS_NAME = "openfile_epub_positions"

    private fun keyFor(uriOrPath: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(uriOrPath.toByteArray(Charsets.UTF_8))
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }

    fun load(context: Context, uriOrPath: String): EpubReadingPosition {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val k = keyFor(uriOrPath)
        val defaultTheme = prefs.getString("global_theme", EpubReaderTheme.DAY.name)
            ?.let { name -> runCatching { EpubReaderTheme.valueOf(name) }.getOrNull() }
            ?: EpubReaderTheme.DAY
        val defaultFont = prefs.getInt("global_font_sp", 18).coerceIn(13, 28)
        return EpubReadingPosition(
            spineIndex = prefs.getInt("${k}_spine", 0).coerceAtLeast(0),
            scrollRatio = prefs.getFloat("${k}_scroll", 0f).coerceIn(0f, 1f),
            fontSizeSp = defaultFont,
            theme = defaultTheme
        )
    }

    fun savePosition(context: Context, uriOrPath: String, spineIndex: Int, scrollRatio: Float) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val k = keyFor(uriOrPath)
        prefs.edit()
            .putInt("${k}_spine", spineIndex.coerceAtLeast(0))
            .putFloat("${k}_scroll", scrollRatio.coerceIn(0f, 1f))
            .apply()
    }

    fun saveTypography(context: Context, fontSizeSp: Int, theme: EpubReaderTheme) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt("global_font_sp", fontSizeSp.coerceIn(13, 28))
            .putString("global_theme", theme.name)
            .apply()
    }
}

/**
 * Sandboxed built-in EPUB reader MVP (#40 Phase 3):
 * - Ordered reading spine & TOC sheet
 * - Network-disabled WebView serving only safe relative entries inside the EPUB ZIP
 * - Day / Warm / Night themes, font size controls, and automatic RTL/Arabic detection
 * - Persistent `(uriHash, spineIndex, scrollRatio)` resume state
 */
/**
 * Pure LTR/RTL horizontal swipe-to-chapter mapping for EPUB Reader (#61).
 * LTR: Swipe Left (deltaX < 0) = Next (+1), Swipe Right (deltaX > 0) = Previous (-1).
 * RTL: Swipe Right (deltaX > 0) = Next (+1), Swipe Left (deltaX < 0) = Previous (-1).
 */
fun resolveEpubSwipeDelta(deltaX: Float, isRtl: Boolean): Int {
    if (deltaX == 0f) return 0
    return if (isRtl) {
        if (deltaX > 0f) 1 else -1
    } else {
        if (deltaX < 0f) 1 else -1
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun EpubDocumentViewer(
    file: FileReference,
    isBarsVisible: Boolean = true,
    onToggleImmersive: (() -> Unit)? = null,
    onOpenExternal: (() -> Unit)? = null,
    onOpenMore: (() -> Unit)? = null,
    onReaderThemeChanged: ((EpubReaderTheme) -> Unit)? = null,
    onReadingProgressChanged: ((currentPage: Int, totalPages: Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val gesturesEnabled = LocalGesturesEnabled.current
    val saved = remember(file.uriOrPath) { EpubReadingPositionStore.load(context, file.uriOrPath) }

    var book by remember(file.uriOrPath) { mutableStateOf<EpubBookMetadata?>(null) }
    var isLoadingBook by remember(file.uriOrPath) { mutableStateOf(true) }
    var currentSpineIndex by remember(file.uriOrPath) { mutableIntStateOf(saved.spineIndex) }
    var fontSizeSp by remember(file.uriOrPath) { mutableIntStateOf(saved.fontSizeSp) }
    var readerTheme by remember(file.uriOrPath) { mutableStateOf(saved.theme) }
    var chapterPayload by remember(file.uriOrPath) { mutableStateOf<Pair<String, String>?>(null) }
    var showTocSheet by remember { mutableStateOf(false) }
    var pendingRestoreScrollRatio by remember(file.uriOrPath) { mutableStateOf(saved.scrollRatio) }
    var activeWebView by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(readerTheme) {
        onReaderThemeChanged?.invoke(readerTheme)
    }

    LaunchedEffect(file.uriOrPath) {
        isLoadingBook = true
        val loaded = withContext(Dispatchers.IO) { EpubBookReader.loadBook(context, file) }
        book = loaded
        if (loaded != null && loaded.chapters.isNotEmpty()) {
            currentSpineIndex = currentSpineIndex.coerceIn(0, loaded.chapters.lastIndex)
        }
        isLoadingBook = false
    }

    val currentChapter = book?.chapters?.getOrNull(currentSpineIndex)
    val expectedTagKey = currentChapter?.let { "${it.zipPath}|${readerTheme.name}|$fontSizeSp" }
    val latestGesturesEnabled by androidx.compose.runtime.rememberUpdatedState(gesturesEnabled)
    val latestBook by androidx.compose.runtime.rememberUpdatedState(book)
    val latestSpineIndex by androidx.compose.runtime.rememberUpdatedState(currentSpineIndex)

    LaunchedEffect(book, currentSpineIndex) {
        val total = book?.chapters?.size ?: 0
        if (total > 0) {
            onReadingProgressChanged?.invoke(currentSpineIndex + 1, total)
        }
    }

    LaunchedEffect(book, expectedTagKey) {
        val loadedBook = book ?: return@LaunchedEffect
        val chap = currentChapter ?: return@LaunchedEffect
        val key = expectedTagKey ?: return@LaunchedEffect
        val html = withContext(Dispatchers.IO) {
            val raw = EpubBookReader.readEntryBytes(context, file, chap.zipPath)
                ?.toString(Charsets.UTF_8)
                ?: "<p>Unable to load chapter.</p>"
            EpubBookReader.prepareChapterHtml(
                rawHtml = raw,
                chapterZipPath = chap.zipPath,
                theme = readerTheme,
                fontSizeSp = fontSizeSp,
                bookLanguage = loadedBook.language
            )
        }
        chapterPayload = key to html
    }

    DisposableEffect(file.uriOrPath, currentSpineIndex) {
        onDispose {
            activeWebView?.let { wv ->
                val maxScroll = (wv.contentHeight * wv.resources.displayMetrics.density - wv.height).coerceAtLeast(1f)
                val ratio = (wv.scrollY / maxScroll).coerceIn(0f, 1f)
                EpubReadingPositionStore.savePosition(context, file.uriOrPath, currentSpineIndex, ratio)
            }
        }
    }

    val bgComposeColor = Color(AndroidColor.parseColor(readerTheme.bgHex))
    val barBg = when (readerTheme) {
        EpubReaderTheme.DAY -> Color(0xF0FFFFFF)
        EpubReaderTheme.WARM -> Color(0xF0EFE1C6)
        EpubReaderTheme.NIGHT -> Color(0xEC1A1D26)
    }
    val barFg = when (readerTheme) {
        EpubReaderTheme.DAY -> Color(0xFF1E222A)
        EpubReaderTheme.WARM -> Color(0xFF3E2F1C)
        EpubReaderTheme.NIGHT -> Color(0xFFE6E9F0)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgComposeColor)
            .testTag("epub_reader_root")
    ) {
        when {
            isLoadingBook -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
            book == null || book!!.chapters.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Unable to open this EPUB in the built-in reader.",
                        style = MaterialTheme.typography.titleMedium,
                        color = barFg
                    )
                    Text(
                        text = "It may be DRM-protected or use an unsupported package structure.",
                        style = MaterialTheme.typography.bodySmall,
                        color = barFg.copy(alpha = 0.72f)
                    )
                    if (onOpenExternal != null) {
                        Button(onClick = onOpenExternal) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open With External Reader")
                        }
                    }
                }
            }
            else -> {
                val payload = chapterPayload
                val chapterBaseUrl = "https://${EpubBookReader.VIRTUAL_HOST}/${currentChapter?.zipPath.orEmpty()}"
                if (payload != null) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("epub_webview"),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = false
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                // Allow virtual epub.openfile.local requests to reach shouldInterceptRequest;
                                // all external network URLs are strictly blocked below with HTTP 403.
                                settings.blockNetworkLoads = false
                                settings.blockNetworkImage = false
                                settings.builtInZoomControls = false
                                settings.displayZoomControls = false
                                setBackgroundColor(AndroidColor.parseColor(readerTheme.bgHex))
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean = true

                                    override fun shouldInterceptRequest(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): WebResourceResponse? {
                                        val url = request.url
                                        val scheme = url.scheme.orEmpty().lowercase()
                                        // loadDataWithBaseURL submits the main chapter HTML via data:
                                        if (scheme == "data" || scheme == "about") {
                                            return null
                                        }
                                        if (scheme != "https" || url.host != EpubBookReader.VIRTUAL_HOST) {
                                            return WebResourceResponse(
                                                "text/plain",
                                                "UTF-8",
                                                403,
                                                "Blocked",
                                                emptyMap(),
                                                ByteArrayInputStream(ByteArray(0))
                                            )
                                        }
                                        val relPath = url.path?.trimStart('/').orEmpty()
                                        val bytes = EpubBookReader.readEntryBytes(ctx, file, relPath) ?: return null
                                        val mime = EpubBookReader.guessAssetMimeType(relPath)
                                        return WebResourceResponse(mime, "UTF-8", ByteArrayInputStream(bytes))
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        val ratio = pendingRestoreScrollRatio
                                        if (ratio > 0.01f) {
                                            pendingRestoreScrollRatio = 0f
                                            view.postDelayed({
                                                val maxScroll = (view.contentHeight * view.resources.displayMetrics.density - view.height).coerceAtLeast(0f)
                                                view.scrollTo(0, (maxScroll * ratio).toInt())
                                            }, 120L)
                                        }
                                    }
                                }
                                setOnClickListener { onToggleImmersive?.invoke() }
                                val swipeThresholdPx = 88f * resources.displayMetrics.density
                                var downX = 0f
                                var downY = 0f
                                var sawMultiTouch = false
                                var trackingSwipe = false
                                setOnTouchListener { _, ev ->
                                    if (!latestGesturesEnabled) {
                                        trackingSwipe = false
                                        return@setOnTouchListener false
                                    }
                                    when (ev.actionMasked) {
                                        android.view.MotionEvent.ACTION_DOWN -> {
                                            downX = ev.x
                                            downY = ev.y
                                            sawMultiTouch = false
                                            trackingSwipe = true
                                        }
                                        android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                                            sawMultiTouch = true
                                            trackingSwipe = false
                                        }
                                        android.view.MotionEvent.ACTION_UP -> {
                                            if (trackingSwipe && !sawMultiTouch) {
                                                val dx = ev.x - downX
                                                val dy = ev.y - downY
                                                val absDx = kotlin.math.abs(dx)
                                                val absDy = kotlin.math.abs(dy)
                                                if (absDx >= swipeThresholdPx && absDx > absDy * 1.8f) {
                                                    val loadedBook = latestBook
                                                    if (loadedBook != null && loadedBook.chapters.isNotEmpty()) {
                                                        val delta = resolveEpubSwipeDelta(dx, loadedBook.isBookRtl)
                                                        val target = (latestSpineIndex + delta).coerceIn(0, loadedBook.chapters.lastIndex)
                                                        if (target != latestSpineIndex) {
                                                            pendingRestoreScrollRatio = 0f
                                                            currentSpineIndex = target
                                                            EpubReadingPositionStore.savePosition(context, file.uriOrPath, target, 0f)
                                                            trackingSwipe = false
                                                            return@setOnTouchListener true
                                                        }
                                                    }
                                                }
                                            }
                                            trackingSwipe = false
                                        }
                                        android.view.MotionEvent.ACTION_CANCEL -> {
                                            trackingSwipe = false
                                        }
                                    }
                                    false
                                }
                                activeWebView = this
                            }
                        },
                        update = { wv ->
                            activeWebView = wv
                            wv.setBackgroundColor(AndroidColor.parseColor(readerTheme.bgHex))
                            val (loadedKey, loadedHtml) = payload
                            if (wv.tag != loadedKey) {
                                wv.tag = loadedKey
                                wv.loadDataWithBaseURL(chapterBaseUrl, loadedHtml, "text/html", "UTF-8", null)
                            }
                        }
                    )
                }
            }
        }

        val loadedBook = book
        if (loadedBook != null && loadedBook.chapters.isNotEmpty()) {
            AnimatedVisibility(
                visible = isBarsVisible,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .barSwipeUpGesture(if (gesturesEnabled) onOpenMore else null)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = barBg,
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.testTag("epub_floating_bar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            enabled = currentSpineIndex > 0,
                            onClick = {
                                pendingRestoreScrollRatio = 0f
                                currentSpineIndex = (currentSpineIndex - 1).coerceAtLeast(0)
                                EpubReadingPositionStore.savePosition(context, file.uriOrPath, currentSpineIndex, 0f)
                            },
                            modifier = Modifier.size(40.dp).testTag("epub_prev_chapter")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous chapter",
                                tint = if (currentSpineIndex > 0) barFg else barFg.copy(alpha = 0.3f)
                            )
                        }
                        Surface(
                            onClick = { showTocSheet = true },
                            color = Color.Transparent,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("epub_toc_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.FormatListBulleted,
                                    contentDescription = "Table of Contents",
                                    tint = barFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${currentSpineIndex + 1}/${loadedBook.chapters.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = barFg
                                )
                            }
                        }
                        IconButton(
                            enabled = fontSizeSp > 13,
                            onClick = {
                                fontSizeSp = (fontSizeSp - 2).coerceAtLeast(13)
                                EpubReadingPositionStore.saveTypography(context, fontSizeSp, readerTheme)
                            },
                            modifier = Modifier.size(36.dp).testTag("epub_font_dec")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Smaller text", tint = barFg, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = "$fontSizeSp",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = barFg
                        )
                        IconButton(
                            enabled = fontSizeSp < 28,
                            onClick = {
                                fontSizeSp = (fontSizeSp + 2).coerceAtMost(28)
                                EpubReadingPositionStore.saveTypography(context, fontSizeSp, readerTheme)
                            },
                            modifier = Modifier.size(36.dp).testTag("epub_font_inc")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Larger text", tint = barFg, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                val next = when (readerTheme) {
                                    EpubReaderTheme.DAY -> EpubReaderTheme.WARM
                                    EpubReaderTheme.WARM -> EpubReaderTheme.NIGHT
                                    EpubReaderTheme.NIGHT -> EpubReaderTheme.DAY
                                }
                                readerTheme = next
                                EpubReadingPositionStore.saveTypography(context, fontSizeSp, next)
                            },
                            modifier = Modifier.size(40.dp).testTag("epub_theme_toggle")
                        ) {
                            Icon(
                                imageVector = when (readerTheme) {
                                    EpubReaderTheme.DAY -> Icons.Filled.LightMode
                                    EpubReaderTheme.WARM -> Icons.Filled.WbSunny
                                    EpubReaderTheme.NIGHT -> Icons.Filled.DarkMode
                                },
                                contentDescription = "Theme: ${readerTheme.label}",
                                tint = barFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            enabled = currentSpineIndex < loadedBook.chapters.lastIndex,
                            onClick = {
                                pendingRestoreScrollRatio = 0f
                                currentSpineIndex = (currentSpineIndex + 1).coerceAtMost(loadedBook.chapters.lastIndex)
                                EpubReadingPositionStore.savePosition(context, file.uriOrPath, currentSpineIndex, 0f)
                            },
                            modifier = Modifier.size(40.dp).testTag("epub_next_chapter")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next chapter",
                                tint = if (currentSpineIndex < loadedBook.chapters.lastIndex) barFg else barFg.copy(alpha = 0.3f)
                            )
                        }
                        if (onOpenMore != null) {
                            IconButton(
                                onClick = onOpenMore,
                                modifier = Modifier.size(40.dp).testTag("epub_more_button")
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "More actions",
                                    tint = barFg,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTocSheet && book != null) {
        val loadedBook = book!!
        val tocBg = when (readerTheme) {
            EpubReaderTheme.DAY -> Color(0xFFFFFFFF)
            EpubReaderTheme.WARM -> Color(0xFFF4EAD5)
            EpubReaderTheme.NIGHT -> Color(0xFF1A1D26)
        }
        val tocFg = when (readerTheme) {
            EpubReaderTheme.DAY -> Color(0xFF1E222A)
            EpubReaderTheme.WARM -> Color(0xFF3E2F1C)
            EpubReaderTheme.NIGHT -> Color(0xFFE6E9F0)
        }
        val tocMuted = tocFg.copy(alpha = 0.68f)
        val tocAccent = when (readerTheme) {
            EpubReaderTheme.DAY -> Color(0xFF1F5BB0)
            EpubReaderTheme.WARM -> Color(0xFF8D532D)
            EpubReaderTheme.NIGHT -> Color(0xFF90CAF9)
        }
        val tocHighlight = when (readerTheme) {
            EpubReaderTheme.DAY -> Color(0x1A1F5BB0)
            EpubReaderTheme.WARM -> Color(0x228D532D)
            EpubReaderTheme.NIGHT -> Color(0x2690CAF9)
        }
        val tocDivider = tocFg.copy(alpha = 0.14f)
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = tocBg,
            contentColor = tocFg,
            modifier = Modifier.testTag("epub_toc_sheet")
        ) {
            com.example.ui.theme.ForceSheetLightStatusBarIcons(
                isDarkSheet = readerTheme == EpubReaderTheme.NIGHT
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = loadedBook.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tocFg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (loadedBook.author.isNotBlank()) {
                    Text(
                        text = loadedBook.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = tocMuted
                    )
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = tocDivider)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    items(loadedBook.chapters, key = { it.index }) { chap ->
                        val isCurrent = chap.index == currentSpineIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pendingRestoreScrollRatio = 0f
                                    currentSpineIndex = chap.index
                                    EpubReadingPositionStore.savePosition(context, file.uriOrPath, chap.index, 0f)
                                    showTocSheet = false
                                }
                                .background(
                                    if (isCurrent) tocHighlight
                                    else Color.Transparent
                                )
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${chap.index + 1}. ${chap.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                color = if (isCurrent) tocAccent else tocFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
