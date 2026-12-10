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
import com.example.core.model.FileReference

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
    onRemovePasswordPermanently: ((String) -> Unit)? = null,
    onManagePassword: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var password by remember(file.uriOrPath) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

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
                onClick = { onUnlockAndOpen(password) },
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
