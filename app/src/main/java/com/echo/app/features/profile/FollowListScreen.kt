package com.echo.app.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.echo.app.data.*
import com.echo.app.ui.theme.Background
import com.echo.app.ui.theme.TextMuted
import com.echo.app.ui.theme.TextSecondary

enum class FollowListType {
    FOLLOWERS, FOLLOWING
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowListScreen(
    userId: String,
    type: FollowListType,
    onUserClick: (String) -> Unit,
    onBack: () -> Unit
) {
    val followRepository = remember { FollowRepository() }
    val userProfileRepository = remember { UserProfileRepository.getInstance() }
    
    var users by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userId, type) {
        isLoading = true
        val result = if (type == FollowListType.FOLLOWERS) {
            followRepository.getFollowers(userId)
        } else {
            followRepository.getFollowing(userId)
        }

        if (result.isSuccess) {
            val ids = result.getOrNull() ?: emptyList()
            if (ids.isEmpty()) {
                users = emptyList()
                isLoading = false
            } else {
                // Batch fetch profiles to avoid N+1
                val profileResult = userProfileRepository.getProfiles(ids)
                if (profileResult.isSuccess) {
                    users = profileResult.getOrNull() ?: emptyList()
                } else {
                    error = profileResult.exceptionOrNull()?.message
                }
                isLoading = false
            }
        } else {
            error = result.exceptionOrNull()?.message
            isLoading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        if (type == FollowListType.FOLLOWERS) "FOLLOWERS" else "FOLLOWING",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Background,
                    titleContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().background(Background).padding(innerPadding)) {
            when {
                isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center).size(24.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                error != null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Error loading list", color = Color.White)
                        Text(error!!, color = TextMuted, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { /* Trigger retry */ }) {
                            Text("Retry")
                        }
                    }
                }
                users.isEmpty() -> {
                    Text(
                        if (type == FollowListType.FOLLOWERS) "No followers yet." else "Not following anyone yet.",
                        modifier = Modifier.align(Alignment.Center),
                        color = TextMuted
                    )
                }
                else -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(users, key = { it.id }) { user ->
                            UserFollowRow(user = user, onClick = { onUserClick(user.id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserFollowRow(user: UserProfile, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!user.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = user.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    user.displayName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Text(
                user.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
