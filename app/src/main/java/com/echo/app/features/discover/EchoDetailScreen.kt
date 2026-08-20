package com.echo.app.features.discover

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.echo.app.data.*
import com.echo.app.utils.LocationUtils
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import com.echo.app.utils.TimeUtils
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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
    var echo by remember { mutableStateOf<Echo?>(null) }
    var isInitialLoading by remember { mutableStateOf(true) }

    LaunchedEffect(echoId, allEchos) {
        val local = allEchos.find { it.id == echoId }
        if (local != null) {
            echo = local
            isInitialLoading = false
        } else if (echoId != null) {
            Log.d("NotificationDeepLink", "Echo $echoId not found in local cache, fetching from cloud...")
            val result = repository.fetchEchoById(echoId)
            if (result.isSuccess) {
                echo = result.getOrNull()
                if (echo == null) {
                    Log.e("NotificationDeepLink", "Echo $echoId not found in cloud")
                } else {
                    Log.d("NotificationDeepLink", "Echo $echoId fetched successfully from cloud")
                }
            } else {
                Log.e("NotificationDeepLink", "Failed to fetch echo $echoId: ${result.exceptionOrNull()?.message}")
            }
            isInitialLoading = false
        }
    }
    
    // Video Player State
    val exoPlayer = remember(echo) {
        if (echo?.mediaType == EchoMediaType.VIDEO) {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
            }
        } else null
    }

    if (exoPlayer != null) {
        DisposableEffect(exoPlayer) {
            onDispose {
                exoPlayer.release()
            }
        }
    }

    val currentUser = remember { authRepository.getCurrentUser() }
    val isOwner = echo?.userId == currentUser?.id

    var showMenu by remember { mutableStateOf(false) }
    var isReporting by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    
    val locationRepository = remember { LocationRepository(context) }
    val locationState by locationRepository.currentLocationState.collectAsState()
    
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var newCommentText by remember { mutableStateOf("") }
    var isPostingComment by remember { mutableStateOf(false) }
    var isLoadingComments by remember { mutableStateOf(true) }

    val onDeleteComment: (String) -> Unit = { commentId ->
        scope.launch {
            val result = repository.deleteComment(echo!!.id, commentId)
            if (result.isSuccess) {
                comments = comments.filter { it.id != commentId }
                snackbarHostState.showSnackbar("Comment deleted")
            } else {
                snackbarHostState.showSnackbar("Delete failed: ${result.exceptionOrNull()?.message}")
            }
        }
    }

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

    val distanceDisplay = remember(echo, locationState) {
        val currentEcho = echo
        if (currentEcho != null && currentEcho.latitude != null && currentEcho.longitude != null && locationState is LocationState.Available) {
            val userLoc = (locationState as LocationState.Available).location
            val dist = LocationUtils.calculateDistance(userLoc.latitude, userLoc.longitude, currentEcho.latitude, currentEcho.longitude)
            LocationUtils.formatDistance(dist)
        } else {
            null
        }
    }

    if (echo == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (isInitialLoading) {
                CircularProgressIndicator()
            } else {
                Text("Echo not found")
            }
        }
        return
    }

    val currentEcho = echo!!

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("ECHO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            if (isOwner) {
                                DropdownMenuItem(
                                    text = { Text("Delete Echo", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMenu = false
                                        showDeleteConfirm = true
                                    },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { 
                                        if (isReporting) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Reporting...")
                                            }
                                        } else {
                                            Text("Report Echo", color = MaterialTheme.colorScheme.error)
                                        }
                                    },
                                    onClick = {
                                        if (!isReporting) {
                                            isReporting = true
                                            scope.launch {
                                                val result = safetyRepository.submitReport(
                                                    targetId = currentEcho.id,
                                                    targetType = "ECHO",
                                                    reason = "ECHO_REPORT",
                                                    contentSnapshot = currentEcho.caption
                                                )
                                                isReporting = false
                                                showMenu = false
                                                if (result.isSuccess) {
                                                    snackbarHostState.showSnackbar("Report submitted")
                                                } else {
                                                    snackbarHostState.showSnackbar(
                                                        "Report failed: ${result.exceptionOrNull()?.message}"
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isReporting,
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Report,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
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
                                comments = comments + result.getOrNull()!!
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
                    TextButton(
                        onClick = {
                            showDeleteConfirm = false
                            isDeleting = true
                            scope.launch {
                                val result = repository.deleteEcho(currentEcho.id)
                                if (result.isSuccess) {
                                    onBack()
                                } else {
                                    isDeleting = false
                                    snackbarHostState.showSnackbar("Delete failed: ${result.exceptionOrNull()?.message}")
                                }
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            item {
                EchoContent(
                    echo = currentEcho,
                    distanceDisplay = distanceDisplay,
                    onUserClick = onUserClick,
                    onLikeClick = {
                        scope.launch {
                            repository.toggleLike(currentEcho.id)
                        }
                    },
                    currentUserId = currentUser?.id,
                    onDeleteComment = onDeleteComment
                )
            }

            item {
                Text(
                    "COMMENTS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                )
            }

            if (isLoadingComments) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                }
            } else if (comments.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No comments yet. Be the first!", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                items(comments) { comment ->
                    CommentRow(
                        comment = comment,
                        onUserClick = onUserClick,
                        currentUserId = currentUser?.id,
                        onReport = {
                            if (!isReporting && it.id != null) {
                                isReporting = true
                                scope.launch {
                                    val result = safetyRepository.submitReport(
                                        targetId = it.id,
                                        targetType = "COMMENT",
                                        reason = "COMMENT_REPORT",
                                        contentSnapshot = it.content
                                    )
                                    isReporting = false
                                    if (result.isSuccess) {
                                        snackbarHostState.showSnackbar("Report submitted")
                                    } else {
                                        snackbarHostState.showSnackbar(
                                            "Report failed: ${result.exceptionOrNull()?.message}"
                                        )
                                    }
                                }
                            }
                        },
                        onDelete = onDeleteComment
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
fun EchoContent(
    echo: Echo,
    distanceDisplay: String?,
    onUserClick: (String) -> Unit,
    onLikeClick: () -> Unit,
    currentUserId: String?,
    onDeleteComment: (String) -> Unit
) {
    val mediaItems = if (echo.mediaItems.isEmpty()) {
        listOf(EchoMediaItem(echo.mediaUri, echo.mediaType, echo.mediaWidth, echo.mediaHeight, echo.mediaDurationMs, echo.mediaSizeBytes, echo.mediaMimeType))
    } else {
        echo.mediaItems
    }

    val pagerState = rememberPagerState(pageCount = { mediaItems.size })

    Column {
        // Media Carousel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f) // Standard square for carousel, items scale inside
                .background(SurfaceSecondary),
            contentAlignment = Alignment.Center
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val item = mediaItems[page]
                MediaItemView(item)
            }
            
            // Indicator
            if (mediaItems.size > 1) {
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp),
                    color = Color.Black.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "${pagerState.currentPage + 1} / ${mediaItems.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Content
        Column(modifier = Modifier.padding(16.dp)) {
            // User info
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { echo.userId?.let { onUserClick(it) } },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!echo.avatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(echo.avatarUri)
                                .crossfade(true)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            echo.username.take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(echo.username, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${echo.locationName ?: "Current Location"} ${if (distanceDisplay != null) "• $distanceDisplay away" else ""} • ${TimeUtils.getRelativeTimeSpanString(echo.createdAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Music & Location Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (echo.musicTitle != null) {
                    InfoBadge(icon = Icons.Default.MusicNote, text = "${echo.musicTitle} • ${echo.musicArtist}")
                }
                if (echo.locationName != null) {
                    InfoBadge(icon = Icons.Default.LocationOn, text = echo.locationName)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = echo.caption,
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.2
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Engagement Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EngagementAction(
                    icon = if (echo.isLikedByMe) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    label = if (echo.likeCount == 1) "1 Like" else "${echo.likeCount} Likes",
                    tint = if (echo.isLikedByMe) Color.Red else MaterialTheme.colorScheme.onSurface,
                    onClick = onLikeClick
                )
                Spacer(modifier = Modifier.width(24.dp))
                EngagementAction(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = if (echo.commentCount == 1) "1 Comment" else "${echo.commentCount} Comments",
                    tint = MaterialTheme.colorScheme.onSurface,
                    onClick = { /* Scroll to comments? Already in list */ }
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Border.copy(alpha = 0.2f))
        }
    }
}

@Composable
fun MediaItemView(item: EchoMediaItem) {
    val context = LocalContext.current
    if (item.type == EchoMediaType.VIDEO) {
        val player = remember(item.url) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(item.url))
                repeatMode = Player.REPEAT_MODE_ONE
                prepare()
                playWhenReady = true
            }
        }
        DisposableEffect(player) {
            onDispose { player.release() }
        }
        
        var isBuffering by remember { mutableStateOf(false) }
        LaunchedEffect(player) {
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    isBuffering = state == Player.STATE_BUFFERING
                }
            })
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            if (isBuffering) {
                CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f))
            }
        }
    } else {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.url)
                .crossfade(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun CommentRow(
    comment: Comment,
    onUserClick: (String) -> Unit,
    currentUserId: String?,
    onReport: (Comment) -> Unit,
    onDelete: (String) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val isOwner = comment.userId == currentUserId

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Comment?") },
            confirmButton = {
                TextButton(onClick = { 
                    showDeleteConfirm = false
                    comment.id?.let { onDelete(it) }
                }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        val displayName = comment.authorProfile?.displayName ?: "User"
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable { onUserClick(comment.userId) },
            contentAlignment = Alignment.Center
        ) {
            val avatarUrl = comment.authorProfile?.avatarUrl
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(avatarUrl)
                        .crossfade(true)
                        .size(100) // Small avatar size
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(displayName.take(1).uppercase(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onUserClick(comment.userId) })
                Spacer(modifier = Modifier.width(8.dp))
                Text(TimeUtils.getRelativeTimeSpanString(comment.createdAt), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            Text(comment.content, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
        }

        if (comment.userId != currentUserId || isOwner) {
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "More",
                        modifier = Modifier.size(16.dp),
                        tint = TextMuted
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (isOwner) {
                        DropdownMenuItem(
                            text = { Text("Delete Comment", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                showDeleteConfirm = true
                            },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Report Comment", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                onReport(comment)
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Report,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CommentInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    isPosting: Boolean,
    onSend: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().imePadding(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, Border.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Add a comment...", style = MaterialTheme.typography.bodyMedium) },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceSecondary,
                    unfocusedContainerColor = SurfaceSecondary,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                )
            )
            Spacer(modifier = Modifier.width(12.dp))
            IconButton(
                onClick = onSend,
                enabled = text.isNotBlank() && !isPosting,
                colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
            ) {
                if (isPosting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}

@Composable
fun EngagementAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onClick() }) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = tint)
        Spacer(modifier = Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = tint)
    }
}

@Composable
fun InfoBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
        border = androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(4.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
