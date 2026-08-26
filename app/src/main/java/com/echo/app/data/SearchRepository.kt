package com.echo.app.data

import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SearchRepository {
    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest

    suspend fun searchUsers(query: String): Result<List<UserProfile>> = withContext(Dispatchers.IO) {
        try {
            val users = postgrest["profiles"]
                .select {
                    filter {
                        or {
                            ilike("username", "%$query%")
                            ilike("display_name", "%$query%")
                        }
                    }
                    limit(20)
                }
                .decodeList<UserProfile>()
            Result.success(users)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun searchEchoes(query: String): Result<List<CloudEcho>> = withContext(Dispatchers.IO) {
        try {
            val echoes = postgrest["echos"]
                .select(Columns.raw("*, profiles(*), likes(count), comments(count)")) {
                    filter {
                        ilike("caption", "%$query%")
                    }
                    order("created_at", Order.DESCENDING)
                    limit(20)
                }
                .decodeList<CloudEcho>()
            Result.success(echoes)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun getSuggestedCreators(): Result<List<UserProfile>> = withContext(Dispatchers.IO) {
        try {
            // Simply fetch some active profiles as a suggestion
            val users = postgrest["profiles"]
                .select {
                    limit(10)
                }
                .decodeList<UserProfile>()
            Result.success(users)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout") -> 
                Exception("Network error.")
            else -> Exception("Search failed.")
        }
    }
}
