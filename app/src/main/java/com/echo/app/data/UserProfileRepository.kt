package com.echo.app.data

import android.util.Log
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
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

class UserProfileRepository {
    private val client = SupabaseClientProvider.getClient()
    private val postgrest = client.postgrest

    suspend fun getProfile(userId: String): Result<UserProfile?> = withContext(Dispatchers.IO) {
        try {
            val profile = postgrest["profiles"]
                .select {
                    filter {
                        eq("id", userId)
                    }
                }
                .decodeSingleOrNull<UserProfile>()
            Result.success(profile)
        } catch (e: Exception) {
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
            // Upsert will insert if not exists, or do nothing if it does (on conflict id)
            postgrest["profiles"].upsert(profile)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProfile(profile: UserProfile): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            postgrest["profiles"].update(profile) {
                filter {
                    eq("id", profile.id)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateLocation(latitude: Double, longitude: Double): Result<Unit> = withContext(Dispatchers.IO) {
        Log.d("LocationSync", "Got location: latitude=$latitude, longitude=$longitude")
        
        try {
            val user = client.auth.currentUserOrNull() 
            if (user == null) {
                Log.w("LocationSync", "Location sync skipped: Not logged in")
                return@withContext Result.failure(Exception("Not logged in"))
            }

            Log.d("LocationSync", "Updating Supabase profile location for user: ${user.id}...")
            
            // Use current UTC timestamp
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
            
            Log.d("LocationSync", "Location sync successful")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LocationSync", "Location sync failed: ${e.message}", e)
            Result.failure(e)
        }
    }
}
