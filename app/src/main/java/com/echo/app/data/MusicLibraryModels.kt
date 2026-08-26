package com.echo.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SavedMusic(
    @SerialName("id")
    val id: String? = null,
    @SerialName("user_id")
    val userId: String? = null,
    @SerialName("track_id")
    val trackId: String,
    @SerialName("provider")
    val provider: String,
    @SerialName("title")
    val title: String,
    @SerialName("artist")
    val artist: String,
    @SerialName("artwork_url")
    val artworkUrl: String? = null,
    @SerialName("audio_reference")
    val audioReference: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null
)

@Serializable
data class RecentMusic(
    @SerialName("id")
    val id: String? = null,
    @SerialName("user_id")
    val userId: String? = null,
    @SerialName("track_id")
    val trackId: String,
    @SerialName("provider")
    val provider: String,
    @SerialName("title")
    val title: String,
    @SerialName("artist")
    val artist: String,
    @SerialName("artwork_url")
    val artworkUrl: String? = null,
    @SerialName("audio_reference")
    val audioReference: String? = null,
    @SerialName("last_used_at")
    val lastUsedAt: String? = null
)

@Serializable
data class MusicInteraction(
    @SerialName("id")
    val id: String? = null,
    @SerialName("user_id")
    val userId: String? = null,
    @SerialName("track_id")
    val trackId: String,
    @SerialName("provider")
    val provider: String,
    @SerialName("action")
    val action: MusicAction,
    @SerialName("timestamp")
    val timestamp: String? = null
)

enum class MusicAction {
    SEARCH, OPEN, PREVIEW, PLAY, SKIP, SAVE, UNSAVE, SELECT, USE_IN_ECHO
}
