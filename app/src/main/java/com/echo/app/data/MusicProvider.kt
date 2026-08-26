package com.echo.app.data

import kotlinx.serialization.Serializable

interface MusicProvider {
    val providerId: String
    suspend fun search(query: String, limit: Int = 20): Result<List<MusicSearchResult>>
    suspend fun getDiscovery(limitPerSection: Int = 6): Result<Map<String, List<MusicSearchResult>>>
}

@Serializable
data class MusicSearchResult(
    val provider: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val artworkUrl: String?,
    val previewUrl: String?,
    val durationMs: Long,
    val isFullTrack: Boolean = false,
    val suggestedStartMs: Long? = null // Popular segment start
)
