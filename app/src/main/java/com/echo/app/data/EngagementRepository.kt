package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class EngagementRepository {
    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest

    suspend fun toggleLike(echoId: String, userId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            // Check if liked using the correct Phase 10.1 table
            val existing = postgrest["echo_reactions"]
                .select {
                    filter {
                        eq("echo_id", echoId)
                        eq("user_id", userId)
                    }
                }
                .decodeSingleOrNull<Like>()

            if (existing != null) {
                // Unlike
                postgrest["echo_reactions"].delete {
                    filter {
                        eq("echo_id", echoId)
                        eq("user_id", userId)
                    }
                }
                Result.success(false)
            } else {
                // Like
                val like = Like(echoId = echoId, userId = userId)
                postgrest["echo_reactions"].insert(like)
                Result.success(true)
            }
        } catch (e: Exception) {
            Log.e("EngagementRepository", "Error toggling like: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getComments(echoId: String): Result<List<Comment>> = withContext(Dispatchers.IO) {
        try {
            val comments = postgrest["echo_comments"]
                .select(Columns.raw("*, profiles(*)")) {
                    filter {
                        eq("echo_id", echoId)
                    }
                    order("created_at", Order.ASCENDING)
                }
                .decodeList<Comment>()
            Result.success(comments)
        } catch (e: Exception) {
            Log.e("EngagementRepository", "Error fetching comments: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun postComment(echoId: String, userId: String, content: String): Result<Comment> = withContext(Dispatchers.IO) {
        try {
            Log.d("EngagementRepository", "Posting comment for Echo $echoId by User $userId")
            val comment = Comment(echoId = echoId, userId = userId, content = content)
            val result = postgrest["echo_comments"]
                .insert(comment) {
                    select(Columns.raw("*, profiles(*)"))
                }
                .decodeSingle<Comment>()
            Log.d("EngagementRepository", "Comment posted and decoded successfully: ${result.id}")
            Result.success(result)
        } catch (e: Exception) {
            Log.e("EngagementRepository", "Error posting comment: ${e.message}", e)
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun deleteComment(commentId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            postgrest["echo_comments"].delete {
                filter {
                    eq("id", commentId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("EngagementRepository", "Error deleting comment: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout") -> 
                Exception("Network error.")
            msg.contains("42501") || msg.contains("violates row-level security") ->
                Exception("Action not allowed.")
            else -> Exception("Something went wrong.")
        }
    }
}
