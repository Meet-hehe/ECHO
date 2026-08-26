package com.echo.app.data

import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class FollowRepository {
    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest

    suspend fun followUser(followerId: String, followingId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Get target profile to check if it's private
            val profileResponse = postgrest["profiles"].select {
                filter { eq("id", followingId) }
            }.decodeSingleOrNull<UserProfile>()
            
            val isPrivate = profileResponse?.isPrivate ?: false
            val status = if (isPrivate) "pending" else "accepted"

            val follow = Follow(followerId = followerId, followingId = followingId, status = status)
            postgrest["follows"].insert(follow)
            
            // Trigger Notification
            NotificationManager.notify(
                recipientId = followingId,
                actorId = followerId,
                type = NotificationType.FOLLOW
            )
            
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout") -> 
                Exception("Network connection issues.")
            msg.contains("duplicate key") || msg.contains("23505") ->
                Exception("Action already performed.")
            msg.contains("42501") ->
                Exception("Permission denied.")
            else -> Exception("Something went wrong.")
        }
    }

    suspend fun unfollowUser(followerId: String, followingId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            postgrest["follows"].delete {
                filter {
                    eq("follower_id", followerId)
                    eq("following_id", followingId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getPendingRequests(userId: String): Result<List<Follow>> = withContext(Dispatchers.IO) {
        try {
            val response = postgrest["follows"]
                .select(Columns.raw("*, profiles:follower_id(*)")) {
                    filter {
                        eq("following_id", userId)
                        eq("status", "pending")
                    }
                }
            Result.success(response.decodeList<Follow>())
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun acceptRequest(followerId: String, followingId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val update = buildJsonObject {
                put("status", "accepted")
            }
            postgrest["follows"].update(update) {
                filter {
                    eq("follower_id", followerId)
                    eq("following_id", followingId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun rejectRequest(followerId: String, followingId: String): Result<Unit> = withContext(Dispatchers.IO) {
        unfollowUser(followerId, followingId)
    }

    suspend fun isFollowing(followerId: String, followingId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val response = postgrest["follows"]
                .select {
                    filter {
                        eq("follower_id", followerId)
                        eq("following_id", followingId)
                    }
                }
            val follow = response.decodeSingleOrNull<Follow>()
            follow?.status == "accepted"
        } catch (e: Exception) {
            false
        }
    }

    suspend fun getFollowStatus(followerId: String, followingId: String): String? = withContext(Dispatchers.IO) {
        try {
            val response = postgrest["follows"]
                .select {
                    filter {
                        eq("follower_id", followerId)
                        eq("following_id", followingId)
                    }
                }
            response.decodeSingleOrNull<Follow>()?.status
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getFollowerCount(userId: String): Long = withContext(Dispatchers.IO) {
        try {
            postgrest["follows"]
                .select {
                    filter {
                        eq("following_id", userId)
                        eq("status", "accepted")
                    }
                    count(Count.EXACT)
                }
                .countOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    suspend fun getFollowingCount(userId: String): Long = withContext(Dispatchers.IO) {
        try {
            postgrest["follows"]
                .select {
                    filter {
                        eq("follower_id", userId)
                        eq("status", "accepted")
                    }
                    count(Count.EXACT)
                }
                .countOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    suspend fun getFollowers(userId: String): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val follows = postgrest["follows"]
                .select {
                    filter {
                        eq("following_id", userId)
                        eq("status", "accepted")
                    }
                }
                .decodeList<Follow>()
            Result.success(follows.map { it.followerId })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFollowing(userId: String): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val follows = postgrest["follows"]
                .select {
                    filter {
                        eq("follower_id", userId)
                        eq("status", "accepted")
                    }
                }
                .decodeList<Follow>()
            Result.success(follows.map { it.followingId })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
