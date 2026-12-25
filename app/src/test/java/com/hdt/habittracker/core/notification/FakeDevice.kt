package com.hdt.habittracker.core.notification

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import android.service.notification.StatusBarNotification
import com.hdt.habittracker.data.FakeClock
import java.time.Instant
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager

/** The parts of Android that reminders go through: alarms, broadcasts and the notification shade. */
class FakeDevice(private val clock: FakeClock) {

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val alarmManager get() = app.getSystemService(AlarmManager::class.java)
    private val notificationManager get() = app.getSystemService(NotificationManager::class.java)

    @Suppress("DEPRECATION")
    val alarmTimes: List<Instant>
        get() = shadowOf(alarmManager).scheduledAlarms.map { Instant.ofEpochMilli(it.triggerAtTime) }

    val notifications: List<Notification>
        get() = shadowOf(notificationManager).allNotifications

    fun broadcast(action: String) = app.sendBroadcast(Intent(action))

    /** Moves the clock to [now] and delivers every alarm that is due, each one once. */
    @Suppress("DEPRECATION")
    fun fireAlarmsDueAt(now: Instant) {
        clock.now = now
        shadowOf(alarmManager).scheduledAlarms
            .filter { it.triggerAtTime <= now.toEpochMilli() }
            .map { checkNotNull(it.operation) { "A reminder has to survive the end of the process" } }
            .forEach {
                alarmManager.cancel(it)
                it.send()
            }
    }

    /**
     * What a force stop does: the alarms are gone. Their PendingIntents stay, as older versions of
     * Android do not cancel them, so finding one does not prove that there is an alarm.
     */
    @Suppress("DEPRECATION")
    fun dropAlarms() = shadowOf(alarmManager).scheduledAlarms.toList()
        .forEach { alarmManager.cancel(checkNotNull(it.operation)) }

    fun await(what: String, condition: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("Timed out waiting for: $what. Alarms: $alarmTimes, shade: ${notifications.map { it.title }}")
    }

    /** Gives background work time to finish, before checking that something did not happen. */
    fun settle() = repeat(30) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(10)
    }
}

/**
 * Android posts a notification in the background, so right after `notify` it may still be missing
 * from `activeNotifications`. Robolectric posts at once. Here they stay missing until [caughtUp].
 */
@Implements(NotificationManager::class)
class LaggingNotificationManager : ShadowNotificationManager() {

    @Volatile
    var caughtUp = false

    @Implementation
    override fun getActiveNotifications(): Array<StatusBarNotification> =
        if (caughtUp) super.getActiveNotifications() else emptyArray()
}

val Notification.title: String get() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()

val Notification.text: String get() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

val Notification.done: Notification.Action
    get() = actions.orEmpty().single { it.title.toString() == "Done" }

/** On a device the permission and the notification setting of the app always agree. */
fun setNotificationsAllowed(allowed: Boolean) {
    val app = RuntimeEnvironment.getApplication()
    if (allowed) {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }
    shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(allowed)
}
