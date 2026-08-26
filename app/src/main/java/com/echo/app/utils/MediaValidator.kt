package com.echo.app.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap

enum class MediaType {
    PROFILE_IMAGE, ECHO_IMAGE, ECHO_VIDEO, AUDIO
}

sealed class ValidationResult {
    object Success : ValidationResult()
    data class Error(val message: String) : ValidationResult()
}

object MediaValidator {

    private const val MB = 1024 * 1024

    private val ALLOWED_IMAGE_TYPES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
    private val ALLOWED_VIDEO_TYPES = setOf("video/mp4", "video/webm", "video/quicktime")
    private val ALLOWED_AUDIO_TYPES = setOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/mp4", "audio/x-m4a", "audio/aac")

    fun validate(context: Context, uri: Uri, type: MediaType): ValidationResult {
        val mimeType = context.contentResolver.getType(uri) ?: getMimeTypeFromExtension(context, uri)
        val size = getFileSize(context, uri)

        return when (type) {
            MediaType.PROFILE_IMAGE -> {
                if (mimeType !in ALLOWED_IMAGE_TYPES) {
                    return ValidationResult.Error("Unsupported image type. Use JPG, PNG, or WEBP.")
                }
                if (size > 5 * MB) {
                    return ValidationResult.Error("Profile image is too large. Maximum size is 5 MB.")
                }
                ValidationResult.Success
            }
            MediaType.ECHO_IMAGE -> {
                if (mimeType !in ALLOWED_IMAGE_TYPES) {
                    return ValidationResult.Error("Unsupported image type. Use JPG, PNG, or WEBP.")
                }
                if (size > 10 * MB) {
                    return ValidationResult.Error("This image is too large. Maximum size is 10 MB.")
                }
                ValidationResult.Success
            }
            MediaType.ECHO_VIDEO -> {
                if (mimeType !in ALLOWED_VIDEO_TYPES) {
                    return ValidationResult.Error("Unsupported video type. Use MP4, WEBM, or MOV.")
                }
                if (size > 25 * MB) {
                    return ValidationResult.Error("This video is too large. Maximum size is 25 MB.")
                }
                ValidationResult.Success
            }
            MediaType.AUDIO -> {
                if (mimeType !in ALLOWED_AUDIO_TYPES) {
                    return ValidationResult.Error("Unsupported audio type. Use MP3, WAV, or M4A.")
                }
                if (size > 20 * MB) {
                    return ValidationResult.Error("This audio file is too large. Maximum size is 20 MB.")
                }
                ValidationResult.Success
            }
        }
    }

    private fun getFileSize(context: Context, uri: Uri): Long {
        var size: Long = 0
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (sizeIndex != -1 && cursor.moveToFirst()) {
                size = cursor.getLong(sizeIndex)
            }
        }
        return size
    }

    private fun getMimeTypeFromExtension(context: Context, uri: Uri): String? {
        val extension = MimeTypeMap.getFileExtensionFromUrl(uri.toString())
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    }
}
