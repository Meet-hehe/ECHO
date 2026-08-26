package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class DeviceTokenRepository {

    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest
    private val auth = client.auth

    suspend fun upsertToken(token: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val user = auth.currentUserOrNull()

                if (user == null) {
                    return@withContext Result.failure(
                        Exception("Not logged in")
                    )
                }

                postgrest.rpc(
                    function = "register_device_token",
                    parameters = buildJsonObject {
                        put("p_token", token)
                        put("p_platform", "ANDROID")
                    }
                )

                Result.success(Unit)

            } catch (e: Exception) {
                Log.e("DeviceTokenRepo", "Token registration failed: ${e.message}")
                Result.failure(mapSupabaseError(e))
            }
        }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return if (msg.contains("timeout") || msg.contains("Unable to resolve host")) {
            Exception("Network error during push registration.")
        } else {
            Exception("Push registration failed.")
        }
    }

    suspend fun removeToken(token: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                postgrest["device_tokens"].delete {
                    filter {
                        eq("token", token)
                    }
                }
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun removeAllTokensForCurrentUser(): Result<Unit> =
        withContext(Dispatchers.IO) {

            try {
                val user = auth.currentUserOrNull()
                    ?: return@withContext Result.failure(
                        Exception("Not logged in")
                    )

                postgrest["device_tokens"].delete {
                    filter {
                        eq("user_id", user.id)
                    }
                }

                Result.success(Unit)

            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}