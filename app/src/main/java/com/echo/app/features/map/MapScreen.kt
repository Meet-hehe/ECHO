package com.echo.app.features.map

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.echo.app.data.*
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfacePrimary
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import com.echo.app.utils.TimeUtils
import kotlinx.coroutines.launch

@Composable
fun MapScreen(
    onEchoClick: (String) -> Unit,
    onNavigateToCreate: () -> Unit,
    onUserClick: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { EchoRepository.getInstance(context) }
    val locationRepository = remember { LocationRepository(context) }
    val nearbyRepository = remember { NearbyEchoRepository(repository) }
    
    val locationState by locationRepository.currentLocationState.collectAsState()
    
    var selectedRadiusMeters by remember { mutableStateOf(1000f) }
    var selectedEchoId by remember { mutableStateOf<String?>(null) }

    // Optimization: Only trigger recalculation if the user moves significantly (e.g., > 10m)
    // or if the radius changes.
    val lastSignificantLocation = remember { mutableStateOf<EchoLocation?>(null) }
    val stableLocation = remember(locationState) {
        val current = (locationState as? LocationState.Available)?.location
        val last = lastSignificantLocation.value
        
        if (current != null && last != null) {
            val moved = com.echo.app.utils.LocationUtils.calculateDistance(
                current.latitude, current.longitude,
                last.latitude, last.longitude
            )
            if (moved > 10f) {
                lastSignificantLocation.value = current
                current
            } else {
                last
            }
        } else if (current != null) {
            lastSignificantLocation.value = current
            current
        } else {
            null
        }
    }
    
    val nearbyEchosState = remember(stableLocation, selectedRadiusMeters) {
        if (stableLocation != null) {
            nearbyRepository.getNearbyEchos(stableLocation.latitude, stableLocation.longitude, selectedRadiusMeters)
        } else {
            null
        }
    }
    
    val nearbyEchos by nearbyEchosState?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList<EchoWithDistance>()) }
    
    val selectedEchoWithDistance = remember(selectedEchoId, nearbyEchos) {
        nearbyEchos.find { it.echo.id == selectedEchoId }
    }

    LaunchedEffect(Unit) {
        locationRepository.fetchCurrentLocation()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )

        // Echo Pins
        nearbyEchos.forEach { item ->
            val echo = item.echo
            val xOffset = ((echo.longitude!!.hashCode() % 200) - 100).dp
            val yOffset = ((echo.latitude!!.hashCode() % 200) - 100).dp
            
            EchoPin(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = xOffset, y = yOffset),
                onClick = { selectedEchoId = echo.id }
            )
        }
        
        if (locationState is LocationState.Available) {
            UserLocationPin(Modifier.align(Alignment.Center))
        }

        // Overlay
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(16.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                color = SurfacePrimary.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, Border.copy(alpha = 0.3f)),
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Search Echos nearby...", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            
            RadiusSelector(
                currentRadius = selectedRadiusMeters,
                onRadiusSelected = { selectedRadiusMeters = it }
            )
        }

        // Preview Card
        AnimatedVisibility(
            visible = selectedEchoWithDistance != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 80.dp, start = 16.dp, end = 16.dp)
        ) {
            selectedEchoWithDistance?.let { item ->
                EchoPreviewCard(
                    item = item, 
                    onClose = { selectedEchoId = null },
                    onClick = { onEchoClick(item.echo.id) },
                    onUserClick = onUserClick
                )
            }
        }

        // FAB
        FloatingActionButton(
            onClick = { 
                scope.launch {
                    locationRepository.fetchCurrentLocation()
                }
            },
            modifier = Modifier
                .padding(16.dp)
                .align(Alignment.BottomEnd)
                .offset(y = if (selectedEchoWithDistance != null) (-180).dp else (-16).dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape
        ) {
            if (locationState is LocationState.Loading) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.MyLocation, contentDescription = "Current Location")
            }
        }
        
        // Empty/Error
        Box(modifier = Modifier.align(Alignment.Center)) {
            when {
                locationState is LocationState.PermissionDenied -> {
                    ErrorMessage("Location permission required.")
                }
                locationState is LocationState.Unavailable -> {
                    ErrorMessage("Location unavailable.")
                }
                nearbyEchos.isEmpty() && locationState is LocationState.Available -> {
                    MapEmptyState(
                        radius = formatRadius(selectedRadiusMeters),
                        onNavigateToCreate = onNavigateToCreate
                    )
                }
            }
        }
    }
}

@Composable
fun RadiusSelector(currentRadius: Float, onRadiusSelected: (Float) -> Unit) {
    val options = listOf(100f to "100m", 500f to "500m", 1000f to "1km", 5000f to "5km")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (meters, label) ->
            val isSelected = currentRadius == meters
            FilterChip(
                selected = isSelected,
                onClick = { onRadiusSelected(meters) },
                label = { Text(label) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = SurfaceSecondary.copy(alpha = 0.8f),
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true, selected = isSelected,
                    borderColor = Border.copy(alpha = 0.3f),
                    selectedBorderColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
}

@Composable
fun MapEmptyState(radius: String, onNavigateToCreate: () -> Unit) {
    Surface(
        modifier = Modifier.padding(32.dp),
        color = SurfaceSecondary.copy(alpha = 0.9f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Border.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            Spacer(modifier = Modifier.height(16.dp))
            Text("No echoes within $radius", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Be the first to leave a moment here.", style = MaterialTheme.typography.bodySmall, color = TextMuted, modifier = Modifier.padding(top = 4.dp))
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onNavigateToCreate, shape = RoundedCornerShape(28.dp)) {
                Text("Create Echo")
            }
        }
    }
}

@Composable
fun UserLocationPin(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(32.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), CircleShape).padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.size(12.dp).background(Color.White, CircleShape).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape))
    }
}

@Composable
fun ErrorMessage(message: String) {
    Surface(color = SurfaceSecondary.copy(alpha = 0.9f), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Border.copy(alpha = 0.3f))) {
        Text(message, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = TextMuted)
    }
}

private fun formatRadius(meters: Float): String = if (meters < 1000) "${meters.toInt()}m" else "${(meters/1000).toInt()}km"

@Composable
fun EchoPin(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(initialValue = 1f, targetValue = 1.2f, animationSpec = infiniteRepeatable(animation = tween(1000, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse), label = "scale")
    val opacity by infiniteTransition.animateFloat(initialValue = 0.6f, targetValue = 0.2f, animationSpec = infiniteRepeatable(animation = tween(1000, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse), label = "opacity")
    Box(modifier = modifier.size(48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.size(40.dp).scale(scale).background(MaterialTheme.colorScheme.primary.copy(alpha = opacity), CircleShape))
        Box(modifier = Modifier.size(20.dp).background(MaterialTheme.colorScheme.primary, CircleShape).border(2.dp, Color.White, CircleShape))
    }
}

@Composable
fun EchoPreviewCard(
    item: EchoWithDistance, 
    onClose: () -> Unit, 
    onClick: () -> Unit,
    onUserClick: (String) -> Unit
) {
    val echo = item.echo
    Surface(modifier = Modifier.fillMaxWidth().height(140.dp).clickable(onClick = onClick), shape = RoundedCornerShape(24.dp), color = SurfaceSecondary, border = BorderStroke(1.dp, Border.copy(alpha = 0.3f)), tonalElevation = 8.dp) {
        Row(modifier = Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(100.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                if (echo.mediaUri.isNotEmpty()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(echo.mediaUri)
                            .crossfade(true)
                            .size(200) // Small preview size
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    if (echo.mediaType == EchoMediaType.VIDEO) {
                        Icon(Icons.Default.PlayCircle, contentDescription = "Video", modifier = Modifier.size(24.dp), tint = Color.White.copy(alpha = 0.8f))
                    }
                } else {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), modifier = Modifier.size(32.dp))
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = echo.username, 
                    style = MaterialTheme.typography.titleMedium, 
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { echo.userId?.let { onUserClick(it) } }
                )
                Text(text = "📍 ${item.distanceDisplay} away", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(text = "${echo.locationName ?: "Current Location"} • ${TimeUtils.getRelativeTimeSpanString(echo.createdAt)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Spacer(modifier = Modifier.height(4.dp))
                if (echo.musicTitle != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(echo.musicTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.Top)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
            }
        }
    }
}
