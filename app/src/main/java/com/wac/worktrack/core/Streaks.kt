package com.wac.worktrack.core

import com.wac.worktrack.data.Habit
import com.wac.worktrack.data.HabitLog

/** Streak earned by the badge, shortest first. */
data class StreakBadge(val days: Int, val name: String)

object Streaks {
    val badges = listOf(
        StreakBadge(3, "Starter"),
        StreakBadge(7, "One week"),
        StreakBadge(14, "Two weeks"),
        StreakBadge(30, "One month"),
        StreakBadge(60, "Two months"),
        StreakBadge(100, "Centurion"),
        StreakBadge(365, "One year"),
    )

    fun badgeFor(streak: Int): StreakBadge? = badges.lastOrNull { streak >= it.days }

    fun nextBadge(streak: Int): StreakBadge? = badges.firstOrNull { streak < it.days }

    /**
     * Times in a row a habit was done on the days it's due, counting back from today. Days it isn't
     * due and leave days are skipped, and today not being done yet doesn't break the streak.
     */
    fun habitStreak(habit: Habit, doneDays: Set<Long>, today: Long, leave: Set<Long> = emptySet()): Int {
        var day = today
        var count = 0
        while (day >= habit.createdDay) {
            if (habit.isDueOn(day) && day !in leave) {
                if (day in doneDays) count++ else if (day != today) break
            }
            day--
        }
        return count
    }

    /** Habits due on [day]: none on a leave day. */
    fun dueOn(habits: List<Habit>, day: Long, leave: Set<Long> = emptySet()): List<Habit> =
        if (day in leave) emptyList() else habits.filter { it.isDueOn(day) }

    /** Whether every habit due on [day] was done that day. A day with nothing due isn't. */
    fun allDone(habits: List<Habit>, doneByDay: Map<Long, Set<Long>>, day: Long, leave: Set<Long> = emptySet()): Boolean {
        val due = dueOn(habits, day, leave)
        if (due.isEmpty()) return false
        val done = doneByDay[day].orEmpty()
        return due.all { it.id in done }
    }

    /**
     * Days in a row with every due habit done: the dashboard streak. Days with nothing due (a
     * Sunday when every habit is Monday to Friday) and leave days are skipped, and today counts once it's done.
     */
    fun dayStreak(habits: List<Habit>, logs: List<HabitLog>, today: Long, leave: Set<Long> = emptySet()): Int {
        val first = habits.minOfOrNull { it.createdDay } ?: return 0
        val doneByDay = byDay(logs)
        var count = 0
        for (day in today downTo first) {
            if (dueOn(habits, day, leave).isEmpty()) continue
            if (allDone(habits, doneByDay, day, leave)) count++ else if (day != today) break
        }
        return count
    }

    /** Longest run of all-done days ever, skipping days with nothing due and leave days. */
    fun bestDayStreak(habits: List<Habit>, logs: List<HabitLog>, today: Long, leave: Set<Long> = emptySet()): Int {
        val first = habits.minOfOrNull { it.createdDay } ?: return 0
        val doneByDay = byDay(logs)
        var best = 0
        var run = 0
        for (day in first..today) {
            if (dueOn(habits, day, leave).isEmpty()) continue
            if (allDone(habits, doneByDay, day, leave)) {
                run++
                best = maxOf(best, run)
            } else if (day != today) {
                run = 0
            }
        }
        return best
    }

    fun byDay(logs: List<HabitLog>): Map<Long, Set<Long>> =
        logs.groupBy({ it.date }, { it.habitId }).mapValues { it.value.toSet() }
}
