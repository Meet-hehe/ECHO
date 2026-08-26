package com.echo.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChatRoom(
    @SerialName("id")
    val id: String = "",
    @SerialName("participant_1_profile")
    val profile1: UserProfile? = null,
    @SerialName("participant_2_profile")
    val profile2: UserProfile? = null,
    @SerialName("participant_1")
    val participant1: String? = null,
    @SerialName("participant_2")
    val participant2: String? = null,
    @SerialName("last_message_at")
    val lastMessageAt: String? = null,
    
    // Virtual field for preview
    @SerialName("messages")
    val lastMessages: List<ChatMessage> = emptyList()
)

@Serializable
data class ChatMessage(
    @SerialName("id")
    val id: String? = null,
    @SerialName("room_id")
    val roomId: String? = null,
    @SerialName("sender_id")
    val senderId: String? = null,
    @SerialName("content")
    val content: String? = "",
    @SerialName("read_at")
    val readAt: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null
)
