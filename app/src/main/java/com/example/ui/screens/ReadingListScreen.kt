package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.database.ReadingItemEntity
import com.example.core.model.FileReference
import com.example.core.model.ProviderType
import com.example.core.model.formatByteSize
import com.example.ui.components.DocxThumbnailBadge
import com.example.ui.components.EpubThumbnailBadge
import com.example.ui.components.PdfThumbnailBadge
import java.io.File

private enum class ReadingFilter(val label: String) {
    ALL("All"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed")
}

/**
 * Dedicated Reading List screen (#57) for `.pdf`, `.epub`, and `.docx` books,
 * matching the visual rhythm of Home and Favorites screens.
 */
@Composable
fun ReadingListScreen(
    items: List<ReadingItemEntity>,
    onOpenItem: (ReadingItemEntity) -> Unit,
    onAddDocumentUri: (android.net.Uri) -> Unit,
    onBrowseStorage: () -> Unit,
    onToggleCompleted: (ReadingItemEntity) -> Unit,
    onRemoveItem: (ReadingItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeFilter by rememberSaveable { mutableStateOf(ReadingFilter.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAddDocumentUri(uri)
    }

    val completedCount = remember(items) { items.count { it.isCompleted } }
    val inProgressCount = remember(items) { items.count { !it.isCompleted } }

    val filtered = remember(items, activeFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            val matchesFilter = when (activeFilter) {
                ReadingFilter.ALL -> true
                ReadingFilter.IN_PROGRESS -> !item.isCompleted
                ReadingFilter.COMPLETED -> item.isCompleted
            }
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.extension.lowercase().contains(q) ||
                item.uriOrPath.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .testTag("reading_list_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Stats & Add Book CTA
        item(key = "reading_header") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(Color(0xFF00897B).copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = Color(0xFF00897B),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reading List",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$inProgressCount active • $completedCount finished",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                picker.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/epub+zip",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("reading_add_book_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Book")
                        }
                        OutlinedButton(onClick = onBrowseStorage) {
                            Text("Browse")
                        }
                    }
                }
            }
        }

        // Search & Filter Chips
        item(key = "reading_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filter books by title or format…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("reading_search_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReadingFilter.entries.forEach { f ->
                        FilterChip(
                            selected = activeFilter == f,
                            onClick = { activeFilter = f },
                            label = { Text(f.label) },
                            modifier = Modifier.testTag("reading_filter_${f.name}")
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "reading_empty") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = if (items.isEmpty()) "Your Reading List is empty" else "No matching books",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (items.isEmpty()) {
                                "Tap Add Book or use the menu on any PDF, EPUB, or DOCX file to choose Add to Reading."
                            } else {
                                "Try another filter or clear the search box."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(items = filtered, key = { it.uriOrPath }) { entry ->
                ReadingListRow(
                    item = entry,
                    onOpen = { onOpenItem(entry) },
                    onToggleCompleted = { onToggleCompleted(entry) },
                    onRemove = { onRemoveItem(entry) }
                )
            }
        }
    }
}

@Composable
private fun ReadingListRow(
    item: ReadingItemEntity,
    onOpen: () -> Unit,
    onToggleCompleted: () -> Unit,
    onRemove: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val provider = remember(item.providerType) {
        runCatching { ProviderType.valueOf(item.providerType) }.getOrDefault(ProviderType.LOCAL)
    }
    val extLower = remember(item.extension, item.title) {
        item.extension.ifBlank { item.title.substringAfterLast('.', "") }.lowercase()
    }
    val fileRef = remember(item) {
        FileReference(
            providerType = provider,
            uriOrPath = item.uriOrPath,
            displayName = item.title,
            parentUriOrPath = if (provider == ProviderType.LOCAL) File(item.uriOrPath).parent else null,
            isDirectory = false,
            sizeBytes = item.sizeBytes,
            mimeType = item.mimeType,
            extension = extLower
        )
    }
    val isMissingLocal = remember(item) {
        provider == ProviderType.LOCAL && !item.uriOrPath.startsWith("content://") && !File(item.uriOrPath).exists()
    }
    val badgeColor = when (extLower) {
        "pdf" -> Color(0xFFD32F2F)
        "epub" -> Color(0xFF00897B)
        "docx" -> Color(0xFF1976D2)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        onClick = { if (!isMissingLocal) onOpen() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reading_row_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 60.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                when (extLower) {
                    "pdf" -> PdfThumbnailBadge(file = fileRef, size = 48.dp, modifier = Modifier.fillMaxSize())
                    "epub" -> EpubThumbnailBadge(file = fileRef, size = 48.dp, modifier = Modifier.fillMaxSize())
                    "docx" -> DocxThumbnailBadge(file = fileRef, size = 48.dp, modifier = Modifier.fillMaxSize())
                    else -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(badgeColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (extLower == "pdf") Icons.Filled.PictureAsPdf else Icons.Filled.Description,
                            contentDescription = null,
                            tint = badgeColor
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val metaText = buildString {
                    if (item.sizeBytes > 0L) append(formatByteSize(item.sizeBytes))
                    if (provider == ProviderType.LOCAL) {
                        val folder = File(item.uriOrPath).parentFile?.name
                        if (!folder.isNullOrBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(folder)
                        }
                    } else if (isNotEmpty()) {
                        append(" • External")
                    } else {
                        append("External document")
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = badgeColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = extLower.uppercase().ifBlank { "DOC" },
                            color = badgeColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isMissingLocal) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "File unavailable (moved or deleted)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    val progressText = when {
                        item.isCompleted -> "Completed • 100%"
                        item.totalPages > 0 -> "Page ${item.lastPage.coerceAtLeast(1)} of ${item.totalPages} • ${item.progressPercent}%"
                        else -> "Not started yet"
                    }
                    val readingTeal = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF4DB6AC) else Color(0xFF00695C)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (item.isCompleted) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = readingTeal,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = progressText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.isCompleted) readingTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (item.isCompleted) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (item.progressPercent.coerceIn(0, 100)) / 100f },
                        color = readingTeal,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More actions for ${item.title}")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (!isMissingLocal) {
                        DropdownMenuItem(
                            text = { Text("Open") },
                            onClick = {
                                menuExpanded = false
                                onOpen()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (item.isCompleted) "Mark In Progress" else "Mark Completed") },
                            onClick = {
                                menuExpanded = false
                                onToggleCompleted()
                            }
                        )
                        HorizontalDivider()
                    }
                    DropdownMenuItem(
                        text = { Text("Remove from Reading List", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}
