package com.wac.worktrack.core

import com.wac.worktrack.data.Leave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeavesTest {
    private val today = 20_000L

    @Test
    fun leaveDaysExpandsRanges() {
        val days = Leaves.leaveDays(listOf(Leave(fromDay = today, toDay = today + 2), Leave(fromDay = today + 2, toDay = today + 3)))
        assertEquals((today..today + 3).toSet(), days)
    }

    @Test
    fun nextWorkingDaySkipsBackToBackLeave() {
        val days = Leaves.leaveDays(listOf(Leave(fromDay = today, toDay = today + 1), Leave(fromDay = today + 2, toDay = today + 2)))
        assertEquals(today + 3, Leaves.nextWorkingDay(today, days))
        assertEquals(today - 1, Leaves.nextWorkingDay(today - 1, days))
    }

    @Test
    fun reminderOnLeaveMovesToSameTimeNextWorkingDay() {
        val days = setOf(today, today + 1)
        val at = Day.millisAt(today, 9 * 60 + 30)
        assertEquals(Day.millisAt(today + 2, 9 * 60 + 30), Leaves.movedOff(at, days))
        assertNull(Leaves.movedOff(Day.millisAt(today + 2, 9 * 60), days))
    }

    @Test
    fun onNowFindsCurrentLeave() {
        val leave = Leave(fromDay = today - 1, toDay = today + 1)
        assertEquals(leave, Leaves.onNow(listOf(leave), today))
        assertNull(Leaves.onNow(listOf(leave), today + 2))
    }
}
