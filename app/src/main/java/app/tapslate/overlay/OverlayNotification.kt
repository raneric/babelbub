package app.tapslate.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.tapslate.MainActivity
import app.tapslate.R

/** The low-importance channel for the "Tapslate is on" notification. */
internal fun createNotificationChannel(context: Context, channelId: String) {
    val channel = NotificationChannel(
        channelId,
        context.getString(R.string.channel_name),
        NotificationManager.IMPORTANCE_LOW,
    )
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
}

/** Ongoing notification while the bubble is on: tap opens the app, [stopIntent] stops the service. */
internal fun buildNotification(context: Context, channelId: String, stopIntent: Intent): Notification {
    val openApp = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE,
    )
    val stop = PendingIntent.getService(context, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE)
    return NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_bubble)
        .setContentTitle(context.getString(R.string.notification_title))
        .setContentText(context.getString(R.string.notification_text))
        .setContentIntent(openApp)
        .addAction(0, context.getString(R.string.stop), stop)
        .setOngoing(true)
        .build()
}
