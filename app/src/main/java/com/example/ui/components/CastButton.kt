package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.example.core.cast.CastController
import com.example.core.model.FileReference
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastContext
import kotlinx.coroutines.launch

/**
 * Cast button for media players: casts [file] to the connected TV when a Cast session
 * exists, otherwise opens a device picker.
 */
@Composable
fun CastToTvButton(
    file: FileReference,
    tint: Color = Color.White
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPicker by remember { mutableStateOf(false) }

    fun cast() {
        scope.launch {
            CastController.castLocalFile(context, file).onFailure { err ->
                Toast.makeText(context, err.message ?: "Casting failed", Toast.LENGTH_LONG).show()
            }
        }
    }

    IconButton(onClick = {
        if (CastController.isConnected(context)) cast() else showPicker = true
    }) {
        Icon(
            imageVector = Icons.Filled.Cast,
            contentDescription = "Cast to TV",
            tint = tint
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
