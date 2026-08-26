package com.echo.app.features.echo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import com.echo.app.data.*
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import com.echo.app.utils.MediaType
import com.echo.app.utils.MediaValidator
import com.echo.app.utils.ValidationResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEchoScreen(onPostSuccess: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { EchoRepository.getInstance(context) }
    val authRepository = remember { AuthRepository() }
    val libraryRepository = remember { MusicLibraryRepository() }
    val userProfileRepository = remember { UserProfileRepository.getInstance() }
    val locationRepository = remember { LocationRepository(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    
    val userProfile by userProfileRepository.userProfile.collectAsState()
    val currentUser = remember { authRepository.getCurrentUser() }

    LaunchedEffect(currentUser) {
        currentUser?.id?.let { userProfileRepository.fetchProfile(it) }
    }
    
    var caption by remember { mutableStateOf("") }
    var selectedMediaUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    
    // Music State
    var musicSourceType by remember { mutableStateOf<String?>(null) } // LOCAL or SEARCH
    var musicProvider by remember { mutableStateOf<String?>(null) }
    var musicTrackId by remember { mutableStateOf<String?>(null) }
    var musicUrl by remember { mutableStateOf<String?>(null) }
    var musicTitle by remember { mutableStateOf<String?>(null) }
    var musicArtist by remember { mutableStateOf<String?>(null) }
    var musicArtworkUrl by remember { mutableStateOf<String?>(null) }
    var musicClipStartMs by remember { mutableStateOf<Long?>(null) }
    var musicClipEndMs by remember { mutableStateOf<Long?>(null) }
    var localAudioUri by remember { mutableStateOf<Uri?>(null) }

    // UI Sheets State
    var showMusicSelection by remember { mutableStateOf(false) }
    var showMusicSearch by remember { mutableStateOf(false) }
    var showClipSelector by remember { mutableStateOf(false) }
    var pendingTrack by remember { mutableStateOf<MusicSearchResult?>(null) }
    var pendingLocalAudio by remember { mutableStateOf<Pair<Uri, Long>?>(null) } // Uri, Duration

    var selectedLocation by remember { mutableStateOf<EchoLocation?>(null) }
    var isPosting by remember { mutableStateOf(false) }
    var postingStep by remember { mutableStateOf("") }
    var uploadProgress by remember { mutableStateOf(0f) }
    var isGettingLocation by remember { mutableStateOf(false) }
    
    val scrollState = rememberScrollState()

    // Local Audio Picker
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri ->
            if (uri != null) {
                // Validate Audio
                val validation = MediaValidator.validate(context, uri, MediaType.AUDIO)
                if (validation is ValidationResult.Error) {
                    scope.launch { snackbarHostState.showSnackbar(validation.message) }
                    return@rememberLauncherForActivityResult
                }

                // Extract metadata and open clip selector
                try {
                    val retriever = android.media.MediaMetadataRetriever()
                    retriever.setDataSource(context, uri)
                    val duration = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
                    val title = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE) ?: "Unknown Track"
                    val artist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Local File"
                    retriever.release()

                    musicTitle = title
                    musicArtist = artist
                    pendingLocalAudio = uri to duration
                    showClipSelector = true
                } catch (e: Exception) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Error reading audio file")
                    }
                }
            }
        }
    )

    // Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                val validatedUris = mutableListOf<Uri>()
                uris.forEach { uri ->
                    val isVideo = context.contentResolver.getType(uri)?.contains("video") == true
                    val type = if (isVideo) MediaType.ECHO_VIDEO else MediaType.ECHO_IMAGE
                    
                    val validation = MediaValidator.validate(context, uri, type)
                    if (validation is ValidationResult.Success) {
                        try {
                            context.contentResolver.takePersistableUriPermission(
                                uri,
                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                            validatedUris.add(uri)
                        } catch (e: Exception) {}
                    } else if (validation is ValidationResult.Error) {
                        scope.launch { snackbarHostState.showSnackbar(validation.message) }
                    }
                }
                selectedMediaUris = (selectedMediaUris + validatedUris).distinct().take(10)
            }
        }
    )

    // Location Permission
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { permissions ->
            val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                         permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                isGettingLocation = true
                scope.launch {
                    val location = locationRepository.getCurrentLocation()
                    if (location != null) {
                        selectedLocation = location
                    } else {
                        snackbarHostState.showSnackbar("Location unavailable. Make sure GPS is enabled.")
                    }
                    isGettingLocation = false
                }
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar("Location permission denied.")
                }
            }
        }
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .padding(20.dp)
        ) {
            Text(
                text = "CREATE ECHO",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = 2.sp,
                modifier = Modifier.padding(bottom = 32.dp)
            )

            // Media Selection
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(SurfaceSecondary, MaterialTheme.colorScheme.primary.copy(alpha = 0.05f))
                        )
                    )
                    .border(1.dp, Border.copy(alpha = 0.3f), MaterialTheme.shapes.extraLarge)
                    .clickable {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                contentAlignment = Alignment.Center
            ) {
                if (selectedMediaUris.isEmpty()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Add photos or videos", style = MaterialTheme.typography.bodyLarge, color = TextMuted)
                        Text("(Up to 10)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyRow(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(selectedMediaUris) { uri ->
                                Box(modifier = Modifier.size(240.dp, 300.dp).clip(RoundedCornerShape(16.dp))) {
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    val isVideo = context.contentResolver.getType(uri)?.contains("video") == true
                                    if (isVideo) {
                                        Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(48.dp).align(Alignment.Center), tint = Color.White.copy(alpha = 0.8f))
                                    }
                                    IconButton(
                                        onClick = { selectedMediaUris = selectedMediaUris.filter { it != uri } },
                                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).size(24.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            if (selectedMediaUris.size < 10) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .size(100.dp, 300.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(SurfaceSecondary)
                                            .border(1.dp, Border.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                            .clickable { photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add More", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Music Section
            val isMusicSelected = musicUrl != null || localAudioUri != null
            CreateSection(
                icon = Icons.Default.MusicNote,
                title = if (!isMusicSelected) "Add Music" else musicTitle ?: "Audio Track",
                subtitle = if (!isMusicSelected) "Choose a soundtrack for this moment" else musicArtist ?: "Selected Clip",
                isSelected = isMusicSelected,
                onAction = { showMusicSelection = true },
                onRemove = { 
                    musicUrl = null
                    localAudioUri = null
                    musicSourceType = null
                    musicTitle = null
                    musicArtist = null
                    musicArtworkUrl = null
                    musicClipStartMs = null
                    musicClipEndMs = null
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Location Section
            CreateSection(
                icon = Icons.Default.LocationOn,
                title = when {
                    isGettingLocation -> "Getting location..."
                    selectedLocation != null -> selectedLocation!!.name ?: "Current Location"
                    else -> "Tag Location"
                },
                subtitle = if (selectedLocation == null) "Add where this moment happened" else "Location added",
                isSelected = selectedLocation != null,
                isLoading = isGettingLocation,
                onAction = {
                    val fineLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    val coarseLocation = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                    
                    if (fineLocation == PackageManager.PERMISSION_GRANTED || coarseLocation == PackageManager.PERMISSION_GRANTED) {
                        isGettingLocation = true
                        scope.launch {
                            val location = locationRepository.getCurrentLocation()
                            if (location != null) {
                                selectedLocation = location
                            } else {
                                snackbarHostState.showSnackbar("Location unavailable. Make sure GPS is enabled.")
                            }
                            isGettingLocation = false
                        }
                    } else {
                        locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                },
                onRemove = { selectedLocation = null }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Caption
            Text("Caption", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("What's the vibe at this spot?", color = TextMuted) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceSecondary,
                    unfocusedContainerColor = SurfaceSecondary,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Border.copy(alpha = 0.5f)
                )
            )

            Spacer(modifier = Modifier.height(32.dp))

            // POST Button
            Button(
                onClick = {
                    if (selectedMediaUris.isEmpty()) return@Button
                    
                    val username = userProfile?.displayName ?: userProfile?.username ?: currentUser?.userMetadata?.get("username")?.toString() ?: "User"
                    val avatarUrl = userProfile?.avatarUrl ?: currentUser?.userMetadata?.get("avatar_url")?.toString()

                    val newEcho = Echo(
                        id = UUID.randomUUID().toString(),
                        userId = currentUser?.id,
                        username = username,
                        userHandle = "@user",
                        avatarUri = avatarUrl,
                        mediaUri = "", // Will be set by repository
                        mediaType = EchoMediaType.IMAGE, // Placeholder
                        caption = caption,
                        musicTrackId = musicTrackId,
                        musicProvider = musicProvider,
                        musicTitle = musicTitle,
                        musicArtist = musicArtist,
                        musicArtworkUrl = musicArtworkUrl,
                        musicUrl = musicUrl,
                        musicSourceType = musicSourceType,
                        musicClipStartMs = musicClipStartMs,
                        musicClipEndMs = musicClipEndMs,
                        locationName = selectedLocation?.name,
                        latitude = selectedLocation?.latitude,
                        longitude = selectedLocation?.longitude,
                        createdAt = System.currentTimeMillis()
                    )

                    isPosting = true
                    postingStep = "Starting upload..."
                    uploadProgress = 0f
                    scope.launch {
                        if (currentUser == null) {
                            snackbarHostState.showSnackbar("You must be logged in to post.")
                            isPosting = false
                            return@launch
                        }
                        
                        val result = repository.addMultiMediaEcho(
                            newEcho, 
                            selectedMediaUris, 
                            audioUri = localAudioUri,
                            onProgress = { progress ->
                                uploadProgress = progress
                                postingStep = if (progress < 1f) "Uploading... ${(progress * 100).toInt()}%" else "Finishing..."
                            }
                        )

                        if (result.isSuccess) {
                            postingStep = "Posted!"
                            uploadProgress = 1f
                            delay(500)
                            onPostSuccess()
                        } else {
                            isPosting = false
                            snackbarHostState.showSnackbar("Upload failed: ${result.exceptionOrNull()?.message}")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                enabled = selectedMediaUris.isNotEmpty() && !isPosting,
                shape = RoundedCornerShape(28.dp)
            ) {
                if (isPosting) {
                    CircularProgressIndicator(
                        progress = { uploadProgress },
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(postingStep)
                } else {
                    Text("POST ECHO", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            
            Spacer(modifier = Modifier.height(48.dp))
        }

        // --- Music Sheets ---
        if (showMusicSelection) {
            MusicSelectionSheet(
                onDismiss = { showMusicSelection = false },
                onSearchMusic = {
                    showMusicSelection = false
                    showMusicSearch = true
                },
                onUploadAudio = {
                    showMusicSelection = false
                    audioPickerLauncher.launch("audio/*")
                }
            )
        }

        if (showMusicSearch) {
            MusicSearchSheet(
                onDismiss = { showMusicSearch = false },
                onUploadClick = {
                    showMusicSearch = false
                    audioPickerLauncher.launch("audio/*")
                },
                onSelectTrack = { track ->
                    showMusicSearch = false
                    pendingTrack = track
                    musicTitle = track.title
                    musicArtist = track.artist
                    musicArtworkUrl = track.artworkUrl
                    showClipSelector = true
                }
            )
        }

        if (showClipSelector) {
            val trackToSelect = if (pendingTrack != null) {
                pendingTrack!!
            } else if (pendingLocalAudio != null) {
                MusicSearchResult(
                    provider = "LOCAL",
                    trackId = "local_${System.currentTimeMillis()}",
                    title = musicTitle ?: "Unknown",
                    artist = musicArtist ?: "Local",
                    album = null,
                    artworkUrl = null,
                    previewUrl = pendingLocalAudio!!.first.toString(),
                    durationMs = pendingLocalAudio!!.second,
                    isFullTrack = true
                )
            } else null

            if (trackToSelect != null) {
                MusicClipSelectorSheet(
                    track = trackToSelect,
                    onDismiss = { 
                        showClipSelector = false 
                        pendingTrack = null
                        pendingLocalAudio = null
                    },
                    onAttach = { start, end ->
                        musicClipStartMs = start
                        musicClipEndMs = end
                        
                        val track = pendingTrack
                        if (track != null) {
                            musicSourceType = "SEARCH"
                            musicUrl = track.previewUrl
                            musicProvider = track.provider
                            musicTrackId = track.trackId
                            musicArtworkUrl = track.artworkUrl
                            
                            scope.launch {
                                libraryRepository.addToRecent(track)
                            }
                        } else if (pendingLocalAudio != null) {
                            musicSourceType = "LOCAL"
                            musicProvider = "LOCAL"
                            localAudioUri = pendingLocalAudio!!.first
                        }
                        showClipSelector = false
                        pendingTrack = null
                        pendingLocalAudio = null
                    }
                )
            }
        }

        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
fun CreateSection(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    isSelected: Boolean,
    isLoading: Boolean = false,
    onAction: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { if (!isLoading) onAction() },
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else SurfaceSecondary,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else Border.copy(alpha = 0.3f))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            } else {
                Icon(icon, contentDescription = null, tint = if (isSelected) MaterialTheme.colorScheme.primary else TextMuted, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else TextMuted)
            }
            if (isSelected && !isLoading) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Close, contentDescription = "Remove", tint = TextMuted, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
