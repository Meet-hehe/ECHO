package com.echo.app.features.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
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
import com.echo.app.ui.theme.AccentPrimary
import com.echo.app.ui.theme.Border
import com.echo.app.ui.theme.SurfaceSecondary
import com.echo.app.ui.theme.TextMuted
import com.echo.app.ui.theme.TextPrimary
import com.echo.app.utils.TimeUtils
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    roomId: String,
    otherUserId: String,
    otherUserName: String,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository() }
    val chatRepository = remember { ChatRepository() }
    val userProfileRepository = remember { UserProfileRepository.getInstance() }
    val currentUser = remember { authRepository.getCurrentUser() }
    
    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var newMessageText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var otherUserProfile by remember { mutableStateOf<UserProfile?>(null) }
    
    val listState = rememberLazyListState()

    fun loadMessages() {
        if (roomId.isBlank()) return
        scope.launch {
            isLoading = true
            errorMessage = null
            val result = chatRepository.getMessages(roomId)
            if (result.isSuccess) {
                messages = result.getOrNull() ?: emptyList()
                if (currentUser != null) {
                    chatRepository.markMessagesAsRead(roomId, currentUser.id)
                }
            } else {
                val error = result.exceptionOrNull()
                if (error !is kotlinx.coroutines.CancellationException) {
                    errorMessage = error?.message ?: "Failed to load messages"
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(roomId, otherUserId) {
        if (roomId.isBlank()) {
            onBack()
            return@LaunchedEffect
        }

        // Fetch other user profile
        val profileResult = userProfileRepository.getProfile(otherUserId)
        if (profileResult.isSuccess) {
            otherUserProfile = profileResult.getOrNull()
        }

        loadMessages()
        
        // Subscribe to real-time
        scope.launch {
            chatRepository.subscribeToMessages(roomId).collect { msg ->
                if (msg.roomId == roomId && msg.id != null) {
                    if (msg.content == "DELETED_MESSAGE_MARKER") {
                        messages = messages.filter { it.id != msg.id }
                    } else if (!messages.any { it.id == msg.id }) {
                        messages = (messages + msg).distinctBy { it.id }.sortedBy { it.createdAt }
                        if (currentUser != null && msg.senderId != currentUser.id) {
                            chatRepository.markMessagesAsRead(roomId, currentUser.id)
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(roomId) {
        onDispose {
            // Use AuthRepository's internal client scope or just a background scope
            // For now, scope.launch with NonCancellable is safer than GlobalScope
            scope.launch {
                chatRepository.unsubscribeFromMessages(roomId)
            }
        }
    }

    // Auto scroll to bottom
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!otherUserProfile?.avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = otherUserProfile!!.avatarUrl,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    otherUserName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = otherUserProfile?.displayName ?: otherUserName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "@${otherUserProfile?.username ?: "user"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (isLoading) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            } else if (errorMessage != null) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(errorMessage!!, color = TextMuted)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { loadMessages() }) {
                            Text("Retry")
                        }
                    }
                }
            } else {
                if (messages.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Start the conversation", color = TextMuted)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(messages, key = { it.id ?: it.hashCode() }) { message ->
                            MessageBubble(
                                message = message,
                                isFromMe = message.senderId == currentUser?.id,
                                onDelete = {
                                    scope.launch {
                                        val result = chatRepository.deleteMessage(message.id!!)
                                        if (result.isSuccess) {
                                            messages = messages.filter { it.id != message.id }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            ChatInputBar(
                text = newMessageText,
                onTextChange = { newMessageText = it },
                isSending = isSending,
                onSend = {
                    if (newMessageText.isNotBlank() && currentUser != null) {
                        val content = newMessageText.trim()
                        
                        // Optimistic UI update
                        val optimisticId = java.util.UUID.randomUUID().toString()
                        val tempMsg = ChatMessage(
                            id = optimisticId,
                            roomId = roomId,
                            senderId = currentUser.id,
                            content = content,
                            createdAt = System.currentTimeMillis().toString()
                        )
                        messages = (messages + tempMsg).distinctBy { it.id }.sortedBy { it.createdAt }
                        
                        newMessageText = ""
                        isSending = true
                        scope.launch {
                            val result = chatRepository.sendMessage(roomId, currentUser.id, otherUserId, content)
                            if (result.isSuccess) {
                                val sentMsg = result.getOrNull()
                                if (sentMsg != null) {
                                    // Replace temp message with server message
                                    messages = messages.filter { it.id != optimisticId }
                                    if (!messages.any { it.id == sentMsg.id }) {
                                        messages = (messages + sentMsg).distinctBy { it.id }.sortedBy { it.createdAt }
                                    }
                                }
                            } else {
                                // Revert on failure
                                messages = messages.filter { it.id != optimisticId }
                                isSending = false
                            }
                            isSending = false
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun MessageBubble(message: ChatMessage, isFromMe: Boolean, onDelete: () -> Unit) {
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Message?") },
            text = { Text("This will delete the message for everyone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start
    ) {
        Box {
            Surface(
                color = if (isFromMe) MaterialTheme.colorScheme.primary else SurfaceSecondary,
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isFromMe) 16.dp else 4.dp,
                    bottomEnd = if (isFromMe) 4.dp else 16.dp
                ),
                modifier = Modifier.clickable {
                    if (isFromMe) showMenu = true
                }
            ) {
                Text(
                    text = if (message.content == "DELETED_MESSAGE_MARKER") "[Message deleted]" else (message.content ?: ""),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    color = if (isFromMe) Color.White else TextPrimary,
                    style = if (message.content == "DELETED_MESSAGE_MARKER") MaterialTheme.typography.bodySmall.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic) else MaterialTheme.typography.bodyLarge
                )
            }
            
            if (isFromMe && message.content != "DELETED_MESSAGE_MARKER") {
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showMenu = false
                            showDeleteConfirm = true
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                    )
                }
            }
        }
        
        val timeText = remember(message.createdAt) {
            message.createdAt?.let { TimeUtils.getRelativeTimeSpanString(it) } ?: ""
        }
        
        Text(
            text = timeText,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
        )
    }
}

@Composable
fun ChatInputBar(
    text: String,
    onTextChange: (String) -> Unit,
    isSending: Boolean,
    onSend: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, Border.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message...", style = MaterialTheme.typography.bodyMedium) },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceSecondary,
                    unfocusedContainerColor = SurfaceSecondary,
                    focusedBorderColor = AccentPrimary.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.Transparent
                )
            )
            Spacer(modifier = Modifier.width(12.dp))
            IconButton(
                onClick = onSend,
                enabled = text.isNotBlank() && !isSending,
                colors = IconButtonDefaults.iconButtonColors(
                    contentColor = AccentPrimary,
                    disabledContentColor = TextMuted
                )
            ) {
                if (isSending) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }
}
