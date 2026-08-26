package com.echo.app.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.echo.app.data.*
import com.echo.app.ui.theme.Background
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowRequestsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository() }
    val followRepository = remember { FollowRepository() }
    val currentUser = remember { authRepository.getCurrentUser() }
    
    var requests by remember { mutableStateOf<List<Follow>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            isLoading = true
            val result = followRepository.getPendingRequests(currentUser.id)
            if (result.isSuccess) {
                requests = result.getOrNull() ?: emptyList()
            }
            isLoading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FOLLOW REQUESTS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Background, titleContentColor = Color.White)
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().background(Background).padding(innerPadding)) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (requests.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Group, contentDescription = null, modifier = Modifier.size(64.dp), tint = TextMuted.copy(alpha = 0.3f))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("No follow requests", color = TextMuted)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(requests) { request ->
                        FollowRequestRow(
                            request = request,
                            onAccept = {
                                scope.launch {
                                    val result = followRepository.acceptRequest(request.followerId, request.followingId)
                                    if (result.isSuccess) {
                                        requests = requests.filter { it.id != request.id }
                                    }
                                }
                            },
                            onReject = {
                                scope.launch {
                                    val result = followRepository.rejectRequest(request.followerId, request.followingId)
                                    if (result.isSuccess) {
                                        requests = requests.filter { it.id != request.id }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FollowRequestRow(request: Follow, onAccept: () -> Unit, onReject: () -> Unit) {
    val profile = request.followerProfile
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).background(SurfaceSecondary),
            contentAlignment = Alignment.Center
        ) {
            if (!profile?.avatarUrl.isNullOrBlank()) {
                AsyncImage(model = profile!!.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(profile?.displayName?.take(1)?.uppercase() ?: "U", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        
        Spacer(modifier = Modifier.width(12.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Text(profile?.displayName ?: "User", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = Color.White)
            Text("@${profile?.username ?: "user"}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        
        Row {
            TextButton(onClick = onReject) {
                Text("Reject", color = MaterialTheme.colorScheme.error)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAccept,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text("Accept", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
