package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

@Serializable
internal data class LocationUpdate(
    @SerialName("last_latitude")
    val lastLatitude: Double,
    @SerialName("last_longitude")
    val lastLongitude: Double,
    @SerialName("last_location_updated_at")
    val lastLocationUpdatedAt: String
)

class UserProfileRepository private constructor() {
    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest

    private val _userProfile = kotlinx.coroutines.flow.MutableStateFlow<UserProfile?>(null)
    val userProfile = _userProfile.asStateFlow()

    private val profilesCache = mutableMapOf<String, UserProfile>()

    suspend fun fetchProfile(userId: String) = withContext(Dispatchers.IO) {
        val result = getProfile(userId)
        if (result.isSuccess) {
            val profile = result.getOrNull()
            if (profile != null) profilesCache[userId] = profile
            Log.d("ECHO_DEBUG", "Profile updated")
            _userProfile.value = profile
        }
    }

    suspend fun getProfile(userId: String): Result<UserProfile?> = withContext(Dispatchers.IO) {
        // Check cache first
        profilesCache[userId]?.let { return@withContext Result.success(it) }
        
        try {
            val profile = postgrest["profiles"]
                .select {
                    filter {
                        eq("id", userId)
                    }
                }
                .decodeSingleOrNull<UserProfile>()
            Log.d("ECHO_DEBUG", "DB fetch profile for $userId: avatar=${profile?.avatarUrl}")
            if (profile != null) profilesCache[userId] = profile
            Result.success(profile)
        } catch (e: Exception) {
            Log.e("ECHO_DEBUG", "DB fetch profile ERROR for $userId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getProfiles(userIds: List<String>): Result<List<UserProfile>> = withContext(Dispatchers.IO) {
        if (userIds.isEmpty()) return@withContext Result.success(emptyList())
        
        // Use cache for as many as possible
        val cached = userIds.mapNotNull { profilesCache[it] }
        val missing = userIds.filter { it !in profilesCache.keys }
        
        if (missing.isEmpty()) return@withContext Result.success(cached)
        
        try {
            val response = postgrest["profiles"]
                .select {
                    filter {
                        isIn("id", missing)
                    }
                }
            val loaded = response.decodeList<UserProfile>()
            loaded.forEach { profilesCache[it.id] = it }
            Result.success((cached + loaded).distinctBy { it.id })
        } catch (e: Exception) {
            Log.e("ECHO_DEBUG", "Batch fetch profiles ERROR: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun createProfile(profile: UserProfile): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            postgrest["profiles"].insert(profile)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun ensureProfileExists(profile: UserProfile): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val existing = getProfile(profile.id).getOrNull()
            if (existing == null) {
                Log.d("ECHO_DEBUG", "Profile not found for ${profile.id}, inserting new one.")
                postgrest["profiles"].insert(profile)
            } else {
                Log.d("ECHO_DEBUG", "Profile already exists for ${profile.id}. avatarUrl=${existing.avatarUrl}")
                if (profile.avatarUrl != null && profile.avatarUrl != existing.avatarUrl) {
                    Log.d("ECHO_DEBUG", "Updating existing profile with new avatarUrl: ${profile.avatarUrl}")
                    val updated = existing.copy(
                        username = profile.username,
                        displayName = profile.displayName,
                        avatarUrl = profile.avatarUrl
                    )
                    updateProfile(updated)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ECHO_DEBUG", "ensureProfileExists failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(profile: UserProfile): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            Log.d("ECHO_DEBUG", "STEP 5: Updating database profile for ${profile.id}. avatar_url=${profile.avatarUrl}")
            
            postgrest["profiles"].update(profile) {
                filter {
                    eq("id", profile.id)
                }
            }
            
            // Immediately verify the update by fetching from DB
            val verifiedResult = getProfile(profile.id)
            val verified = verifiedResult.getOrNull()
            
            Log.d("ECHO_DEBUG", "STEP 6: Database re-fetch verification: avatar_url=${verified?.avatarUrl}")

            // If we intended to set an avatar but it's null in DB, it's a failure
            if (profile.avatarUrl != null && verified?.avatarUrl == null) {
                Log.e("ECHO_DEBUG", "STEP 6 ERROR: Verification failed. avatar_url is null in DB after update.")
                return@withContext Result.failure(Exception("Database verification failed: avatar_url not saved"))
            }

            // Update StateFlow if it matches the current authenticated user, even if previously null
            val currentUser = client.auth.currentUserOrNull()
            if (profile.id == currentUser?.id) {
                Log.d("ECHO_DEBUG", "STEP 7: Updating shared StateFlow for current user")
                _userProfile.value = verified ?: profile
            }
            
            Log.d("ECHO_DEBUG", "STEP 7: Update complete and verified")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ECHO_DEBUG", "STEP 5 ERROR: updateProfile failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updatePrivacy(isPrivate: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = client.auth.currentUserOrNull() ?: return@withContext Result.failure(Exception("Not logged in"))
            val update = buildJsonObject {
                put("is_private", isPrivate)
            }
            postgrest["profiles"].update(update) {
                filter { eq("id", user.id) }
            }
            // Update local state if needed
            _userProfile.value?.let { 
                if (it.id == user.id) _userProfile.value = it.copy(isPrivate = isPrivate)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun updateNotificationPrefs(prefs: NotificationPrefs): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = client.auth.currentUserOrNull() ?: return@withContext Result.failure(Exception("Not logged in"))
            
            // Serialize prefs to json object
            val prefsJson = kotlinx.serialization.json.Json.encodeToJsonElement(NotificationPrefs.serializer(), prefs)
            
            val update = buildJsonObject {
                put("notification_prefs", prefsJson)
            }
            postgrest["profiles"].update(update) {
                filter { eq("id", user.id) }
            }
            // Update local state if needed
            _userProfile.value?.let { 
                if (it.id == user.id) _userProfile.value = it.copy(notificationPrefs = prefs)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    suspend fun deleteAccount(context: android.content.Context): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = client.auth.currentUserOrNull() ?: return@withContext Result.failure(Exception("Not logged in"))
            
            postgrest["profiles"].delete {
                filter { eq("id", user.id) }
            }
            
            // Comprehensive sign out and cleanup
            AuthRepository().signOut(context)
            
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout") -> 
                Exception("Network error. Please try again.")
            msg.contains("401") || msg.contains("JWT") -> 
                Exception("Session expired.")
            else -> Exception("Something went wrong.")
        }
    }

    suspend fun updateLocation(latitude: Double, longitude: Double): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val user = client.auth.currentUserOrNull() 
            if (user == null) return@withContext Result.failure(Exception("Not logged in"))

            val now = Instant.now().toString()
            val update = LocationUpdate(
                lastLatitude = latitude,
                lastLongitude = longitude,
                lastLocationUpdatedAt = now
            )

            postgrest["profiles"].update<LocationUpdate>(update) {
                filter {
                    eq("id", user.id)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun clearCache() {
        profilesCache.clear()
        _userProfile.value = null
    }

    companion object {
        @Volatile
        private var INSTANCE: UserProfileRepository? = null

        fun getInstance(): UserProfileRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: UserProfileRepository().also { INSTANCE = it }
            }
        }
    }
}
