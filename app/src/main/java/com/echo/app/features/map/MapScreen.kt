package com.echo.app.features.map

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Point
import android.util.Log
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.echo.app.data.*
import com.echo.app.ui.theme.*
import com.echo.app.utils.TimeUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay

// --- Custom Tile Sources (Esri Hybrid) ---

val EsriSatelliteTileSource = object : OnlineTileSourceBase(
    "EsriSatellite", 0, 19, 256, "",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/")
) {
    override fun getTileURLString(pTileIndex: Long): String =
        "$baseUrl${MapTileIndex.getZoom(pTileIndex)}/${MapTileIndex.getY(pTileIndex)}/${MapTileIndex.getX(pTileIndex)}"
    override fun getCopyrightNotice(): String = "Source: Esri, Maxar"
}

val EsriHybridLabelsTileSource = object : OnlineTileSourceBase(
    "EsriHybridLabels", 0, 19, 256, "",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/")
) {
    override fun getTileURLString(pTileIndex: Long): String =
        "$baseUrl${MapTileIndex.getZoom(pTileIndex)}/${MapTileIndex.getY(pTileIndex)}/${MapTileIndex.getX(pTileIndex)}"
}

val EsriHybridRoadsTileSource = object : OnlineTileSourceBase(
    "EsriHybridRoads", 0, 19, 256, "",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/")
) {
    override fun getTileURLString(pTileIndex: Long): String =
        "$baseUrl${MapTileIndex.getZoom(pTileIndex)}/${MapTileIndex.getY(pTileIndex)}/${MapTileIndex.getX(pTileIndex)}"
}

// --- Discovery Models ---

enum class RadiusOption(val meters: Float, val label: String) {
    R500M(500f, "500m"),
    R1KM(1000f, "1km"),
    R5KM(5000f, "5km"),
    R10KM(10000f, "10km");

    companion object {
        fun fromMeters(meters: Float): RadiusOption = 
            entries.find { it.meters == meters } ?: R1KM
    }
}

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
    val mapStateRepository = remember { MapStateRepository.getInstance() }
    
    val locationState by locationRepository.currentLocationState.collectAsState()
    
    var selectedRadius by remember { 
        mutableStateOf(RadiusOption.fromMeters(mapStateRepository.lastRadiusMeters)) 
    }
    var selectedEchoId by remember { mutableStateOf<String?>(mapStateRepository.selectedEchoId) }

    // --- LOCATION PERMISSION FLOW ---
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.any { it }
        if (granted) {
            Log.d("MapScreen", "Location permission granted, refreshing location...")
            scope.launch {
                locationRepository.fetchCurrentLocation()
            }
        } else {
            Log.w("MapScreen", "Location permission denied.")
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

    LaunchedEffect(Unit) {
        checkAndRequestLocationPermission()
    }
    
    // --- STARTUP LOGGING ---
    val startupStart = remember { SystemClock.elapsedRealtime() }
    fun logStartup(step: String) {
        val elapsed = SystemClock.elapsedRealtime() - startupStart
        Log.d("ECHO_MAP_STARTUP", "$step: ${elapsed}ms")
    }

    // --- CRITICAL REVEAL STATE ---
    var initialCameraReady by remember { mutableStateOf(false) }

    // Optimization: Debounced nearby search
    val stableLocation = remember(locationState) {
        (locationState as? LocationState.Available)?.location
    }
    
    val nearbyEchos by remember(stableLocation, selectedRadius) {
        if (stableLocation != null) {
            nearbyRepository.getNearbyEchos(stableLocation.latitude, stableLocation.longitude, selectedRadius.meters)
        } else {
            kotlinx.coroutines.flow.flowOf(emptyList<EchoWithDistance>())
        }
    }.collectAsState(initial = emptyList())
    
    // Clear selection if it falls outside the new radius
    LaunchedEffect(nearbyEchos) {
        if (selectedEchoId != null && nearbyEchos.none { it.echo.id == selectedEchoId }) {
            Log.d("ECHO_RADIUS", "Clearing selection: $selectedEchoId is outside ${selectedRadius.label}")
            selectedEchoId = null
        }
        Log.d("ECHO_RADIUS", "Radius: ${selectedRadius.label}, eligibleEchoes: ${nearbyEchos.size}")
    }

    val selectedEchoWithDistance = remember(selectedEchoId, nearbyEchos) {
        nearbyEchos.find { it.echo.id == selectedEchoId }
    }

    // --- MapView Instance ---
    val mapView = remember { 
        logStartup("MAPVIEW_INIT_START")
        MapView(context).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#08090D"))
            setTileSource(EsriSatelliteTileSource)
            setMultiTouchControls(true)
            setBuiltInZoomControls(false)
            minZoomLevel = 4.0
            maxZoomLevel = 19.0

            val labelsProvider = MapTileProviderBasic(context, EsriHybridLabelsTileSource)
            overlays.add(TilesOverlay(labelsProvider, context).apply {
                loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            })
            
            val roadsProvider = MapTileProviderBasic(context, EsriHybridRoadsTileSource)
            overlays.add(TilesOverlay(roadsProvider, context).apply {
                loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            })
            
            // Restore position if available
            mapStateRepository.cameraCenter?.let {
                controller.setZoom(mapStateRepository.zoomLevel)
                controller.setCenter(it)
            }
        }.also { logStartup("MAPVIEW_INIT_FINISHED") }
    }

    // Camera Init Logic
    LaunchedEffect(locationState) {
        if (!initialCameraReady) {
            // Priority: 1. Saved State, 2. GPS, 3. Fallback
            val savedCenter = mapStateRepository.cameraCenter
            if (savedCenter != null) {
                logStartup("CAMERA_RESTORED")
                initialCameraReady = true
                return@LaunchedEffect
            }

            when (locationState) {
                is LocationState.Available -> {
                    logStartup("LOCATION_RECEIVED")
                    val userLoc = (locationState as LocationState.Available).location
                    mapView.controller.setZoom(15.0)
                    mapView.controller.setCenter(GeoPoint(userLoc.latitude, userLoc.longitude))
                    logStartup("CAMERA_SET_USER")
                    initialCameraReady = true
                }
                is LocationState.Error, is LocationState.Unavailable, is LocationState.PermissionDenied -> {
                    logStartup("LOCATION_FALLBACK_TRIGGERED")
                    mapView.controller.setZoom(6.0)
                    mapView.controller.setCenter(GeoPoint(22.2587, 71.1924))
                    logStartup("CAMERA_SET_FALLBACK")
                    initialCameraReady = true
                }
                else -> {
                    if (locationState is LocationState.Loading) {
                        locationRepository.fetchCurrentLocation()
                    }
                    scope.launch {
                        delay(2000)
                        if (!initialCameraReady) {
                            logStartup("LOCATION_TIMEOUT_FALLBACK")
                            mapView.controller.setZoom(6.0)
                            mapView.controller.setCenter(GeoPoint(22.2587, 71.1924))
                            initialCameraReady = true
                        }
                    }
                }
            }
        }
    }

    // Persistent State Persistence
    LaunchedEffect(selectedRadius) { mapStateRepository.lastRadiusMeters = selectedRadius.meters }
    LaunchedEffect(selectedEchoId) { mapStateRepository.selectedEchoId = selectedEchoId }

    var mapUpdateTrigger by remember { mutableStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(mapView, lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> mapView.onResume()
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                    // Save position on pause
                    mapStateRepository.cameraCenter = mapView.mapCenter as GeoPoint
                    mapStateRepository.zoomLevel = mapView.zoomLevelDouble
                    mapView.onPause()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean { 
                mapUpdateTrigger++
                mapStateRepository.cameraCenter = mapView.mapCenter as GeoPoint
                return true 
            }
            override fun onZoom(event: ZoomEvent?): Boolean { 
                mapUpdateTrigger++
                mapStateRepository.zoomLevel = mapView.zoomLevelDouble
                return true 
            }
        })
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // Discovery State
    var centerEchoId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(mapUpdateTrigger, nearbyEchos, selectedEchoId) {
        if (!initialCameraReady || selectedEchoId != null) {
            centerEchoId = null
            return@LaunchedEffect
        }
        delay(600) // Slightly faster debounce
        
        val center = mapView.mapCenter
        // Optimized calculation using local variables to avoid multiple property accesses
        val centerLat = center.latitude
        val centerLon = center.longitude
        
        val nearest = nearbyEchos.minByOrNull {
            val lat = it.echo.latitude ?: 0.0
            val lon = it.echo.longitude ?: 0.0
            // Simple Euclidean for discovery ranking is fine and fast
            val dLat = centerLat - lat
            val dLon = centerLon - lon
            dLat * dLat + dLon * dLon
        }
        if (nearest != null) {
            val proj = mapView.projection
            val sp = Point()
            val lat = nearest.echo.latitude ?: 0.0
            val lon = nearest.echo.longitude ?: 0.0
            proj.toPixels(GeoPoint(lat, lon), sp)
            val isVisible = sp.x > 150 && sp.x < mapView.width - 150 && sp.y > 150 && sp.y < mapView.height - 150
            centerEchoId = if (isVisible) nearest.echo.id else null
            
            Log.d("ECHO_DISCOVERY", "eligible=${nearbyEchos.size}, nearestEcho=${nearest.echo.id}, isVisible=$isVisible")
        } else {
            centerEchoId = null
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Background)) {
        AndroidView(
            factory = { mapView }, 
            modifier = Modifier.fillMaxSize().background(Background)
        )

        if (initialCameraReady) {
            MapOverlayContent(
                mapView = mapView,
                nearbyEchos = nearbyEchos,
                locationState = locationState,
                selectedEchoId = selectedEchoId ?: centerEchoId,
                mapUpdateTrigger = mapUpdateTrigger,
                onMarkerClick = { selectedEchoId = it }
            )

            MapHeader(locationState)
            
            Box(modifier = Modifier.align(Alignment.TopCenter).padding(top = 100.dp)) {
                RadiusSelector(selectedRadius) { selectedRadius = it }
            }

            Box(modifier = Modifier.align(Alignment.Center)) {
                when {
                    locationState is LocationState.PermissionDenied -> ErrorMessage("Location permission required.")
                    locationState is LocationState.Unavailable -> ErrorMessage("Location unavailable.")
                    nearbyEchos.isEmpty() && locationState is LocationState.Available -> {
                        MapEmptyState(
                            radius = selectedRadius.label,
                            onNavigateToCreate = onNavigateToCreate
                        )
                    }
                }
            }

            val activePreviewItem = selectedEchoWithDistance ?: nearbyEchos.find { it.echo.id == centerEchoId }
            
            AnimatedVisibility(
                visible = activePreviewItem != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 90.dp, start = 16.dp, end = 16.dp)
            ) {
                activePreviewItem?.let { item ->
                    EchoPreviewCard(
                        item = item, 
                        onClose = { selectedEchoId = null; centerEchoId = null }, 
                        onClick = { onEchoClick(item.echo.id) }, 
                        onUserClick = onUserClick,
                        isProminent = selectedEchoId == item.echo.id
                    )
                }
            }

            FloatingActionButton(
                onClick = {
                    scope.launch {
                        (locationState as? LocationState.Available)?.let {
                            mapView.controller.animateTo(GeoPoint(it.location.latitude, it.location.longitude), 17.5, 800L)
                        } ?: locationRepository.fetchCurrentLocation()
                    }
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).offset(y = if (activePreviewItem != null) (-260).dp else (-16).dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Locate Me")
            }
        }

        // FULL SCREEN LOADING OVERLAY
        AnimatedVisibility(
            visible = !initialCameraReady,
            enter = fadeIn(),
            exit = fadeOut(tween(400))
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = Background) {
                Box(contentAlignment = Alignment.Center) {
                    // Animated Radar Background
                    val infiniteTransition = rememberInfiniteTransition(label = "loadingRadar")
                    val radarScale by infiniteTransition.animateFloat(
                        initialValue = 0.5f,
                        targetValue = 2.5f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = LinearOutSlowInEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "radarScale"
                    )
                    val radarAlpha by infiniteTransition.animateFloat(
                        initialValue = 0.3f,
                        targetValue = 0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = LinearOutSlowInEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "radarAlpha"
                    )

                    Box(
                        modifier = Modifier
                            .size(300.dp)
                            .scale(radarScale)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = radarAlpha), CircleShape)
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(80.dp)
                            )
                            Icon(
                                Icons.Default.Explore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(32.dp))
                        Text(
                            "SYNCHRONIZING MAP...",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        Text(
                            "Securing satellite connection",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        LaunchedEffect(initialCameraReady) {
            if (initialCameraReady) {
                logStartup("MAP_REVEAL_STARTED")
            }
        }
    }
}

@Composable
fun MapHeader(locationState: LocationState) {
    Surface(
        modifier = Modifier
            .statusBarsPadding()
            .fillMaxWidth()
            .padding(20.dp)
            .height(64.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = Background.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp), 
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Explore, 
                contentDescription = null, 
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = "ECHO MAP", 
                    style = MaterialTheme.typography.labelMedium, 
                    fontWeight = FontWeight.ExtraBold, 
                    color = MaterialTheme.colorScheme.primary, 
                    letterSpacing = 2.sp
                )
                Text(
                    text = if (locationState is LocationState.Available) "Discovering local moments" else "Finding your location...",
                    style = MaterialTheme.typography.labelSmall, 
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
fun MapOverlayContent(
    mapView: MapView,
    nearbyEchos: List<EchoWithDistance>,
    locationState: LocationState,
    selectedEchoId: String?,
    mapUpdateTrigger: Int,
    onMarkerClick: (String) -> Unit
) {
    val projection = mapView.projection
    val density = LocalContext.current.resources.displayMetrics.density

    Box(modifier = Modifier.fillMaxSize()) {
        nearbyEchos.forEach { item ->
            val echo = item.echo
            if (echo.latitude != null && echo.longitude != null && mapUpdateTrigger >= 0) {
                val point = GeoPoint(echo.latitude, echo.longitude)
                val screenPoint = Point()
                projection.toPixels(point, screenPoint)
                if (screenPoint.x > -100 && screenPoint.x < mapView.width + 100 && screenPoint.y > -100 && screenPoint.y < mapView.height + 100) {
                    Box(modifier = Modifier.offset((screenPoint.x / density).dp - 24.dp, (screenPoint.y / density).dp - 24.dp)) {
                        EchoPin(isSelected = selectedEchoId == echo.id) { onMarkerClick(echo.id) }
                    }
                }
            }
        }
        (locationState as? LocationState.Available)?.let {
            val point = GeoPoint(it.location.latitude, it.location.longitude)
            val screenPoint = Point()
            projection.toPixels(point, screenPoint)
            if (mapUpdateTrigger >= 0) {
                Box(modifier = Modifier.offset((screenPoint.x / density).dp - 24.dp, (screenPoint.y / density).dp - 24.dp)) {
                    UserLocationPin()
                }
            }
        }
    }
}

@Composable
fun EchoPin(isSelected: Boolean, onClick: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "pulse"
    )
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.6f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Restart), label = "alpha"
    )
    Box(modifier = Modifier.size(48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.size(24.dp).scale(pulse).background(MaterialTheme.colorScheme.primary.copy(alpha = alpha), CircleShape))
        Surface(
            modifier = Modifier.size(if (isSelected) 28.dp else 22.dp),
            shape = CircleShape,
            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
            border = BorderStroke(2.dp, if (isSelected) Color.White else MaterialTheme.colorScheme.primary),
            shadowElevation = 6.dp
        ) {
            if (isSelected) Icon(Icons.Default.MusicNote, null, modifier = Modifier.padding(6.dp), tint = Color.White)
        }
    }
}

@Composable
fun UserLocationPin() {
    val infiniteTransition = rememberInfiniteTransition(label = "userPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f, targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(2500, easing = LinearOutSlowInEasing), RepeatMode.Restart), label = "pulse"
    )
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.4f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(2500, easing = LinearOutSlowInEasing), RepeatMode.Restart), label = "alpha"
    )
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.size(24.dp).scale(pulse).background(MaterialTheme.colorScheme.primary.copy(alpha = alpha), CircleShape))
        Box(modifier = Modifier.size(14.dp).background(Color.White, CircleShape).padding(2.dp)) {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary, CircleShape).border(2.dp, Color.White, CircleShape))
        }
    }
}

@Composable
fun RadiusSelector(currentRadius: RadiusOption, onRadiusSelected: (RadiusOption) -> Unit) {
    val options = RadiusOption.entries
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(horizontal = 20.dp)
    ) {
        options.forEach { option ->
            val isSelected = currentRadius == option
            Surface(
                onClick = { onRadiusSelected(option) },
                shape = CircleShape,
                color = if (isSelected) MaterialTheme.colorScheme.primary else SurfaceSecondary.copy(alpha = 0.85f),
                border = if (isSelected) null else BorderStroke(1.dp, Border.copy(alpha = 0.3f))
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) Color.White else TextSecondary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun EchoPreviewCard(
    item: EchoWithDistance, 
    onClose: () -> Unit, 
    onClick: () -> Unit, 
    onUserClick: (String) -> Unit,
    isProminent: Boolean
) {
    val echo = item.echo
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(156.dp)
            .clickable(onClick = onClick)
            .scale(if (isProminent) 1f else 0.96f),
        shape = MaterialTheme.shapes.extraLarge, 
        color = SurfaceSecondary.copy(alpha = 0.98f), 
        border = BorderStroke(1.dp, if (isProminent) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else Border.copy(alpha = 0.3f)), 
        tonalElevation = 0.dp,
        shadowElevation = 16.dp
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(110.dp).clip(RoundedCornerShape(20.dp)).background(SurfacePrimary)) {
                if (echo.mediaUri.isNotEmpty()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(echo.mediaUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    if (echo.mediaType == EchoMediaType.VIDEO) {
                        Icon(Icons.Default.PlayCircle, null, modifier = Modifier.size(32.dp).align(Alignment.Center), tint = Color.White.copy(alpha = 0.8f))
                    }
                } else {
                    Icon(Icons.Default.MusicNote, null, modifier = Modifier.size(40.dp).align(Alignment.Center), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                }
            }
            Spacer(modifier = Modifier.width(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = echo.username, 
                    style = MaterialTheme.typography.titleMedium, 
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { echo.userId?.let { onUserClick(it) } }
                )
                Text(text = "📍 ${item.distanceDisplay} away", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(
                    text = echo.caption, 
                    style = MaterialTheme.typography.bodySmall, 
                    maxLines = 2, 
                    color = TextMuted,
                    lineHeight = 16.sp
                )
                if (echo.musicTitle != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MusicNote, null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(echo.musicTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.Top)) {
                Icon(Icons.Default.Close, null, tint = TextMuted)
            }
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
            Icon(Icons.Default.Explore, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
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
fun ErrorMessage(message: String) {
    Surface(color = SurfaceSecondary.copy(alpha = 0.9f), shape = RoundedCornerShape(12.dp)) {
        Text(message, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = TextMuted)
    }
}
