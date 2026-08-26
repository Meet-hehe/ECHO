package com.echo.app.data

import android.content.Context
import android.net.Uri
import android.util.Log
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.webkit.MimeTypeMap
import com.echo.app.BuildConfig
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class MediaMetadata(
    val width: Int?,
    val height: Int?,
    val durationMs: Long? = null,
    val sizeBytes: Long,
    val mimeType: String
)

data class MediaUploadResult(
    val url: String,
    val metadata: MediaMetadata
)

class MediaStorageRepository(private val context: Context) {
    private val client = SupabaseClientProvider.getClient()
    private val storage = client.storage
    private val auth = client.auth
    private val bucket = storage["echo-media"]

    suspend fun uploadMedia(
        uri: Uri,
        onProgress: (Float) -> Unit = {}
    ): Result<MediaUploadResult> = withContext(Dispatchers.IO) {
        try {
            val currentUser = auth.currentUserOrNull()
                ?: return@withContext Result.failure(Exception("Authentication required for media upload"))
            
            val userId = currentUser.id
            if (userId.isBlank()) {
                return@withContext Result.failure(Exception("Invalid user session ID"))
            }

            // 1. Extract Initial Metadata & Prepare/Optimize Media
            val (bytes, metadata) = prepareMediaAndExtractMetadata(uri)
            
            // CONSTRUCT PATH: {user_id}/{unique_filename}
            val fileName = "${UUID.randomUUID()}.${getFileExtension(uri) ?: "bin"}"
            val path = "$userId/$fileName"
            
            Log.d("MediaStorageRepository", "Attempting secure upload for user $userId to path: $path (Size: ${bytes.size} bytes)")
            
            // 2. Upload
            onProgress(0.1f)
            bucket.upload(path, bytes) {
                upsert = false
            }
            onProgress(1.0f)
            
            // Construct the public URL manually
            val baseUrl = BuildConfig.SUPABASE_URL.removeSuffix("/")
            val publicUrl = "$baseUrl/storage/v1/object/public/echo-media/$path"
            
            Log.d("MediaStorageRepository", "Upload success. Generated Public URL: $publicUrl")
            
            if (publicUrl.isBlank()) {
                return@withContext Result.failure(Exception("Generated media URL is empty"))
            }
            
            Result.success(MediaUploadResult(publicUrl, metadata))
        } catch (e: Exception) {
            Log.e("MediaStorageRepository", "Secure upload failed: ${e.message}", e)
            Result.failure(mapSupabaseError(e))
        }
    }

    private fun mapSupabaseError(e: Exception): Exception {
        val msg = e.message ?: ""
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout") -> 
                Exception("Network error. Please check your internet connection.")
            msg.contains("401") || msg.contains("JWT") -> 
                Exception("Session expired. Please log in again.")
            msg.contains("quota") || msg.contains("size") -> 
                Exception("Media file is too large or storage quota exceeded.")
            else -> Exception("Couldn't upload media. Please try again.")
        }
    }

    private suspend fun prepareMediaAndExtractMetadata(uri: Uri): Pair<ByteArray, MediaMetadata> = withContext(Dispatchers.IO) {
        val type = context.contentResolver.getType(uri) ?: "application/octet-stream"
        
        if (type.startsWith("image/")) {
            // ... existing image logic ...
            Log.d("MediaStorageRepository", "Optimizing image and extracting metadata: $uri")
            val compressed = compressImage(uri)
            
            // Extract metadata from final compressed image
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(compressed, 0, compressed.size, options)
            
            val metadata = MediaMetadata(
                width = options.outWidth,
                height = options.outHeight,
                sizeBytes = compressed.size.toLong(),
                mimeType = "image/jpeg" // We encode to JPEG in Phase 8.3
            )
            Pair(compressed, metadata)
        } else if (type.startsWith("video/")) {
            Log.d("MediaStorageRepository", "Extracting video metadata: $uri")
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } 
                ?: throw Exception("Could not read media file")
            
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                
                val metadata = MediaMetadata(
                    width = width,
                    height = height,
                    durationMs = duration,
                    sizeBytes = bytes.size.toLong(),
                    mimeType = type
                )
                Pair(bytes, metadata)
            } finally {
                retriever.release()
            }
        } else if (type.startsWith("audio/")) {
            Log.d("MediaStorageRepository", "Extracting audio metadata: $uri")
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } 
                ?: throw Exception("Could not read audio file")
            
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                
                val metadata = MediaMetadata(
                    width = null,
                    height = null,
                    durationMs = duration,
                    sizeBytes = bytes.size.toLong(),
                    mimeType = type
                )
                Pair(bytes, metadata)
            } finally {
                retriever.release()
            }
        } else {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } 
                ?: throw Exception("Could not read media file")
            val metadata = MediaMetadata(
                width = null,
                height = null,
                sizeBytes = bytes.size.toLong(),
                mimeType = type
            )
            Pair(bytes, metadata)
        }
    }

    private fun compressImage(uri: Uri): ByteArray {
        val maxDimension = 2048
        val quality = 85

        // 1. Decode bounds
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }

        // 2. Calculate sample size (memory safety)
        var inSampleSize = 1
        if (options.outHeight > maxDimension || options.outWidth > maxDimension) {
            val halfHeight = options.outHeight / 2
            val halfWidth = options.outWidth / 2
            while (halfHeight / inSampleSize >= maxDimension && halfWidth / inSampleSize >= maxDimension) {
                inSampleSize *= 2
            }
        }

        // 3. Decode with sample size
        val decodeOptions = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOptions) }
            ?: throw Exception("Failed to decode image stream")

        // 4. Precise Resize
        val finalBitmap = if (bitmap.width > maxDimension || bitmap.height > maxDimension) {
            val ratio = bitmap.width.toFloat() / bitmap.height.toFloat()
            val newWidth = if (ratio > 1) maxDimension else (maxDimension * ratio).toInt()
            val newHeight = if (ratio > 1) (maxDimension / ratio).toInt() else maxDimension
            Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
        } else {
            bitmap
        }

        // 5. Compress
        val outputStream = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)
        
        // Cleanup
        if (finalBitmap != bitmap) bitmap.recycle()
        finalBitmap.recycle()

        return outputStream.toByteArray()
    }

    suspend fun deleteMedia(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Path should be e.g. "user-id/file.jpg"
            bucket.delete(path)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("MediaStorageRepository", "Delete failed for path $path: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Extracts the relative storage path from a full Supabase public URL.
     * Expected format: .../storage/v1/object/public/echo-media/{user_id}/{filename}
     */
    fun extractPathFromUrl(url: String): String? {
        return try {
            if (url.contains("/echo-media/")) {
                url.substringAfter("/echo-media/")
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun deleteAllMedia(urls: List<String>): Result<Unit> = withContext(Dispatchers.IO) {
        val paths = urls.mapNotNull { extractPathFromUrl(it) }
        if (paths.isEmpty()) return@withContext Result.success(Unit)

        try {
            // Bulk delete
            bucket.delete(paths)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("MediaStorageRepository", "Bulk delete failed: ${e.message}")
            // Fallback: try deleting one by one if bulk fails
            paths.forEach { deleteMedia(it) }
            Result.failure(e)
        }
    }

    private fun getFileExtension(uri: Uri): String? {
        return if (uri.scheme == "content") {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(context.contentResolver.getType(uri))
        } else {
            MimeTypeMap.getFileExtensionFromUrl(uri.toString())
        }
    }
}
