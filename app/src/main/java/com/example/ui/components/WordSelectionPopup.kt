package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.dictionary.DictionaryDefinitionResult
import com.example.core.dictionary.DictionaryEngine
import com.example.core.dictionary.DictionaryStatus
import kotlinx.coroutines.launch

/**
 * Wraps any composable containing a `SelectionContainer` and adds an instant Material 3
 * floating word-action bar whenever text is selected so users can define, search on web,
 * or search inside the document with one tap without breaking native copy/select-all handles.
 */
@Composable
fun WordLookupTextToolbarProvider(
    onLookupSelectedText: (String) -> Unit,
    onSearchInDocument: ((String) -> Unit)? = null,
    onSelectionActiveChange: ((Boolean) -> Unit)? = null,
    onClearSelection: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val parentToolbar = LocalTextToolbar.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    var isSelectionShown by remember { mutableStateOf(false) }
    var activeCopyCallback by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(isSelectionShown) {
        onSelectionActiveChange?.invoke(isSelectionShown)
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            onSelectionActiveChange?.invoke(false)
        }
    }

    fun dismissSelection() {
        parentToolbar.hide()
        isSelectionShown = false
        activeCopyCallback = null
        focusManager.clearFocus(force = true)
        onClearSelection?.invoke()
    }

    val delegatingToolbar = remember(parentToolbar) {
        object : TextToolbar {
            override val status: TextToolbarStatus
                get() = parentToolbar.status

            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?
            ) {
                activeCopyCallback = onCopyRequested
                isSelectionShown = onCopyRequested != null
                parentToolbar.showMenu(
                    rect = rect,
                    onCopyRequested = onCopyRequested,
                    onPasteRequested = onPasteRequested,
                    onCutRequested = onCutRequested,
                    onSelectAllRequested = onSelectAllRequested
                )
            }

            override fun hide() {
                isSelectionShown = false
                activeCopyCallback = null
                parentToolbar.hide()
            }
        }
    }

    fun captureSelectedText(): String? {
        val copyFn = activeCopyCallback ?: return null
        val previous = clipboardManager.getText()
        copyFn.invoke()
        val captured = clipboardManager.getText()?.text?.trim()
        if (previous != null && previous.text != captured) {
            // Keep captured text usable while avoiding unexpected data loss only if empty
        }
        return captured?.takeIf { it.isNotEmpty() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTextToolbar provides delegatingToolbar) {
            content()
        }

        AnimatedVisibility(
            visible = isSelectionShown,
            enter = fadeIn(animationSpec = tween(durationMillis = 180)) +
                scaleIn(
                    initialScale = 0.86f,
                    transformOrigin = TransformOrigin(0.5f, 1f),
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMedium
                    )
                ) +
                slideInVertically(
                    initialOffsetY = { it / 2 },
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = Spring.StiffnessMedium
                    )
                ),
            exit = fadeOut(animationSpec = tween(durationMillis = 130)) +
                scaleOut(
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, 1f),
                    animationSpec = tween(durationMillis = 130)
                ) +
                slideOutVertically(
                    targetOffsetY = { it / 2 },
                    animationSpec = tween(durationMillis = 130)
                ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 8.dp,
                modifier = Modifier.testTag("text_selection_action_bar")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val selected = captureSelectedText()
                            dismissSelection()
                            if (selected != null) {
                                onLookupSelectedText(selected)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("selection_define_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = "Define selected word",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Meaning", style = MaterialTheme.typography.labelLarge)
                    }

                    if (onSearchInDocument != null) {
                        FilledTonalButton(
                            onClick = {
                                val selected = captureSelectedText()
                                dismissSelection()
                                if (selected != null) {
                                    onSearchInDocument(selected)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("selection_search_doc_button")
                        ) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = "Search selected text in document",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Find", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    IconButton(
                        onClick = { dismissSelection() },
                        modifier = Modifier.testTag("selection_dismiss_button")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Dismiss selection actions",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private enum class DictionaryResultTab(val label: String) {
    OFFLINE("Offline"),
    ONLINE("Online")
}

/**
 * Interactive bottom sheet displayed whenever a user selects a word or phrase in a PDF or any document.
 * Offers Copy, Search in Document, Share, Offline Dictionary lookup (if downloaded),
 * Online Dictionary meaning lookup with smooth slide transitions between sources,
 * Direct Web Search, and one-tap Offline Dictionary download.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordActionPopupSheet(
    selectedText: String,
    dictionaryEngine: DictionaryEngine,
    onDismiss: () -> Unit,
    onSearchInDocument: ((String) -> Unit)? = null,
    autoLookupBoth: Boolean = false
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val dictStatus by dictionaryEngine.status.collectAsStateWithLifecycle()

    // Extract individual selectable word chips when a short phrase is selected
    val wordCandidates = remember(selectedText) {
        selectedText.split(Regex("\\s+"))
            .map { DictionaryEngine.normalizeWord(it) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(8)
    }
    var activeWord by remember(selectedText) {
        mutableStateOf(wordCandidates.firstOrNull() ?: DictionaryEngine.normalizeWord(selectedText))
    }

    var activeTab by remember(selectedText) {
        mutableStateOf(
            if (dictStatus.isDownloaded || !autoLookupBoth) {
                DictionaryResultTab.OFFLINE
            } else {
                DictionaryResultTab.ONLINE
            }
        )
    }

    var offlineResult by remember(activeWord) { mutableStateOf<DictionaryDefinitionResult?>(null) }
    var isLoadingOffline by remember(activeWord) { mutableStateOf(false) }
    var offlineNotFound by remember(activeWord) { mutableStateOf(false) }
    var offlineSuggestions by remember(activeWord) { mutableStateOf<List<String>>(emptyList()) }

    var onlineResult by remember(activeWord) { mutableStateOf<DictionaryDefinitionResult?>(null) }
    var isLoadingOnline by remember(activeWord) { mutableStateOf(false) }
    var onlineError by remember(activeWord) { mutableStateOf<String?>(null) }

    // Automatically check offline dictionary (when downloaded) and, when autoLookupBoth is enabled
    // or when the user switches to the Online tab, also fetch the online dictionary result.
    LaunchedEffect(activeWord, dictStatus.isDownloaded, autoLookupBoth) {
        if (activeWord.isBlank()) return@LaunchedEffect

        if (dictStatus.isDownloaded) {
            launch {
                isLoadingOffline = true
                offlineNotFound = false
                val offline = dictionaryEngine.lookupOffline(activeWord)
                offlineResult = offline
                offlineNotFound = offline == null
                offlineSuggestions = if (offline == null) dictionaryEngine.suggestOffline(activeWord) else emptyList()
                isLoadingOffline = false
            }
        } else {
            offlineResult = null
            offlineNotFound = false
            offlineSuggestions = emptyList()
            isLoadingOffline = false
        }

        if (autoLookupBoth && onlineResult == null) {
            launch {
                isLoadingOnline = true
                onlineError = null
                dictionaryEngine.lookupOnline(activeWord)
                    .onSuccess { onlineResult = it }
                    .onFailure { onlineError = it.message ?: "Online dictionary unavailable" }
                isLoadingOnline = false
            }
        }
    }

    // Trigger online fetch automatically if the user switches to the Online tab before it loaded
    LaunchedEffect(activeTab, activeWord) {
        if (activeTab == DictionaryResultTab.ONLINE &&
            activeWord.isNotBlank() &&
            onlineResult == null &&
            !isLoadingOnline &&
            onlineError == null
        ) {
            isLoadingOnline = true
            dictionaryEngine.lookupOnline(activeWord)
                .onSuccess { onlineResult = it }
                .onFailure { onlineError = it.message ?: "Online dictionary unavailable" }
            isLoadingOnline = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("word_action_popup_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Selected text & close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Selected Text",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = selectedText.trim(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close word options")
                }
            }

            // If multiple words were selected, let the user pick which individual word to define
            if (wordCandidates.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    wordCandidates.forEach { token ->
                        FilterChip(
                            selected = token == activeWord,
                            onClick = { activeWord = token },
                            label = { Text(token) }
                        )
                    }
                }
            }

            // Primary action chips: Copy, Find in Doc, Share, Web Search
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AssistChip(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(selectedText.trim()))
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    label = { Text("Copy") },
                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("word_popup_copy")
                )

                if (onSearchInDocument != null) {
                    AssistChip(
                        onClick = {
                            onDismiss()
                            onSearchInDocument(selectedText.trim())
                        },
                        label = { Text("Find in Document") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("word_popup_find_in_doc")
                    )
                }

                AssistChip(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, selectedText.trim())
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share text"))
                        }
                    },
                    label = { Text("Share") },
                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("word_popup_share")
                )

                AssistChip(
                    onClick = {
                        val url = DictionaryEngine.buildWebSearchUrl(activeWord.ifBlank { selectedText })
                        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        runCatching { context.startActivity(webIntent) }.onFailure {
                            Toast.makeText(context, "No browser app available", Toast.LENGTH_SHORT).show()
                        }
                    },
                    label = { Text("Search Web") },
                    leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("word_popup_web_search")
                )
            }

            HorizontalDivider()

            // Dictionary Meaning Header + Refresh Online action
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Dictionary Meaning",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (activeWord.isNotBlank()) {
                    OutlinedButton(
                        enabled = !isLoadingOnline,
                        onClick = {
                            activeTab = DictionaryResultTab.ONLINE
                            scope.launch {
                                isLoadingOnline = true
                                onlineError = null
                                dictionaryEngine.lookupOnline(activeWord)
                                    .onSuccess { onlineResult = it }
                                    .onFailure { onlineError = it.message ?: "Online lookup failed" }
                                isLoadingOnline = false
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("word_popup_online_lookup")
                    ) {
                        Icon(
                            if (onlineResult != null) Icons.Filled.Refresh else Icons.Filled.Language,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (onlineResult != null) "Refresh" else "Online")
                    }
                }
            }

            // Sliding Pill Switcher between Offline & Online Dictionary Results
            DictionarySourceSwitcher(
                selectedTab = activeTab,
                offlineReady = offlineResult != null,
                onlineReady = onlineResult != null,
                isLoadingOffline = isLoadingOffline,
                isLoadingOnline = isLoadingOnline,
                onSelectTab = { activeTab = it }
            )

            // Smooth directional horizontal slide transition between Offline and Online results
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally(
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> direction * (fullWidth / 3) }
                    ) + fadeIn(animationSpec = tween(durationMillis = 220)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -direction * (fullWidth / 3) }
                            ) + fadeOut(animationSpec = tween(durationMillis = 180))
                        )
                        .using(
                            SizeTransform(
                                clip = false,
                                sizeAnimationSpec = { _, _ ->
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                }
                            )
                        )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dictionary_slide_container"),
                label = "dictionary_source_slide"
            ) { tab ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (tab) {
                        DictionaryResultTab.OFFLINE -> {
                            if (dictStatus.isDownloaded) {
                                when {
                                    isLoadingOffline -> {
                                        DictionaryLoadingRow(
                                            message = "Searching offline dictionary for \"$activeWord\"..."
                                        )
                                    }
                                    offlineResult != null -> {
                                        DictionaryDefinitionCard(
                                            result = offlineResult!!,
                                            modifier = Modifier.testTag("word_popup_offline_definition_card")
                                        )
                                    }
                                    offlineNotFound -> {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = "\"$activeWord\" was not found in the offline dictionary.",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (offlineSuggestions.isNotEmpty()) {
                                                    Text(
                                                        text = "Did you mean",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    FlowRow(
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        offlineSuggestions.forEach { suggestion ->
                                                            AssistChip(
                                                                onClick = { activeWord = suggestion },
                                                                label = { Text(suggestion) }
                                                            )
                                                        }
                                                    }
                                                }
                                                FilledTonalButton(
                                                    onClick = { activeTab = DictionaryResultTab.ONLINE },
                                                    modifier = Modifier.testTag("switch_to_online_from_offline")
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Language,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("View Online Dictionary")
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                OfflineDictionaryDownloadCard(
                                    status = dictStatus,
                                    onDownloadClick = {
                                        scope.launch {
                                            dictionaryEngine.downloadOfflineDictionary()
                                        }
                                    }
                                )
                            }
                        }

                        DictionaryResultTab.ONLINE -> {
                            when {
                                isLoadingOnline -> {
                                    DictionaryLoadingRow(
                                        message = "Searching online dictionary for \"$activeWord\"..."
                                    )
                                }
                                onlineResult != null -> {
                                    DictionaryDefinitionCard(
                                        result = onlineResult!!,
                                        modifier = Modifier.testTag("word_popup_definition_card")
                                    )
                                }
                                onlineError != null -> {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "Online Dictionary: ${onlineError!!}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                FilledTonalButton(
                                                    onClick = {
                                                        scope.launch {
                                                            isLoadingOnline = true
                                                            onlineError = null
                                                            dictionaryEngine.lookupOnline(activeWord)
                                                                .onSuccess { onlineResult = it }
                                                                .onFailure {
                                                                    onlineError = it.message ?: "Online lookup failed"
                                                                }
                                                            isLoadingOnline = false
                                                        }
                                                    },
                                                    modifier = Modifier.testTag("retry_online_lookup_button")
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Refresh,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Retry")
                                                }
                                                if (dictStatus.isDownloaded) {
                                                    OutlinedButton(
                                                        onClick = { activeTab = DictionaryResultTab.OFFLINE }
                                                    ) {
                                                        Text("Use Offline")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DictionarySourceSwitcher(
    selectedTab: DictionaryResultTab,
    offlineReady: Boolean,
    onlineReady: Boolean,
    isLoadingOffline: Boolean,
    isLoadingOnline: Boolean,
    onSelectTab: (DictionaryResultTab) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("dictionary_source_switcher")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val segmentWidth = maxWidth / 2
            val indicatorOffset by animateDpAsState(
                targetValue = if (selectedTab == DictionaryResultTab.OFFLINE) 0.dp else segmentWidth,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "dictionary_tab_indicator_offset"
            )

            // Animated sliding active pill
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
            ) {}

            Row(modifier = Modifier.fillMaxSize()) {
                DictionaryTabSegment(
                    label = "Offline",
                    icon = Icons.Filled.OfflinePin,
                    selected = selectedTab == DictionaryResultTab.OFFLINE,
                    hasResult = offlineReady,
                    isLoading = isLoadingOffline,
                    onClick = { onSelectTab(DictionaryResultTab.OFFLINE) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("dict_tab_offline")
                )
                DictionaryTabSegment(
                    label = "Online",
                    icon = Icons.Filled.Language,
                    selected = selectedTab == DictionaryResultTab.ONLINE,
                    hasResult = onlineReady,
                    isLoading = isLoadingOnline,
                    onClick = { onSelectTab(DictionaryResultTab.ONLINE) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("dict_tab_online")
                )
            }
        }
    }
}

@Composable
private fun DictionaryTabSegment(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    hasResult: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor
        )
        if (isLoading) {
            Spacer(Modifier.width(6.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.6.dp,
                color = contentColor
            )
        } else if (hasResult) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun DictionaryLoadingRow(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DictionaryDefinitionCard(
    result: DictionaryDefinitionResult,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = result.matchedWord,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    result.phonetic?.let { ph ->
                        Text(
                            text = ph,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = result.sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            result.senses.forEach { sense ->
                Text(
                    text = sense.partOfSpeech,
                    style = MaterialTheme.typography.labelMedium,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.secondary
                )
                sense.definitions.forEachIndexed { idx, def ->
                    Text(
                        text = if (sense.definitions.size > 1) "${idx + 1}. $def" else def,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                sense.examples.take(2).forEach { ex ->
                    Text(
                        text = "\"$ex\"",
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineDictionaryDownloadCard(
    status: DictionaryStatus,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Offline English Dictionary",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = "Download the offline English dictionary (WordNet 3.1, ~22 MB) for instant word meanings inside PDFs and documents.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
            )
            if (status.isDownloading) {
                LinearProgressIndicator(
                    progress = { status.progressFraction.coerceIn(0.02f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = status.statusMessage ?: "Downloading...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            } else {
                status.statusMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                status.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Button(
                    onClick = onDownloadClick,
                    modifier = Modifier.testTag("download_offline_dictionary_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download English Dictionary")
                }
            }
        }
    }
}
