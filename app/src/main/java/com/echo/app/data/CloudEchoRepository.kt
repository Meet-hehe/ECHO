package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CloudEchoRepository {
    private val client = SupabaseClientProvider.getClient()
    val postgrest = client.postgrest

    suspend fun createEcho(echo: CloudEcho): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Log.d("CloudEchoRepository", "PostGREST Insert:")
            Log.d("CloudEchoRepository", "  - User ID: ${echo.userId}")
            Log.d("CloudEchoRepository", "  - Media URL: ${echo.mediaUrl}")
            Log.d("CloudEchoRepository", "  - Caption: ${echo.caption.take(20)}...")
            
            if (echo.mediaUrl.isBlank()) {
                Log.e("CloudEchoRepository", "REJECTED: media_url is empty")
                return@withContext Result.failure(Exception("Cannot insert Echo with empty media_url"))
            }

            postgrest["echos"].insert(echo)
            Log.d("CloudEchoRepository", "Insert successful")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("CloudEchoRepository", "Insert failed: ${e.message}", e)
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getEchoesPage(
        pageSize: Int = 20,
        lastTimestamp: String? = null,
        lastId: String? = null
    ): Result<List<CloudEcho>> = withContext(Dispatchers.IO) {
        try {
            val response = postgrest["echos"]
                .select(io.github.jan.supabase.postgrest.query.Columns.raw("*, profiles(*), likes(count), comments(count)")) {
                    filter {
                        if (lastTimestamp != null && lastId != null) {
                            or {
                                lt("created_at", lastTimestamp)
                                and {
                                    eq("created_at", lastTimestamp)
                                    lt("id", lastId)
                                }
                            }
                        }
                    }
                    order("created_at", Order.DESCENDING)
                    order("id", Order.DESCENDING)
                    limit(pageSize.toLong())
                }
            Result.success(response.decodeList<CloudEcho>())
        } catch (e: Exception) {
            Log.e("CloudEchoRepository", "Error fetching echoes page: ${e.message}", e)
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout") || msg.contains("ConnectException") -> 
                Exception("Network connection issues. Please check your internet.")
            msg.contains("JWT") || msg.contains("401") || msg.contains("token") -> 
                Exception("Session expired. Please log in again.")
            msg.contains("42501") || msg.contains("violates row-level security") ->
                Exception("You don't have permission to do this.")
            msg.contains("duplicate key") || msg.contains("23505") ->
                Exception("This already exists.")
            else -> Exception("Something went wrong. Please try again later.")
        }
    }

    suspend fun getFollowingFeedPage(
        followingIds: List<String>,
        pageSize: Int = 20,
        lastTimestamp: String? = null,
        lastId: String? = null
    ): Result<List<CloudEcho>> = withContext(Dispatchers.IO) {
        if (followingIds.isEmpty()) return@withContext Result.success(emptyList())
        try {
            val response = postgrest["echos"]
                .select(io.github.jan.supabase.postgrest.query.Columns.raw("*, profiles(*), likes(count), comments(count)")) {
                    filter {
                        isIn("user_id", followingIds)
                        if (lastTimestamp != null && lastId != null) {
                            or {
                                lt("created_at", lastTimestamp)
                                and {
                                    eq("created_at", lastTimestamp)
                                    lt("id", lastId)
                                }
                            }
                        }
                    }
                    order("created_at", Order.DESCENDING)
                    order("id", Order.DESCENDING)
                    limit(pageSize.toLong())
                }
            Result.success(response.decodeList<CloudEcho>())
        } catch (e: Exception) {
            Log.e("CloudEchoRepository", "Error fetching following feed page: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getUserEchoes(userId: String): Result<List<CloudEcho>> = withContext(Dispatchers.IO) {
        try {
            val echoes = postgrest["echos"]
                .select(io.github.jan.supabase.postgrest.query.Columns.raw("*, profiles(*), likes(count), comments(count)")) {
                    filter {
                        eq("user_id", userId)
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<CloudEcho>()
            Result.success(echoes)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getEchoById(id: String): Result<CloudEcho?> = withContext(Dispatchers.IO) {
        try {
            val echo = postgrest["echos"]
                .select(io.github.jan.supabase.postgrest.query.Columns.raw("*, profiles(*), likes(count), comments(count)")) {
                    filter {
                        eq("id", id)
                    }
                }
                .decodeSingleOrNull<CloudEcho>()
            Result.success(echo)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getTrendingEchoes(limit: Int = 10): Result<List<CloudEcho>> = withContext(Dispatchers.IO) {
        try {
            val response = postgrest["echos"]
                .select(io.github.jan.supabase.postgrest.query.Columns.raw("*, profiles(*), likes(count), comments(count)")) {
                    order("created_at", Order.DESCENDING)
                    limit(50)
                }
            val list = response.decodeList<CloudEcho>()
            val ranked = list.sortedByDescending { (it.likes?.firstOrNull()?.count ?: 0) * 2 + (it.comments?.firstOrNull()?.count ?: 0) }
                .take(limit)
            Result.success(ranked)
        } catch (e: Exception) {
            Log.e("CloudEchoRepository", "Error fetching trending: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getRecentEchoes(limit: Int = 10): Result<List<CloudEcho>> = withContext(Dispatchers.IO) {
        getEchoesPage(pageSize = limit)
    }

    suspend fun deleteEcho(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            postgrest["echos"].delete {
                filter {
                    eq("id", id)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }
}
