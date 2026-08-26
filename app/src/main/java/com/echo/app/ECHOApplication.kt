package com.echo.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.util.DebugLogger
import org.osmdroid.config.Configuration

class ECHOApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        // Initialize osmdroid configuration
        val sharedPrefs = getSharedPreferences("osmdroid", MODE_PRIVATE)
        Configuration.getInstance().load(this, sharedPrefs)
        
        // Use a more unique and standard User-Agent to avoid being blocked by tile providers
        Configuration.getInstance().userAgentValue = "${packageName}/1.0 (Android; ${android.os.Build.MODEL})"
        
        // Caching performance improvements
        Configuration.getInstance().setTileDownloadThreads(8)
        Configuration.getInstance().setTileFileSystemCacheMaxBytes(256L * 1024 * 1024) // 256MB
        Configuration.getInstance().setTileFileSystemCacheTrimBytes(200L * 1024 * 1024) // Trim to 200MB
        
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Default Channel
            val name = "Activity Notifications"
            val descriptionText = "Notifications for likes, comments, and follows"
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel("default_channel", name, importance).apply {
                description = descriptionText
            }
            notificationManager.createNotificationChannel(channel)

            // Messages Channel
            val msgName = "Messages"
            val msgDesc = "Real-time chat message alerts"
            val msgImportance = NotificationManager.IMPORTANCE_HIGH
            val msgChannel = NotificationChannel("messages_channel", msgName, msgImportance).apply {
                description = msgDesc
            }
            notificationManager.createNotificationChannel(msgChannel)
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20) // Use 20% of available RAM for image cache
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(128 * 1024 * 1024) // 128MB disk cache
                    .build()
            }
            .crossfade(true) // Smooth transition between images
            .respectCacheHeaders(false) // Cache even if headers say otherwise (helpful for Supabase)
            .apply {
                if (BuildConfig.DEBUG) {
                    logger(DebugLogger())
                }
            }
            .build()
    }
}
