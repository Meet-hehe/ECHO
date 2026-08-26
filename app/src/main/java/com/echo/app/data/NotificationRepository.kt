package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Count
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class NotificationRepository {
    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest

    suspend fun getNotifications(userId: String): Result<List<Notification>> = withContext(Dispatchers.IO) {
        try {
            // Note: profiles:actor_id(*) maps the actor_id foreign key to profiles object
            // echo_comments:comment_id(*) maps the comment_id foreign key to echo_comments object
            val notifications = postgrest["notifications"]
                .select(Columns.raw("*, profiles:actor_id(*), echo_comments:comment_id(*)")) {
                    filter {
                        eq("recipient_id", userId)
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<Notification>()
            Result.success(notifications)
        } catch (e: Exception) {
            Log.e("NotificationRepo", "Error fetching notifications: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun markAsRead(notificationId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val update = buildJsonObject {
                put("is_read", true)
            }
            postgrest["notifications"].update(update) {
                filter {
                    eq("id", notificationId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("NotificationRepo", "Error marking notification as read: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun insertNotification(notification: Notification): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            postgrest["notifications"].insert(notification)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("NotificationRepo", "Error inserting notification: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getUnreadCount(userId: String): Long = withContext(Dispatchers.IO) {
        try {
            val count = postgrest["notifications"]
                .select {
                    filter {
                        eq("recipient_id", userId)
                        eq("is_read", false)
                    }
                    count(Count.EXACT)
                }
                .countOrNull() ?: 0L
            count
        } catch (e: Exception) {
            0L
        }
    }

    suspend fun markAllAsRead(userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val update = buildJsonObject {
                put("is_read", true)
            }
            postgrest["notifications"].update(update) {
                filter {
                    eq("recipient_id", userId)
                    eq("is_read", false)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("NotificationRepo", "Error marking all notifications as read: ${e.message}")
            Result.failure(e)
        }
    }
}
