package com.echo.app.data

import android.util.Log
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.android.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ITunesResponse(
    val resultCount: Int,
    val results: List<ITunesTrack>
)

@Serializable
data class ITunesTrack(
    val trackId: Long,
    val trackName: String? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val artworkUrl100: String? = null,
    val previewUrl: String? = null,
    val trackTimeMillis: Long? = null
)

class MusicSearchRepository : MusicProvider {
    override val providerId: String = "ITUNES"
    
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val client = HttpClient(Android)

    override suspend fun search(query: String, limit: Int): Result<List<MusicSearchResult>> = withContext(Dispatchers.IO) {
        try {
            val url = "https://itunes.apple.com/search?term=${query.replace(" ", "+")}&media=music&limit=$limit"
            val httpResponse: HttpResponse = client.get(url)
            val responseText = httpResponse.bodyAsText()
            
            val response = json.decodeFromString<ITunesResponse>(responseText)
            
            val mapped = response.results.map { track ->
                val duration = track.trackTimeMillis ?: 30000L
                MusicSearchResult(
                    provider = "ITUNES",
                    trackId = track.trackId.toString(),
                    title = track.trackName ?: "Unknown Title",
                    artist = track.artistName ?: "Unknown Artist",
                    album = track.collectionName,
                    artworkUrl = track.artworkUrl100?.replace("100x100bb.jpg", "600x600bb.jpg"), // Higher res
                    previewUrl = track.previewUrl,
                    durationMs = duration,
                    isFullTrack = false,
                    suggestedStartMs = if (duration > 10000L) duration / 3 else null // Simulating popular start
                )
            }
            // Prioritize results with previews
            val sorted = mapped.sortedByDescending { it.previewUrl != null }
            Result.success(sorted)
        } catch (e: Exception) {
            Log.e("MusicSearchRepo", "Search failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    override suspend fun getDiscovery(limitPerSection: Int): Result<Map<String, List<MusicSearchResult>>> = withContext(Dispatchers.IO) {
        try {
            val sections = mapOf(
                "Popular Picks" to "trending 2026",
                "Discovery" to "new hits"
            )
            
            val results = sections.mapValues { (_, query) ->
                search(query, limit = limitPerSection).getOrNull() ?: emptyList()
            }
            Result.success(results)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
