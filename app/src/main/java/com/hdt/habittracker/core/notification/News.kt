package com.hdt.habittracker.core.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.hdt.habittracker.R

/** Also written in the manifest, for the pushes that the system shows by itself. */
private const val NEWS_CHANNEL_ID = "news"

/** Pushes from the Firebase console, SPEC-MONETIZATION section 10. */
class PushService : FirebaseMessagingService() {
    /** Only for a push that arrives while the app is open, or one that has only data. */
    override fun onMessageReceived(message: RemoteMessage) {
        val notification = message.notification ?: return
        showNews(this, notification.title, notification.body, message.messageId.hashCode())
    }
}

/** A channel of its own, so that the user can turn the news off and keep the reminders. */
internal fun createNewsChannel(context: Context) {
    val channel = NotificationChannel(
        NEWS_CHANNEL_ID,
        context.getString(R.string.news_channel),
        NotificationManager.IMPORTANCE_DEFAULT,
    ).apply { setSound(null, null) }
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
}

/** Android drops the notification by itself while the app may not show any. */
private fun showNews(context: Context, title: String?, body: String?, id: Int) {
    if (title.isNullOrBlank() && body.isNullOrBlank()) return
    createNewsChannel(context)
    // Like the tap on a push that the system shows: the running activity comes to the front.
    val open = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    context.getSystemService(NotificationManager::class.java).notify(
        // The tag keeps these apart from the reminders, which use the habit id.
        NEWS_CHANNEL_ID,
        id,
        Notification.Builder(context, NEWS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bell)
            .setColor(context.getColor(R.color.brand))
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    open,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setAutoCancel(true)
            .build(),
    )
}
