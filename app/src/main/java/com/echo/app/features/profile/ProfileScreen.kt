package com.echo.app.features.profile

import android.util.Log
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
import androidx.compose.ui.unit.sp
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
    onFollowersClick: (String) -> Unit,
    onFollowingClick: (String) -> Unit,
    onMessageClick: (String, String, String) -> Unit, // roomId, otherId, otherName
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { EchoRepository.getInstance(context) }
    val authRepository = remember { AuthRepository() }
    val userProfileRepository = remember { UserProfileRepository.getInstance() }
    val followRepository = remember { FollowRepository() }
    val chatRepository = remember { ChatRepository() }
    val safetyRepository = remember { SafetyRepository() }
    val snackbarHostState = remember { SnackbarHostState() }
    
    val liveUserProfile by userProfileRepository.userProfile.collectAsState()
    
    val echos by repository.echos.collectAsState()
    val currentUser = remember { authRepository.getCurrentUser() }
    
    // Determine target user ID
    val targetUserId = userId ?: currentUser?.id ?: ""
    val isOwnProfile = targetUserId == currentUser?.id
    
    if (targetUserId.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(com.echo.app.ui.theme.Background), contentAlignment = Alignment.Center) {
            Text("User not found", color = TextMuted)
        }
        return
    }
    
    var userProfile by remember { mutableStateOf<UserProfile?>(null) }
    
    // If it's our own profile, prioritize the live state from repository, but fallback to local fetch
    val effectiveProfile = if (isOwnProfile) liveUserProfile ?: userProfile else userProfile
    var isFollowing by remember { mutableStateOf(false) }
    var followStatus by remember { mutableStateOf<String?>(null) }
    var isBlockedMutual by remember { mutableStateOf(false) }
    var amIBlocker by remember { mutableStateOf(false) }
    var followerCount by remember { mutableLongStateOf(0L) }
    var followingCount by remember { mutableLongStateOf(0L) }
    var isLoadingFollow by remember { mutableStateOf(false) }
    var isLoadingSafety by remember { mutableStateOf(false) }
    var isLoadingProfile by remember { mutableStateOf(true) }

    var isReporting by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }

    var userEchos by remember { mutableStateOf<List<Echo>>(emptyList()) }
    var isLoadingEchos by remember { mutableStateOf(true) }

    LaunchedEffect(targetUserId, currentUser) {
        isLoadingProfile = true
        isLoadingEchos = true
        
        // Fetch profile
        val profileResult = userProfileRepository.getProfile(targetUserId)
        if (profileResult.isSuccess) {
            userProfile = profileResult.getOrNull()
        }
        
        // Fetch user echoes from server
        val echoResult = repository.fetchUserEchos(targetUserId)
        if (echoResult.isSuccess) {
            userEchos = echoResult.getOrNull() ?: emptyList()
        }
        isLoadingEchos = false
        
        // Fetch follow stats
        followerCount = followRepository.getFollowerCount(targetUserId)
        followingCount = followRepository.getFollowingCount(targetUserId)
        
        // Check if following and safety status
        if (!isOwnProfile && currentUser != null) {
            followStatus = followRepository.getFollowStatus(currentUser.id, targetUserId)
            isFollowing = followStatus == "accepted"
            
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
    
    val bio = effectiveProfile?.bio
    val displayName = effectiveProfile?.displayName ?: (if (isOwnProfile && currentUser != null) currentUser.userMetadata?.get("username")?.jsonPrimitive?.content else null) ?: "User"
    val handle = "@${effectiveProfile?.username ?: (if (isOwnProfile && currentUser != null) currentUser.email?.substringBefore("@") else null) ?: "user"}"

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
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
                    val avatarUrl = effectiveProfile?.avatarUrl
                    if (!avatarUrl.isNullOrBlank()) {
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
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    handle,
                    style = MaterialTheme.typography.bodyLarge,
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
                    ProfileStat(userEchos.size.toString(), "Echos", onClick = {})
                    ProfileStat(followerCount.toString(), "Followers", onClick = { onFollowersClick(targetUserId) })
                    ProfileStat(followingCount.toString(), "Following", onClick = { onFollowingClick(targetUserId) })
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
                                    val wasStatus = followStatus
                                    val wasFollowing = isFollowing
                                    val wasCount = followerCount

                                    // Optimistic Update
                                    if (wasStatus != null) {
                                        followStatus = null
                                        isFollowing = false
                                        if (wasStatus == "accepted") followerCount--
                                    } else {
                                        val nextStatus = if (effectiveProfile?.isPrivate == true) "pending" else "accepted"
                                        followStatus = nextStatus
                                        isFollowing = nextStatus == "accepted"
                                        if (isFollowing) followerCount++
                                    }

                                    val result = if (wasStatus != null) {
                                        followRepository.unfollowUser(currentUser.id, targetUserId)
                                    } else {
                                        followRepository.followUser(currentUser.id, targetUserId)
                                    }

                                    if (result.isSuccess) {
                                        // Re-fetch to ensure sync with server logic (e.g. they changed privacy mid-flight)
                                        followStatus = followRepository.getFollowStatus(currentUser.id, targetUserId)
                                        isFollowing = followStatus == "accepted"
                                    } else {
                                        // Rollback
                                        followStatus = wasStatus
                                        isFollowing = wasFollowing
                                        followerCount = wasCount
                                        snackbarHostState.showSnackbar(result.exceptionOrNull()?.message ?: "Action failed")
                                    }
                                    isLoadingFollow = false
                                }
                            },
                            modifier = Modifier.weight(1f, fill = false).widthIn(min = 120.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (followStatus != null) SurfaceSecondary else AccentPrimary
                            ),
                            enabled = !isLoadingFollow
                        ) {
                            if (isLoadingFollow) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Text(
                                    when (followStatus) {
                                        "accepted" -> "Following"
                                        "pending" -> "Requested"
                                        else -> if (effectiveProfile?.isPrivate == true) "Request" else "Follow"
                                    }
                                )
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
                            showReportSheet = true
                        },
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .fillMaxWidth(0.6f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        enabled = !isReporting
                    ) {
                        if (isReporting) {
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
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
            )

            if (isLoadingEchos) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                }
            } else if (userEchos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = TextMuted.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            if (isOwnProfile) "You haven't posted any echos yet." else "No echos yet.",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(userEchos, key = { it.id }) { echo ->
                        ProfileEchoItem(echo, onClick = { onEchoClick(echo.id) })
                    }
                }
            }
        }

        if (showReportSheet) {
            ReportBottomSheet(
                onDismiss = { showReportSheet = false },
                onSubmit = { reason ->
                    isReporting = true
                    scope.launch {
                        val result = safetyRepository.submitReport(
                            targetId = targetUserId,
                            targetType = "USER",
                            reason = reason,
                            contentSnapshot = displayName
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
fun ProfileStat(count: String, label: String, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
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
