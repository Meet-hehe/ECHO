package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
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

    suspend fun getRooms(userId: String): Result<List<ChatRoom>> = withContext(Dispatchers.IO) {
        try {
            Log.d("ChatRepo_Diag", "Fetching full inbox for user: $userId")
            
            // Fixed join using explicit table!column relationship mapping
            val response = postgrest["chat_rooms"]
                .select(Columns.raw("*, profiles_1:profiles!participant_1(*), profiles_2:profiles!participant_2(*), messages(content, created_at)")) {
                    filter {
                        or {
                            eq("participant_1", userId)
                            eq("participant_2", userId)
                        }
                    }
                    order("last_message_at", Order.DESCENDING)
                }
            
            val rooms = response.decodeList<ChatRoom>()
            Log.d("ChatRepo_Diag", "Success: ${rooms.size} rooms decoded")
            
            Result.success(rooms)
        } catch (e: Exception) {
            Log.e("ChatRepo_Diag", "Failed to decode inbox: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getOrCreateRoom(user1: String, user2: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (user1 == user2) return@withContext Result.failure(Exception("Cannot message yourself"))
            
            val sorted = listOf(user1, user2).sorted()
            val p1 = sorted[0]
            val p2 = sorted[1]

            // Check existing
            val response = postgrest["chat_rooms"]
                .select {
                    filter {
                        eq("participant_1", p1)
                        eq("participant_2", p2)
                    }
                }
            val existing = response.decodeSingleOrNull<ChatRoom>()

            if (existing != null) {
                return@withContext Result.success(existing.id)
            }

            // Create new
            val roomData = buildJsonObject {
                put("participant_1", p1)
                put("participant_2", p2)
            }
            val insertResponse = postgrest["chat_rooms"]
                .insert(roomData) {
                    select()
                }
            val newRoom = insertResponse.decodeSingle<ChatRoom>()
            
            Result.success(newRoom.id)
        } catch (e: Exception) {
            Log.e("ChatRepo", "Error creating room: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getMessages(roomId: String): Result<List<ChatMessage>> = withContext(Dispatchers.IO) {
        try {
            val messages = postgrest["messages"]
                .select {
                    filter {
                        eq("room_id", roomId)
                    }
                    order("created_at", Order.ASCENDING)
                }
                .decodeList<ChatMessage>()
            Result.success(messages)
        } catch (e: Exception) {
            Log.e("ChatRepo", "Error getting messages: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun sendMessage(roomId: String, senderId: String, content: String): Result<ChatMessage> = withContext(Dispatchers.IO) {
        try {
            val message = ChatMessage(roomId = roomId, senderId = senderId, content = content)
            val response = postgrest["messages"].insert(message) {
                select()
            }
            Result.success(response.decodeSingle<ChatMessage>())
        } catch (e: Exception) {
            Log.e("ChatRepo", "Error sending message: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun subscribeToMessages(roomId: String): Flow<ChatMessage> {
        val channel = realtime.channel("room_$roomId")
        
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
                else -> ChatMessage(id = null, content = "", roomId = roomId) // Should not happen
            }
        }
        
        realtime.connect()
        channel.subscribe()
        
        return flow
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
