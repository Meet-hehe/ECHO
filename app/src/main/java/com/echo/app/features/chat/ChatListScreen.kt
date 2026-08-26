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
import coil.request.ImageRequest
import com.echo.app.data.*
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import com.echo.app.ui.theme.TextPrimary
import com.echo.app.ui.theme.TextVeryMuted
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
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showNewChatSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<UserProfile>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    fun loadRooms() {
        if (currentUser != null) {
            scope.launch {
                isLoading = true
                errorMessage = null
                android.util.Log.d("ChatList", "Requesting rooms for ${currentUser.id}")
                val result = chatRepository.getRooms(currentUser.id)
                if (result.isSuccess) {
                    rooms = result.getOrNull() ?: emptyList()
                    android.util.Log.d("ChatList", "Loaded ${rooms.size} rooms")
                } else {
                    val error = result.exceptionOrNull()
                    android.util.Log.e("ChatList", "Load rooms FAILED: ${error?.message}")
                    errorMessage = error?.message ?: "Failed to load chats"
                }
                isLoading = false
            }
        }
    }

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            loadRooms()
            
            scope.launch {
                chatRepository.subscribeToInboxUpdates(currentUser.id).collect {
                    val result = chatRepository.getRooms(currentUser.id)
                    if (result.isSuccess) {
                        rooms = result.getOrNull() ?: emptyList()
                    }
                }
            }
        }
    }

    DisposableEffect(currentUser?.id) {
        onDispose {
            currentUser?.id?.let { id ->
                scope.launch {
                    chatRepository.unsubscribeFromInbox(id)
                }
            }
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (currentUser != null && !isLoading) {
                    scope.launch {
                        val result = chatRepository.getRooms(currentUser.id)
                        if (result.isSuccess) {
                            rooms = result.getOrNull() ?: emptyList()
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp
            ) {
                TopAppBar(
                    modifier = Modifier.statusBarsPadding(),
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
                        containerColor = Color.Transparent, // Managed by Surface
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            } else if (errorMessage != null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(errorMessage!!, color = TextMuted)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { loadRooms() }) {
                            Text("Retry")
                        }
                    }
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
                    items(rooms, key = { it.id }) { room ->
                        val otherProfile = if (room.participant1 == currentUser?.id) room.profile2 else room.profile1
                        val otherId = if (room.participant1 == currentUser?.id) room.participant2 else room.participant1
                        val otherName = otherProfile?.displayName ?: "User"
                        val lastMsg = room.lastMessages.firstOrNull()
                        
                        // Simple logic for unread: if last message sender is NOT me AND read_at is null
                        val isUnread = lastMsg != null && lastMsg.senderId != currentUser?.id && lastMsg.readAt == null

                        ChatRoomItem(
                            profile = otherProfile,
                            lastMessage = lastMsg?.content ?: "No messages yet",
                            timestamp = room.lastMessageAt,
                            isUnread = isUnread,
                            onClick = { onChatClick(room.id, otherId ?: "", otherName) }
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
                        items(searchResults, key = { it.id }) { profile ->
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
            .clip(MaterialTheme.shapes.medium)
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
    isUnread: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .background(if (isUnread) MaterialTheme.colorScheme.primary.copy(alpha = 0.04f) else Color.Transparent)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!profile?.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(profile!!.avatarUrl)
                        .crossfade(true)
                        .size(120)
                        .build(),
                    contentDescription = null, 
                    modifier = Modifier.fillMaxSize(), 
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(profile?.displayName?.take(1)?.uppercase() ?: "U", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
            }
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.displayName ?: "User", 
                        style = MaterialTheme.typography.bodyLarge, 
                        fontWeight = if (isUnread) FontWeight.ExtraBold else FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (isUnread) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                    }
                }
                if (timestamp != null) {
                    Text(
                        text = TimeUtils.getRelativeTimeSpanString(timestamp), 
                        style = MaterialTheme.typography.labelSmall, 
                        color = if (isUnread) MaterialTheme.colorScheme.primary else TextVeryMuted
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = lastMessage, 
                style = MaterialTheme.typography.bodyMedium, 
                color = if (isUnread) TextPrimary else TextMuted, 
                maxLines = 1, 
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                fontWeight = if (isUnread) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}
