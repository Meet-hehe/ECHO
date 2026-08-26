package com.echo.app.features.discover

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.echo.app.data.*
import com.echo.app.ui.theme.*
import com.echo.app.utils.TimeUtils
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    onEchoClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    onSearchClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { EchoRepository.getInstance(context) }
    val locationRepository = remember { LocationRepository(context) }
    val nearbyRepository = remember { NearbyEchoRepository(repository) }

    val forYouEchos by repository.forYouEchos.collectAsState()
    val followingEchos by repository.followingEchos.collectAsState()
    val trendingEchos by repository.trendingEchos.collectAsState()
    val recentEchos by repository.recentEchos.collectAsState()
    val locationState by locationRepository.currentLocationState.collectAsState()
    
    val isRefreshing = remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val isLoading by remember {
        derivedStateOf {
            forYouEchos.isEmpty() && followingEchos.isEmpty() && trendingEchos.isEmpty() && recentEchos.isEmpty()
        }
    }

    // --- LOCATION PERMISSION FLOW ---
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.any { it }
        if (granted) {
            scope.launch {
                locationRepository.fetchCurrentLocation()
            }
        }
    }

    fun checkAndRequestLocationPermission() {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        
        if (!hasFine && !hasCoarse) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val nearbyEchos by remember(locationState) {
        if (locationState is LocationState.Available) {
            val loc = (locationState as LocationState.Available).location
            nearbyRepository.getNearbyEchos(loc.latitude, loc.longitude, 10000f) // 10km for explore
        } else {
            flowOf(emptyList<EchoWithDistance>())
        }
    }.collectAsState(initial = emptyList())

    LaunchedEffect(Unit) {
        checkAndRequestLocationPermission()
        locationRepository.fetchCurrentLocation()
    }

    LaunchedEffect(locationState) {
        val loc = (locationState as? LocationState.Available)?.location
        repository.refreshAllExplore(loc)
    }

    Column(modifier = Modifier.fillMaxSize().background(Background)) {
        // Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Background,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 16.dp, start = 20.dp, end = 20.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "EXPLORE",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Discover moments happening around you",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(SurfaceSecondary)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = TextPrimary)
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing.value,
            onRefresh = {
                scope.launch {
                    isRefreshing.value = true
                    errorMessage = null
                    val loc = (locationState as? LocationState.Available)?.location
                    repository.refreshAllExplore(loc)
                    isRefreshing.value = false
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLoading && !isRefreshing.value) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    // Show error bar if any
                    errorMessage?.let { msg ->
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(msg, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    // 1. FOR YOU
                    item(key = "section_foryou") {
                        ExploreSection(
                            title = "FOR YOU",
                            echos = forYouEchos.take(8),
                            onEchoClick = onEchoClick,
                            onUserClick = onUserClick,
                            emptyMessage = "No Echoes to discover yet."
                        )
                    }

                    // 2. TRENDING
                    item(key = "section_trending") {
                        ExploreSection(
                            title = "TRENDING",
                            echos = trendingEchos,
                            onEchoClick = onEchoClick,
                            onUserClick = onUserClick,
                            emptyMessage = "No trending Echoes yet."
                        )
                    }

                    // 3. RECENT
                    item(key = "section_recent") {
                        ExploreSection(
                            title = "RECENT",
                            echos = recentEchos,
                            onEchoClick = onEchoClick,
                            onUserClick = onUserClick,
                            emptyMessage = "No Echoes yet."
                        )
                    }

                    // 4. NEARBY
                    item(key = "section_nearby") {
                        ExploreSection(
                            title = "NEARBY",
                            echos = nearbyEchos.map { it.echo },
                            distances = nearbyEchos.associate { it.echo.id to it.distanceDisplay },
                            onEchoClick = onEchoClick,
                            onUserClick = onUserClick,
                            emptyMessage = if (locationState is LocationState.Available) "No Echoes nearby." else "Enable location to discover Echoes near you"
                        )
                    }

                    // 5. FOLLOWING
                    item(key = "section_following") {
                        ExploreSection(
                            title = "FOLLOWING",
                            echos = followingEchos.take(8),
                            onEchoClick = onEchoClick,
                            onUserClick = onUserClick,
                            emptyMessage = "Follow creators to see their latest Echoes here."
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExploreSection(
    title: String,
    echos: List<Echo>,
    distances: Map<String, String> = emptyMap(),
    onEchoClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    emptyMessage: String
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = AccentPrimary,
                letterSpacing = 1.sp
            )
            Text(
                text = "See all",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { /* Future Feature */ }
            )
        }

        if (echos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceSecondary.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextVeryMuted
                )
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(echos, key = { it.id }) { echo ->
                    ExploreEchoCard(
                        echo = echo,
                        distance = distances[echo.id],
                        onClick = { onEchoClick(echo.id) },
                        onUserClick = { echo.userId?.let { onUserClick(it) } }
                    )
                }
            }
        }
    }
}

@Composable
fun ExploreEchoCard(
    echo: Echo,
    distance: String?,
    onClick: () -> Unit,
    onUserClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(200.dp)
            .height(280.dp)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = SurfaceSecondary),
        border = BorderStroke(1.dp, Border.copy(alpha = 0.2f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Media
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(echo.mediaUri)
                    .crossfade(true)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            // Gradient Overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)),
                            startY = 400f
                        )
                    )
            )

            // Video Indicator
            if (echo.mediaType == EchoMediaType.VIDEO) {
                Icon(
                    Icons.Default.PlayCircle,
                    contentDescription = null,
                    modifier = Modifier
                        .size(32.dp)
                        .align(Alignment.Center),
                    tint = Color.White.copy(alpha = 0.7f)
                )
            }

            // Info overlay
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onUserClick() }
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!echo.avatarUri.isNullOrBlank()) {
                            AsyncImage(
                                model = echo.avatarUri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Text(
                                echo.username.take(1).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = echo.username,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Text(
                    text = echo.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    fontSize = 11.sp
                )

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (distance != null) {
                        Icon(Icons.Default.LocationOn, null, modifier = Modifier.size(10.dp), tint = AccentPrimary)
                        Text(
                            text = distance,
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentPrimary,
                            fontSize = 10.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = TimeUtils.getRelativeTimeSpanString(echo.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
            
            // Interaction overlay (top right)
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                InteractionChip(icon = Icons.Default.Favorite, count = echo.likeCount)
                if (echo.musicTitle != null) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MusicNote, null, modifier = Modifier.size(14.dp), tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun InteractionChip(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int) {
    Surface(
        color = Color.Black.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, null, modifier = Modifier.size(12.dp), tint = Color.White)
            if (count > 0) {
                Text(count.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun EchoCard(
    echo: Echo, 
    onClick: () -> Unit,
    onUserClick: (String) -> Unit,
    onLikeClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = SurfaceSecondary),
        border = BorderStroke(1.dp, Border.copy(alpha = 0.3f))
    ) {
        Column {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).clickable {
                        echo.userId?.let { onUserClick(it) }
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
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
                            contentDescription = "Avatar",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            echo.username.take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = echo.username,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${echo.locationName ?: "Unknown Location"} • ${TimeUtils.getRelativeTimeSpanString(echo.createdAt)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextMuted
                            )
                        }
                    }
                }
                IconButton(onClick = { /* TODO */ }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More", tint = TextMuted)
                }
            }

            // Media
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f) // Instagram-style square media
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceSecondary),
                contentAlignment = Alignment.Center
            ) {
                if (echo.mediaUri.isNotEmpty()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(echo.mediaUri)
                            .crossfade(true)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    if (echo.mediaType == EchoMediaType.VIDEO) {
                        Icon(
                            Icons.Default.PlayCircle,
                            contentDescription = "Video",
                            modifier = Modifier.size(48.dp),
                            tint = Color.White.copy(alpha = 0.8f)
                        )
                    }
                } else {
                    Icon(
                        Icons.Default.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    )
                }
            }

            // Footer / Content
            Column(modifier = Modifier.padding(16.dp)) {
                // Engagement Actions
                Row(
                    modifier = Modifier.padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    EngagementIcon(
                        icon = if (echo.isLikedByMe) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                        count = echo.likeCount,
                        tint = if (echo.isLikedByMe) AccentPrimary else TextMuted,
                        onClick = onLikeClick
                    )
                    EngagementIcon(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        count = echo.commentCount,
                        tint = TextMuted,
                        onClick = onClick
                    )
                }

                // Song Info
                if (echo.musicTitle != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Small artwork
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!echo.musicArtworkUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = echo.musicArtworkUrl,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    Icons.Default.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${echo.musicTitle} • ${echo.musicArtist}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Text(
                    text = echo.caption,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.2
                )
            }
        }
    }
}

@Composable
fun EngagementIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, 
            contentDescription = null, 
            modifier = Modifier.size(24.dp),
            tint = tint
        )
        if (count > 0) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = tint,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
