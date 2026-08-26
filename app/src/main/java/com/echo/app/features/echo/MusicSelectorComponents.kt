package com.echo.app.features.echo

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import com.echo.app.data.*
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import com.echo.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicSelectionSheet(
    onDismiss: () -> Unit,
    onSearchMusic: () -> Unit,
    onUploadAudio: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Border) }
    ) {
        Column(modifier = Modifier.padding(16.dp).padding(bottom = 32.dp)) {
            Text(
                "Add Music",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            MusicSourceOption(
                title = "Search Music",
                subtitle = "Browse our global catalog",
                icon = Icons.Default.Search,
                onClick = onSearchMusic
            )

            Spacer(modifier = Modifier.height(16.dp))

            MusicSourceOption(
                title = "Upload Audio",
                subtitle = "Select a file from your device",
                icon = Icons.Default.CloudUpload,
                onClick = onUploadAudio
            )
        }
    }
}

@Composable
fun MusicSourceOption(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = SurfaceSecondary,
        border = androidx.compose.foundation.BorderStroke(1.dp, Border.copy(alpha = 0.3f))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicDiscoverySheet(
    onDismiss: () -> Unit,
    onUploadClick: () -> Unit,
    onSelectTrack: (MusicSearchResult) -> Unit
) {
    val scope = rememberCoroutineScope()
    val searchManager = remember { MusicSearchManager() }
    val libraryRepo = remember { MusicLibraryRepository() }
    
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("For You", "Search", "Saved", "Recent")
    
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MusicSearchResult>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    
    var discoveryResults by remember { mutableStateOf<Map<String, List<MusicSearchResult>>>(emptyMap()) }
    var isDiscoveryLoading by remember { mutableStateOf(true) }

    val savedMusic by libraryRepo.savedMusic.collectAsState()
    val recentMusic by libraryRepo.recentMusic.collectAsState()

    val context = LocalContext.current
    val previewPlayer = remember { ExoPlayer.Builder(context).build() }
    var playingTrackId by remember { mutableStateOf<String?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.release() }
    }

    LaunchedEffect(Unit) {
        launch { libraryRepo.fetchSavedMusic() }
        launch { libraryRepo.fetchRecentMusic() }
        launch { 
            val discoveryResult = searchManager.getDiscovery()
            var sections = discoveryResult.getOrNull() ?: emptyMap()
            val recommended = (recentMusic.map { it.toSearchResult() } + savedMusic.map { it.toSearchResult() }).distinctBy { it.trackId }.take(10)
            if (recommended.isNotEmpty()) sections = mapOf("Recommended for You" to recommended) + sections
            discoveryResults = sections
            isDiscoveryLoading = false
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.length < 2) {
            searchResults = emptyList()
            return@LaunchedEffect
        }
        delay(500)
        isSearching = true
        val result = searchManager.search(searchQuery)
        if (result.isSuccess) searchResults = result.getOrNull() ?: emptyList()
        isSearching = false
    }

    fun onTogglePreview(track: MusicSearchResult) {
        if (playingTrackId == track.trackId) {
            if (isPreviewPlaying) { previewPlayer.pause(); isPreviewPlaying = false }
            else { previewPlayer.play(); isPreviewPlaying = true }
        } else {
            previewPlayer.stop()
            track.previewUrl?.let { url ->
                previewPlayer.setMediaItem(MediaItem.fromUri(url))
                previewPlayer.prepare()
                previewPlayer.play()
                playingTrackId = track.trackId
                isPreviewPlaying = true
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Border) }
    ) {
        Column(modifier = Modifier.fillMaxHeight(0.9f)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Music", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                IconButton(onClick = onUploadClick) {
                    Icon(Icons.Default.CloudUpload, contentDescription = "Upload Full Song", tint = MaterialTheme.colorScheme.primary)
                }
            }

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 24.dp,
                divider = {},
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(tabPositions[selectedTab]), color = MaterialTheme.colorScheme.primary)
                }
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal) })
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Box(modifier = Modifier.weight(1f).padding(horizontal = 24.dp)) {
                // Refresh saved list when tab selected
                LaunchedEffect(selectedTab) {
                    if (selectedTab == 2) libraryRepo.fetchSavedMusic()
                    if (selectedTab == 3) libraryRepo.fetchRecentMusic()
                }

                when (selectedTab) {
                    0 -> DiscoveryView(isDiscoveryLoading, discoveryResults, savedMusic, playingTrackId, isPreviewPlaying, ::onTogglePreview, { track -> scope.launch { if (savedMusic.any { it.trackId == track.trackId }) libraryRepo.unsaveMusic(track.trackId, track.provider) else libraryRepo.saveMusic(track) } }, onSelectTrack)
                    1 -> SearchView(searchQuery, { searchQuery = it }, isSearching, searchResults, savedMusic, playingTrackId, isPreviewPlaying, ::onTogglePreview, { track -> scope.launch { if (savedMusic.any { it.trackId == track.trackId }) libraryRepo.unsaveMusic(track.trackId, track.provider) else libraryRepo.saveMusic(track) } }, onSelectTrack)
                    2 -> LibraryListView(savedMusic.map { it.toSearchResult() }, savedMusic, playingTrackId, isPreviewPlaying, ::onTogglePreview, { track -> scope.launch { libraryRepo.unsaveMusic(track.trackId, track.provider) } }, onSelectTrack, "No saved music yet.")
                    3 -> LibraryListView(recentMusic.map { it.toSearchResult() }, savedMusic, playingTrackId, isPreviewPlaying, ::onTogglePreview, { track -> scope.launch { if (savedMusic.any { it.trackId == track.trackId }) libraryRepo.unsaveMusic(track.trackId, track.provider) else libraryRepo.saveMusic(track) } }, onSelectTrack, "No recently used music.")
                }
            }
        }
    }
}

@Composable
fun DiscoveryView(
    isLoading: Boolean,
    sections: Map<String, List<MusicSearchResult>>,
    savedMusic: List<SavedMusic>,
    playingTrackId: String?,
    isPreviewPlaying: Boolean,
    onTogglePreview: (MusicSearchResult) -> Unit,
    onToggleSave: (MusicSearchResult) -> Unit,
    onSelectTrack: (MusicSearchResult) -> Unit
) {
    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            sections.forEach { (title, tracks) ->
                item {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
                items(tracks) { track ->
                    TrackResultRow(
                        track = track,
                        isSaved = savedMusic.any { it.trackId == track.trackId },
                        isPlaying = playingTrackId == track.trackId && isPreviewPlaying,
                        onPreviewClick = { onTogglePreview(track) },
                        onSaveClick = { onToggleSave(track) },
                        onClick = { onSelectTrack(track) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
fun SearchView(
    query: String,
    onQueryChange: (String) -> Unit,
    isSearching: Boolean,
    results: List<MusicSearchResult>,
    savedMusic: List<SavedMusic>,
    playingTrackId: String?,
    isPreviewPlaying: Boolean,
    onTogglePreview: (MusicSearchResult) -> Unit,
    onToggleSave: (MusicSearchResult) -> Unit,
    onSelectTrack: (MusicSearchResult) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            placeholder = { Text("Search songs or artists...", color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
            shape = RoundedCornerShape(28.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceSecondary,
                unfocusedContainerColor = SurfaceSecondary,
                unfocusedBorderColor = Border.copy(alpha = 0.3f)
            )
        )

        if (isSearching) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            }
        } else if (results.isEmpty() && query.length >= 2) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No music found.", color = TextMuted)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(results) { track ->
                    TrackResultRow(
                        track = track,
                        isSaved = savedMusic.any { it.trackId == track.trackId },
                        isPlaying = playingTrackId == track.trackId && isPreviewPlaying,
                        onPreviewClick = { onTogglePreview(track) },
                        onSaveClick = { onToggleSave(track) },
                        onClick = { onSelectTrack(track) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
fun LibraryListView(
    tracks: List<MusicSearchResult>,
    savedMusic: List<SavedMusic>,
    playingTrackId: String?,
    isPreviewPlaying: Boolean,
    onTogglePreview: (MusicSearchResult) -> Unit,
    onToggleSave: (MusicSearchResult) -> Unit,
    onSelectTrack: (MusicSearchResult) -> Unit,
    emptyMessage: String
) {
    if (tracks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyMessage, color = TextMuted)
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(tracks) { track ->
                TrackResultRow(
                    track = track,
                    isSaved = savedMusic.any { it.trackId == track.trackId },
                    isPlaying = playingTrackId == track.trackId && isPreviewPlaying,
                    onPreviewClick = { onTogglePreview(track) },
                    onSaveClick = { onToggleSave(track) },
                    onClick = { onSelectTrack(track) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun TrackResultRow(
    track: MusicSearchResult,
    isSaved: Boolean,
    isPlaying: Boolean,
    onPreviewClick: () -> Unit,
    onSaveClick: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Artwork with Play/Pause overlay
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceSecondary)
                .clickable(onClick = onPreviewClick)
        ) {
            if (track.artworkUrl != null) {
                AsyncImage(model = track.artworkUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.align(Alignment.Center), tint = TextMuted)
            }
            
            // Play/Pause Overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isPlaying) 0.4f else 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = TextMuted, maxLines = 1)
        }

        // Save Button
        IconButton(onClick = onSaveClick) {
            Icon(
                imageVector = if (isSaved) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (isSaved) "Unsave" else "Save",
                tint = if (isSaved) Color.Red else TextMuted,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicSearchSheet(
    onDismiss: () -> Unit,
    onUploadClick: () -> Unit,
    onSelectTrack: (MusicSearchResult) -> Unit
) {
    MusicDiscoverySheet(onDismiss, onUploadClick, onSelectTrack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicClipSelectorSheet(
    track: MusicSearchResult,
    onDismiss: () -> Unit,
    onAttach: (Long, Long) -> Unit
) {
    val title = track.title
    val artist = track.artist
    val artworkUrl = track.artworkUrl
    val previewUrl = track.previewUrl ?: ""
    val durationMs = track.durationMs

    val context = LocalContext.current
    var actualDurationMs by remember(durationMs) { mutableLongStateOf(durationMs) }
    
    var selectionMode by remember { mutableStateOf(SelectionMode.FIXED_15) }
    
    val minClipMs = 3000L
    
    // Default to suggested start if exists
    val initialStart = track.suggestedStartMs ?: 0L
    var clipStartMs by remember { mutableLongStateOf(initialStart) }
    var clipEndMs by remember { mutableLongStateOf((initialStart + 15000L).coerceAtMost(durationMs)) }

    val exoPlayer = remember(previewUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(previewUrl))
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var playbackPosition by remember { mutableLongStateOf(0L) }

    LaunchedEffect(exoPlayer) {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    val pDuration = exoPlayer.duration
                    if (pDuration > 0) {
                        actualDurationMs = pDuration
                        // Clamp selection if it was initialized with a wrong duration
                        if (clipEndMs > actualDurationMs) {
                            clipEndMs = actualDurationMs
                            if (clipEndMs - clipStartMs < minClipMs) {
                                clipStartMs = (clipEndMs - minClipMs).coerceAtLeast(0L)
                            }
                        }
                    }
                }
            }
        })
        while (true) {
            val pos = exoPlayer.currentPosition
            playbackPosition = pos
            if (pos >= clipEndMs && isPlaying) {
                exoPlayer.seekTo(clipStartMs)
            }
            delay(50)
        }
    }

    // Handle Mode Changes
    fun updateMode(mode: SelectionMode) {
        selectionMode = mode
        if (mode == SelectionMode.CUSTOM) return

        val targetDuration = when(mode) {
            SelectionMode.FIXED_15 -> 15000L
            SelectionMode.FIXED_30 -> 30000L
            else -> 15000L
        }.coerceAtMost(actualDurationMs)

        // Adjust end based on start to maintain fixed duration
        var newEnd = clipStartMs + targetDuration
        var newStart = clipStartMs
        
        if (newEnd > actualDurationMs) {
            newEnd = actualDurationMs
            newStart = (newEnd - targetDuration).coerceAtLeast(0L)
        }
        
        clipStartMs = newStart
        clipEndMs = newEnd
        
        // Seek to start for preview
        exoPlayer.seekTo(clipStartMs)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null // We'll use a custom header
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(artist, style = MaterialTheme.typography.bodySmall, color = TextMuted, maxLines = 1)
                }
                TextButton(onClick = { onAttach(clipStartMs, clipEndMs) }) {
                    Text("Done", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Artwork
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceSecondary)
            ) {
                if (artworkUrl != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(artworkUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(48.dp).align(Alignment.Center), tint = TextMuted)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            
            // Time Display Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { if (isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "${formatTime(clipStartMs)} – ${formatTime(clipEndMs)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Timeline with Waveform
            MusicClipTimeline(
                mediaDurationMs = actualDurationMs,
                trackId = track.trackId,
                clipStartMs = clipStartMs,
                clipEndMs = clipEndMs,
                selectionMode = selectionMode,
                playbackPositionMs = if (isPlaying) playbackPosition else null,
                suggestedStartMs = track.suggestedStartMs,
                onClipChange = { start, end ->
                    clipStartMs = start
                    clipEndMs = end
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            if (track.suggestedStartMs != null) {
                TextButton(
                    onClick = {
                        val duration = clipEndMs - clipStartMs
                        clipStartMs = track.suggestedStartMs
                        clipEndMs = (clipStartMs + duration).coerceAtMost(actualDurationMs)
                        exoPlayer.seekTo(clipStartMs)
                    },
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Jump to popular part", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Duration Pills
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val modes = listOf(
                    SelectionMode.FIXED_15 to "15s",
                    SelectionMode.FIXED_30 to "30s",
                    SelectionMode.CUSTOM to "Custom"
                )
                modes.forEach { (mode, label) ->
                    val isSelected = selectionMode == mode
                    Surface(
                        onClick = { updateMode(mode) },
                        modifier = Modifier.weight(1f).height(40.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else SurfaceSecondary,
                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, Border.copy(alpha = 0.3f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (isSelected) Color.White else TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(java.util.Locale.getDefault(), "%d:%02d", minutes, seconds)
}
