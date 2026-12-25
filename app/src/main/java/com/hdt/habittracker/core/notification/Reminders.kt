package com.hdt.habittracker.core.notification

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Bundle
import com.hdt.habittracker.MainActivity
import com.hdt.habittracker.R
import com.hdt.habittracker.domain.Analytics
import com.hdt.habittracker.domain.AnalyticsEvent
import com.hdt.habittracker.domain.CheckIn
import com.hdt.habittracker.domain.CheckInFrom
import com.hdt.habittracker.domain.CheckInRepository
import com.hdt.habittracker.domain.CheckInUseCase
import com.hdt.habittracker.domain.Habit
import com.hdt.habittracker.domain.HabitRepository
import com.hdt.habittracker.domain.Settings
import com.hdt.habittracker.domain.SettingsRepository
import com.hdt.habittracker.domain.StreakCalculator
import com.hdt.habittracker.domain.nextReminder
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CHANNEL_ID = "reminders"

/**
 * Section 5 of docs/SPEC.md. Every habit with a reminder has one alarm, for its next reminder, and
 * at most one notification, with the id of the habit.
 */
class Reminders(
    private val context: Context,
    private val habits: HabitRepository,
    private val checkIns: CheckInRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val checkIn: CheckInUseCase,
    private val analytics: Analytics,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    /**
     * The day the alarm of each habit is for, by habit id. Android does not tell which alarms
     * exist, and a PendingIntent can outlive its alarm. Not in DataStore, as this is no user data
     * but a note next to an alarm, which is set without suspending.
     */
    private val alarmDates = context.getSharedPreferences("reminder_alarms", Context.MODE_PRIVATE)

    /** The open app and the receiver must not work on the same notification at once. */
    private val mutex = Mutex()

    private val today: LocalDate get() = LocalDate.now(clock)

    /** Keeps alarms and notifications in step with what the user does in the open app. */
    suspend fun watch() {
        var known: Map<Long, LocalTime>? = null
        combine(habits.observeHabits(), checkIns.observeCheckIns(), settings.settings, ::Triple)
            .collect { (habits, checkIns, settings) ->
                mutex.withLock {
                    val times = habits.reminderTimes(settings)
                    val before = known
                    if (before == null) {
                        // A force stop drops all alarms, and Android tells nobody.
                        times.forEach { (id, time) -> restoreAlarm(id, time) }
                    } else {
                        times.filter { (id, time) -> before[id] != time }
                            .forEach { (id, time) -> setAlarm(id, time) }
                        (before.keys - times.keys).forEach(::cancelAlarm)
                    }
                    known = times
                    removeOutdatedNotifications(times.keys, checkIns)
                }
            }
    }

    /** A reboot drops all alarms. The app may have been opened first and have set them already. */
    suspend fun onBoot() = mutex.withLock {
        habits.observeHabits().first().reminderTimes(settings.settings.first())
            .forEach { (id, time) -> restoreAlarm(id, time) }
    }

    /** After a change of the clock or the time zone, which leaves alarms at the wrong moment. */
    suspend fun reschedule() = mutex.withLock {
        habits.observeHabits().first().reminderTimes(settings.settings.first())
            .forEach { (id, time) -> setAlarm(id, time) }
        retireOldNotifications()
    }

    /** Called when the alarm of a habit, set for [date], goes off. */
    suspend fun remind(habitId: Long, date: LocalDate) = mutex.withLock {
        val habit = habits.observeHabits().first().find { it.id == habitId } ?: return@withLock
        val time = listOf(habit).reminderTimes(settings.settings.first())[habitId]
            ?: return@withLock
        setAlarm(habitId, time)
        // An alarm for late in the evening can arrive after midnight.
        if (date != today) return@withLock
        val checkIns = checkIns.observeCheckIns().first()
        if (checkIns.any { it.habitId == habitId && it.localDate == date }) return@withLock
        val freezeDates = this.checkIns.observeFreezeDates().first()
        val streaks = StreakCalculator.calculate(checkIns, clock.instant(), clock.zone, freezeDates)
        // Android posts in the background, so what is shown is not known right after show(). Reading
        // it then could miss this reminder, or put the one of yesterday back over it.
        retireOldNotifications()
        show(habit, streak = streaks.habitStreaks[habitId] ?: 0, date = date)
        setNewDayAlarm(date)
        // Without the permission Android drops the notification silently.
        if (context.areNotificationsAllowed()) analytics.log(AnalyticsEvent.ReminderShown)
    }

    /** The Done button of a notification that was shown on [date]. */
    suspend fun done(habitId: Long, date: LocalDate) = mutex.withLock {
        if (date == today) {
            checkIn(habitId, CheckInFrom.NOTIFICATION)
            notificationManager.cancel(habitId.toInt())
            analytics.log(AnalyticsEvent.ReminderDone)
        } else {
            retireOldNotifications()
        }
    }

    /**
     * From the next day on, Done only opens the app. The button has to hold the activity itself:
     * since Android 12 a receiver may not open one.
     */
    suspend fun onNewDay() = mutex.withLock { retireOldNotifications() }

    private fun retireOldNotifications() {
        val (current, old) = shownNotifications().partition { it.date == today }
        old.forEach { (habitId, _, notification) ->
            notificationManager.notify(
                habitId.toInt(),
                Notification.Builder.recoverBuilder(context, notification)
                    .setActions(doneAction(openApp()))
                    .setOnlyAlertOnce(true)
                    .build(),
            )
        }
        if (current.isNotEmpty()) setNewDayAlarm(today)
    }

    /** For the midnight that ends [date]. */
    private fun setNewDayAlarm(date: LocalDate) {
        val midnight = date.plusDays(1).atStartOfDay(clock.zone).toInstant()
        setAlarm(midnight, broadcast(ReminderReceiver.newDay(context)))
    }

    /** Those of an earlier day have no use once the app is open. */
    private fun removeOutdatedNotifications(remindedIds: Set<Long>, checkIns: List<CheckIn>) {
        val doneIds = checkIns.filter { it.localDate == today }.map { it.habitId }.toSet()
        shownNotifications()
            .filter { it.date != today || it.habitId in doneIds || it.habitId !in remindedIds }
            .forEach { notificationManager.cancel(it.habitId.toInt()) }
    }

    private fun show(habit: Habit, streak: Int, date: LocalDate) {
        createReminderChannel(context)
        val text = when (streak) {
            0 -> context.getString(R.string.reminder_text_none)
            1 -> context.getString(R.string.reminder_text_one)
            else -> context.getString(R.string.reminder_text_other, streak)
        }
        val done = PendingIntent.getBroadcast(
            context,
            habit.id.toInt(),
            ReminderReceiver.done(context, habit.id, date),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        notificationManager.notify(
            habit.id.toInt(),
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle(habit.name)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openApp())
                .setAutoCancel(true)
                .addAction(doneAction(done))
                .addExtras(Bundle().apply { putReminder(habit.id, date) })
                .build(),
        )
    }

    private fun doneAction(intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_check),
            context.getString(R.string.reminder_done),
            intent,
        ).build()

    /** Always opens on Home, also when the app was left on another screen. */
    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun shownNotifications(): List<ShownNotification> =
        notificationManager.activeNotifications.mapNotNull { active ->
            active.notification.extras.reminder()
                ?.let { (habitId, date) -> ShownNotification(habitId, date, active.notification) }
        }

    /**
     * Sets an alarm again that may be gone or may still be there. Android may deliver alarms some
     * minutes late, so one for today that has not arrived yet stays at its time, even if that has
     * passed: moving it to tomorrow would skip the reminder of today.
     */
    private fun restoreAlarm(habitId: Long, time: LocalTime) {
        if (alarmDates.getString(habitId.toString(), null) == today.toString()) {
            setAlarm(habitId, today.atTime(time).atZone(clock.zone).toInstant())
        } else {
            setAlarm(habitId, time)
        }
    }

    private fun setAlarm(habitId: Long, time: LocalTime) =
        setAlarm(habitId, nextReminder(time, clock.instant(), clock.zone))

    private fun setAlarm(habitId: Long, at: Instant) {
        val date = at.atZone(clock.zone).toLocalDate()
        alarmDates.edit().putString(habitId.toString(), date.toString()).apply()
        setAlarm(at, reminderBroadcast(habitId, date))
    }

    /** Inexact, but it also goes off while the phone lies idle. */
    private fun setAlarm(at: Instant, operation: PendingIntent) =
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), operation)

    private fun cancelAlarm(habitId: Long) {
        alarmManager.cancel(reminderBroadcast(habitId, today)) // The date does not matter here.
        alarmDates.edit().remove(habitId.toString()).apply()
    }

    private fun reminderBroadcast(habitId: Long, date: LocalDate): PendingIntent =
        broadcast(ReminderReceiver.remind(context, habitId, date), habitId.toInt())

    private fun broadcast(intent: Intent, requestCode: Int = 0): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}

/** Android ignores the call for a channel that is already there. */
internal fun createReminderChannel(context: Context) {
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        ),
    )
}

private data class ShownNotification(
    val habitId: Long,
    val date: LocalDate,
    val notification: Notification,
)

/** Empty while the user has turned off all reminders in [settings]. */
private fun List<Habit>.reminderTimes(settings: Settings): Map<Long, LocalTime> = buildMap {
    if (!settings.remindersOn) return@buildMap
    this@reminderTimes.filter { it.archivedAt == null }.forEach { habit ->
        habit.reminderTime?.let { put(habit.id, it) }
    }
}
