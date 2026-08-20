package com.echo.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChatRoom(
    @SerialName("id")
    val id: String,
    @SerialName("participant_1")
    val participant1: String,
    @SerialName("participant_2")
    val participant2: String,
    @SerialName("last_message_at")
    val lastMessageAt: String? = null,
    
    // Join with profiles
    @SerialName("profiles_1")
    val profile1: UserProfile? = null,
    @SerialName("profiles_2")
    val profile2: UserProfile? = null,
    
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
    val content: String,
    @SerialName("created_at")
    val createdAt: String? = null
)
