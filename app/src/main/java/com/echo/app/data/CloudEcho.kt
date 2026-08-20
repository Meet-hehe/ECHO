package com.echo.app.data

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CloudEcho(
    @SerialName("id")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val id: String? = null,
    @SerialName("user_id")
    val userId: String,
    @SerialName("media_url")
    val mediaUrl: String,
    @SerialName("media_type")
    val mediaType: String,
    @SerialName("caption")
    val caption: String,
    @SerialName("music_id")
    val musicId: String? = null,
    @SerialName("music_title")
    val musicTitle: String? = null,
    @SerialName("music_artist")
    val musicArtist: String? = null,
    @SerialName("music_album")
    val musicAlbum: String? = null,
    @SerialName("music_artwork")
    val musicArtwork: String? = null,
    @SerialName("location_name")
    val locationName: String? = null,
    @SerialName("latitude")
    val latitude: Double? = null,
    @SerialName("longitude")
    val longitude: Double? = null,
    @SerialName("media_width")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val mediaWidth: Int? = null,
    @SerialName("media_height")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val mediaHeight: Int? = null,
    @SerialName("media_duration_ms")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val mediaDurationMs: Long? = null,
    @SerialName("media_size_bytes")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val mediaSizeBytes: Long? = null,
    @SerialName("media_mime_type")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val mediaMimeType: String? = null,
    @SerialName("media_items")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val mediaItems: List<EchoMediaItem>? = null,
    @SerialName("created_at")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val createdAt: String? = null,
    
    // Join with profiles
    @SerialName("profiles")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val authorProfile: UserProfile? = null,

    // Engagement counts
    @SerialName("likes")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val likes: List<CountWrapper>? = null,
    @SerialName("comments")
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val comments: List<CountWrapper>? = null
)
