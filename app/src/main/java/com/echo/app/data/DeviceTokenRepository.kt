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

            Log.d("DeviceTokenRepo", "upsertToken() CALLED")

            try {
                val user = auth.currentUserOrNull()

                if (user == null) {
                    Log.e("DeviceTokenRepo", "NO CURRENT USER")
                    return@withContext Result.failure(
                        Exception("Not logged in")
                    )
                }

                Log.d(
                    "DeviceTokenRepo",
                    "User ID: ${user.id}"
                )

                Log.d(
                    "DeviceTokenRepo",
                    "Token received: ${token.take(10)}..."
                )

                postgrest.rpc(
                    function = "register_device_token",
                    parameters = buildJsonObject {
                        put("p_token", token)
                        put("p_platform", "ANDROID")
                    }
                )

                Log.d(
                    "DeviceTokenRepo",
                    "RPC REGISTRATION SUCCESSFUL"
                )

                Result.success(Unit)

            } catch (e: Exception) {

                Log.e(
                    "DeviceTokenRepo",
                    "INSERT FAILED: ${e.message}",
                    e
                )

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