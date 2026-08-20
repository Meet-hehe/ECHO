package com.echo.app.features.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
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
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import com.echo.app.utils.TimeUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    onBack: () -> Unit,
    onChatClick: (String, String, String) -> Unit // roomId, otherUserId, otherUserName
) {
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository() }
    val chatRepository = remember { ChatRepository() }
    val searchRepository = remember { SearchRepository() }
    val currentUser = remember { authRepository.getCurrentUser() }
    
    var rooms by remember { mutableStateOf<List<ChatRoom>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showNewChatSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            val result = chatRepository.getRooms(currentUser.id)
            if (result.isSuccess) {
                val loadedRooms = result.getOrNull() ?: emptyList()
                rooms = loadedRooms
                android.util.Log.d("ChatList_Diag", "UI state updated with ${loadedRooms.size} rooms")
            } else {
                val error = result.exceptionOrNull()
                android.util.Log.e("ChatList_Diag", "UI failed to load rooms: ${error?.message}")
            }
            isLoading = false
        } else {
            android.util.Log.w("ChatList_Diag", "CurrentUser is null, skipping fetch")
        }
    }

    LaunchedEffect(searchQuery) {
        if (searchQuery.length >= 2) {
            delay(300)
            isSearching = true
            val result = searchRepository.searchUsers(searchQuery)
            if (result.isSuccess) {
                searchResults = (result.getOrNull() ?: emptyList()).filter { it.id != currentUser?.id }
            }
            isSearching = false
        } else {
            searchResults = emptyList()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MESSAGES", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showNewChatSearch = true }) {
                        Icon(Icons.Default.Add, contentDescription = "New Message", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            } else if (rooms.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(64.dp), tint = TextMuted.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Your conversations will appear here.", color = TextMuted)
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = { showNewChatSearch = true },
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Text("New Message")
                        }
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(rooms) { room ->
                        val otherProfile = if (room.participant1 == currentUser?.id) room.profile2 else room.profile1
                        val otherId = otherProfile?.id ?: ""
                        val otherName = otherProfile?.displayName ?: "User"
                        val lastMsg = room.lastMessages.firstOrNull()
                        
                        ChatRoomItem(
                            profile = otherProfile,
                            lastMessage = lastMsg?.content ?: "No messages yet",
                            timestamp = room.lastMessageAt,
                            onClick = { onChatClick(room.id, otherId, otherName) }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 72.dp), color = Border.copy(alpha = 0.1f), thickness = 0.5.dp)
                    }
                }
            }
        }

        if (showNewChatSearch) {
            ModalBottomSheet(
                onDismissRequest = { 
                    showNewChatSearch = false 
                    searchQuery = ""
                },
                containerColor = MaterialTheme.colorScheme.surface,
                dragHandle = { BottomSheetDefaults.DragHandle(color = Border) }
            ) {
                Column(modifier = Modifier.fillMaxHeight(0.9f).padding(horizontal = 16.dp)) {
                    Text(
                        "NEW MESSAGE", 
                        style = MaterialTheme.typography.titleMedium, 
                        fontWeight = FontWeight.Bold, 
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        placeholder = { Text("Search people...", color = TextMuted) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                        shape = RoundedCornerShape(28.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceSecondary,
                            unfocusedContainerColor = SurfaceSecondary,
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            unfocusedBorderColor = Border.copy(alpha = 0.3f)
                        )
                    )

                    if (isSearching) {
                        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(), 
                        verticalArrangement = Arrangement.spacedBy(4.dp), 
                        contentPadding = PaddingValues(bottom = 32.dp)
                    ) {
                        items(searchResults) { profile ->
                            UserChatRow(profile = profile, onClick = {
                                if (currentUser != null) {
                                    scope.launch {
                                        val result = chatRepository.getOrCreateRoom(currentUser.id, profile.id)
                                        if (result.isSuccess) {
                                            onChatClick(result.getOrNull()!!, profile.id, profile.displayName)
                                            showNewChatSearch = false
                                            searchQuery = ""
                                        }
                                    }
                                }
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UserChatRow(profile: UserProfile, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!profile.avatarUrl.isNullOrBlank()) {
                AsyncImage(model = profile.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(profile.displayName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(profile.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            Text("@${profile.username}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}

@Composable
fun ChatRoomItem(
    profile: UserProfile?,
    lastMessage: String,
    timestamp: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!profile?.avatarUrl.isNullOrBlank()) {
                AsyncImage(model = profile!!.avatarUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Text(profile?.displayName?.take(1)?.uppercase() ?: "U", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(profile?.displayName ?: "User", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    Text("@${profile?.username ?: "user"}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                if (timestamp != null) {
                    Text(TimeUtils.getRelativeTimeSpanString(timestamp), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(lastMessage, style = MaterialTheme.typography.bodyMedium, color = TextMuted, maxLines = 1)
        }
    }
}
