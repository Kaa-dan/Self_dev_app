package com.wac.worktrack.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.wac.worktrack.MainActivity
import com.wac.worktrack.R
import com.wac.worktrack.WorkTrackApp
import com.wac.worktrack.core.Day
import com.wac.worktrack.core.Leaves
import com.wac.worktrack.core.db
import com.wac.worktrack.core.timeLabel
import com.wac.worktrack.data.Reminder
import kotlinx.coroutines.launch

/**
 * Reminder notifications: a heads-up one day before the reminder's time, and another at the time
 * itself (with a Done button).
 */
object ReminderAlarms {
    private const val CHANNEL = "reminders"
    private const val TAG = "reminder"
    private const val EXTRA_ID = "reminder"

    const val EARLY = "com.wac.worktrack.REMINDER_EARLY"
    const val DUE = "com.wac.worktrack.REMINDER_DUE"
    const val DONE = "com.wac.worktrack.REMINDER_DONE"

    const val DAY_BEFORE_MILLIS = 24 * 60 * 60_000L

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "A day before a reminder, and at its time"
                enableVibration(true)
            },
        )
    }

    /** The alerts still ahead for a reminder at [atMillis]: a day before, then at the time. */
    fun alertTimes(atMillis: Long, now: Long): List<Pair<String, Long>> =
        listOf(EARLY to atMillis - DAY_BEFORE_MILLIS, DUE to atMillis).filter { it.second > now }

    /** "Tomorrow · 9:00 AM", "Wed, 31 Dec · 6:30 PM". */
    fun label(atMillis: Long, today: Long = Day.today()): String =
        "${Day.label(Day.ofMillis(atMillis), today)} · ${timeLabel(Day.minutesOfMillis(atMillis))}"

    // ------------------------------------------------------------ Scheduling

    /** Sets (or clears, once done) both of the reminder's alerts. */
    fun schedule(context: Context, reminder: Reminder) {
        cancelAlarms(context, reminder.id)
        if (reminder.doneAt != null) return
        alertTimes(reminder.atMillis, System.currentTimeMillis()).forEach { (action, at) ->
            setExact(context, at, broadcast(context, action, reminder.id))
        }
    }

    /** Clears the alarms and any notification showing (deleted or ticked off). */
    fun cancel(context: Context, id: Long) {
        cancelAlarms(context, id)
        NotificationManagerCompat.from(context).cancel(TAG, id.toInt())
    }

    suspend fun rescheduleAll(context: Context) {
        context.db.reminders().pendingNow().forEach { schedule(context, it) }
    }

    private fun cancelAlarms(context: Context, id: Long) {
        listOf(EARLY, DUE).forEach { alarms(context).cancel(broadcast(context, it, id)) }
    }

    private fun setExact(context: Context, at: Long, pending: PendingIntent) {
        val am = alarms(context)
        if (HabitAlarms.canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    // ------------------------------------------------------------ Actions

    suspend fun handle(context: Context, action: String, id: Long) {
        val dao = context.db.reminders()
        val reminder = dao.reminder(id) ?: return cancel(context, id)
        when (action) {
            EARLY, DUE -> {
                if (reminder.doneAt != null) return
                val leave = Leaves.daysNow(context)
                // Falls on a leave day: quietly move it to the next working day, same time.
                Leaves.movedOff(reminder.atMillis, leave)?.let { moved ->
                    val updated = reminder.copy(atMillis = moved)
                    dao.save(updated)
                    return schedule(context, updated)
                }
                if (Day.today() in leave) return // a heads-up on a leave day: stay quiet
                notify(context, reminder, early = action == EARLY)
            }
            DONE -> {
                dao.save(reminder.copy(doneAt = System.currentTimeMillis()))
                cancel(context, id)
            }
        }
    }

    private fun notify(context: Context, reminder: Reminder, early: Boolean) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val time = timeLabel(Day.minutesOfMillis(reminder.atMillis))
        val lines = listOf(if (early) "Tomorrow at $time" else "Now · $time", reminder.note).filter { it.isNotBlank() }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_check)
            .setContentTitle(if (early) "Tomorrow: ${reminder.title}" else reminder.title)
            .setContentText(lines.joinToString(" · "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .addAction(0, "Done", broadcast(context, DONE, reminder.id))
            .build()
        NotificationManagerCompat.from(context).notify(TAG, reminder.id.toInt(), n)
    }

    // ------------------------------------------------------------ Plumbing

    fun reminderId(intent: Intent) = intent.getLongExtra(EXTRA_ID, -1)

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun broadcast(context: Context, action: String, id: Long) = PendingIntent.getBroadcast(
        context, id.toInt(),
        Intent(context, ReminderReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pending = goAsync()
        (context.applicationContext as WorkTrackApp).scope.launch {
            try {
                ReminderAlarms.handle(context, action, ReminderAlarms.reminderId(intent))
            } finally {
                pending.finish()
            }
        }
    }
}
