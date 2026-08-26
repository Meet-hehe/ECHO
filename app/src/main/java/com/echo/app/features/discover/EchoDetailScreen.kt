package com.echo.app.features.discover

import android.util.Log
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.echo.app.data.*
import com.echo.app.utils.LocationUtils
import com.echo.app.ui.theme.*
import com.echo.app.utils.TimeUtils
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.echo.app.features.profile.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EchoDetailScreen(
    echoId: String?,
    onBack: () -> Unit,
    onUserClick: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { EchoRepository.getInstance(context) }
    val authRepository = remember { AuthRepository() }
    val safetyRepository = remember { SafetyRepository() }
    val snackbarHostState = remember { SnackbarHostState() }
    
    val allEchos by repository.echos.collectAsState()
    val echo = remember(echoId, allEchos) {
        allEchos.find { it.id == echoId }
    }
    
    var cloudEcho by remember { mutableStateOf<Echo?>(null) }
    var isInitialLoading by remember { mutableStateOf(true) }

    LaunchedEffect(echoId) {
        if (echoId != null && allEchos.none { it.id == echoId }) {
            val result = repository.fetchEchoById(echoId)
            if (result.isSuccess) {
                cloudEcho = result.getOrNull()
            }
            isInitialLoading = false
        } else {
            isInitialLoading = false
        }
    }

    val effectiveEcho = echo ?: cloudEcho

    val currentUser = remember { authRepository.getCurrentUser() }
    val isOwner = effectiveEcho?.userId == currentUser?.id

    var showMenu by remember { mutableStateOf(false) }
    var isReporting by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var reportTargetInfo by remember { mutableStateOf<Pair<String, String>?>(null) } // ID, type
    var showDeleteConfirm by remember { mutableStateOf(false) }
    
    val locationRepository = remember { LocationRepository(context) }
    val locationState by locationRepository.currentLocationState.collectAsState()
    
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var newCommentText by remember { mutableStateOf("") }
    var isPostingComment by remember { mutableStateOf(false) }
    var isLoadingComments by remember { mutableStateOf(true) }

    LaunchedEffect(echoId) {
        if (echoId != null) {
            isLoadingComments = true
            val result = repository.getComments(echoId)
            if (result.isSuccess) {
                comments = result.getOrNull() ?: emptyList()
            }
            isLoadingComments = false
        }
    }

    val distanceDisplay = remember(effectiveEcho, locationState) {
        val current = effectiveEcho
        if (current != null && current.latitude != null && current.longitude != null && locationState is LocationState.Available) {
            val userLoc = (locationState as LocationState.Available).location
            val dist = LocationUtils.calculateDistance(userLoc.latitude, userLoc.longitude, current.latitude, current.longitude)
            LocationUtils.formatDistance(dist)
        } else null
    }

    if (effectiveEcho == null) {
        Box(modifier = Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
            if (isInitialLoading) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = AccentPrimary)
            else Text("Echo not found", color = TextMuted)
        }
        return
    }

    val currentEcho = effectiveEcho

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Background,
                tonalElevation = 0.dp
            ) {
                TopAppBar(
                    modifier = Modifier.statusBarsPadding(),
                    title = { Text("ECHO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.sp) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            if (isOwner) {
                                DropdownMenuItem(
                                    text = { Text("Delete Echo", color = Error) },
                                    onClick = { showMenu = false; showDeleteConfirm = true },
                                    leadingIcon = { Icon(Icons.Default.Delete, null, tint = Error) }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text("Report Echo", color = Error) },
                                    onClick = {
                                        showMenu = false
                                        if (isOwner) {
                                            scope.launch { snackbarHostState.showSnackbar("You can't report your own echo.") }
                                        } else {
                                            reportTargetInfo = currentEcho.id to "ECHO"
                                            showReportSheet = true
                                        }
                                    },
                                    leadingIcon = { Icon(Icons.Default.Report, null, tint = Error) }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White, navigationIconContentColor = Color.White, actionIconContentColor = Color.White)
                )
            }
        },
        bottomBar = {
            CommentInputBar(
                text = newCommentText,
                onTextChange = { newCommentText = it },
                isPosting = isPostingComment,
                onSend = {
                    if (newCommentText.isNotBlank()) {
                        isPostingComment = true
                        scope.launch {
                            val result = repository.addComment(currentEcho.id, newCommentText)
                            if (result.isSuccess) {
                                comments = (comments + result.getOrNull()!!).distinctBy { it.id }
                                newCommentText = ""
                            }
                            isPostingComment = false
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (showDeleteConfirm) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text("Delete Echo?") },
                text = { Text("This action cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            if (repository.deleteEcho(currentEcho.id).isSuccess) onBack()
                        }
                    }, colors = ButtonDefaults.textButtonColors(contentColor = Error)) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
            )
        }

        LazyColumn(modifier = Modifier.fillMaxSize().background(Background).padding(innerPadding)) {
            item {
                EchoHeroContent(
                    echo = currentEcho,
                    distanceDisplay = distanceDisplay,
                    onUserClick = onUserClick,
                    onLikeClick = { scope.launch { repository.toggleLike(currentEcho.id) } }
                )
            }

            item {
                Text(
                    "COMMENTS (${comments.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = AccentPrimary,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                )
            }

            if (isLoadingComments) {
                item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator(color = AccentPrimary, modifier = Modifier.size(24.dp), strokeWidth = 2.dp) } }
            } else if (comments.isEmpty()) {
                item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { Text("No comments yet.", color = TextMuted) } }
            } else {
                items(comments, key = { it.id ?: UUID.randomUUID().toString() }) { comment ->
                    CommentRow(
                        comment = comment,
                        onUserClick = onUserClick,
                        currentUserId = currentUser?.id,
                        isEchoOwner = isOwner,
                        onDelete = { id -> scope.launch { if (repository.deleteComment(currentEcho.id, id).isSuccess) comments = comments.filter { it.id != id } } },
                        onReport = { id ->
                            reportTargetInfo = id to "COMMENT"
                            showReportSheet = true
                        }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(40.dp)) }
        }

        if (showReportSheet && reportTargetInfo != null) {
            ReportBottomSheet(
                onDismiss = { showReportSheet = false },
                onSubmit = { reason ->
                    isReporting = true
                    scope.launch {
                        val (id, type) = reportTargetInfo!!
                        val snapshot = if (type == "ECHO") currentEcho.caption else if (type == "COMMENT") comments.find { it.id == id }?.content else null
                        
                        val result = safetyRepository.submitReport(
                            targetId = id,
                            targetType = type,
                            reason = reason,
                            contentSnapshot = snapshot
                        )
                        isReporting = false
                        showReportSheet = false
                        if (result.isSuccess) {
                            snackbarHostState.showSnackbar("Report submitted. Thanks for helping keep ECHO safe.")
                        } else {
                            snackbarHostState.showSnackbar(result.exceptionOrNull()?.message ?: "Report failed")
                        }
                    }
                },
                isSubmitting = isReporting
            )
        }
    }
}

@Composable
fun EchoHeroContent(
    echo: Echo,
    distanceDisplay: String?,
    onUserClick: (String) -> Unit,
    onLikeClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val mediaItems = if (echo.mediaItems.isEmpty()) {
        listOf(EchoMediaItem(echo.mediaUri, echo.mediaType, echo.mediaWidth, echo.mediaHeight, echo.mediaDurationMs, echo.mediaSizeBytes, echo.mediaMimeType))
    } else echo.mediaItems

    val pagerState = rememberPagerState(pageCount = { mediaItems.size })
    val hasExternalMusic = !echo.musicUrl.isNullOrBlank()

    Column {
        // Media Carousel
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(SurfacePrimary)) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                MediaItemView(mediaItems[page], mute = hasExternalMusic)
            }
            if (mediaItems.size > 1) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                    color = Color.Black.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(mediaItems.size) { i ->
                            Box(Modifier.size(6.dp).clip(CircleShape).background(if (pagerState.currentPage == i) Color.White else Color.White.copy(alpha = 0.3f)))
                        }
                    }
                }
            }
        }

        // Creator Info & Body
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { echo.userId?.let { onUserClick(it) } }) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(SurfaceSecondary).border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                    AsyncImage(model = echo.avatarUri, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(echo.username, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${echo.locationName ?: "Near you"} ${if (distanceDisplay != null) "• $distanceDisplay" else ""} • ${TimeUtils.getRelativeTimeSpanString(echo.createdAt)}",
                        style = MaterialTheme.typography.labelSmall, color = TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!echo.musicUrl.isNullOrBlank()) {
                EchoAudioPlayer(
                    url = echo.musicUrl,
                    title = echo.musicTitle ?: "Original Audio",
                    artist = echo.musicArtist ?: echo.username,
                    clipStartMs = echo.musicClipStartMs,
                    clipEndMs = echo.musicClipEndMs,
                    artworkUrl = echo.musicArtworkUrl
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            Text(text = echo.caption, style = MaterialTheme.typography.bodyLarge, lineHeight = 22.sp)

            Spacer(modifier = Modifier.height(24.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                var isLiking by remember { mutableStateOf(false) }
                EngagementButton(
                    icon = if (echo.isLikedByMe) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    label = echo.likeCount.toString(),
                    active = echo.isLikedByMe,
                    activeColor = AccentPrimary,
                    onClick = {
                        if (isLiking) return@EngagementButton
                        isLiking = true
                        scope.launch {
                            onLikeClick()
                            isLiking = false
                        }
                    }
                )
                Spacer(modifier = Modifier.width(20.dp))
                EngagementButton(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = echo.commentCount.toString(),
                    active = false,
                    onClick = {}
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Border.copy(alpha = 0.2f))
        }
    }
}

@Composable
fun MediaItemView(item: EchoMediaItem, mute: Boolean = false) {
    val context = LocalContext.current
    if (item.type == EchoMediaType.VIDEO) {
        val player = remember(item.url) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(item.url))
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (mute) 0f else 1f
                prepare()
            }
        }
        
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(player, lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> player.play()
                    Lifecycle.Event.ON_PAUSE -> player.pause()
                    else -> {}
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
                player.release()
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = false; setBackgroundColor(android.graphics.Color.BLACK) } }, modifier = Modifier.fillMaxSize())
        }
    } else {
        AsyncImage(model = item.url, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
fun EchoAudioPlayer(url: String, title: String, artist: String, clipStartMs: Long?, clipEndMs: Long?, artworkUrl: String?) {
    val context = LocalContext.current
    val startMs = clipStartMs ?: 0L
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            if (startMs > 0) seekTo(startMs)
            prepare()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPos by remember { mutableLongStateOf(startMs) }
    var duration by remember { mutableLongStateOf(0L) }

    LaunchedEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) duration = player.duration }
        })
        while (true) {
            currentPos = player.currentPosition
            if (clipEndMs != null && clipEndMs > 0 && currentPos >= clipEndMs) {
                player.pause()
                player.seekTo(startMs)
            }
            delay(200)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large), 
        color = SurfaceSecondary, 
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(SurfacePrimary)) {
                AsyncImage(model = artworkUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(artist, style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1)
                val total = if (clipEndMs != null && clipEndMs > 0) clipEndMs - startMs else duration - startMs
                if (total > 0) LinearProgressIndicator(progress = { (currentPos - startMs).toFloat() / total }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(2.dp).clip(CircleShape), color = AccentPrimary, trackColor = Color.White.copy(alpha = 0.1f))
            }
            IconButton(onClick = { if (isPlaying) player.pause() else player.play() }) {
                Icon(if (isPlaying) Icons.Default.PauseCircleFilled else Icons.Default.PlayCircleFilled, null, modifier = Modifier.size(40.dp), tint = AccentPrimary)
            }
        }
    }
}

@Composable
fun EngagementButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, activeColor: Color = Color.Unspecified, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onClick() }) {
        Icon(icon, null, modifier = Modifier.size(24.dp), tint = if (active) activeColor else Color.White.copy(alpha = 0.7f))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = if (active) activeColor else Color.White.copy(alpha = 0.7f))
    }
}

@Composable
fun CommentRow(
    comment: Comment, 
    onUserClick: (String) -> Unit, 
    currentUserId: String?, 
    isEchoOwner: Boolean, 
    onDelete: (String) -> Unit,
    onReport: (String) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(SurfaceSecondary).clickable { onUserClick(comment.userId) }) {
            AsyncImage(model = comment.authorProfile?.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(comment.authorProfile?.displayName ?: "User", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(TimeUtils.getRelativeTimeSpanString(comment.createdAt), style = MaterialTheme.typography.labelSmall, color = TextVeryMuted)
            }
            Text(comment.content, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.padding(top = 2.dp))
        }
        
        Box {
            IconButton(onClick = { showMenu = true }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.MoreVert, null, modifier = Modifier.size(14.dp), tint = TextVeryMuted)
            }
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                if (comment.userId == currentUserId || isEchoOwner) {
                    DropdownMenuItem(
                        text = { Text("Delete", color = Error) },
                        onClick = {
                            showMenu = false
                            comment.id?.let { onDelete(it) }
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, null, tint = Error, modifier = Modifier.size(18.dp)) }
                    )
                }
                if (comment.userId != currentUserId) {
                    DropdownMenuItem(
                        text = { Text("Report", color = Error) },
                        onClick = {
                            showMenu = false
                            comment.id?.let { onReport(it) }
                        },
                        leadingIcon = { Icon(Icons.Default.Report, null, tint = Error, modifier = Modifier.size(18.dp)) }
                    )
                }
            }
        }
    }
}

@Composable
fun CommentInputBar(text: String, onTextChange: (String) -> Unit, isPosting: Boolean, onSend: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth().imePadding(), color = SurfacePrimary, tonalElevation = 8.dp, border = BorderStroke(0.5.dp, Border.copy(alpha = 0.3f))) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text, onValueChange = onTextChange, modifier = Modifier.weight(1f),
                placeholder = { Text("Add a comment...", style = MaterialTheme.typography.bodyMedium) },
                shape = RoundedCornerShape(24.dp), maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceSecondary, 
                    unfocusedContainerColor = SurfaceSecondary, 
                    focusedBorderColor = AccentPrimary.copy(alpha = 0.5f), 
                    unfocusedBorderColor = Color.Transparent
                )
            )
            Spacer(Modifier.width(12.dp))
            IconButton(onClick = onSend, enabled = text.isNotBlank() && !isPosting, colors = IconButtonDefaults.iconButtonColors(contentColor = AccentPrimary)) {
                if (isPosting) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Filled.Send, null)
            }
        }
    }
}
