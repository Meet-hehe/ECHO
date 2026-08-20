package com.echo.app.data

import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Count
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FollowRepository {
    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest

    suspend fun followUser(followerId: String, followingId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val follow = Follow(followerId = followerId, followingId = followingId)
            postgrest["follows"].insert(follow)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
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
            Result.failure(e)
        }
    }

    suspend fun isFollowing(followerId: String, followingId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val count = postgrest["follows"]
                .select {
                    filter {
                        eq("follower_id", followerId)
                        eq("following_id", followingId)
                    }
                    count(Count.EXACT)
                }
                .countOrNull() ?: 0L
            count > 0
        } catch (e: Exception) {
            false
        }
    }

    suspend fun getFollowerCount(userId: String): Long = withContext(Dispatchers.IO) {
        try {
            postgrest["follows"]
                .select {
                    filter {
                        eq("following_id", userId)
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
                    }
                }
                .decodeList<Follow>()
            Result.success(follows.map { it.followingId })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
