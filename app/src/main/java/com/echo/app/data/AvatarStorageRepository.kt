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
            // Removed debug log
            
            val inputStream = context.contentResolver.openInputStream(uri) 
                ?: return@withContext Result.failure(Exception("Could not open input stream"))
            
            val bytes = inputStream.use { it.readBytes() }
            Log.d("ECHO_DEBUG", "STEP 2: Uploading ${bytes.size} bytes from URI: $uri")
            
            val path = "$userId/avatar.jpg"
            Log.d("ECHO_DEBUG", "STEP 2: Bucket: avatars, Path: $path")
            
            bucket.upload(path, bytes) {
                upsert = true
            }
            Log.d("ECHO_DEBUG", "STEP 3: Upload successful")
            
            val baseUrl = BuildConfig.SUPABASE_URL.removeSuffix("/")
            val publicUrl = "$baseUrl/storage/v1/object/public/avatars/$path"
            
            Log.d("ECHO_DEBUG", "STEP 4: Avatar URL generated: $publicUrl")
            
            Result.success(publicUrl)
        } catch (e: Exception) {
            Log.e("ECHO_DEBUG", "STEP 2/3 ERROR: Avatar upload failed: ${e.message}", e)
            Result.failure(e)
        }
    }
}
