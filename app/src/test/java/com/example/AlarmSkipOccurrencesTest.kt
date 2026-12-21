package com.example

import com.example.data.Alarm
import com.example.data.AlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AlarmSkipOccurrencesTest {

    private fun millisOf(year: Int, month1Based: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(TimeZone.getDefault()).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun cyclicEvery3Days_skipsConsecutiveOccurrencesWithoutModifyingPattern() {
        val start = millisOf(2026, 12, 21, 18, 30)
        val from = millisOf(2026, 12, 21, 10, 0)
        val alarm = Alarm(
            id = 1,
            label = "Cycle",
            hour = 18,
            minute = 30,
            alarmType = "CYCLIC",
            cyclicIntervalDays = 3,
            cyclicStartDate = start
        )

        val first5 = AlarmScheduler.calculateUpcomingOccurrences(alarm, count = 5, fromMillis = from)
            .map { AlarmScheduler.dateKey(it) }
        assertEquals(
            listOf("2026-12-21", "2026-12-24", "2026-12-27", "2026-12-30", "2027-01-02"),
            first5
        )

        // Skip Dec 21 only -> next is Dec 24
        val skip1 = alarm.copy(skippedDates = "2026-12-21")
        assertEquals("2026-12-24", AlarmScheduler.dateKey(AlarmScheduler.calculateNextTriggerTime(skip1, from)))

        // Skip Dec 21 & 24 -> next is Dec 27
        val skip2 = alarm.copy(skippedDates = "2026-12-21,2026-12-24")
        assertEquals("2026-12-27", AlarmScheduler.dateKey(AlarmScheduler.calculateNextTriggerTime(skip2, from)))

        // Skip Dec 21, 24 & 27 -> next is Dec 30
        val skip3 = alarm.copy(skippedDates = "2026-12-21,2026-12-24,2026-12-27")
        assertEquals("2026-12-30", AlarmScheduler.dateKey(AlarmScheduler.calculateNextTriggerTime(skip3, from)))
    }

    @Test
    fun monthlyDate31_handlesMonthEndAndLeapYear() {
        val start = millisOf(2028, 1, 31, 9, 0) // 2028 is a leap year
        val from = millisOf(2028, 1, 1, 8, 0)
        val alarm = Alarm(
            id = 2,
            label = "Month End",
            hour = 9,
            minute = 0,
            alarmType = "MONTHLY",
            recurrenceSubtype = "DATE",
            monthlyDates = "31",
            cyclicStartDate = start
        )
        val next4 = AlarmScheduler.calculateUpcomingOccurrences(alarm, count = 4, fromMillis = from)
            .map { AlarmScheduler.dateKey(it) }
        assertEquals(
            listOf("2028-01-31", "2028-02-29", "2028-03-31", "2028-04-30"),
            next4
        )
    }

    @Test
    fun yearlyLeapDay_skipsToNextYear() {
        val start = millisOf(2028, 2, 29, 8, 0)
        val from = millisOf(2028, 1, 1, 8, 0)
        val alarm = Alarm(
            id = 3,
            label = "Leap Day",
            hour = 8,
            minute = 0,
            alarmType = "YEARLY",
            recurrenceSubtype = "DATE",
            monthlyDates = "29",
            cyclicStartDate = start
        )
        val next2 = AlarmScheduler.calculateUpcomingOccurrences(alarm, count = 2, fromMillis = from)
            .map { AlarmScheduler.dateKey(it) }
        assertEquals(listOf("2028-02-29", "2029-02-28"), next2)

        val skipped = alarm.copy(skippedDates = "2028-02-29")
        assertEquals("2029-02-28", AlarmScheduler.dateKey(AlarmScheduler.calculateNextTriggerTime(skipped, from)))
    }
}
