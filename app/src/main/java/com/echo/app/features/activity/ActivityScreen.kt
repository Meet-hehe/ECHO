package com.echo.app.features.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.echo.app.data.*
import com.echo.app.ui.theme.*
import com.echo.app.utils.TimeUtils
import kotlinx.coroutines.launch

@Composable
fun ActivityScreen(
    onEchoClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    onMessagesClick: () -> Unit,
    onDirectMessageClick: (String, String, String) -> Unit // roomId, otherId, otherName
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository() }
    val notificationRepository = remember { NotificationRepository() }
    val currentUser = remember { authRepository.getCurrentUser() }
    
    var notifications by remember { mutableStateOf<List<Notification>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            val result = notificationRepository.getNotifications(currentUser.id)
            if (result.isSuccess) {
                notifications = result.getOrNull() ?: emptyList()
            }
            isLoading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ACTIVITY",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onMessagesClick) {
                    Icon(Icons.Default.Chat, contentDescription = "Messages")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            if (notifications.any { !it.isRead }) {
                TextButton(
                    onClick = {
                        scope.launch {
                            currentUser?.id?.let {
                                val result = notificationRepository.markAllAsRead(it)
                                if (result.isSuccess) {
                                    notifications = notifications.map { it.copy(isRead = true) }
                                }
                            }
                        }
                    }
                ) {
                    Text("Mark all as read", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        } else if (notifications.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No activity yet.", color = TextMuted)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                items(notifications, key = { it.id ?: it.hashCode() }) { notification ->
                    NotificationItem(
                        notification = notification,
                        onClick = {
                            scope.launch {
                                if (!notification.isRead) {
                                    notification.id?.let { id ->
                                        notificationRepository.markAsRead(id)
                                        notifications = notifications.map { 
                                            if (it.id == id) it.copy(isRead = true) else it
                                        }
                                    }
                                }
                                
                                when (notification.type) {
                                    NotificationType.LIKE, NotificationType.COMMENT, NotificationType.REACTION, NotificationType.NEARBY_ECHO -> {
                                        notification.echoId?.let { onEchoClick(it) }
                                    }
                                    NotificationType.FOLLOW -> {
                                        onUserClick(notification.actorId)
                                    }
                                    NotificationType.MESSAGE -> {
                                        val roomId = notification.roomId ?: ""
                                        val otherId = notification.actorId
                                        val otherName = notification.actorProfile?.displayName ?: "User"
                                        if (roomId.isNotEmpty()) {
                                            onDirectMessageClick(roomId, otherId, otherName)
                                        } else {
                                            onMessagesClick()
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationItem(
    notification: Notification,
    onClick: () -> Unit
) {
    val actor = notification.actorProfile
    val displayName = actor?.displayName ?: "User"
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .background(if (notification.isRead) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.05f))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Actor Avatar
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            if (!actor?.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(actor!!.avatarUrl)
                        .crossfade(true)
                        .size(100) // Small avatar size
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(displayName.take(1).uppercase(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            
            // Type Icon Badge
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .align(Alignment.BottomEnd)
                    .background(Color.Black, CircleShape)
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (notification.type) {
                        NotificationType.LIKE, NotificationType.REACTION -> Icons.Default.Favorite
                        NotificationType.COMMENT -> Icons.Default.ChatBubble
                        NotificationType.FOLLOW -> Icons.Default.PersonAdd
                        NotificationType.MESSAGE -> Icons.Default.Chat
                        NotificationType.NEARBY_ECHO -> Icons.Default.Explore
                    },
                    contentDescription = null,
                    tint = when (notification.type) {
                        NotificationType.LIKE, NotificationType.REACTION -> AccentPrimary
                        NotificationType.COMMENT -> Color.Cyan
                        NotificationType.FOLLOW -> AccentPrimary
                        NotificationType.MESSAGE -> Success
                        NotificationType.NEARBY_ECHO -> AccentSecondary
                    },
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Content
        Column(modifier = Modifier.weight(1f)) {
            val text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(displayName)
                }
                append(" ")
                append(
                    when (notification.type) {
                        NotificationType.LIKE, NotificationType.REACTION -> "liked your Echo"
                        NotificationType.COMMENT -> "commented: \"${notification.comment?.content ?: ""}\""
                        NotificationType.FOLLOW -> "started following you"
                        NotificationType.MESSAGE -> "sent you a message"
                        NotificationType.NEARBY_ECHO -> "posted a new Echo nearby"
                    }
                )
            }
            
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 20.sp,
                maxLines = 3
            )
            
            Text(
                text = TimeUtils.getRelativeTimeSpanString(notification.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (!notification.isRead) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}
