package com.echo.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    @SerialName("id")
    val id: String,
    @SerialName("username")
    val username: String,
    @SerialName("display_name")
    val displayName: String,
    @SerialName("avatar_url")
    val avatarUrl: String? = null,
    @SerialName("bio")
    val bio: String? = null,
    @SerialName("is_private")
    val isPrivate: Boolean = false,
    @SerialName("notification_prefs")
    val notificationPrefs: NotificationPrefs = NotificationPrefs(),
    @SerialName("last_latitude")
    val lastLatitude: Double? = null,
    @SerialName("last_longitude")
    val lastLongitude: Double? = null,
    @SerialName("last_location_updated_at")
    val lastLocationUpdatedAt: String? = null,
    @SerialName("created_at")
    val createdAt: String? = null
)

@Serializable
data class NotificationPrefs(
    val likes: Boolean = true,
    val comments: Boolean = true,
    val follows: Boolean = true,
    val messages: Boolean = true
)
