package com.example.ui.screens

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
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
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import com.example.core.iptv.IptvChannel
import com.example.core.iptv.IptvEngine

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
    // Kept in a process-level holder as well: rotating switches the app between its
    // compact and wide layouts, which disposes this subtree and would lose plain remember state.
    var activeChannel by remember { mutableStateOf(IptvPlayerHolder.activeChannel) }
    fun updateActiveChannel(channel: IptvChannel?) {
        activeChannel = channel
        IptvPlayerHolder.activeChannel = channel
    }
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
            onClose = {
                IptvPlayerHolder.release()
                updateActiveChannel(null)
            },
            playlist = filteredChannels,
            onChangeChannel = { updateActiveChannel(it) },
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
                updateActiveChannel(IptvChannel(
                    id = "direct_${url.hashCode()}",
                    name = name.ifBlank { "Direct Stream" },
                    streamUrl = url,
                    groupTitle = "My Streams",
                    isCustom = true
                ))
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
                                .clickable { updateActiveChannel(ch) }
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
    onOpenExternal: (String) -> Unit,
    playlist: List<IptvChannel> = emptyList(),
    onChangeChannel: (IptvChannel) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
    }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var showControls by remember { mutableStateOf(true) }
    var gestureHint by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var playbackError by remember(channel.streamUrl) { mutableStateOf<String?>(null) }
    var isBuffering by remember(channel.streamUrl) { mutableStateOf(true) }
    var retryAttempt by remember(channel.streamUrl) { mutableIntStateOf(0) }
    var isPlaying by remember(channel.streamUrl) { mutableStateOf(true) }
    var positionMs by remember(channel.streamUrl) { mutableLongStateOf(0L) }
    var durationMs by remember(channel.streamUrl) { mutableLongStateOf(0L) }

    BackHandler(onBack = onClose)

    val player = remember(channel.streamUrl) {
        IptvPlayerHolder.obtain(channel.streamUrl) {
        // IPTV servers commonly require a browser-like UA, follow redirects across
        // protocols and are often plain HTTP - configure the data source accordingly.
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
            )
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        val mediaSourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(context, httpFactory)
        )
        // Same FFmpeg-backed decoder stack as the rest of the app so codec support is consistent.
        val renderersFactory = NextRenderersFactory(context).apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            setEnableDecoderFallback(true)
        }
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .build().apply {
                setMediaItem(MediaItem.fromUri(channel.streamUrl))
                playWhenReady = true
                prepare()
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    retryAttempt = 0
                    playbackError = null
                }
                if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                    retryAttempt = 0
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                if (retryAttempt < 3) {
                    // Live streams drop often - reconnect automatically before surfacing an error.
                    retryAttempt += 1
                    scope.launch {
                        delay(1_500L * retryAttempt)
                        isBuffering = true
                        player.prepare()
                        player.playWhenReady = true
                    }
                } else {
                    playbackError = error.localizedMessage ?: "Stream unavailable or geo-restricted."
                }
            }
        }
        player.addListener(listener)

        onDispose {
            player.removeListener(listener)
            // The player is owned by IptvPlayerHolder so it survives rotation;
            // it is released when the player overlay is closed or the channel changes.
        }
    }

    LaunchedEffect(player) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0L } ?: 0L
            delay(500)
        }
    }

    // The system tears down a dialog window on rotation; re-keying by orientation makes
    // Compose dispose and recreate it, while the player keeps playing in IptvPlayerHolder.
    key(isLandscape) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogView = LocalView.current
        val dialogWindow = remember(dialogView) { (dialogView.parent as? DialogWindowProvider)?.window }
        DisposableEffect(dialogWindow) {
            val window = dialogWindow
            window?.let {
                it.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                runCatching {
                    it.attributes = it.attributes.apply {
                        layoutInDisplayCutoutMode =
                            android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                val ctrl = WindowCompat.getInsetsController(it, it.decorView)
                ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctrl.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                window?.let {
                    it.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars())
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
                        useController = false
                        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                update = { view -> view.player = player },
                modifier = Modifier.fillMaxSize()
            )

            // Gesture layer: tap toggles controls; vertical swipe adjusts brightness (left)
            // or volume (right) - the standard streamer gesture layout.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var moved = 0f
                            var lastY = down.position.y
                            var lastX = down.position.x
                            // Volume is an integer stream index; accumulate the fractional
                            // position so small swipes still move it smoothly.
                            var pendingVolume: Float? = null
                            do {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val dy = change.position.y - lastY
                                val dx = change.position.x - lastX
                                lastY = change.position.y
                                lastX = change.position.x
                                moved += kotlin.math.abs(dy) + kotlin.math.abs(dx)
                                if (moved > viewConfiguration.touchSlop) {
                                    val fraction = dy / size.height
                                    if (lastX < size.width / 2f) {
                                        val window = dialogWindow ?: activity?.window
                                        if (window != null) {
                                            val attrs = window.attributes
                                            val current = if (attrs.screenBrightness >= 0f) attrs.screenBrightness else 0.5f
                                            val next = (current - fraction).coerceIn(0.05f, 1f)
                                            window.attributes = attrs.apply { screenBrightness = next }
                                            gestureHint = "Brightness" to next
                                        }
                                    } else {
                                        val current = pendingVolume
                                            ?: audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                                        val next = (current - fraction * maxVolume)
                                            .coerceIn(0f, maxVolume.toFloat())
                                        pendingVolume = next
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next.roundToInt(), 0)
                                        gestureHint = "Volume" to next / maxVolume
                                    }
                                    change.consume()
                                }
                            } while (event.changes.any { it.pressed })
                            gestureHint = null
                            if (moved <= viewConfiguration.touchSlop) {
                                showControls = !showControls
                            }
                        }
                    }
            )

            // Brightness / volume indicator
            gestureHint?.let { (label, value) ->
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (label == "Volume") Icons.AutoMirrored.Filled.VolumeUp else Icons.Filled.Brightness6,
                            contentDescription = null,
                            tint = Color.White
                        )
                        LinearProgressIndicator(
                            progress = { value.coerceIn(0f, 1f) },
                            modifier = Modifier.width(140.dp)
                        )
                        Text(
                            text = "${(value.coerceIn(0f, 1f) * 100).roundToInt()}%",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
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
            if (playlist.size > 1) {
                val currentIndex = playlist.indexOfFirst { it.streamUrl == channel.streamUrl }
                IconButton(
                    onClick = { if (currentIndex > 0) onChangeChannel(playlist[currentIndex - 1]) },
                    enabled = currentIndex > 0
                ) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous channel", tint = Color.White)
                }
                IconButton(
                    onClick = {
                        if (currentIndex in 0 until playlist.size - 1) onChangeChannel(playlist[currentIndex + 1])
                    },
                    enabled = currentIndex in 0 until playlist.size - 1
                ) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next channel", tint = Color.White)
                }
            }
            IconButton(onClick = {
                activity?.requestedOrientation = if (isLandscape) {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
            }) {
                Icon(Icons.Filled.ScreenRotation, contentDescription = "Rotate", tint = Color.White)
            }
        }

        // Center play / pause
        IconButton(
            onClick = { if (player.isPlaying) player.pause() else player.play() },
            modifier = Modifier
                .align(Alignment.Center)
                .size(64.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(52.dp)
            )
        }

        // Bottom seek / time bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatStreamTime(positionMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = if (durationMs > 0L) formatStreamTime(durationMs) else "LIVE",
                    color = if (durationMs > 0L) Color.White else Color(0xFFEF4444),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            if (durationMs > 0L) {
                Slider(
                    value = (positionMs.toFloat() / durationMs).coerceIn(0f, 1f),
                    onValueChange = { fraction ->
                        val target = (fraction * durationMs).toLong()
                        player.seekTo(target)
                        positionMs = target
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
            }
        }

        if (isBuffering && playbackError == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (retryAttempt == 0) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Text(
                        text = "Reconnecting… ($retryAttempt/3)",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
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

private fun formatStreamTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(total / 60, total % 60)
}

/**
 * Keeps the live IPTV player alive across configuration changes (rotation) so the
 * stream keeps playing instead of restarting. Released when the overlay is closed
 * or another channel is opened.
 */
private object IptvPlayerHolder {
    private var player: ExoPlayer? = null
    private var streamUrl: String? = null

    /** The channel currently shown in the player overlay; survives layout switches. */
    var activeChannel: IptvChannel? = null

    fun obtain(url: String, factory: () -> ExoPlayer): ExoPlayer {
        val existing = player
        if (existing != null && streamUrl == url) return existing
        release()
        return factory().also {
            player = it
            streamUrl = url
        }
    }

    fun release() {
        runCatching { player?.release() }
        player = null
        streamUrl = null
    }
}
