package com.echo.app.features.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import com.echo.app.features.discover.EchoCard
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onUserClick: (String) -> Unit,
    onEchoClick: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var userResults by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var echoResults by remember { mutableStateOf<List<Echo>>(emptyList()) }
    var suggestedCreators by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    
    val context = androidx.compose.ui.platform.LocalContext.current
    val searchRepository = remember { SearchRepository() }
    val echoRepository = remember { EchoRepository.getInstance(context) }
    val scope = rememberCoroutineScope()

    // Fetch suggested creators on launch
    LaunchedEffect(Unit) {
        val result = searchRepository.getSuggestedCreators()
        if (result.isSuccess) {
            suggestedCreators = result.getOrNull() ?: emptyList()
        }
    }

    // Debounced search
    LaunchedEffect(searchQuery) {
        if (searchQuery.length >= 2) {
            delay(300)
            isLoading = true
            
            // Search Users
            val userResult = searchRepository.searchUsers(searchQuery)
            if (userResult.isSuccess) {
                userResults = userResult.getOrNull() ?: emptyList()
            }
            
            // Search Echoes
            val echoResult = searchRepository.searchEchoes(searchQuery)
            if (echoResult.isSuccess) {
                val cloudEchoes = echoResult.getOrNull() ?: emptyList()
                echoResults = cloudEchoes.map { ce ->
                    // Simplified mapping logic for search results
                    Echo(
                        id = ce.id ?: "",
                        userId = ce.userId,
                        username = ce.authorProfile?.displayName ?: ce.authorProfile?.username ?: "User",
                        userHandle = "@${ce.authorProfile?.username ?: "user"}",
                        avatarUri = ce.authorProfile?.avatarUrl,
                        mediaUri = ce.mediaUrl,
                        mediaType = if (ce.mediaType == "VIDEO") EchoMediaType.VIDEO else EchoMediaType.IMAGE,
                        caption = ce.caption,
                        likeCount = ce.likes?.firstOrNull()?.count ?: 0,
                        commentCount = ce.comments?.firstOrNull()?.count ?: 0,
                        createdAt = 0L // Placeholder
                    )
                }
            }
            isLoading = false
        } else {
            userResults = emptyList()
            echoResults = emptyList()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier.statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Search vibes, people, moments...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear")
                                    }
                                }
                            },
                            shape = MaterialTheme.shapes.extraLarge,
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = SurfaceSecondary,
                                unfocusedContainerColor = SurfaceSecondary,
                                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                unfocusedBorderColor = Color.Transparent
                            )
                        )
                    }
                    
                    if (isLoading) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.Transparent
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (searchQuery.isEmpty()) {
                // Suggested Creators
                if (suggestedCreators.isNotEmpty()) {
                    item {
                        Text(
                            "SUGGESTED CREATORS",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                        )
                        
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(suggestedCreators) { profile ->
                                SuggestedCreatorItem(profile, onUserClick)
                            }
                        }
                    }
                }
            } else {
                // Search Results - Users
                if (userResults.isNotEmpty()) {
                    item {
                        Text(
                            "PEOPLE",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                        )
                    }
                    items(userResults) { profile ->
                        UserResultItem(profile, onUserClick)
                    }
                }
                
                // Search Results - Echoes
                if (echoResults.isNotEmpty()) {
                    item {
                        Text(
                            "ECHOES",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                        )
                    }
                    items(echoResults) { echo ->
                        EchoCard(
                            echo = echo,
                            onClick = { onEchoClick(echo.id) },
                            onUserClick = onUserClick,
                            onLikeClick = {
                                scope.launch {
                                    echoRepository.toggleLike(echo.id)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SuggestedCreatorItem(profile: UserProfile, onUserClick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .width(100.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable { onUserClick(profile.id) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!profile.avatarUrl.isNullOrBlank()) {
                AsyncImage(model = profile.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(profile.displayName.take(1).uppercase(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(profile.displayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("@${profile.username}", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1)
    }
}

@Composable
fun UserResultItem(profile: UserProfile, onUserClick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { onUserClick(profile.id) }
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!profile.avatarUrl.isNullOrBlank()) {
                AsyncImage(model = profile.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(profile.displayName.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(profile.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text("@${profile.username}", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        }
    }
}
