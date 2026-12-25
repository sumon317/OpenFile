package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.example.core.cast.CastController
import com.example.core.cast.CastRemoteState
import com.example.core.model.FileReference
import com.example.ui.theme.OpenFileDarkroomTheme
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Cast button for both audio and video players:
 * - When disconnected: opens [CastDevicePickerDialog] and streams [file] once a TV is chosen.
 * - When connected: shows active [Icons.Filled.CastConnected] state and opens [CastRemoteControlDialog]
 *   with remote play/pause, seek, stop, recast, and disconnect controls.
 */
@Composable
fun CastToTvButton(
    file: FileReference,
    tint: Color = Color.White,
    containerColor: Color = Color(0xFF1E1F28),
    onCastStarted: () -> Unit = {},
    onDialogVisibilityChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }
    var showRemoteControls by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(CastController.isConnected(context)) }

    LaunchedEffect(showPicker, showRemoteControls) {
        onDialogVisibilityChange(showPicker || showRemoteControls)
    }
    DisposableEffect(Unit) {
        onDispose { onDialogVisibilityChange(false) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            connected = CastController.isConnected(context)
            delay(1_500L)
        }
    }

    fun cast(waitForSession: Boolean = false) {
        scope.launch {
            if (waitForSession && !CastController.isConnected(context)) {
                Toast.makeText(context, "Connecting to Cast device…", Toast.LENGTH_SHORT).show()
                repeat(24) {
                    if (CastController.isConnected(context)) return@repeat
                    delay(250L)
                }
            }
            CastController.castLocalFile(context, file)
                .onSuccess {
                    connected = true
                    onCastStarted()
                    Toast.makeText(context, "Casting ${file.displayName}", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, err.message ?: "Casting failed", Toast.LENGTH_LONG).show()
                }
        }
    }

    IconButton(onClick = {
        connected = CastController.isConnected(context)
        if (connected) {
            showRemoteControls = true
        } else {
            showPicker = true
        }
    }) {
        Icon(
            imageVector = if (connected) Icons.Filled.CastConnected else Icons.Filled.Cast,
            contentDescription = if (connected) "Cast Remote Controls" else "Cast to TV",
            tint = if (connected) MaterialTheme.colorScheme.primary else tint
        )
    }

    if (showPicker) {
        CastDevicePickerDialog(
            containerColor = containerColor,
            onDismiss = { showPicker = false },
            onRouteSelected = {
                showPicker = false
                cast(waitForSession = true)
            }
        )
    }

    if (showRemoteControls) {
        CastRemoteControlDialog(
            currentFile = file,
            containerColor = containerColor,
            onCastCurrentFile = { cast(waitForSession = false) },
            onDismiss = {
                connected = CastController.isConnected(context)
                showRemoteControls = false
            }
        )
    }
}

/**
 * Remote playback control dialog for an active Android TV / Chromecast session.
 */
@Composable
fun CastRemoteControlDialog(
    currentFile: FileReference,
    onCastCurrentFile: () -> Unit,
    onDismiss: () -> Unit,
    containerColor: Color = Color(0xFF1E1F28)
) {
    val context = LocalContext.current
    var remoteState by remember { mutableStateOf(CastController.queryRemoteState(context)) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var consecutiveDisconnects = 0
        while (true) {
            val state = CastController.queryRemoteState(context)
            remoteState = state
            if (!state.isConnected) {
                consecutiveDisconnects++
                if (consecutiveDisconnects >= 2) {
                    onDismiss()
                    break
                }
            } else {
                consecutiveDisconnects = 0
            }
            if (!isScrubbing && state.durationMs > 0L) {
                scrubFraction = (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
            }
            delay(1_000L)
        }
    }

    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobalRemote = !com.example.ui.theme.LocalForceDarkroomTheme.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (followGlobalRemote) MaterialTheme.colorScheme.surfaceContainerHigh else containerColor,
        title = {
            Column {
                Text(
                    text = remoteState.deviceName.ifBlank { "Cast to TV" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    remoteState.mediaTitle.ifBlank { currentFile.displayName }.takeIf { it.isNotBlank() },
                    remoteState.mediaArtist.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (remoteState.durationMs > 0L) {
                    Slider(
                        value = scrubFraction,
                        onValueChange = { value ->
                            isScrubbing = true
                            scrubFraction = value
                        },
                        onValueChangeFinished = {
                            val targetMs = (scrubFraction * remoteState.durationMs).toLong()
                            CastController.seekTo(context, targetMs)
                            isScrubbing = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val shownPos = if (isScrubbing) {
                            (scrubFraction * remoteState.durationMs).toLong()
                        } else {
                            remoteState.positionMs
                        }
                        Text(
                            text = formatCastTime(shownPos),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatCastTime(remoteState.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { CastController.seekBy(context, -10_000L) }) {
                        Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10s")
                    }
                    FilledTonalIconButton(
                        onClick = { CastController.togglePlayPause(context) },
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            imageVector = if (remoteState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (remoteState.isPlaying) "Pause" else "Play"
                        )
                    }
                    IconButton(onClick = { CastController.seekBy(context, 10_000L) }) {
                        Icon(Icons.Filled.Forward10, contentDescription = "Forward 10s")
                    }
                    IconButton(onClick = { CastController.stopPlayback(context) }) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stop Casting")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCastCurrentFile) {
                Text("Cast This File")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    CastController.disconnect(context)
                    onDismiss()
                }) {
                    Text("Disconnect", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
    }
}

private fun formatCastTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/**
 * Lists discoverable Cast devices (via MediaRouter) and lets the user connect to one.
 */
@Composable
fun CastDevicePickerDialog(
    onDismiss: () -> Unit,
    onRouteSelected: () -> Unit,
    containerColor: Color = Color(0xFF1E1F28)
) {
    val context = LocalContext.current
    var routes by remember { mutableStateOf<List<MediaRouter.RouteInfo>>(emptyList()) }
    var scanNonce by remember { mutableIntStateOf(0) }

    DisposableEffect(scanNonce) {
        runCatching { CastContext.getSharedInstance(context.applicationContext) }
        val router = MediaRouter.getInstance(context.applicationContext)
        val selector = MediaRouteSelector.Builder()
            .addControlCategory(
                CastMediaControlIntent.categoryForCast(
                    CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
                )
            )
            .build()
        fun refresh() {
            routes = router.routes.filter { !it.isDefault && it.matchesSelector(selector) && it.isEnabled }
        }
        val callback = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        }
        router.addCallback(
            selector,
            callback,
            MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
        )
        refresh()
        onDispose { router.removeCallback(callback) }
    }

    OpenFileDarkroomTheme(forceSystemBarsDark = false) {
    val followGlobal = !com.example.ui.theme.LocalForceDarkroomTheme.current
    val resolvedContainer = if (followGlobal) MaterialTheme.colorScheme.surfaceContainerHigh else containerColor
    val titleColor = if (followGlobal) MaterialTheme.colorScheme.onSurface else Color.White
    val bodyMuted = if (followGlobal) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFB4B8C8)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = resolvedContainer,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        dismissButton = {
            TextButton(onClick = { scanNonce++ }) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Rescan")
            }
        },
        title = { Text("Cast to TV", color = titleColor, fontWeight = FontWeight.Bold) },
        text = {
            if (routes.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Searching for Cast devices…", style = MaterialTheme.typography.bodyMedium, color = titleColor)
                    }
                    Text(
                        "Make sure your TV or Chromecast is powered on and connected to the same Wi-Fi network.",
                        style = MaterialTheme.typography.bodySmall,
                        color = bodyMuted
                    )
                }
            } else {
                LazyColumn {
                    items(routes, key = { it.id }) { route ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching { route.select() }
                                    onRouteSelected()
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(route.name ?: "Unknown device", style = MaterialTheme.typography.bodyMedium, color = titleColor, fontWeight = FontWeight.Medium)
                            val description = route.description
                            if (!description.isNullOrBlank()) {
                                Text(
                                    description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bodyMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    )
    }
}
