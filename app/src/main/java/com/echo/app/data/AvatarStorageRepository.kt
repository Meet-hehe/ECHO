package com.echo.app.data

import android.content.Context
import android.net.Uri
import android.util.Log
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.echo.app.BuildConfig

class AvatarStorageRepository(private val context: Context) {
    private val client = SupabaseClientProvider.getClient()
    private val storage = client.storage
    private val auth = client.auth
    private val bucket = storage["avatars"]

    suspend fun uploadAvatar(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val currentUser = auth.currentUserOrNull()
                ?: return@withContext Result.failure(Exception("Authentication required for avatar upload"))
            
            val userId = currentUser.id
            val inputStream = context.contentResolver.openInputStream(uri) 
                ?: return@withContext Result.failure(Exception("Could not open input stream"))
            
            val bytes = inputStream.use { it.readBytes() }
            
            // Fixed path for user's avatar
            val path = "$userId/avatar.jpg"
            
            Log.d("AvatarStorage", "Uploading avatar for user $userId to path: $path")
            
            // Use upsert = true so we replace the existing avatar
            bucket.upload(path, bytes) {
                upsert = true
            }
            
            val baseUrl = BuildConfig.SUPABASE_URL.removeSuffix("/")
            val publicUrl = "$baseUrl/storage/v1/object/public/avatars/$path"
            
            Log.d("AvatarStorage", "Avatar upload successful. URL: $publicUrl")
            
            Result.success(publicUrl)
        } catch (e: Exception) {
            Log.e("AvatarStorage", "Avatar upload failed: ${e.message}", e)
            Result.failure(e)
        }
    }
}
