package com.wac.worktrack.core

import android.content.Context
import com.wac.worktrack.data.Leave
import com.wac.worktrack.notify.ReminderAlarms

/**
 * Leave: days off. On a leave day nothing notifies (habit alarms, reminder alerts), habit streaks
 * skip the day, and a reminder that falls on it moves to the next working day at the same time.
 */
object Leaves {
    /** Every epoch day covered by [leaves]. */
    fun leaveDays(leaves: List<Leave>): Set<Long> =
        leaves.flatMapTo(HashSet()) { it.days }

    /** First day on or after [day] that isn't a leave day. */
    fun nextWorkingDay(day: Long, leaveDays: Set<Long>): Long {
        var d = day
        while (d in leaveDays) d++
        return d
    }

    /** Where a reminder at [atMillis] should go: the same time on the next working day, or null if it's fine. */
    fun movedOff(atMillis: Long, leaveDays: Set<Long>): Long? {
        val day = Day.ofMillis(atMillis)
        if (day !in leaveDays) return null
        return Day.millisAt(nextWorkingDay(day, leaveDays), Day.minutesOfMillis(atMillis))
    }

    /** Leave going on [today], if any. */
    fun onNow(leaves: List<Leave>, today: Long): Leave? = leaves.firstOrNull { today in it.days }

    suspend fun daysNow(context: Context): Set<Long> = leaveDays(context.db.leaves().all())

    /** Saves [leave], then moves any reminder still to do off the leave days and resets its alerts. */
    suspend fun save(context: Context, leave: Leave) {
        val db = context.db
        db.leaves().save(leave)
        val days = daysNow(context)
        db.reminders().pendingNow().forEach { r ->
            val moved = movedOff(r.atMillis, days) ?: return@forEach
            val updated = r.copy(atMillis = moved)
            db.reminders().save(updated)
            ReminderAlarms.schedule(context, updated)
        }
    }

    /** Ends leave going on now: it stops at yesterday, or goes away if it only started today. */
    suspend fun end(context: Context, leave: Leave, today: Long) {
        val dao = context.db.leaves()
        if (leave.fromDay >= today) dao.delete(leave) else dao.save(leave.copy(toDay = today - 1))
    }
}
