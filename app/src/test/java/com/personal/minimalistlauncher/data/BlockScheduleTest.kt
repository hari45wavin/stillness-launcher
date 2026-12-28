package com.personal.minimalistlauncher.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BlockScheduleTest {
    private fun calendarAt(dayOfWeek: Int, hour: Int, minute: Int): Calendar =
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, dayOfWeek)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    @Test
    fun daytimeSchedule_matchesInsideWindowOnly() {
        val sched = BlockSchedule(
            name = "Work",
            enabled = true,
            daysOfWeek = setOf(Calendar.MONDAY, Calendar.TUESDAY),
            startHour = 9,
            startMinute = 0,
            endHour = 17,
            endMinute = 0,
        )
        assertTrue(sched.isActiveNow(calendarAt(Calendar.MONDAY, 9, 0)))
        assertTrue(sched.isActiveNow(calendarAt(Calendar.MONDAY, 13, 30)))
        assertFalse(sched.isActiveNow(calendarAt(Calendar.MONDAY, 17, 0)))
        assertFalse(sched.isActiveNow(calendarAt(Calendar.WEDNESDAY, 10, 0)))
    }

    @Test
    fun overnightSchedule_wrapsAcrossMidnight() {
        val sched = BlockSchedule(
            name = "Sleep",
            enabled = true,
            daysOfWeek = setOf(Calendar.MONDAY),
            startHour = 22,
            startMinute = 30,
            endHour = 7,
            endMinute = 0,
        )
        assertTrue(sched.isActiveNow(calendarAt(Calendar.MONDAY, 23, 0)))
        assertTrue(sched.isActiveNow(calendarAt(Calendar.TUESDAY, 6, 59)))
        assertFalse(sched.isActiveNow(calendarAt(Calendar.TUESDAY, 7, 0)))
        assertFalse(sched.isActiveNow(calendarAt(Calendar.MONDAY, 21, 0)))
    }

    @Test
    fun disabledSchedule_isNeverActive() {
        val sched = BlockSchedule(
            name = "Off",
            enabled = false,
            daysOfWeek = setOf(Calendar.MONDAY),
            startHour = 0,
            startMinute = 0,
            endHour = 23,
            endMinute = 59,
        )
        assertFalse(sched.isActiveNow(calendarAt(Calendar.MONDAY, 12, 0)))
    }
}
