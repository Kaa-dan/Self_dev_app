package com.wac.worktrack.notify

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderAlarmsTest {
    private val hour = 60 * 60_000L
    private val now = 1_000_000_000_000L

    @Test
    fun moreThanADayAway_alertsTheDayBeforeAndOnTime() {
        val at = now + 30 * hour
        assertEquals(
            listOf(ReminderAlarms.EARLY to at - 24 * hour, ReminderAlarms.DUE to at),
            ReminderAlarms.alertTimes(at, now),
        )
    }

    @Test
    fun lessThanADayAway_alertsOnlyOnTime() {
        val at = now + 5 * hour
        assertEquals(listOf(ReminderAlarms.DUE to at), ReminderAlarms.alertTimes(at, now))
    }

    @Test
    fun past_noAlerts() {
        assertEquals(emptyList<Pair<String, Long>>(), ReminderAlarms.alertTimes(now - hour, now))
    }
}
