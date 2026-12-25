package com.hdt.habittracker.core.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

private const val ACTION_REMIND = "com.hdt.habittracker.REMIND"
private const val ACTION_DONE = "com.hdt.habittracker.DONE"
private const val ACTION_NEW_DAY = "com.hdt.habittracker.NEW_DAY"

private const val EXTRA_HABIT_ID = "habitId"
private const val EXTRA_DATE = "date"

/** Where alarms, the Done button and changes to the device clock arrive, with the app closed too. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // During a backup Android runs the process without HabitApplication, so without Koin.
        val reminders = GlobalContext.getOrNull()?.get<Reminders>() ?: return
        when (intent.action) {
            ACTION_REMIND -> intent.extras?.reminder()?.let { (habitId, date) ->
                runAsync { reminders.remind(habitId, date) }
            }
            ACTION_DONE -> intent.extras?.reminder()?.let { (habitId, date) ->
                runAsync { reminders.done(habitId, date) }
            }
            ACTION_NEW_DAY -> runAsync { reminders.onNewDay() }
            Intent.ACTION_BOOT_COMPLETED -> runAsync { reminders.onBoot() }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> runAsync { reminders.reschedule() }
        }
    }

    /** Android keeps the process alive until the pending result is finished. */
    private fun runAsync(block: suspend () -> Unit) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                block()
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun remind(context: Context, habitId: Long, date: LocalDate): Intent =
            intent(context, ACTION_REMIND)
                .putExtras(Bundle().apply { putReminder(habitId, date) })

        fun done(context: Context, habitId: Long, date: LocalDate): Intent =
            intent(context, ACTION_DONE)
                .putExtras(Bundle().apply { putReminder(habitId, date) })

        fun newDay(context: Context): Intent = intent(context, ACTION_NEW_DAY)

        private fun intent(context: Context, action: String) =
            Intent(context, ReminderReceiver::class.java).setAction(action)
    }
}

internal fun Bundle.putReminder(habitId: Long, date: LocalDate) {
    putLong(EXTRA_HABIT_ID, habitId)
    putString(EXTRA_DATE, date.toString())
}

/** The habit and the day a reminder is about, or null if this is not about a reminder. */
internal fun Bundle.reminder(): Pair<Long, LocalDate>? =
    getString(EXTRA_DATE)?.let { getLong(EXTRA_HABIT_ID) to LocalDate.parse(it) }
