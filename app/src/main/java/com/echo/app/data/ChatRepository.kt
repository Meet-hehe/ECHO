package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ChatRepository {
    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest
    private val realtime = client.realtime
    private val userProfileRepository = UserProfileRepository.getInstance()

    suspend fun getRooms(userId: String): Result<List<ChatRoom>> = withContext(Dispatchers.IO) {
        try {
            Log.d("ChatRepo", "Loading inbox for $userId")
            
            // Step 1: Fetch rooms ONLY
            val response = postgrest["chat_rooms"]
                .select {
                    filter {
                        or {
                            eq("participant_1", userId)
                            eq("participant_2", userId)
                        }
                    }
                    order("last_message_at", Order.DESCENDING)
                }
            
            val rooms = response.decodeList<ChatRoom>()
            Log.d("ChatRepo", "Step 1: Decoded ${rooms.size} rooms")
            if (rooms.isEmpty()) return@withContext Result.success(emptyList())

            // Step 2: Batch fetch profiles
            val allParticipantIds = rooms.flatMap { listOfNotNull(it.participant1, it.participant2) }.distinct()
            val profilesResult = userProfileRepository.getProfiles(allParticipantIds)
            val profilesMap = if (profilesResult.isSuccess) {
                profilesResult.getOrNull()?.associateBy { it.id } ?: emptyMap()
            } else emptyMap()

            // Step 3: Combine and Fetch latest messages (Manual loop for safety)
            val roomsWithMessages = rooms.map { room ->
                val latestMsg = try {
                    postgrest["messages"]
                        .select {
                            filter {
                                eq("room_id", room.id)
                            }
                            order("created_at", Order.DESCENDING)
                            limit(1)
                        }
                        .decodeSingleOrNull<ChatMessage>()
                } catch (e: Exception) {
                    Log.e("ChatRepo", "Failed to fetch latest message for room ${room.id}")
                    null
                }
                
                room.copy(
                    profile1 = profilesMap[room.participant1 ?: ""],
                    profile2 = profilesMap[room.participant2 ?: ""],
                    lastMessages = if (latestMsg != null) listOf(latestMsg) else emptyList()
                )
            }
            
            Result.success(roomsWithMessages)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e("ChatRepo", "INBOX_LOAD_FAILURE: ${e.message}", e)
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getRoom(roomId: String): Result<ChatRoom> = withContext(Dispatchers.IO) {
        try {
            // Simplified query to avoid join complexity
            val room = postgrest["chat_rooms"]
                .select {
                    filter {
                        eq("id", roomId)
                    }
                }
                .decodeSingle<ChatRoom>()
            
            // Resolve profiles
            val profiles = userProfileRepository.getProfiles(listOfNotNull(room.participant1, room.participant2))
            val profilesMap = profiles.getOrNull()?.associateBy { it.id } ?: emptyMap()

            Result.success(room.copy(
                profile1 = profilesMap[room.participant1 ?: ""],
                profile2 = profilesMap[room.participant2 ?: ""]
            ))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout") || msg.contains("ConnectException") -> 
                Exception("Network error. Please check your connection.")
            msg.contains("JWT") || msg.contains("401") || msg.contains("token") -> 
                Exception("Session expired.")
            msg.contains("406") || msg.contains("JSON") || msg.contains("Serialization") ->
                Exception("Data error. Please try again later.")
            else -> Exception("Something went wrong.")
        }
    }

    suspend fun getOrCreateRoom(user1: String, user2: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (user1 == user2) return@withContext Result.failure(Exception("Cannot message yourself"))
            
            val sorted = listOf(user1, user2).sorted()
            val p1 = sorted[0]
            val p2 = sorted[1]

            // Check existing - use a direct select without joins for efficiency
            val response = postgrest["chat_rooms"]
                .select {
                    filter {
                        eq("participant_1", p1)
                        eq("participant_2", p2)
                    }
                }
            
            // Handle case where response might be empty list or null
            val existing = try { response.decodeSingleOrNull<ChatRoom>() } catch (e: Exception) { null }

            if (existing != null) {
                return@withContext Result.success(existing.id)
            }

            // Create new
            val roomData = buildJsonObject {
                put("participant_1", p1)
                put("participant_2", p2)
            }
            
            try {
                val insertResponse = postgrest["chat_rooms"]
                    .insert(roomData) {
                        select()
                    }
                val newRoom = insertResponse.decodeSingle<ChatRoom>()
                Result.success(newRoom.id)
            } catch (e: Exception) {
                // Handle race condition: if someone created it between our check and insert
                if (e.message?.contains("23505") == true || e.message?.contains("duplicate key") == true) {
                    val fallback = postgrest["chat_rooms"].select {
                        filter {
                            eq("participant_1", p1)
                            eq("participant_2", p2)
                        }
                    }.decodeSingle<ChatRoom>()
                    Result.success(fallback.id)
                } else {
                    throw e
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e("ChatRepo", "Error creating room: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getMessages(roomId: String, limit: Int = 50, offset: Int = 0): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        try {
            val response = postgrest["messages"]
                .select {
                    filter {
                        eq("room_id", roomId)
                    }
                    order("created_at", Order.DESCENDING)
                    limit(limit.toLong())
                    range(offset.toLong(), (offset + limit - 1).toLong())
                }
            
            val messages = try {
                response.decodeList<ChatMessage>()
            } catch (e: Exception) {
                Log.e("ChatRepo", "Failed to decode message list for room $roomId: ${e.message}")
                // Try decoding individually to salvage what we can?
                // For now, return a specific data error.
                throw Exception("Could not read some messages. Please update the app.")
            }
            
            // Reverse because we want oldest first in the UI list, but we fetch newest first for pagination
            Result.success(messages.reversed())
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e("ChatRepo", "Error getting messages for room $roomId: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun sendMessage(roomId: String, senderId: String, recipientId: String, content: String): Result<ChatMessage> = withContext(Dispatchers.IO) {
        try {
            val message = ChatMessage(roomId = roomId, senderId = senderId, content = content)
            val response = postgrest["messages"].insert(message) {
                select()
            }
            
            val sentMsg = try {
                response.decodeSingle<ChatMessage>()
            } catch (e: Exception) {
                Log.e("ChatRepo", "Failed to decode sent message: ${e.message}")
                // Fallback: manually construct if insert was successful
                message.copy(id = "server_confirmed", createdAt = java.time.Instant.now().toString())
            }
            
            // Trigger Notification
            NotificationManager.notify(
                recipientId = recipientId,
                actorId = senderId,
                type = NotificationType.MESSAGE,
                roomId = roomId,
                body = content.take(100) // Preview for push
            )
            
            Result.success(sentMsg)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e("ChatRepo", "Error sending message: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun markMessagesAsRead(roomId: String, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = java.time.Instant.now().toString()
            val update = buildJsonObject {
                put("read_at", now)
            }
            postgrest["messages"].update(update) {
                filter {
                    eq("room_id", roomId)
                    neq("sender_id", userId) // Mark messages NOT sent by me
                    filter("read_at", io.github.jan.supabase.postgrest.query.filter.FilterOperator.IS, "null")
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.e("ChatRepo", "Error marking messages as read: ${e.message}")
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun subscribeToMessages(roomId: String): Flow<ChatMessage> {
        val channelId = "room_$roomId"
        val channel = realtime.channel(channelId)
        
        val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
        }.map { action ->
            when (action) {
                is PostgresAction.Insert -> action.decodeRecord<ChatMessage>()
                is PostgresAction.Update -> action.decodeRecord<ChatMessage>()
                is PostgresAction.Delete -> {
                    val id = action.oldRecord["id"]?.toString()?.replace("\"", "") ?: ""
                    ChatMessage(id = id, content = "DELETED_MESSAGE_MARKER", roomId = roomId)
                }
                else -> ChatMessage(id = null, content = "", roomId = roomId)
            }
        }.map { msg ->
            // Client-side filtering as a fallback if server-side filter property access is restricted in this SDK version
            if (msg.roomId == roomId) msg else ChatMessage(id = null, content = "", roomId = roomId)
        }
        
        realtime.connect()
        channel.subscribe()
        
        return flow
    }

    suspend fun subscribeToInboxUpdates(userId: String): Flow<Unit> {
        val channel = realtime.channel("inbox_$userId")
        
        // Listen for new messages in ANY room
        // This is a bit broad, but combined with RLS on the messages table,
        // the user will only receive events for rooms they are in.
        val flow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "messages"
        }.map { Unit }
        
        realtime.connect()
        channel.subscribe()
        return flow
    }

    suspend fun unsubscribeFromInbox(userId: String) = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
        try {
            val channelId = "inbox_$userId"
            client.realtime.removeChannel(realtime.channel(channelId))
        } catch (e: Exception) {
            Log.e("ChatRepo", "Failed to unsubscribe from inbox: ${e.message}")
        }
    }

    suspend fun unsubscribeFromMessages(roomId: String) = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
        try {
            val channelId = "room_$roomId"
            client.realtime.removeChannel(realtime.channel(channelId))
        } catch (e: Exception) {
            Log.e("ChatRepo", "Failed to unsubscribe from room: ${e.message}")
        }
    }

    suspend fun deleteMessage(messageId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            postgrest["messages"].delete {
                filter {
                    eq("id", messageId)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ChatRepo", "Error deleting message: ${e.message}")
            Result.failure(e)
        }
    }
}
