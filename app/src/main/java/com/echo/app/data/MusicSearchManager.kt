package com.echo.app.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

class MusicSearchManager {
    private val providers = listOf(
        MusicSearchRepository(),
        YouTubeMusicRepository()
    )

    suspend fun search(query: String, limit: Int = 20): Result<List<MusicSearchResult>> = coroutineScope {
        try {
            val jobs = providers.map { provider ->
                async { provider.search(query, limit / providers.size) }
            }
            
            val allResults = jobs.flatMap { it.await().getOrNull() ?: emptyList() }
            
            // "Best Result" ranking:
            // 1. Matches exact title/artist better
            // 2. Has high-res artwork
            // 3. Has a preview
            // 4. Source preference (YT Music usually has full tracks)
            val sorted = allResults.sortedWith(
                compareByDescending<MusicSearchResult> { it.previewUrl != null }
                    .thenByDescending { it.isFullTrack }
                    .thenBy { it.title.length } // Shorter titles often more accurate
            )
            
            Result.success(sorted)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getDiscovery(): Result<Map<String, List<MusicSearchResult>>> = coroutineScope {
        try {
            val jobs = providers.map { async { it.getDiscovery(6) } }
            val allSections = mutableMapOf<String, List<MusicSearchResult>>()
            
            jobs.forEach { job ->
                allSections.putAll(job.await().getOrNull() ?: emptyMap())
            }
            
            Result.success(allSections)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
