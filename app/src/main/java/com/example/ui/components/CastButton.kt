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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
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
    tint: Color = Color.White
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }
    var showRemoteControls by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(CastController.isConnected(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            connected = CastController.isConnected(context)
            delay(1_500L)
        }
    }

    fun cast() {
        scope.launch {
            CastController.castLocalFile(context, file)
                .onSuccess {
                    connected = true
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
            onDismiss = { showPicker = false },
            onRouteSelected = {
                showPicker = false
                cast()
            }
        )
    }

    if (showRemoteControls) {
        CastRemoteControlDialog(
            currentFile = file,
            onCastCurrentFile = { cast() },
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var remoteState by remember { mutableStateOf(CastController.queryRemoteState(context)) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            val state = CastController.queryRemoteState(context)
            remoteState = state
            if (!state.isConnected) {
                onDismiss()
                break
            }
            if (!isScrubbing && state.durationMs > 0L) {
                scrubFraction = (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
            }
            delay(1_000L)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = remoteState.deviceName.ifBlank { "Cast to TV" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = remoteState.mediaTitle.ifBlank { currentFile.displayName },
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
    onRouteSelected: () -> Unit
) {
    val context = LocalContext.current
    var routes by remember { mutableStateOf<List<MediaRouter.RouteInfo>>(emptyList()) }

    DisposableEffect(Unit) {
        runCatching { CastContext.getSharedInstance(context) }
        val router = MediaRouter.getInstance(context)
        val selector = MediaRouteSelector.Builder()
            .addControlCategory(
                CastMediaControlIntent.categoryForCast(
                    CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
                )
            )
            .build()
        fun refresh() {
            routes = router.routes.filter { it.matchesSelector(selector) && it.isEnabled }
        }
        val callback = object : MediaRouter.Callback() {
            override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
            override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        }
        router.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        refresh()
        onDispose { router.removeCallback(callback) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        title = { Text("Cast to TV") },
        text = {
            if (routes.isEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Searching for devices…", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Make sure the TV or Chromecast is on the same Wi-Fi network.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            Text(route.name ?: "Unknown device", style = MaterialTheme.typography.bodyMedium)
                            val description = route.description
                            if (!description.isNullOrBlank()) {
                                Text(
                                    description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}
