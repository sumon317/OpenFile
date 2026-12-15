package com.example.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.core.iptv.IptvChannel
import com.example.core.iptv.IptvEngine
import com.example.core.iptv.IptvPlaylistSource

/**
 * IPTV & FreeTV Live Stream Browser + Built-in Direct HLS/MPEG-TS Player.
 */
@Composable
fun IptvScreen(
    onShowStatus: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var customPlaylists by remember { mutableStateOf(IptvEngine.loadCustomPlaylists(context)) }
    var customStreams by remember { mutableStateOf(IptvEngine.loadCustomStreams(context)) }
    val allPlaylists = remember(customPlaylists) { IptvEngine.builtInPlaylists + customPlaylists }

    var selectedPlaylist by remember { mutableStateOf(IptvEngine.builtInPlaylists.first()) }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    var activeChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(selectedPlaylist.m3uUrl, reloadNonce) {
        isLoading = true
        loadError = null
        selectedGroup = null
        IptvEngine.fetchPlaylist(selectedPlaylist.m3uUrl)
            .onSuccess { list ->
                channels = list
                if (list.isEmpty()) {
                    loadError = "No playable channels found in this playlist."
                }
            }
            .onFailure { err ->
                channels = emptyList()
                loadError = err.message ?: "Failed to load playlist. Check your internet connection."
            }
        isLoading = false
    }

    val combinedChannels = remember(channels, customStreams) {
        if (customStreams.isEmpty()) channels else customStreams + channels
    }

    val groups = remember(combinedChannels) {
        combinedChannels.map { it.groupTitle }.distinct().sorted().take(24)
    }

    val filteredChannels = remember(combinedChannels, searchQuery, selectedGroup) {
        val q = searchQuery.trim()
        combinedChannels.filter { ch ->
            (selectedGroup == null || ch.groupTitle == selectedGroup) &&
                (q.isEmpty() || ch.name.contains(q, ignoreCase = true) || ch.groupTitle.contains(q, ignoreCase = true))
        }
    }

    // Active full-screen live stream player overlay
    activeChannel?.let { playing ->
        IptvLivePlayerOverlay(
            channel = playing,
            onClose = { activeChannel = null },
            onOpenExternal = { url ->
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        setDataAndType(Uri.parse(url), "video/*")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(intent, "Open stream with"))
                }.onFailure {
                    onShowStatus("No external player available for this stream")
                }
            }
        )
        return
    }

    if (showAddDialog) {
        AddIptvSourceDialog(
            onDismiss = { showAddDialog = false },
            onPlayDirectStream = { name, url ->
                IptvEngine.addCustomStream(context, name, url)
                customStreams = IptvEngine.loadCustomStreams(context)
                showAddDialog = false
                activeChannel = IptvChannel(
                    id = "direct_${url.hashCode()}",
                    name = name.ifBlank { "Direct Stream" },
                    streamUrl = url,
                    groupTitle = "My Streams",
                    isCustom = true
                )
            },
            onAddM3uPlaylist = { title, url ->
                IptvEngine.addCustomPlaylist(context, title, url)
                customPlaylists = IptvEngine.loadCustomPlaylists(context)
                val added = customPlaylists.firstOrNull { it.m3uUrl == url.trim() }
                if (added != null) {
                    selectedPlaylist = added
                }
                showAddDialog = false
                onShowStatus("Added IPTV playlist '${title.ifBlank { "Custom M3U" }}'")
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("iptv_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Filled.LiveTv,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "IPTV & FreeTV",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${filteredChannels.size} channels • ${selectedPlaylist.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { reloadNonce++ }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh playlist")
                }
                Button(
                    onClick = { showAddDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("iptv_add_source_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add URL")
                }
            }
        }

        // Playlist Source Strip (horizontally scrollable)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            allPlaylists.forEach { src ->
                FilterChip(
                    selected = selectedPlaylist.id == src.id,
                    onClick = { selectedPlaylist = src },
                    label = { Text(src.title, style = MaterialTheme.typography.labelMedium) },
                    trailingIcon = if (src.isCustom) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove playlist",
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable {
                                        IptvEngine.removeCustomPlaylist(context, src.m3uUrl)
                                        customPlaylists = IptvEngine.loadCustomPlaylists(context)
                                        if (selectedPlaylist.id == src.id) {
                                            selectedPlaylist = IptvEngine.builtInPlaylists.first()
                                        }
                                    }
                            )
                        }
                    } else null,
                    modifier = Modifier.testTag("iptv_playlist_${src.id}")
                )
            }
        }

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search channels or categories...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("iptv_search_field")
        )

        // Group filter chips (when playlist has multiple groups)
        if (groups.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedGroup == null,
                    onClick = { selectedGroup = null },
                    label = { Text("All Groups", style = MaterialTheme.typography.labelSmall) }
                )
                groups.forEach { grp ->
                    FilterChip(
                        selected = selectedGroup == grp,
                        onClick = { selectedGroup = if (selectedGroup == grp) null else grp },
                        label = { Text(grp, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator()
                        Text(
                            text = "Loading ${selectedPlaylist.title} channels...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            loadError != null && filteredChannels.isEmpty() -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(loadError!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = { reloadNonce++ }) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                    }
                }
            }
            filteredChannels.isEmpty() -> {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No matching channels", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    items(filteredChannels, key = { it.id }) { ch ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activeChannel = ch }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!ch.logoUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ch.logoUrl,
                                            contentDescription = ch.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize().padding(4.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.LiveTv,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ch.groupTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (ch.isCustom) {
                                    IconButton(
                                        onClick = {
                                            IptvEngine.removeCustomStream(context, ch.streamUrl)
                                            customStreams = IptvEngine.loadCustomStreams(context)
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Delete custom stream",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Play ${ch.name}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun IptvLivePlayerOverlay(
    channel: IptvChannel,
    onClose: () -> Unit,
    onOpenExternal: (String) -> Unit
) {
    val context = LocalContext.current
    var playbackError by remember(channel.streamUrl) { mutableStateOf<String?>(null) }
    var isBuffering by remember(channel.streamUrl) { mutableStateOf(true) }

    BackHandler(onBack = onClose)

    val player = remember(channel.streamUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(channel.streamUrl))
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playbackError = error.localizedMessage ?: "Stream unavailable or geo-restricted."
            }
        }
        player.addListener(listener)

        val window = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
            ?.window
        if (window != null) {
            runCatching {
                val ctrl = WindowCompat.getInsetsController(window, window.decorView)
                ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctrl.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            player.removeListener(listener)
            player.release()
            if (window != null) {
                runCatching {
                    WindowCompat.getInsetsController(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top live header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                    )
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEF4444)
                    )
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = channel.groupTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.LightGray,
                    maxLines = 1
                )
            }
            IconButton(onClick = { onOpenExternal(channel.streamUrl) }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open external", tint = Color.White)
            }
        }

        if (isBuffering && playbackError == null) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        playbackError?.let { err ->
            Surface(
                color = Color(0xDD1A1D24),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Stream Error", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(err, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF8A80))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            playbackError = null
                            isBuffering = true
                            player.prepare()
                            player.playWhenReady = true
                        }) {
                            Text("Retry", color = Color.White)
                        }
                        Button(onClick = { onOpenExternal(channel.streamUrl) }) {
                            Text("External Player")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddIptvSourceDialog(
    onDismiss: () -> Unit,
    onPlayDirectStream: (name: String, url: String) -> Unit,
    onAddM3uPlaylist: (title: String, url: String) -> Unit
) {
    var isDirectStream by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add IPTV / Direct Stream") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isDirectStream,
                        onClick = { isDirectStream = false },
                        label = { Text("M3U Playlist") }
                    )
                    FilterChip(
                        selected = isDirectStream,
                        onClick = { isDirectStream = true },
                        label = { Text("Direct Stream") }
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isDirectStream) "Channel name" else "Playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(if (isDirectStream) "Stream URL (.m3u8, .ts, .mp4)" else "M3U / M3U8 playlist URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = url.trim().startsWith("http://", ignoreCase = true) ||
                    url.trim().startsWith("https://", ignoreCase = true) ||
                    url.trim().startsWith("rtsp://", ignoreCase = true),
                onClick = {
                    if (isDirectStream) {
                        onPlayDirectStream(name, url.trim())
                    } else {
                        onAddM3uPlaylist(name, url.trim())
                    }
                }
            ) {
                Text(if (isDirectStream) "Play & Save" else "Add Playlist")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
