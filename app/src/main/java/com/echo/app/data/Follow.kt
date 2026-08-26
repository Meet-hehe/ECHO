package com.echo.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Follow(
    @SerialName("id")
    val id: String? = null,
    @SerialName("follower_id")
    val followerId: String,
    @SerialName("following_id")
    val followingId: String,
    @SerialName("status")
    val status: String = "accepted", // 'pending' or 'accepted'
    @SerialName("created_at")
    val createdAt: String? = null,
    // Join with profiles
    @SerialName("profiles")
    val followerProfile: UserProfile? = null
)
