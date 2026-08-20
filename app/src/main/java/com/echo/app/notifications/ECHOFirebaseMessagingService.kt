package com.echo.app.notifications

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.echo.app.MainActivity
import com.echo.app.R
import com.echo.app.data.DeviceTokenRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ECHOFirebaseMessagingService : FirebaseMessagingService() {
    private val repository = DeviceTokenRepository()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d("FCM_Service", "Message received from: ${remoteMessage.from}")
        Log.d("FCM_Service", "Data payload: ${remoteMessage.data}")

        val title = remoteMessage.notification?.title ?: remoteMessage.data["title"] ?: "ECHO"
        val body = remoteMessage.notification?.body ?: remoteMessage.data["body"] ?: ""
        
        // Notification type for deep linking
        val notificationType = remoteMessage.data["type"]
        Log.d("FCM_Service", "Notification Type: $notificationType")

        showNotification(title, body, remoteMessage.data)
    }

    private fun showNotification(title: String, message: String, data: Map<String, String> = emptyMap()) {
        Log.d("FCM_Service", "Displaying notification: $title - $message")
        
        // Create an Intent for the MainActivity
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            // Add all data from FCM to intent extras
            data.forEach { (key, value) ->
                putExtra(key, value)
            }
            // Explicitly mark this as a notification intent
            putExtra("is_notification", true)
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 
            System.currentTimeMillis().toInt(), 
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, "default_channel")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        Log.d("FCM_Service", "Navigation intent created with data: ${data.keys}")

        try {
            val notificationManager = NotificationManagerCompat.from(this)
            notificationManager.notify(System.currentTimeMillis().toInt(), builder.build())
            Log.d("FCM_Service", "Notification displayed successfully")
        } catch (e: SecurityException) {
            Log.e("FCM_Service", "Notification permission missing", e)
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("FCM_Service", "New token received: ${token.take(10)}...")
        
        // Sync with Supabase if a session exists
        scope.launch {
            val result = repository.upsertToken(token)
            if (result.isSuccess) {
                Log.d("FCM_Service", "Token synced successfully")
            } else {
                Log.e("FCM_Service", "Token sync failed: ${result.exceptionOrNull()?.message}")
            }
        }
    }
}