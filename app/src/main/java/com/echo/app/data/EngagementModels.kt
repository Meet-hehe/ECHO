package com.echo.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Like(
    @SerialName("id")
    val id: String? = null,
    @SerialName("echo_id")
    val echoId: String,
    @SerialName("user_id")
    val userId: String,
    @SerialName("created_at")
    val createdAt: String? = null
)

@Serializable
data class Comment(
    @SerialName("id")
    val id: String? = null,
    @SerialName("echo_id")
    val echoId: String,
    @SerialName("user_id")
    val userId: String,
    @SerialName("content")
    val content: String,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null,
    // Join with profiles
    @SerialName("profiles")
    val authorProfile: UserProfile? = null
)

@Serializable
data class CountWrapper(
    val count: Int
)
