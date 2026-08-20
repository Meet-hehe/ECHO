package com.echo.app.data
import android.util.Log

import com.echo.app.notifications.PushNotificationManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class AuthRepository {
    private val client = SupabaseClientProvider.getClient()
    private val auth = client.auth
    private val userProfileRepository = UserProfileRepository()

    suspend fun signUp(email: String, password: String, username: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = auth.signUpWith(Email) {
                this.email = email
                this.password = password
                data = buildJsonObject {
                    put("username", username)
                }
            }
            
            // Create profile in 'profiles' table
            val userId = response?.id
            if (userId != null) {
                val profile = UserProfile(
                    id = userId,
                    username = username,
                    displayName = username // Default display name to username
                )
                userProfileRepository.createProfile(profile)
            }
            
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signIn(email: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
            
            // Proactively ensure profile exists on successful sign in
            val user = auth.currentUserOrNull()
            Log.d("AuthDebug", "Current user ID: ${user?.id}")

            if (user != null) {
                val username = user.userMetadata?.get("username")?.jsonPrimitive?.content 
                    ?: user.email?.substringBefore("@") 
                    ?: "user_${user.id.take(5)}"
                
                userProfileRepository.ensureProfileExists(
                    UserProfile(id = user.id, username = username, displayName = username)
                )
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Clear push tokens before signing out
            PushNotificationManager.clearTokensOnLogout()
            
            auth.signOut()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getCurrentUser(): UserInfo? {
        return auth.currentUserOrNull()
    }

    fun isSessionValid(): Boolean {
        return auth.currentSessionOrNull() != null
    }
}
