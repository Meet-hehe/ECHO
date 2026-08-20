package com.echo.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Block(
    val id: String? = null,

    @SerialName("blocker_id")
    val blockerId: String,

    @SerialName("blocked_id")
    val blockedId: String,

    @SerialName("created_at")
    val createdAt: String? = null
)

@Serializable
data class Report(
    val id: String? = null,

    @SerialName("reporter_id")
    val reporterId: String,

    @SerialName("target_id")
    val targetId: String,

    @SerialName("target_type")
    val targetType: String,

    val reason: String,

    @SerialName("content_snapshot")
    val contentSnapshot: String? = null,

    @SerialName("created_at")
    val createdAt: String? = null
)