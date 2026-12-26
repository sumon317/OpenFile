package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.text.style.TextOverflow
import com.example.core.model.FileReference
import com.example.core.model.formatByteSize
import com.example.core.security.BatchCryptoMode
import com.example.core.security.BatchCryptoProgressSnapshot
import com.example.core.security.BatchSelectionClassification
import com.example.core.security.BatchSelectionKind
import com.example.core.security.FilePasswordEngine

enum class PasswordActionMode(val label: String) {
    ADD("Add Password"),
    CHANGE("Change Password"),
    REMOVE("Remove Password")
}

/**
 * Dialog for adding, changing, or removing password protection on any local file, folder, or PDF.
 */
@Composable
fun PasswordManagementDialog(
    target: FileReference,
    isAlreadyProtected: Boolean,
    isPdfFile: Boolean,
    isBusy: Boolean,
    errorMessage: String?,
    progressFraction: Float? = null,
    progressDetail: String? = null,
    onAddPassword: (newPassword: String, deleteOriginal: Boolean) -> Unit,
    onChangePassword: (currentPassword: String, newPassword: String) -> Unit,
    onRemovePassword: (currentPassword: String) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember(target.uriOrPath, isAlreadyProtected) {
        mutableStateOf(if (isAlreadyProtected) PasswordActionMode.CHANGE else PasswordActionMode.ADD)
    }
    var currentPassword by remember(target.uriOrPath) { mutableStateOf("") }
    var newPassword by remember(target.uriOrPath) { mutableStateOf("") }
    var confirmPassword by remember(target.uriOrPath) { mutableStateOf("") }
    var showPasswords by remember { mutableStateOf(false) }
    var deleteOriginalAfterEncrypt by remember { mutableStateOf(true) }

    val passwordsMatch = newPassword == confirmPassword
    val canSubmit = when (mode) {
        PasswordActionMode.ADD -> newPassword.isNotEmpty() && passwordsMatch
        PasswordActionMode.CHANGE -> currentPassword.isNotEmpty() && newPassword.isNotEmpty() && passwordsMatch
        PasswordActionMode.REMOVE -> currentPassword.isNotEmpty()
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = if (mode == PasswordActionMode.REMOVE) Icons.Filled.LockOpen else Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = when (mode) {
                    PasswordActionMode.ADD -> "Protect with Password"
                    PasswordActionMode.CHANGE -> "Change Password"
                    PasswordActionMode.REMOVE -> "Remove Password"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = target.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                if (isAlreadyProtected) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == PasswordActionMode.CHANGE,
                            onClick = { mode = PasswordActionMode.CHANGE },
                            label = { Text("Change") },
                            modifier = Modifier.testTag("password_mode_change")
                        )
                        FilterChip(
                            selected = mode == PasswordActionMode.REMOVE,
                            onClick = { mode = PasswordActionMode.REMOVE },
                            label = { Text("Remove") },
                            modifier = Modifier.testTag("password_mode_remove")
                        )
                    }
                } else {
                    Text(
                        text = when {
                            isPdfFile -> "Encrypts this PDF natively with standard PDF password protection."
                            target.isDirectory -> "Encrypts this entire folder into an AES-256 protected .oflock container."
                            else -> "Encrypts this file into an AES-256 protected .oflock container."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val visTransform = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()

                if (mode == PasswordActionMode.CHANGE || mode == PasswordActionMode.REMOVE) {
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it },
                        label = { Text("Current Password") },
                        singleLine = true,
                        visualTransformation = visTransform,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (mode == PasswordActionMode.REMOVE) ImeAction.Done else ImeAction.Next
                        ),
                        trailingIcon = {
                            IconButton(onClick = { showPasswords = !showPasswords }) {
                                Icon(
                                    imageVector = if (showPasswords) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPasswords) "Hide passwords" else "Show passwords"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_current_input")
                    )
                }

                if (mode == PasswordActionMode.ADD || mode == PasswordActionMode.CHANGE) {
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text(if (mode == PasswordActionMode.CHANGE) "New Password" else "Password") },
                        singleLine = true,
                        visualTransformation = visTransform,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next
                        ),
                        trailingIcon = {
                            if (mode == PasswordActionMode.ADD) {
                                IconButton(onClick = { showPasswords = !showPasswords }) {
                                    Icon(
                                        imageVector = if (showPasswords) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showPasswords) "Hide passwords" else "Show passwords"
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_new_input")
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm Password") },
                        singleLine = true,
                        isError = confirmPassword.isNotEmpty() && !passwordsMatch,
                        supportingText = if (confirmPassword.isNotEmpty() && !passwordsMatch) {
                            { Text("Passwords do not match") }
                        } else null,
                        visualTransformation = visTransform,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_confirm_input")
                    )
                }

                if (mode == PasswordActionMode.ADD && !isPdfFile) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = deleteOriginalAfterEncrypt,
                            onCheckedChange = { deleteOriginalAfterEncrypt = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Remove unprotected original after locking",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                if (isBusy && (progressFraction != null || progressDetail != null)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (progressFraction != null) {
                            LinearProgressIndicator(
                                progress = { progressFraction.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (!progressDetail.isNullOrBlank()) {
                            Text(
                                text = progressDetail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (mode) {
                        PasswordActionMode.ADD -> onAddPassword(newPassword, deleteOriginalAfterEncrypt)
                        PasswordActionMode.CHANGE -> onChangePassword(currentPassword, newPassword)
                        PasswordActionMode.REMOVE -> onRemovePassword(currentPassword)
                    }
                },
                enabled = canSubmit && !isBusy,
                modifier = Modifier.testTag("password_confirm_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    when (mode) {
                        PasswordActionMode.ADD -> if (isBusy) "Encrypting..." else "Lock"
                        PasswordActionMode.CHANGE -> if (isBusy) "Updating..." else "Change"
                        PasswordActionMode.REMOVE -> if (isBusy) "Decrypting..." else "Remove"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Dialog shown when opening a password-protected `.oflock` file/folder or encrypted ZIP archive.
 */
@Composable
fun UnlockProtectedFileDialog(
    file: FileReference,
    isFolderContainer: Boolean,
    isArchive: Boolean,
    isBusy: Boolean,
    errorMessage: String?,
    onUnlockAndOpen: (String) -> Unit,
    onUnlockAndOpenWithRemember: ((password: String, rememberForBiometric: Boolean) -> Unit)? = null,
    canUseBiometricUnlock: Boolean = false,
    hasSavedBiometricPassword: Boolean = false,
    onUnlockWithBiometric: (() -> Unit)? = null,
    onRemovePasswordPermanently: ((String) -> Unit)? = null,
    onManagePassword: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var password by remember(file.uriOrPath) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var rememberForBiometric by remember(file.uriOrPath) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = { Icon(Icons.Filled.Password, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(
                text = when {
                    isArchive -> "Unlock Encrypted Archive"
                    isFolderContainer -> "Unlock Protected Folder"
                    else -> "Unlock Protected File"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the password for \"${file.displayName}\".",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    isError = errorMessage != null,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unlock_protected_file_input")
                )
                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (canUseBiometricUnlock && hasSavedBiometricPassword && onUnlockWithBiometric != null) {
                    OutlinedButton(
                        onClick = onUnlockWithBiometric,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unlock_with_biometric_button")
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock with Biometrics")
                    }
                }
                if (canUseBiometricUnlock && !isArchive && onUnlockAndOpenWithRemember != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { rememberForBiometric = !rememberForBiometric }
                    ) {
                        Checkbox(
                            checked = rememberForBiometric,
                            onCheckedChange = { rememberForBiometric = it }
                        )
                        Text(
                            text = "Remember for biometric unlock on this device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onRemovePasswordPermanently != null) {
                    Spacer(Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = { onRemovePasswordPermanently(password) },
                        enabled = password.isNotEmpty() && !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Decrypt Permanently Here")
                    }
                }
                if (onManagePassword != null) {
                    TextButton(
                        onClick = onManagePassword,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Change or Remove Password...")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onUnlockAndOpenWithRemember != null) {
                        onUnlockAndOpenWithRemember(password, rememberForBiometric)
                    } else {
                        onUnlockAndOpen(password)
                    }
                },
                enabled = password.isNotEmpty() && !isBusy,
                modifier = Modifier.testTag("unlock_protected_file_confirm")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isBusy) "Unlocking..." else "Unlock & Open")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Dialog for locking or unlocking multiple selected local files/folders in one queued batch.
 */
@Composable
fun BatchPasswordProtectionDialog(
    classification: BatchSelectionClassification,
    unsupportedCount: Int = 0,
    onConfirm: (mode: BatchCryptoMode, password: String, deleteSourceAfterSuccess: Boolean) -> Unit,
    onConfirmSingleContainer: ((password: String, containerName: String, deleteSourceAfterSuccess: Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val defaultMode = remember(classification) {
        if (classification.kind == BatchSelectionKind.ALL_LOCKED) {
            BatchCryptoMode.UNLOCK
        } else {
            BatchCryptoMode.LOCK
        }
    }
    var mode by remember(classification) { mutableStateOf(defaultMode) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var deleteSourceAfterSuccess by remember { mutableStateOf(true) }
    var packIntoSingleContainer by remember { mutableStateOf(false) }
    var containerBaseName by remember { mutableStateOf("Protected_Files") }

    val targetCount = if (mode == BatchCryptoMode.LOCK) {
        classification.lockableCount
    } else {
        classification.unlockableCount
    }
    val skippedByModeCount = if (mode == BatchCryptoMode.LOCK) {
        classification.unlockableCount
    } else {
        classification.lockableCount
    }

    val passwordsMatch = mode == BatchCryptoMode.UNLOCK || password == confirmPassword
    val canSubmit = targetCount > 0 && password.isNotEmpty() && passwordsMatch

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (mode == BatchCryptoMode.UNLOCK) Icons.Filled.LockOpen else Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (mode == BatchCryptoMode.LOCK) {
                    "Batch Lock ($targetCount)"
                } else {
                    "Batch Unlock ($targetCount)"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (classification.kind == BatchSelectionKind.MIXED) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = mode == BatchCryptoMode.LOCK,
                            onClick = { mode = BatchCryptoMode.LOCK },
                            label = { Text("Lock (${classification.lockableCount})") },
                            leadingIcon = {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("batch_password_mode_lock")
                        )
                        FilterChip(
                            selected = mode == BatchCryptoMode.UNLOCK,
                            onClick = { mode = BatchCryptoMode.UNLOCK },
                            label = { Text("Unlock (${classification.unlockableCount})") },
                            leadingIcon = {
                                Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("batch_password_mode_unlock")
                        )
                    }
                }

                val description = buildString {
                    if (mode == BatchCryptoMode.LOCK) {
                        append("Encrypt $targetCount selected ")
                        append(if (targetCount == 1) "item" else "items")
                        append(" into AES-256 .oflock containers (PDFs use native encryption) using one password.")
                    } else {
                        append("Decrypt $targetCount protected ")
                        append(if (targetCount == 1) "item" else "items")
                        append(" in place using one password.")
                    }
                    if (skippedByModeCount > 0) {
                        append(" $skippedByModeCount ")
                        append(
                            if (mode == BatchCryptoMode.LOCK) {
                                if (skippedByModeCount == 1) "already-locked item will be skipped." else "already-locked items will be skipped."
                            } else {
                                if (skippedByModeCount == 1) "unlocked item will be skipped." else "unlocked items will be skipped."
                            }
                        )
                    }
                    if (unsupportedCount > 0) {
                        append(" $unsupportedCount non-local ")
                        append(if (unsupportedCount == 1) "item" else "items")
                        append(" cannot be processed.")
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (mode == BatchCryptoMode.LOCK) ImeAction.Next else ImeAction.Done
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("batch_password_input")
                )

                if (mode == BatchCryptoMode.LOCK) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("Confirm Password") },
                        singleLine = true,
                        isError = confirmPassword.isNotEmpty() && !passwordsMatch,
                        supportingText = if (confirmPassword.isNotEmpty() && !passwordsMatch) {
                            { Text("Passwords do not match") }
                        } else {
                            null
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("batch_password_confirm_input")
                    )
                }

                if (mode == BatchCryptoMode.LOCK && onConfirmSingleContainer != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { packIntoSingleContainer = !packIntoSingleContainer }
                            .testTag("batch_password_single_container_row")
                    ) {
                        Checkbox(
                            checked = packIntoSingleContainer,
                            onCheckedChange = { packIntoSingleContainer = it }
                        )
                        Text(
                            text = "Pack into one in-place .oflock v2 container (selective browse & decrypt)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (packIntoSingleContainer) {
                        OutlinedTextField(
                            value = containerBaseName,
                            onValueChange = { containerBaseName = it },
                            label = { Text("Container name") },
                            suffix = { Text(".oflock") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("batch_password_container_name")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { deleteSourceAfterSuccess = !deleteSourceAfterSuccess }
                ) {
                    Checkbox(
                        checked = deleteSourceAfterSuccess,
                        onCheckedChange = { deleteSourceAfterSuccess = it }
                    )
                    Text(
                        text = if (mode == BatchCryptoMode.LOCK) {
                            "Remove unprotected originals after locking"
                        } else {
                            "Delete .oflock containers after unlocking"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (mode == BatchCryptoMode.LOCK && packIntoSingleContainer && onConfirmSingleContainer != null) {
                        onConfirmSingleContainer(password, containerBaseName.trim().ifBlank { "Protected_Files" }, deleteSourceAfterSuccess)
                    } else {
                        onConfirm(mode, password, deleteSourceAfterSuccess)
                    }
                },
                enabled = canSubmit,
                modifier = Modifier.testTag("batch_password_confirm_button")
            ) {
                Text(
                    if (mode == BatchCryptoMode.LOCK) {
                        "Lock $targetCount"
                    } else {
                        "Unlock $targetCount"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Non-blocking bottom progress banner showing live byte progress, item counter, and ETA
 * for active or recently completed batch lock/unlock jobs.
 */
/**
 * In-place browser sheet for an unlocked multi-entry `.oflock` v2 container (#46).
 * Reads metadata only from RAM; writes decrypted files to disk only when explicitly requested.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockedContainerBrowserSheet(
    session: com.example.core.security.LockedContainerManifestSession,
    isBusy: Boolean = false,
    progressText: String? = null,
    onPreviewEntry: (com.example.core.security.LockedContainerEntry) -> Unit,
    onExtractSelected: (List<com.example.core.security.LockedContainerEntry>, com.example.core.model.ConflictResolution, java.io.File?) -> Unit,
    onExtractAll: (com.example.core.model.ConflictResolution, java.io.File?) -> Unit,
    onManagePassword: (() -> Unit)? = null,
    onCloseAndLock: () -> Unit
) {
    var searchQuery by remember(session.sessionId) { mutableStateOf("") }
    var selectedPaths by remember(session.sessionId) { mutableStateOf(setOf<String>()) }
    var conflictPolicy by remember(session.sessionId) { mutableStateOf(com.example.core.model.ConflictResolution.KEEP_BOTH) }
    var showFolderPicker by remember(session.sessionId) { mutableStateOf(false) }
    var customDestDir by remember(session.sessionId) { mutableStateOf<java.io.File?>(null) }

    val defaultDestDir = remember(session.lockedFile) {
        val parent = session.lockedFile.parentFile
        val base = session.containerName.removeSuffix(".${com.example.core.security.FilePasswordEngine.LOCKED_EXTENSION}").ifBlank { "Decrypted" }
        parent?.let { java.io.File(it, base) }
    }
    val effectiveDestDir = customDestDir ?: defaultDestDir

    val filteredEntries = remember(session.entries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) session.entries
        else session.entries.filter { it.relativePath.lowercase().contains(q) }
    }
    val fileCount = remember(session.entries) { session.entries.count { !it.isDirectory } }
    val selectedEntries = remember(session.entries, selectedPaths) {
        session.entries.filter { it.relativePath in selectedPaths }
    }
    val allFilteredSelected = filteredEntries.isNotEmpty() && filteredEntries.all { it.relativePath in selectedPaths }

    if (showFolderPicker) {
        LocalFolderPickerDialog(
            title = "Decrypt Destination",
            initialDirectory = effectiveDestDir ?: session.lockedFile.parentFile,
            onSelect = { dir ->
                customDestDir = dir
                showFolderPicker = false
            },
            onDismiss = { showFolderPicker = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onCloseAndLock,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("oflock_v2_browser_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.containerName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${com.example.core.model.formatPlural(fileCount, "file")} • Unlocked in memory",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onManagePassword != null) {
                    TextButton(
                        onClick = onManagePassword,
                        enabled = !isBusy
                    ) {
                        Text("Password")
                    }
                }
                TextButton(onClick = onCloseAndLock, modifier = Modifier.testTag("oflock_v2_lock_close")) {
                    Text("Lock & Close")
                }
            }

            if (isBusy && !progressText.isNullOrBlank()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = progressText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter entries…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.FilterChip(
                    selected = allFilteredSelected,
                    onClick = {
                        selectedPaths = if (allFilteredSelected) {
                            selectedPaths - filteredEntries.map { it.relativePath }.toSet()
                        } else {
                            selectedPaths + filteredEntries.map { it.relativePath }
                        }
                    },
                    enabled = !isBusy && filteredEntries.isNotEmpty(),
                    label = { Text(if (allFilteredSelected) "Clear" else "Select All") }
                )
                androidx.compose.material3.FilterChip(
                    selected = conflictPolicy == com.example.core.model.ConflictResolution.KEEP_BOTH,
                    onClick = { conflictPolicy = com.example.core.model.ConflictResolution.KEEP_BOTH },
                    enabled = !isBusy,
                    label = { Text("Rename") }
                )
                androidx.compose.material3.FilterChip(
                    selected = conflictPolicy == com.example.core.model.ConflictResolution.SKIP,
                    onClick = { conflictPolicy = com.example.core.model.ConflictResolution.SKIP },
                    enabled = !isBusy,
                    label = { Text("Skip") }
                )
                androidx.compose.material3.FilterChip(
                    selected = conflictPolicy == com.example.core.model.ConflictResolution.OVERWRITE,
                    onClick = { conflictPolicy = com.example.core.model.ConflictResolution.OVERWRITE },
                    enabled = !isBusy,
                    label = { Text("Overwrite") }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "To: ${effectiveDestDir?.absolutePath ?: "Same folder"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { showFolderPicker = true },
                    enabled = !isBusy
                ) {
                    Text("Choose")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filteredEntries, key = { it.relativePath }) { entry ->
                    val checked = entry.relativePath in selectedPaths
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !entry.isDirectory && !isBusy) { onPreviewEntry(entry) }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                selectedPaths = if (isChecked) {
                                    selectedPaths + entry.relativePath
                                } else {
                                    selectedPaths - entry.relativePath
                                }
                            },
                            enabled = !isBusy
                        )
                        Icon(
                            imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                            contentDescription = null,
                            tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.relativePath,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!entry.isDirectory) {
                                Text(
                                    text = com.example.core.model.formatByteSize(entry.plaintextSize),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onExtractAll(conflictPolicy, customDestDir) },
                    enabled = !isBusy && session.entries.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("oflock_v2_extract_all")
                ) {
                    Text("Decrypt All")
                }
                Button(
                    onClick = { onExtractSelected(selectedEntries, conflictPolicy, customDestDir) },
                    enabled = !isBusy && selectedEntries.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("oflock_v2_extract_selected")
                ) {
                    Text("Decrypt (${selectedEntries.size})")
                }
            }
        }
    }
}

@Composable
fun BatchPasswordProgressBanner(
    snapshot: BatchCryptoProgressSnapshot,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onOpenDetails: () -> Unit
) {
    val actionLabel = if (snapshot.mode == BatchCryptoMode.LOCK) "Locking" else "Unlocking"
    val doneVerb = if (snapshot.mode == BatchCryptoMode.LOCK) "Locked" else "Unlocked"

    val titleText = when {
        snapshot.isRunning -> "$actionLabel ${snapshot.currentIndex} / ${snapshot.totalItems}"
        snapshot.isCancelled -> "Canceled (${snapshot.succeededItems} / ${snapshot.totalItems} done)"
        snapshot.failedItems > 0 -> "$doneVerb ${snapshot.succeededItems} / ${snapshot.totalItems} (${snapshot.failedItems} failed)"
        else -> "$doneVerb ${snapshot.succeededItems} ${if (snapshot.succeededItems == 1) "item" else "items"}"
    }

    val throughputText = FilePasswordEngine.formatThroughput(snapshot.bytesPerSecond)
    val rightMetaText = when {
        snapshot.isRunning -> buildString {
            append("${snapshot.progressPercent}%")
            append(" • ETA ")
            append(FilePasswordEngine.formatEtaDuration(snapshot.etaSeconds))
            if (throughputText.isNotEmpty()) {
                append(" • ")
                append(throughputText)
            }
        }
        snapshot.isCancelled -> "${snapshot.progressPercent}%"
        else -> "100%"
    }

    val leadingIcon = when {
        snapshot.isRunning -> if (snapshot.mode == BatchCryptoMode.LOCK) Icons.Filled.Lock else Icons.Filled.LockOpen
        snapshot.failedItems > 0 || snapshot.isCancelled -> Icons.Filled.ErrorOutline
        else -> Icons.Filled.CheckCircle
    }
    val leadingTint = when {
        snapshot.isRunning -> MaterialTheme.colorScheme.primary
        snapshot.failedItems > 0 -> MaterialTheme.colorScheme.error
        snapshot.isCancelled -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetails)
            .testTag("batch_password_progress_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = leadingTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (snapshot.isRunning) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("batch_password_cancel_button")
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (snapshot.issues.isNotEmpty()) {
                            TextButton(onClick = onOpenDetails) {
                                Text("Details")
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("batch_password_dismiss_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss progress",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            LinearProgressIndicator(
                progress = { snapshot.progressFraction },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (snapshot.isRunning) {
                        snapshot.currentFileName
                    } else {
                        "${formatByteSize(snapshot.processedBytes)} / ${formatByteSize(snapshot.totalBytes)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = rightMetaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Detailed status dialog for an active or completed batch password operation,
 * including per-file failure and skip reasons.
 */
@Composable
fun BatchPasswordProgressDetailsDialog(
    snapshot: BatchCryptoProgressSnapshot,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onClearBanner: () -> Unit
) {
    val modeName = if (snapshot.mode == BatchCryptoMode.LOCK) "Batch Lock" else "Batch Unlock"
    val throughputText = FilePasswordEngine.formatThroughput(snapshot.bytesPerSecond)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (snapshot.mode == BatchCryptoMode.LOCK) Icons.Filled.Lock else Icons.Filled.LockOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(modeName, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    progress = { snapshot.progressFraction },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = buildString {
                        append("${snapshot.progressPercent}% • ${formatByteSize(snapshot.processedBytes)} / ${formatByteSize(snapshot.totalBytes)}")
                        if (snapshot.isRunning) {
                            append(" • ETA ${FilePasswordEngine.formatEtaDuration(snapshot.etaSeconds)}")
                            if (throughputText.isNotEmpty()) append(" ($throughputText)")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Succeeded: ${snapshot.succeededItems} • Failed: ${snapshot.failedItems} • Skipped: ${snapshot.skippedItems} (of ${snapshot.totalItems})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (snapshot.isRunning) {
                    Text(
                        text = "Current: ${snapshot.currentFileName}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (snapshot.issues.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Skipped & Failed Items (${snapshot.issues.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    snapshot.issues.forEach { issue ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = issue.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = issue.reason,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (issue.isSkipped) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (snapshot.isRunning) {
                Button(onClick = onDismiss) {
                    Text("Run in Background")
                }
            } else {
                Button(
                    onClick = {
                        onClearBanner()
                        onDismiss()
                    }
                ) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (snapshot.isRunning) {
                TextButton(onClick = onCancel) {
                    Text("Cancel Batch", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    )
}
