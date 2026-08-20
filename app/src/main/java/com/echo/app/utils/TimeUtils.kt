package com.echo.app.utils

import android.text.format.DateUtils
import java.text.SimpleDateFormat
import java.util.*

object TimeUtils {
    fun getRelativeTimeSpanString(time: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - time
        
        return when {
            diff < DateUtils.MINUTE_IN_MILLIS -> "Just now"
            diff < DateUtils.HOUR_IN_MILLIS -> "${diff / DateUtils.MINUTE_IN_MILLIS}m ago"
            diff < DateUtils.HOUR_IN_MILLIS * 24 -> "${diff / DateUtils.HOUR_IN_MILLIS}h ago"
            diff < DateUtils.DAY_IN_MILLIS * 7 -> "${diff / DateUtils.DAY_IN_MILLIS}d ago"
            else -> {
                val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                sdf.format(Date(time))
            }
        }
    }

    fun getRelativeTimeSpanString(isoString: String?): String {
        if (isoString == null) return ""
        return try {
            val clean = isoString.substringBefore(".")
                .substringBefore("+")
                .substringBefore("Z")
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = sdf.parse(clean)
            if (date != null) getRelativeTimeSpanString(date.time) else ""
        } catch (e: Exception) {
            ""
        }
    }

    fun formatDateTime(time: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault())
        return sdf.format(Date(time))
    }
}
