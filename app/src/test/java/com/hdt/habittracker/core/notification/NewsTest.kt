package com.hdt.habittracker.core.notification

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import com.google.firebase.messaging.RemoteMessage
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** SPEC-MONETIZATION section 10. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class NewsTest {

    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)

    private fun allow() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    /** A message as FCM hands it over. Keys that start with "gcm.n." make its notification part. */
    private fun receive(vararg extras: Pair<String, String>) {
        val bundle = Bundle().apply { extras.forEach { (key, value) -> putString(key, value) } }
        Robolectric.setupService(PushService::class.java).onMessageReceived(RemoteMessage(bundle))
    }

    private fun shown() = shadowOf(manager).allNotifications

    @Test
    fun `a push with a title and a body shows in the news channel`() {
        allow()

        receive("gcm.n.e" to "1", "gcm.n.title" to "Hello", "gcm.n.body" to "Come back")

        val notification = shown().single()
        assertEquals("news", notification.channelId)
        assertEquals("Hello", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Come back", notification.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(R.drawable.ic_bell, notification.smallIcon.resId)
        val open = shadowOf(notification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, open.component?.className)
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        assertEquals(flags, open.flags and flags)
        assertEquals(0, open.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    @Test
    fun `an empty push and one with only data show nothing`() {
        allow()

        receive()
        receive("title" to "Data only", "body" to "Data only")
        receive("gcm.n.e" to "1", "gcm.n.title" to " ")

        assertEquals(0, shown().size)
    }

    /** Android then drops the notification. Robolectric does not, so only the crash is checked. */
    @Test
    fun `without the permission a push does not throw`() {
        receive("gcm.n.e" to "1", "gcm.n.title" to "Hello", "gcm.n.body" to "Come back")
    }

    @Test
    fun `the news have a silent channel apart from the reminders`() {
        createReminderChannel(app)
        createNewsChannel(app)

        val channel = manager.getNotificationChannel("news")
        assertEquals("News and offers", channel.name)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        assertNull(channel.sound)
        assertEquals(listOf("news", "reminders"), manager.notificationChannels.map { it.id }.sorted())
    }

    @Test
    fun `the manifest tells the system how to show a push`() {
        val info = app.packageManager.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA)
        val prefix = "com.google.firebase.messaging.default_notification_"

        assertEquals("news", info.metaData.getString("${prefix}channel_id"))
        assertEquals(R.drawable.ic_bell, info.metaData.getInt("${prefix}icon"))
        assertEquals(R.color.brand, info.metaData.getInt("${prefix}color"))
        val main = app.packageManager.getActivityInfo(
            Intent(app, MainActivity::class.java).component!!,
            0,
        )
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, main.launchMode)
    }
}
