package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class MusicLibraryRepository {
    private val client = SupabaseClientProvider.getClient()
    private val authRepository = AuthRepository()

    private val _savedMusic = MutableStateFlow<List<SavedMusic>>(emptyList())
    val savedMusic: StateFlow<List<SavedMusic>> = _savedMusic

    private val _recentMusic = MutableStateFlow<List<RecentMusic>>(emptyList())
    val recentMusic: StateFlow<List<RecentMusic>> = _recentMusic

    suspend fun fetchSavedMusic() = withContext(Dispatchers.IO) {
        try {
            val user = authRepository.getCurrentUser() ?: return@withContext
            val results = client.postgrest.from("saved_music")
                .select {
                    filter {
                        eq("user_id", user.id)
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<SavedMusic>()
            _savedMusic.value = results
        } catch (e: Exception) {
            Log.e("MusicLibraryRepo", "Failed to fetch saved music: ${e.message}")
        }
    }

    suspend fun saveMusic(track: MusicSearchResult) = withContext(Dispatchers.IO) {
        try {
            val user = authRepository.getCurrentUser() ?: return@withContext
            val saved = SavedMusic(
                userId = user.id,
                trackId = track.trackId,
                provider = track.provider,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                audioReference = track.previewUrl
            )
            // Use upsert to prevent unique constraint errors and refresh timestamp
            client.postgrest.from("saved_music").upsert(saved)
            trackInteraction(track, MusicAction.SAVE)
            fetchSavedMusic()
        } catch (e: Exception) {
            Log.e("MusicLibraryRepo", "Failed to save music: ${e.message}", e)
        }
    }

    suspend fun unsaveMusic(trackId: String, provider: String) = withContext(Dispatchers.IO) {
        try {
            val user = authRepository.getCurrentUser() ?: return@withContext
            client.postgrest.from("saved_music").delete {
                filter {
                    eq("user_id", user.id)
                    eq("track_id", trackId)
                    eq("provider", provider)
                }
            }
            fetchSavedMusic()
        } catch (e: Exception) {
            Log.e("MusicLibraryRepo", "Failed to unsave music: ${e.message}")
        }
    }

    suspend fun fetchRecentMusic() = withContext(Dispatchers.IO) {
        try {
            val user = authRepository.getCurrentUser() ?: return@withContext
            val results = client.postgrest.from("recent_music")
                .select {
                    filter {
                        eq("user_id", user.id)
                    }
                    order("last_used_at", Order.DESCENDING)
                }
                .decodeList<RecentMusic>()
            _recentMusic.value = results.take(20)
        } catch (e: Exception) {
            Log.e("MusicLibraryRepo", "Failed to fetch recent music: ${e.message}")
        }
    }

    suspend fun addToRecent(track: MusicSearchResult) = withContext(Dispatchers.IO) {
        try {
            val user = authRepository.getCurrentUser() ?: return@withContext
            val recent = RecentMusic(
                userId = user.id,
                trackId = track.trackId,
                provider = track.provider,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                audioReference = track.previewUrl
            )
            // Cleanup existing to update timestamp
            client.postgrest.from("recent_music").delete {
                filter {
                    eq("user_id", user.id)
                    eq("track_id", track.trackId)
                    eq("provider", track.provider)
                }
            }
            client.postgrest.from("recent_music").insert(recent)
            trackInteraction(track, MusicAction.USE_IN_ECHO)
            fetchRecentMusic()
        } catch (e: Exception) {
            Log.e("MusicLibraryRepo", "Failed to add to recent: ${e.message}")
        }
    }

    suspend fun trackInteraction(track: MusicSearchResult, action: MusicAction) = withContext(Dispatchers.IO) {
        try {
            val user = authRepository.getCurrentUser() ?: return@withContext
            val interaction = MusicInteraction(
                userId = user.id,
                trackId = track.trackId,
                provider = track.provider,
                action = action
            )
            client.postgrest.from("music_interactions").insert(interaction)
        } catch (e: Exception) {
            Log.e("MusicLibraryRepo", "Failed to track interaction: ${e.message}")
        }
    }

    suspend fun getPersonalizedRecommendations(): Result<List<MusicSearchResult>> = withContext(Dispatchers.IO) {
        try {
            // Simple initial model: Recently used + Saved
            val recent = recentMusic.value.map { it.toSearchResult() }
            val saved = savedMusic.value.map { it.toSearchResult() }
            
            val recommendations = (recent + saved).distinctBy { it.trackId }.take(10)
            
            if (recommendations.isNotEmpty()) {
                Result.success(recommendations)
            } else {
                // If nothing personal, return Trending (via search repo if possible, but let's just return empty Result here to fallback to Discovery)
                Result.success(emptyList())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

// Helpers
fun SavedMusic.toSearchResult() = MusicSearchResult(
    provider = provider,
    trackId = trackId,
    title = title,
    artist = artist,
    album = null,
    artworkUrl = artworkUrl,
    previewUrl = audioReference,
    durationMs = 30000L,
    isFullTrack = false
)

fun RecentMusic.toSearchResult() = MusicSearchResult(
    provider = provider,
    trackId = trackId,
    title = title,
    artist = artist,
    album = null,
    artworkUrl = artworkUrl,
    previewUrl = audioReference,
    durationMs = 30000L,
    isFullTrack = false
)
