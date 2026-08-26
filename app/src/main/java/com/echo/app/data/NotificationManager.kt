package com.echo.app.data

import android.util.Log
import com.echo.app.notifications.PushNotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object NotificationManager {
    private val repository = NotificationRepository()
    private val scope = CoroutineScope(Dispatchers.IO)

    fun notify(
        recipientId: String,
        actorId: String,
        type: NotificationType,
        echoId: String? = null,
        commentId: String? = null,
        roomId: String? = null,
        title: String? = null,
        body: String? = null
    ) {
        if (recipientId == actorId) return // Prevent self-notification

        scope.launch {
            val notification = Notification(
                recipientId = recipientId,
                actorId = actorId,
                type = type,
                echoId = echoId,
                commentId = commentId,
                roomId = roomId,
                title = title,
                body = body
            )
            
            val result = repository.insertNotification(notification)
            if (result.isSuccess) {
                Log.d("NotificationManager", "Notification created: $type")
                
                // Check recipient's notification preferences
                val recipientProfileResult = UserProfileRepository.getInstance().getProfile(recipientId)
                val prefs = recipientProfileResult.getOrNull()?.notificationPrefs ?: NotificationPrefs()
                
                val shouldSendPush = when (type) {
                    NotificationType.LIKE, NotificationType.REACTION -> prefs.likes
                    NotificationType.COMMENT -> prefs.comments
                    NotificationType.FOLLOW -> prefs.follows
                    NotificationType.MESSAGE -> prefs.messages
                    NotificationType.NEARBY_ECHO -> true // Default true for nearby
                }

                if (!shouldSendPush) {
                    Log.d("NotificationManager", "Push skipped due to recipient preferences: $type")
                    return@launch
                }

                // Optional: Send push notification
                val pushTitle = title ?: "ECHO"
                val pushBody = body ?: when (type) {
                    NotificationType.LIKE -> "Someone liked your Echo"
                    NotificationType.COMMENT -> "Someone commented on your Echo"
                    NotificationType.FOLLOW -> "Someone started following you"
                    NotificationType.MESSAGE -> "You have a new message"
                    NotificationType.REACTION -> "Someone reacted to your Echo"
                    NotificationType.NEARBY_ECHO -> "A new Echo was posted nearby"
                }
                
                val data = mutableMapOf(
                    "type" to type.name,
                    "actor_id" to actorId
                )
                echoId?.let { data["echo_id"] = it }
                commentId?.let { data["comment_id"] = it }
                roomId?.let { data["room_id"] = it }
                data["recipient_id"] = recipientId

                PushNotificationManager.sendTestPushNotification(
                    title = pushTitle,
                    body = pushBody,
                    data = data
                )
            } else {
                Log.e("NotificationManager", "Failed to create notification: ${result.exceptionOrNull()?.message}")
            }
        }
    }
}
