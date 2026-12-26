package com.example.ui.components

import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

/**
 * Validates that [rawPath] points to a writable directory, or that its nearest existing ancestor
 * directory is writable when the target folder does not exist yet.
 */
fun validateWritableDestinationDir(rawPath: String): String? {
    val trimmed = rawPath.trim()
    if (trimmed.isEmpty()) return "Enter or choose a destination folder"
    val target = File(trimmed)
    if (target.exists()) {
        if (!target.isDirectory) return "Selected path is not a folder"
        if (!target.canWrite()) return "Folder is not writable"
        return null
    }
    var ancestor = target.parentFile
    while (ancestor != null && !ancestor.exists()) {
        ancestor = ancestor.parentFile
    }
    if (ancestor == null) return "Cannot resolve parent folder"
    if (!ancestor.isDirectory) return "Parent path is not a folder"
    if (!ancestor.canWrite()) return "Parent folder is not writable"
    return null
}

/**
 * Reusable in-app local folder picker shared across Extract Audio (#51), `.oflock` v2
 * decryption (#46), APK backup (#2), archive extraction/compression, and playlist export.
 */
@Composable
fun LocalFolderPickerDialog(
    title: String = "Choose Destination Folder",
    initialDirectory: File? = null,
    onSelect: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val storageRoot = remember {
        runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            ?.takeIf { it.exists() && it.isDirectory }
            ?: File("/")
    }
    var currentDir by remember(initialDirectory) {
        mutableStateOf(
            generateSequence(initialDirectory) { it.parentFile }
                .firstOrNull { it.exists() && it.isDirectory }
                ?: storageRoot
        )
    }
    var refreshNonce by remember { mutableStateOf(0) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var createError by remember { mutableStateOf<String?>(null) }

    val subdirs = remember(currentDir, refreshNonce) {
        runCatching {
            currentDir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                .orEmpty()
        }.getOrDefault(emptyList())
    }
    val writableError = remember(currentDir, refreshNonce) {
        validateWritableDestinationDir(currentDir.absolutePath)
    }
    val canGoUp = currentDir.parentFile != null && currentDir.absolutePath != "/"

    if (showCreateFolder) {
        AlertDialog(
            onDismissRequest = {
                showCreateFolder = false
                createError = null
            },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = {
                        newFolderName = it
                        createError = null
                    },
                    label = { Text("Folder name") },
                    isError = createError != null,
                    supportingText = createError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("folder_picker_new_name")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = newFolderName.trim()
                        if (cleaned.isEmpty() || cleaned == "." || cleaned == ".." ||
                            cleaned.contains('/') || cleaned.contains('\\')
                        ) {
                            createError = "Enter a valid folder name"
                            return@Button
                        }
                        val nextDir = File(currentDir, cleaned)
                        if (nextDir.exists()) {
                            if (nextDir.isDirectory) {
                                currentDir = nextDir
                                showCreateFolder = false
                                newFolderName = ""
                            } else {
                                createError = "A file with that name already exists"
                            }
                            return@Button
                        }
                        if (nextDir.mkdirs()) {
                            currentDir = nextDir
                            refreshNonce++
                            showCreateFolder = false
                            newFolderName = ""
                        } else {
                            createError = "Unable to create folder here"
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateFolder = false
                        createError = null
                    }
                ) { Text("Cancel") }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("local_folder_picker_dialog"),
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        IconButton(
                            onClick = { currentDir.parentFile?.let { currentDir = it } },
                            enabled = canGoUp,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Parent folder",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = currentDir.absolutePath,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = {
                                newFolderName = ""
                                createError = null
                                showCreateFolder = true
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CreateNewFolder,
                                contentDescription = "New folder",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (writableError != null) {
                    Text(
                        text = writableError,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (subdirs.isEmpty()) {
                    Text(
                        text = "No subfolders here",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(subdirs, key = { it.absolutePath }) { folder ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { currentDir = folder }
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = writableError == null,
                onClick = { onSelect(currentDir) },
                modifier = Modifier.testTag("folder_picker_select_btn")
            ) {
                Text("Select Folder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
