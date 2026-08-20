package com.echo.app.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Report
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.echo.app.data.*
import com.echo.app.ui.theme.AccentPrimary
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonPrimitive

@Composable
fun ProfileScreen(
    userId: String? = null, // Optional: if null, shows currentUser
    onSettingsClick: () -> Unit,
    onEchoClick: (String) -> Unit,
    onMessageClick: (String, String, String) -> Unit, // roomId, otherId, otherName
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { EchoRepository.getInstance(context) }
    val authRepository = remember { AuthRepository() }
    val userProfileRepository = remember { UserProfileRepository() }
    val followRepository = remember { FollowRepository() }
    val chatRepository = remember { ChatRepository() }
    val safetyRepository = remember { SafetyRepository() }
    val snackbarHostState = remember { SnackbarHostState() }
    
    val echos by repository.echos.collectAsState()
    val currentUser = remember { authRepository.getCurrentUser() }
    
    // Determine target user ID
    val targetUserId = userId ?: currentUser?.id ?: ""
    val isOwnProfile = targetUserId == currentUser?.id
    
    var userProfile by remember { mutableStateOf<UserProfile?>(null) }
    var isFollowing by remember { mutableStateOf(false) }
    var isBlockedMutual by remember { mutableStateOf(false) }
    var amIBlocker by remember { mutableStateOf(false) }
    var followerCount by remember { mutableLongStateOf(0L) }
    var followingCount by remember { mutableLongStateOf(0L) }
    var isLoadingFollow by remember { mutableStateOf(false) }
    var isLoadingSafety by remember { mutableStateOf(false) }
    var isLoadingProfile by remember { mutableStateOf(true) }

    LaunchedEffect(targetUserId, currentUser) {
        isLoadingProfile = true
        // Fetch profile
        val profileResult = userProfileRepository.getProfile(targetUserId)
        if (profileResult.isSuccess) {
            userProfile = profileResult.getOrNull()
        }
        
        // Fetch follow stats
        followerCount = followRepository.getFollowerCount(targetUserId)
        followingCount = followRepository.getFollowingCount(targetUserId)
        
        // Check if following and safety status
        if (!isOwnProfile && currentUser != null) {
            isFollowing = followRepository.isFollowing(currentUser.id, targetUserId)
            
            // 1. Check if ANY block exists (Mutual)
            val blockedResult = safetyRepository.isBlocked(targetUserId)
            if (blockedResult.isSuccess) {
                isBlockedMutual = blockedResult.getOrNull() ?: false
            }
            
            // 2. Check if I AM the one who blocked them
            val amIBlockerResult = safetyRepository.amIBlocker(targetUserId)
            if (amIBlockerResult.isSuccess) {
                amIBlocker = amIBlockerResult.getOrNull() ?: false
            }
        }
        isLoadingProfile = false
    }
    
    val displayName = userProfile?.displayName ?: (if (isOwnProfile && currentUser != null) currentUser.userMetadata?.get("username")?.jsonPrimitive?.content else null) ?: "User"
    val handle = "@${userProfile?.username ?: (if (isOwnProfile && currentUser != null) currentUser.email?.substringBefore("@") else null) ?: "user"}"
    val bio = userProfile?.bio

    // Filter echos for this user
    val userEchos = echos.filter { it.userId == targetUserId || (it.userId == null && isOwnProfile && it.username == "John Doe") }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }
                
                if (isOwnProfile) {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = TextMuted)
                    }
                } else {
                    Spacer(modifier = Modifier.width(48.dp))
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Profile Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!userProfile?.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(userProfile!!.avatarUrl)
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
                            displayName.take(1).uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    displayName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    handle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted
                )

                if (!bio.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Stats
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileStat(userEchos.size.toString(), "Echos")
                    ProfileStat(followerCount.toString(), "Followers")
                    ProfileStat(followingCount.toString(), "Following")
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Action Button (Follow or Edit Profile)
                if (isOwnProfile) {
                    Button(
                        onClick = onSettingsClick,
                        modifier = Modifier.fillMaxWidth(0.6f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceSecondary)
                    ) {
                        Text("Edit Profile", color = Color.White)
                    }
                } else if (currentUser != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                    ) {
                        Button(
                            onClick = {
                                if (isLoadingFollow) return@Button
                                isLoadingFollow = true
                                scope.launch {
                                    if (isFollowing) {
                                        val result = followRepository.unfollowUser(currentUser.id, targetUserId)
                                        if (result.isSuccess) {
                                            isFollowing = false
                                            followerCount--
                                        }
                                    } else {
                                        val result = followRepository.followUser(currentUser.id, targetUserId)
                                        if (result.isSuccess) {
                                            isFollowing = true
                                            followerCount++
                                        }
                                    }
                                    isLoadingFollow = false
                                }
                            },
                            modifier = Modifier.weight(1f, fill = false).widthIn(min = 120.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isFollowing) SurfaceSecondary else AccentPrimary
                            ),
                            enabled = !isLoadingFollow
                        ) {
                            if (isLoadingFollow) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Text(if (isFollowing) "Following" else "Follow")
                            }
                        }

                        Button(
                            onClick = {
                                scope.launch {
                                    val result = chatRepository.getOrCreateRoom(currentUser.id, targetUserId)
                                    if (result.isSuccess) {
                                        onMessageClick(result.getOrNull()!!, targetUserId, displayName)
                                    } else {
                                        snackbarHostState.showSnackbar("Error starting chat: ${result.exceptionOrNull()?.message}")
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f, fill = false).widthIn(min = 120.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceSecondary),
                            enabled = !isBlockedMutual
                        ) {
                            Text("Message", color = if (isBlockedMutual) Color.Gray else Color.White)
                        }
                    }

                    // Safety Controls (Block & Report)
                    OutlinedButton(
                        onClick = {
                            if (isLoadingSafety) return@OutlinedButton
                            isLoadingSafety = true
                            scope.launch {
                                val result = if (amIBlocker) {
                                    safetyRepository.unblockUser(targetUserId)
                                } else {
                                    safetyRepository.blockUser(targetUserId)
                                }

                                if (result.isSuccess) {
                                    // Refresh status
                                    val newStatus = safetyRepository.isBlocked(targetUserId).getOrNull() ?: false
                                    val newAmIBlocker = safetyRepository.amIBlocker(targetUserId).getOrNull() ?: false
                                    isBlockedMutual = newStatus
                                    amIBlocker = newAmIBlocker

                                    snackbarHostState.showSnackbar(
                                        if (amIBlocker) "User blocked" else "User unblocked"
                                    )
                                    
                                    // Trigger feed cleanup if blocked
                                    if (amIBlocker) {
                                        repository.handleUserBlocked(targetUserId)
                                    } else {
                                        repository.handleUserBlocked("") 
                                    }
                                } else {
                                    snackbarHostState.showSnackbar(
                                        "Action failed: ${result.exceptionOrNull()?.message}"
                                    )
                                }
                                isLoadingSafety = false
                            }
                        },
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .fillMaxWidth(0.6f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        enabled = !isLoadingSafety && (!isBlockedMutual || amIBlocker)
                    ) {
                        if (isLoadingSafety) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text(if (amIBlocker) "Unblock User" else "Block User")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (isLoadingSafety) return@OutlinedButton
                            isLoadingSafety = true
                            scope.launch {
                                val result = safetyRepository.submitReport(
                                    targetId = targetUserId,
                                    targetType = "USER",
                                    reason = "USER_REPORT",
                                    contentSnapshot = displayName
                                )
                                if (result.isSuccess) {
                                    snackbarHostState.showSnackbar("Report submitted")
                                } else {
                                    snackbarHostState.showSnackbar(
                                        "Report failed: ${result.exceptionOrNull()?.message}"
                                    )
                                }
                                isLoadingSafety = false
                            }
                        },
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .fillMaxWidth(0.6f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        enabled = !isLoadingSafety
                    ) {
                        if (isLoadingSafety) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Report User")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            HorizontalDivider(color = Border.copy(alpha = 0.3f), thickness = 0.5.dp)

            Text(
                "MY ECHOS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(userEchos) { echo ->
                    ProfileEchoItem(echo, onClick = { onEchoClick(echo.id) })
                }
            }
        }
    }
}

@Composable
fun ProfileEchoItem(echo: Echo, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(SurfaceSecondary, MaterialTheme.colorScheme.primary.copy(alpha = 0.05f))
                )
            )
            .border(0.5.dp, Border.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (echo.mediaUri.isNotEmpty()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(echo.mediaUri)
                    .crossfade(true)
                    .size(300) // Small size for grid thumbnails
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
                    modifier = Modifier.size(24.dp).align(Alignment.Center),
                    tint = Color.White.copy(alpha = 0.8f)
                )
            }
        } else {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
            )
        }
    }
}

@Composable
fun ProfileStat(count: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            count,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )
    }
}
