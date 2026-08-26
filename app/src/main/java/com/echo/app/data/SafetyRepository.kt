package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

class SafetyRepository {

    private val supabase = SupabaseClientProvider.getClient()
    private val auth = supabase.auth

    /**
     * Block another user.
     * Blocker ID is resolved internally from the active session.
     */
    suspend fun blockUser(
        blockedId: String
    ): Result<Unit> {
        return try {
            val currentUser = auth.currentUserOrNull()
                ?: throw Exception("You must be logged in to block users.")
            
            val blockerId = currentUser.id

            require(blockerId != blockedId) {
                "You cannot block yourself."
            }

            supabase
                .from("blocks")
                .insert(
                    BlockInsert(
                        blockerId = blockerId,
                        blockedId = blockedId
                    )
                )

            Result.success(Unit)
        } catch (e: Exception) {
            val message = e.message ?: ""
            Log.e("SafetyRepo", "blockUser failed: $message")
            val friendlyError = when {
                message.contains("23505") || message.contains("duplicate key") -> 
                    Exception("You've already blocked this user.")
                else -> Exception("Couldn't block user. Please try again.")
            }
            Result.failure(friendlyError)
        }
    }

    /**
     * Remove a block.
     * Blocker ID is resolved internally from the active session.
     */
    suspend fun unblockUser(
        blockedId: String
    ): Result<Unit> {
        return try {
            val currentUser = auth.currentUserOrNull()
                ?: throw Exception("Authentication required.")

            supabase
                .from("blocks")
                .delete {
                    filter {
                        eq("blocker_id", currentUser.id)
                        eq("blocked_id", blockedId)
                    }
                }

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("SafetyRepo", "unblockUser failed: ${e.message}")
            Result.failure(Exception("Couldn't unblock user. Please try again."))
        }
    }

    suspend fun getBlockedUsers(): Result<List<UserProfile>> = withContext(Dispatchers.IO) {
        try {
            val currentUser = auth.currentUserOrNull() ?: return@withContext Result.failure(Exception("Not logged in"))
            
            // Join blocks with profiles
            val response = supabase.from("blocks")
                .select(Columns.raw("*, profiles:blocked_id(*)")) {
                    filter {
                        eq("blocker_id", currentUser.id)
                    }
                }
            
            val blocks = response.decodeList<BlockWithProfile>()
            Result.success(blocks.mapNotNull { it.profile })
        } catch (e: Exception) {
            Log.e("SafetyRepo", "getBlockedUsers failed: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    /**
     * Check whether there is a block between the current user and another user.
     * This checks BOTH directions:
     * 1. I blocked them.
     * 2. They blocked me.
     */
    suspend fun isBlocked(
        targetUserId: String
    ): Result<Boolean> {
        return try {
            val currentUser = auth.currentUserOrNull() ?: return Result.success(false)

            // Fix: Use default select() to fetch all columns, preventing decoding errors 
            // in the Block model which expects blocker_id and blocked_id.
            val result = supabase
                .from("blocks")
                .select {
                    filter {
                        or {
                            // I blocked them
                            and {
                                eq("blocker_id", currentUser.id)
                                eq("blocked_id", targetUserId)
                            }
                            // They blocked me
                            and {
                                eq("blocker_id", targetUserId)
                                eq("blocked_id", currentUser.id)
                            }
                        }
                    }
                }
                .decodeList<Block>()

            Result.success(result.isNotEmpty())
        } catch (e: Exception) {
            Log.e("SafetyRepo", "isBlocked check failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Check if the CURRENT USER has blocked the target user.
     * (Used for toggling the Block/Unblock button text)
     */
    suspend fun amIBlocker(
        targetUserId: String
    ): Result<Boolean> {
        return try {
            val currentUser = auth.currentUserOrNull() ?: return Result.success(false)
            
            // Fix: Use default select() to ensure blocker_id/blocked_id are present for decoding.
            val result = supabase
                .from("blocks")
                .select {
                    filter {
                        eq("blocker_id", currentUser.id)
                        eq("blocked_id", targetUserId)
                    }
                }
                .decodeList<Block>()
            Result.success(result.isNotEmpty())
        } catch (e: Exception) {
            Log.e("SafetyRepo", "amIBlocker check failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Report an Echo, Comment, or User.
     * Reporter ID is resolved internally from the active session.
     */
    suspend fun submitReport(
        targetId: String,
        targetType: String,
        reason: String,
        contentSnapshot: String? = null
    ): Result<Unit> {
        return try {
            val currentUser = auth.currentUserOrNull()
                ?: throw Exception("Authentication required to report.")

            require(targetType in setOf("ECHO", "COMMENT", "USER")) {
                "Invalid report target type."
            }

            // Self-report check for 'USER' type
            if (targetType == "USER" && targetId == currentUser.id) {
                return Result.failure(Exception("You cannot report yourself."))
            }

            supabase
                .from("reports")
                .insert(
                    ReportInsert(
                        reporterId = currentUser.id,
                        targetId = targetId,
                        targetType = targetType,
                        reason = reason,
                        contentSnapshot = contentSnapshot
                    )
                )

            Result.success(Unit)
        } catch (e: Exception) {
            val message = e.message ?: ""
            Log.e("SafetyRepo", "submitReport failed: $message")
            
            // Map common database errors to user-friendly messages
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val message = e.message ?: ""
        return when {
            message.contains("23505") || message.contains("duplicate key") -> 
                Exception("Action already performed.")
            message.contains("no_self_report_user") -> 
                Exception("You can't report your own profile.")
            message.contains("42501") || message.contains("violates row-level security") ->
                Exception("Permission denied.")
            message.contains("Unable to resolve host") || message.contains("timeout") ->
                Exception("Network error. Please check your connection.")
            else -> Exception("Something went wrong. Please try again.")
        }
    }
}

@Serializable
private data class BlockInsert(
    @SerialName("blocker_id")
    val blockerId: String,

    @SerialName("blocked_id")
    val blockedId: String
)

@Serializable
private data class BlockWithProfile(
    @SerialName("blocker_id")
    val blockerId: String,
    @SerialName("blocked_id")
    val blockedId: String,
    @SerialName("profiles")
    val profile: UserProfile? = null
)

@Serializable
private data class ReportInsert(
    @SerialName("reporter_id")
    val reporterId: String,

    @SerialName("target_id")
    val targetId: String,

    @SerialName("target_type")
    val targetType: String,

    val reason: String,

    @SerialName("content_snapshot")
    val contentSnapshot: String? = null
)