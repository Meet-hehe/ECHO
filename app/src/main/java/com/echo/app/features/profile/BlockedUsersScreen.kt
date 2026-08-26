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
import androidx.compose.material.icons.filled.Block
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
import com.echo.app.data.SafetyRepository
import com.echo.app.data.UserProfile
import com.echo.app.data.UserProfileRepository
import com.echo.app.ui.theme.Background
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedUsersScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val safetyRepository = remember { SafetyRepository() }
    val userProfileRepository = remember { UserProfileRepository.getInstance() }
    
    var blockedProfiles by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // This requires a new method in SafetyRepository or a custom query.
    // For now, let's assume we can fetch them.
    // Actually, SafetyRepository doesn't have getBlockedUsers().
    
    LaunchedEffect(Unit) {
        isLoading = true
        val result = safetyRepository.getBlockedUsers()
        if (result.isSuccess) {
            blockedProfiles = result.getOrNull() ?: emptyList()
        }
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("BLOCKED USERS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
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
            } else if (blockedProfiles.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(64.dp), tint = TextMuted.copy(alpha = 0.3f))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("No blocked users", color = TextMuted)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(blockedProfiles) { profile ->
                        BlockedUserRow(
                            profile = profile,
                            onUnblock = {
                                scope.launch {
                                    val result = safetyRepository.unblockUser(profile.id)
                                    if (result.isSuccess) {
                                        blockedProfiles = blockedProfiles.filter { it.id != profile.id }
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
fun BlockedUserRow(profile: UserProfile, onUnblock: () -> Unit) {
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
            if (!profile.avatarUrl.isNullOrBlank()) {
                AsyncImage(model = profile.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(profile.displayName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Text(profile.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = Color.White)
            Text("@${profile.username}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        
        Button(
            onClick = onUnblock,
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceSecondary),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Text("Unblock", style = MaterialTheme.typography.labelMedium)
        }
    }
}
