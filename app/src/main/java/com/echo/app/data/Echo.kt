package com.echo.app.data

import kotlinx.serialization.Serializable

@Serializable
data class EchoMediaItem(
    val url: String,
    val type: EchoMediaType,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Long? = null,
    val sizeBytes: Long? = null,
    val mimeType: String? = null
)

@Serializable
data class Echo(
    val id: String,
    val userId: String? = null, // Cloud user ID
    val username: String,
    val userHandle: String,
    val avatarUri: String? = null,
    val mediaUri: String, // Keep for backward compatibility (Legacy First Item)
    val mediaType: EchoMediaType,
    val caption: String,
    // Carousel support
    val mediaItems: List<EchoMediaItem> = emptyList(),
    // Music info
    val musicTrackId: String? = null,
    val musicProvider: String? = null,
    val musicTitle: String? = null,
    val musicArtist: String? = null,
    val musicArtworkUrl: String? = null,
    val musicUrl: String? = null,
    val musicSourceType: String? = null, // LOCAL or SEARCH
    val musicClipStartMs: Long? = null,
    val musicClipEndMs: Long? = null,
    // Location info
    val locationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    // Engagement
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val isLikedByMe: Boolean = false,
    // Metadata (Legacy Single Media)
    val mediaWidth: Int? = null,
    val mediaHeight: Int? = null,
    val mediaDurationMs: Long? = null,
    val mediaSizeBytes: Long? = null,
    val mediaMimeType: String? = null,
    // Timestamp
    val createdAt: Long = System.currentTimeMillis()
)

enum class EchoMediaType {
    IMAGE, VIDEO
}
