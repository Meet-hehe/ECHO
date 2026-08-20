package com.echo.app.features.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import coil.compose.AsyncImage
import com.echo.app.data.*
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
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

    val echos by repository.echos.collectAsState()
    val followingEchos by repository.followingEchos.collectAsState()
    val locationState by locationRepository.currentLocationState.collectAsState()
    
    val isLoadingForYou by repository.isLoadingForYou.collectAsState()
    val isRefreshingForYou by repository.isRefreshingForYou.collectAsState()
    val isEndOfForYou by repository.isEndOfForYou.collectAsState()
    
    val isLoadingFollowing by repository.isLoadingFollowing.collectAsState()
    val isRefreshingFollowing by repository.isRefreshingFollowing.collectAsState()
    val isEndOfFollowing by repository.isEndOfFollowing.collectAsState()

    val forYouListState = rememberLazyListState()
    val followingListState = rememberLazyListState()
    
    var selectedTab by remember { mutableIntStateOf(0) } // 0: For You, 1: Following

    val nearbyEchos by remember(locationState) {
        if (locationState is LocationState.Available) {
            val loc = (locationState as LocationState.Available).location
            nearbyRepository.getNearbyEchos(loc.latitude, loc.longitude, 5000f) // 5km for discover
        } else {
            flowOf(emptyList<EchoWithDistance>())
        }
    }.collectAsState(initial = emptyList())

    LaunchedEffect(Unit) {
        locationRepository.fetchCurrentLocation()
    }

    // End-of-list detection for For You
    val shouldLoadMoreForYou = remember {
        derivedStateOf {
            val totalItemsCount = forYouListState.layoutInfo.totalItemsCount
            val lastVisibleItemIndex = forYouListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItemsCount > 0 && lastVisibleItemIndex >= (totalItemsCount - 5)
        }
    }

    LaunchedEffect(shouldLoadMoreForYou.value, selectedTab) {
        if (selectedTab == 0 && shouldLoadMoreForYou.value && !isLoadingForYou && !isEndOfForYou) {
            repository.loadNextPageForYou()
        }
    }

    // End-of-list detection for Following
    val shouldLoadMoreFollowing = remember {
        derivedStateOf {
            val totalItemsCount = followingListState.layoutInfo.totalItemsCount
            val lastVisibleItemIndex = followingListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItemsCount > 0 && lastVisibleItemIndex >= (totalItemsCount - 5)
        }
    }

    LaunchedEffect(shouldLoadMoreFollowing.value, selectedTab) {
        if (selectedTab == 1 && shouldLoadMoreFollowing.value && !isLoadingFollowing && !isEndOfFollowing) {
            repository.loadNextPageFollowing()
        }
    }
    
    LaunchedEffect(selectedTab) {
        if (selectedTab == 1 && followingEchos.isEmpty()) {
            repository.refreshFollowing()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Bar with Search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DISCOVER",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onSearchClick) {
                Icon(Icons.Default.Search, contentDescription = "Search")
            }
        }
        
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            divider = {},
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("FOR YOU", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("FOLLOWING", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            )
        }

        if (selectedTab == 0) {
            // For You Feed (Global/Nearby)
            PullToRefreshBox(
                isRefreshing = isRefreshingForYou,
                onRefresh = { repository.refreshForYou() },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = forYouListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Nearby Section
                    if (nearbyEchos.isNotEmpty()) {
                        item {
                            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                                Text(
                                    "ECHOES NEAR YOU",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(nearbyEchos) { item ->
                                        NearbyEchoCard(
                                            item = item, 
                                            onClick = { onEchoClick(item.echo.id) },
                                            onUserClick = onUserClick
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // General Feed
                    item {
                        Text(
                            "RECENT ECHOS",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                        )
                    }

                    items(echos) { echo ->
                        EchoCard(
                            echo = echo, 
                            onClick = { onEchoClick(echo.id) },
                            onUserClick = onUserClick,
                            onLikeClick = {
                                scope.launch {
                                    repository.toggleLike(echo.id)
                                }
                            }
                        )
                    }

                    if (isLoadingForYou && !isEndOfForYou && !isRefreshingForYou) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }
        } else {
            // Following Feed
            PullToRefreshBox(
                isRefreshing = isRefreshingFollowing,
                onRefresh = { repository.refreshFollowing() },
                modifier = Modifier.fillMaxSize()
            ) {
                if (isLoadingFollowing && followingEchos.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                } else if (followingEchos.isEmpty() && !isLoadingFollowing) {
                    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(48.dp), tint = TextMuted)
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Follow creators to see their echos here.", style = MaterialTheme.typography.bodyLarge, color = TextMuted)
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(onClick = onSearchClick) {
                                Text("Find people to follow")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = followingListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(followingEchos) { echo ->
                            EchoCard(
                                echo = echo,
                                onClick = { onEchoClick(echo.id) },
                                onUserClick = onUserClick,
                                onLikeClick = {
                                    scope.launch {
                                        repository.toggleLike(echo.id)
                                    }
                                }
                            )
                        }

                        if (isLoadingFollowing && !isEndOfFollowing && !isRefreshingFollowing) {
                            item {
                                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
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
fun NearbyEchoCard(
    item: EchoWithDistance, 
    onClick: () -> Unit,
    onUserClick: (String) -> Unit
) {
    val echo = item.echo
    Card(
        modifier = Modifier
            .width(280.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceSecondary),
        border = androidx.compose.foundation.BorderStroke(1.dp, Border.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { 
                    echo.userId?.let { onUserClick(it) }
                }
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        echo.username.take(1).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(echo.username, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "📍 ${item.distanceDisplay} • ${TimeUtils.getRelativeTimeSpanString(echo.createdAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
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
                } else {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            if (echo.musicTitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(echo.musicTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
            }
            
            Text(
                echo.caption,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                modifier = Modifier.padding(top = 4.dp)
            )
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
            .padding(horizontal = 16.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceSecondary),
        border = androidx.compose.foundation.BorderStroke(1.dp, Border.copy(alpha = 0.3f))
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
                        Text(
                            echo.username.take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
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
                    .height(260.dp)
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
                            )
                        )
                    ),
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
                        tint = if (echo.isLikedByMe) Color.Red else TextMuted,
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
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                        border = androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.MusicNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${echo.musicTitle} • ${echo.musicArtist}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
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
