package com.echo.app.notifications

import android.util.Log
import com.echo.app.data.DeviceTokenRepository
import com.echo.app.data.SupabaseClientProvider
import com.google.firebase.messaging.FirebaseMessaging
import io.github.jan.supabase.functions.functions
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object PushNotificationManager {

    private val repository = DeviceTokenRepository()
    private val client = SupabaseClientProvider.getClient()

    suspend fun registerCurrentToken() {
        Log.d("PushManager", "registerCurrentToken() CALLED")

        try {
            val token = FirebaseMessaging.getInstance().token.await()
            Log.d("PushManager", "FCM token obtained: ${token.take(10)}...")

            val result = repository.upsertToken(token)

            if (result.isSuccess) {
                Log.d("PushManager", "Token registered successfully")
            } else {
                Log.e(
                    "PushManager",
                    "Token registration failed: ${result.exceptionOrNull()?.message}"
                )
            }

        } catch (e: Exception) {
            Log.e(
                "PushManager",
                "Could not obtain FCM token: ${e.message}"
            )
        }
    }

    suspend fun clearTokensOnLogout() {
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            val result = repository.removeToken(token)
            if (result.isSuccess) {
                Log.d("PushManager", "Current device token cleared on logout")
            }
        } catch (e: Exception) {
            Log.e("PushManager", "Failed to clear current token: ${e.message}")
            // Fallback: remove all just in case, but keep it safe
            repository.removeAllTokensForCurrentUser()
        }
    }

    suspend fun sendTestPushNotification(
        title: String? = null,
        body: String? = null,
        data: Map<String, String>? = null
    ) {
        Log.d("PushManager", "sendTestPushNotification() CALLED - title: $title")

        try {
            val response = client.functions.invoke(
                function = "send-push-notification",
                body = buildJsonObject {
                    title?.let { put("title", it) }
                    body?.let { put("body", it) }
                    data?.let {
                        val dataObj = buildJsonObject {
                            it.forEach { (k, v) -> put(k, v) }
                        }
                        put("data", dataObj)
                    }
                }
            )

            Log.d(
                "PushManager",
                "Test push request result: ${response.status}"
            )

        } catch (e: Exception) {
            Log.e(
                "PushManager",
                "Test push request failed: ${e.message}",
                e
            )
        }
    }
}