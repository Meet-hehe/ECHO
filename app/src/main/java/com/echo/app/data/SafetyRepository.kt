package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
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
            Result.failure(e)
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
            Result.failure(e)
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
            Result.failure(e)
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