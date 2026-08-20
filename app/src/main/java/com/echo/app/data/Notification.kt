package com.echo.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class NotificationType {
    LIKE, COMMENT, FOLLOW, MESSAGE
}

@Serializable
data class Notification(
    @SerialName("id")
    val id: String? = null,
    @SerialName("recipient_id")
    val recipientId: String,
    @SerialName("actor_id")
    val actorId: String,
    @SerialName("type")
    val type: NotificationType,
    @SerialName("echo_id")
    val echoId: String? = null,
    @SerialName("comment_id")
    val commentId: String? = null,
    @SerialName("room_id")
    val roomId: String? = null,
    @SerialName("is_read")
    val isRead: Boolean = false,
    @SerialName("created_at")
    val createdAt: String? = null,
    
    // Joined data
    @SerialName("profiles")
    val actorProfile: UserProfile? = null,
    @SerialName("comments")
    val comment: Comment? = null
)
