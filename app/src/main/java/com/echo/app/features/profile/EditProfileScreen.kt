package com.echo.app.features.profile

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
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
import coil.request.CachePolicy
import com.echo.app.data.*
import com.echo.app.ui.theme.AccentPrimary
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import com.echo.app.utils.MediaType
import com.echo.app.utils.MediaValidator
import com.echo.app.utils.ValidationResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository() }
    val userProfileRepository = remember { UserProfileRepository.getInstance() }
    val avatarRepository = remember { AvatarStorageRepository(context) }
    val echoRepository = remember { EchoRepository.getInstance(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val currentUser = remember { authRepository.getCurrentUser() }
    
    var userProfile by remember { mutableStateOf<UserProfile?>(null) }
    var displayName by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var avatarUrl by remember { mutableStateOf<String?>(null) }
    var selectedAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var showCropper by remember { mutableStateOf(false) }
    var tempPickUri by remember { mutableStateOf<Uri?>(null) }
    
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> 
            if (uri != null) {
                tempPickUri = uri
                showCropper = true
            }
        }
    )

    LaunchedEffect(currentUser) {
        currentUser?.let {
            val result = userProfileRepository.getProfile(it.id)
            if (result.isSuccess) {
                userProfile = result.getOrNull()
                displayName = userProfile?.displayName ?: ""
                bio = userProfile?.bio ?: ""
                avatarUrl = userProfile?.avatarUrl
            }
            isLoading = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text("EDIT PROFILE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        if (!isLoading && !showCropper) {
                            IconButton(
                                onClick = {
                                    if (currentUser != null && userProfile != null) {
                                        Log.d("ECHO_DEBUG", "SAVE button clicked")
                                        isSaving = true
                                        scope.launch {
                                            var cleanAvatarUrl = avatarUrl
                                            
                                            val currentSelectedUri = selectedAvatarUri
                                            if (currentSelectedUri != null) {
                                                // Validate Profile Image
                                                val validation = MediaValidator.validate(context, currentSelectedUri, MediaType.PROFILE_IMAGE)
                                                if (validation is ValidationResult.Error) {
                                                    snackbarHostState.showSnackbar(validation.message)
                                                    isSaving = false
                                                    return@launch
                                                }

                                                val uploadResult = avatarRepository.uploadAvatar(currentSelectedUri)
                                                if (uploadResult.isSuccess) {
                                                    cleanAvatarUrl = uploadResult.getOrNull()
                                                    Log.d("ECHO_DEBUG", "STEP 4: Upload succeeded. Clean URL: $cleanAvatarUrl")
                                                } else {
                                                    val error = uploadResult.exceptionOrNull()?.message ?: "Unknown error"
                                                    Log.e("ECHO_DEBUG", "STEP 2/3 ERROR: Upload FAILED: $error")
                                                    snackbarHostState.showSnackbar("Failed to upload photo: $error")
                                                    isSaving = false
                                                    return@launch
                                                }
                                            }

                                            val updatedProfile = userProfile!!.copy(
                                                displayName = displayName,
                                                bio = bio,
                                                avatarUrl = cleanAvatarUrl
                                            )
                                            val result = userProfileRepository.updateProfile(updatedProfile)
                                            if (result.isSuccess) {
                                                Log.d("ECHO_DEBUG", "Profile update SUCCESS")
                                                
                                                // Bust cache for local UI/Feed only using a temporary version
                                                val uiAvatarUrl = if (cleanAvatarUrl != null) "$cleanAvatarUrl?t=${System.currentTimeMillis()}" else null
                                                
                                                echoRepository.updateUserInfoInCache(
                                                    userId = currentUser.id,
                                                    newUsername = displayName,
                                                    newAvatarUrl = uiAvatarUrl
                                                )
                                                isSaving = false
                                                onBack()
                                            } else {
                                                val error = result.exceptionOrNull()?.message ?: "Unknown error"
                                                Log.e("ECHO_DEBUG", "Profile update FAILED: $error")
                                                snackbarHostState.showSnackbar("Failed to save profile: $error")
                                                isSaving = false
                                            }
                                        }
                                    }
                                },
                                enabled = !isSaving
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = AccentPrimary)
                                } else {
                                    Icon(Icons.Default.Check, contentDescription = "Save", tint = AccentPrimary)
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            }
        ) { innerPadding ->
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = AccentPrimary)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(SurfaceSecondary)
                            .border(1.dp, Border.copy(alpha = 0.3f), CircleShape)
                            .clickable {
                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selectedAvatarUri != null) {
                            AsyncImage(
                                model = selectedAvatarUri,
                                contentDescription = "Avatar",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else if (!avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(avatarUrl)
                                    .crossfade(true)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .build(),
                                contentDescription = "Avatar",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = AccentPrimary.copy(alpha = 0.6f))
                                Text("Change", style = MaterialTheme.typography.labelSmall, color = AccentPrimary)
                            }
                        }
                        
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .align(Alignment.BottomCenter)
                                .background(Color.Black.copy(alpha = 0.4f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                        Text("Display Name", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("How others see you", color = TextMuted) },
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = SurfaceSecondary, unfocusedContainerColor = SurfaceSecondary, focusedBorderColor = AccentPrimary, unfocusedBorderColor = Color.Transparent)
                        )
                    }

                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                        Text("Bio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Tell the world your story", color = TextMuted) },
                            shape = RoundedCornerShape(12.dp),
                            minLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = SurfaceSecondary, unfocusedContainerColor = SurfaceSecondary, focusedBorderColor = AccentPrimary, unfocusedBorderColor = Color.Transparent)
                        )
                    }

                    Spacer(modifier = Modifier.height(32.dp))
                    Text("Note: Your username and email cannot be changed here.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
        }

        if (showCropper && tempPickUri != null) {
            ImageCropScreen(
                imageUri = tempPickUri!!,
                onCropDone = { croppedUri ->
                    selectedAvatarUri = croppedUri
                    showCropper = false
                },
                onCancel = { showCropper = false }
            )
        }
    }
}
