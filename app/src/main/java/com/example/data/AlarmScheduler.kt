package com.example.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.receiver.AlarmReceiver
import java.util.Calendar

class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun schedule(alarm: Alarm) {
        if (!alarm.isEnabled) {
            cancel(alarm)
            return
        }

        val triggerTime = calculateNextTriggerTime(alarm)
        if (triggerTime <= 0L) return

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("ALARM_ID", alarm.id)
            putExtra("ALARM_LABEL", alarm.label)
            putExtra("ALARM_HOUR", alarm.hour)
            putExtra("ALARM_MINUTE", alarm.minute)
            putExtra("ALARM_SOUND", alarm.soundPreset)
            putExtra("ALARM_CUSTOM_URI", alarm.customTrackUri)
            putExtra("ALARM_VIBRATE", alarm.vibrate)
            putExtra("ALARM_VOLUME", alarm.volume)
            putExtra("ALARM_SNOOZE_MINUTES", alarm.snoozeMinutes)
            putExtra("ALARM_TRIGGER_TIME", triggerTime)
            putExtra("WAKEUP_ENABLED", alarm.wakeUpAssuranceEnabled)
            putExtra("WAKEUP_MAX_SNOOZES", alarm.wakeUpMaxSnoozes)
            putExtra("WAKEUP_CHALLENGE_TYPE", alarm.wakeUpChallengeType)
            putExtra("WAKEUP_MATH_DIFFICULTY", alarm.wakeUpMathDifficulty)
            putExtra("WAKEUP_MATH_COUNT", alarm.wakeUpMathCount)
            putExtra("WAKEUP_STEPS_TARGET", alarm.wakeUpStepsTarget)
            putExtra("WAKEUP_QR_CODE", alarm.wakeUpQrCode)
        }

        // Use a unique requestCode for each alarm
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            }
            Log.d("AlarmScheduler", "Alarm scheduled for ${alarm.label} (ID: ${alarm.id}) at $triggerTime")
        } catch (e: SecurityException) {
            // Fallback to inexact alarm if exact permission is missing on Android 14+
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
            Log.w("AlarmScheduler", "Fallback to non-exact alarm due to security exception", e)
        }

        scheduleReminder(alarm, triggerTime)
    }

    private fun scheduleReminder(alarm: Alarm, triggerTime: Long) {
        if (!alarm.reminderEnabled || alarm.reminderMinutes <= 0) {
            cancelReminder(alarm)
            return
        }
        val reminderTime = triggerTime - alarm.reminderMinutes * 60_000L
        if (reminderTime <= System.currentTimeMillis()) {
            cancelReminder(alarm)
            return
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "ACTION_REMINDER"
            putExtra("ALARM_ID", alarm.id)
            putExtra("ALARM_LABEL", alarm.label)
            putExtra("ALARM_HOUR", alarm.hour)
            putExtra("ALARM_MINUTE", alarm.minute)
            putExtra("REMINDER_MINUTES", alarm.reminderMinutes)
            putExtra("OCCURRENCE_DATE_KEY", dateKey(triggerTime))
            putExtra("TRIGGER_TIME", triggerTime)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id + REMINDER_REQUEST_CODE_OFFSET,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderTime, pendingIntent)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderTime, pendingIntent)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderTime, pendingIntent)
        }
    }

    private fun cancelReminder(alarm: Alarm) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "ACTION_REMINDER"
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id + REMINDER_REQUEST_CODE_OFFSET,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun cancel(alarm: Alarm) {
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            Log.d("AlarmScheduler", "Alarm canceled for ${alarm.label} (ID: ${alarm.id})")
        }
        cancelReminder(alarm)
    }

    companion object {
        private const val REMINDER_REQUEST_CODE_OFFSET = 100_000
        const val ACTION_SESSION_RING = "ACTION_SESSION_RING"
        private const val SESSION_REQ_BASE = 300_000
        private const val SESSION_REQ_MAX = 900_000

        /**
         * Allocates a unique, persisted PendingIntent requestCode for a wake-up session
         * so concurrent/overlapping sessions never overwrite each other's alarms.
         */
        @Synchronized
        fun allocateSessionRequestCode(context: Context): Int {
            val prefs = context.applicationContext.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
            val current = prefs.getInt("session_req_seq", SESSION_REQ_BASE)
            val next = if (current >= SESSION_REQ_MAX) SESSION_REQ_BASE else current + 1
            prefs.edit().putInt("session_req_seq", next).apply()
            return current
        }

        /**
         * Schedules the next snooze re-ring within the originating [WakeUpSession].
         * Does NOT touch or create any row in the `alarms` table.
         */
        fun scheduleSessionSnooze(context: Context, session: WakeUpSession) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = ACTION_SESSION_RING
                putExtra("SESSION_ID", session.sessionId)
                putExtra("SESSION_REQUEST_CODE", session.requestCode)
                putExtra("ALARM_ID", session.alarmId)
                putExtra("ALARM_LABEL", session.label)
                putExtra("ALARM_HOUR", session.hour)
                putExtra("ALARM_MINUTE", session.minute)
                putExtra("ALARM_SOUND", session.soundPreset)
                putExtra("ALARM_CUSTOM_URI", session.customTrackUri)
                putExtra("ALARM_VIBRATE", session.vibrate)
                putExtra("ALARM_VOLUME", session.volume)
                putExtra("ALARM_SNOOZE_MINUTES", session.snoozeIntervalMinutes)
                putExtra("ALARM_TRIGGER_TIME", session.originalTriggerTime)
                putExtra("ALARM_IS_SNOOZED", true)
                putExtra("ALARM_SNOOZED_AT", session.snoozedAt)
                putExtra("ALARM_SNOOZED_DURATION", session.snoozeIntervalMinutes)
                putExtra("WAKEUP_ENABLED", session.wakeUpAssuranceEnabled)
                putExtra("WAKEUP_MAX_SNOOZES", session.wakeUpMaxSnoozes)
                putExtra("WAKEUP_SNOOZE_USED", session.snoozeUsed)
                putExtra("WAKEUP_CHALLENGE_TYPE", session.wakeUpChallengeType)
                putExtra("WAKEUP_MATH_DIFFICULTY", session.wakeUpMathDifficulty)
                putExtra("WAKEUP_MATH_COUNT", session.wakeUpMathCount)
                putExtra("WAKEUP_STEPS_TARGET", session.wakeUpStepsTarget)
                putExtra("WAKEUP_QR_CODE", session.wakeUpQrCode)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                session.requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, session.nextRingAt, pendingIntent)
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, session.nextRingAt, pendingIntent)
                }
            } catch (e: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, session.nextRingAt, pendingIntent)
            }
            Log.d("AlarmScheduler", "Session snooze scheduled: ${session.sessionId} (req=${session.requestCode}) at ${session.nextRingAt}")
        }

        fun cancelSessionSnooze(context: Context, requestCode: Int) {
            if (requestCode <= 0) return
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = ACTION_SESSION_RING
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }

        /**
         * Returns a timezone-local calendar date key in "yyyy-MM-dd" format.
         */
        fun dateKey(timeMillis: Long): String {
            val cal = Calendar.getInstance().apply { this.timeInMillis = timeMillis }
            return String.format(
                java.util.Locale.US,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        private fun calculateRawNextTriggerTime(alarm: Alarm, now: Long): Long {
            return when (alarm.alarmType) {
                "ONCE" -> calculateOneOffNextTrigger(alarm, now)
                "DAILY" -> calculateDailyNextTrigger(alarm, now)
                "CYCLIC" -> calculateCyclicNextTrigger(alarm, now)
                "WEEKLY" -> calculateWeeklyNextTrigger(alarm, now)
                "MONTHLY" -> calculateMonthlyNextTrigger(alarm, now)
                "YEARLY" -> calculateYearlyNextTrigger(alarm, now)
                else -> calculateWeeklyNextTrigger(alarm, now)
            }
        }

        /**
         * Returns the next scheduled trigger time strictly after [fromMillis],
         * automatically skipping any date key in [Alarm.skippedDates].
         */
        fun calculateNextTriggerTime(alarm: Alarm, fromMillis: Long = System.currentTimeMillis()): Long {
            val skipped = alarm.getSkippedDatesSet()
            var cursor = fromMillis
            val maxIterations = if (skipped.isEmpty()) 1 else (skipped.size + 64).coerceAtMost(500)
            repeat(maxIterations) {
                val candidate = calculateRawNextTriggerTime(alarm, cursor)
                if (candidate <= 0L) return candidate
                if (!skipped.contains(dateKey(candidate))) {
                    return candidate
                }
                // Advance past this skipped occurrence strictly without modifying the alarm's schedule
                cursor = candidate + 60_000L
            }
            return calculateRawNextTriggerTime(alarm, cursor)
        }

        /**
         * Projects the next [count] scheduled occurrences starting after [fromMillis].
         * If [includeSkipped] is true, skipped dates are included in the list so the UI
         * can display them with a "Skipped" badge and allow restoring them.
         * If [includeSkipped] is false, only active (non-skipped) occurrences are returned.
         */
        fun calculateUpcomingOccurrences(
            alarm: Alarm,
            count: Int = 10,
            fromMillis: Long = System.currentTimeMillis(),
            includeSkipped: Boolean = true
        ): List<Long> {
            if (count <= 0) return emptyList()
            if (alarm.isOneOff) {
                val next = calculateRawNextTriggerTime(alarm, fromMillis)
                if (next <= 0L) return emptyList()
                return if (!includeSkipped && alarm.getSkippedDatesSet().contains(dateKey(next))) {
                    emptyList()
                } else {
                    listOf(next)
                }
            }
            val skipped = alarm.getSkippedDatesSet()
            val results = mutableListOf<Long>()
            var cursor = fromMillis
            var guard = 0
            val maxGuard = (count + skipped.size + 50).coerceAtMost(600)
            while (results.size < count && guard < maxGuard) {
                guard++
                val next = calculateRawNextTriggerTime(alarm, cursor)
                if (next <= 0L || next <= cursor) break
                val isSkipped = skipped.contains(dateKey(next))
                if (includeSkipped || !isSkipped) {
                    results.add(next)
                }
                cursor = next + 60_000L
            }
            return results
        }

        private fun calculateOneOffNextTrigger(alarm: Alarm, now: Long): Long {
            val targetCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (targetCal.timeInMillis <= now) {
                targetCal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return targetCal.timeInMillis
        }

        private fun calculateDailyNextTrigger(alarm: Alarm, now: Long): Long {
            if (alarm.cyclicIntervalDays > 1) {
                return calculateCyclicNextTrigger(alarm, now)
            }
            val targetCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (targetCal.timeInMillis <= now) {
                targetCal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return targetCal.timeInMillis
        }

        private fun calculateCyclicNextTrigger(alarm: Alarm, now: Long): Long {
            val interval = if (alarm.cyclicIntervalDays <= 0) 1 else alarm.cyclicIntervalDays
            val startCal = Calendar.getInstance().apply {
                timeInMillis = alarm.cyclicStartDate
                set(Calendar.HOUR_OF_DAY, alarm.hour)
                set(Calendar.MINUTE, alarm.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            
            if (startCal.timeInMillis > now) {
                return startCal.timeInMillis
            }
            
            val diffMs = now - startCal.timeInMillis
            val intervalMs = interval * 24L * 60 * 60 * 1000
            // Subtract 2 intervals as safety margin against DST 1-hour shifts
            val roughIntervals = ((diffMs / intervalMs) - 2L).coerceAtLeast(0L)
            startCal.add(Calendar.DAY_OF_YEAR, (roughIntervals * interval).toInt())
            
            while (startCal.timeInMillis <= now) {
                startCal.add(Calendar.DAY_OF_YEAR, interval)
            }
            return startCal.timeInMillis
        }

        private fun calculateWeeklyNextTrigger(alarm: Alarm, now: Long): Long {
            val daysSet = alarm.getWeeklyDaysSet()
            
            if (daysSet.isEmpty()) {
                // One-off alarm
                val targetCal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, alarm.hour)
                    set(Calendar.MINUTE, alarm.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (targetCal.timeInMillis <= now) {
                    targetCal.add(Calendar.DAY_OF_YEAR, 1)
                }
                return targetCal.timeInMillis
            } else {
                // Find the next active day of the week, supporting every N weeks
                val calActiveDays = daysSet.map { mapToCalendarDay(it) }.toSet()
                val intervalWeeks = alarm.recurrenceInterval.coerceAtLeast(1)
                val anchorWeekStart = Calendar.getInstance().apply {
                    timeInMillis = alarm.cyclicStartDate
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    // Align to Monday of anchor week for consistent week counting
                    val dow = get(Calendar.DAY_OF_WEEK)
                    val offsetFromMon = if (dow == Calendar.SUNDAY) 6 else (dow - Calendar.MONDAY)
                    add(Calendar.DAY_OF_YEAR, -offsetFromMon)
                }

                val maxSearchDays = intervalWeeks * 7 + 14
                val tempCal = Calendar.getInstance()

                for (i in 0..maxSearchDays) {
                    tempCal.timeInMillis = now
                    tempCal.add(Calendar.DAY_OF_YEAR, i)
                    tempCal.set(Calendar.HOUR_OF_DAY, alarm.hour)
                    tempCal.set(Calendar.MINUTE, alarm.minute)
                    tempCal.set(Calendar.SECOND, 0)
                    tempCal.set(Calendar.MILLISECOND, 0)

                    val dayOfWeek = tempCal.get(Calendar.DAY_OF_WEEK)
                    if (calActiveDays.contains(dayOfWeek) && tempCal.timeInMillis > now) {
                        if (intervalWeeks == 1) {
                            return tempCal.timeInMillis
                        } else {
                            val candWeekStart = (tempCal.clone() as Calendar).apply {
                                set(Calendar.HOUR_OF_DAY, 0)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                                val dow = get(Calendar.DAY_OF_WEEK)
                                val offsetFromMon = if (dow == Calendar.SUNDAY) 6 else (dow - Calendar.MONDAY)
                                add(Calendar.DAY_OF_YEAR, -offsetFromMon)
                            }
                            val diffDays = Math.round((candWeekStart.timeInMillis - anchorWeekStart.timeInMillis) / 86_400_000.0)
                            val diffWeeks = diffDays / 7L
                            if (diffWeeks >= 0 && diffWeeks % intervalWeeks == 0L) {
                                return tempCal.timeInMillis
                            }
                        }
                    }
                }
                
                val fallbackCal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, alarm.hour)
                    set(Calendar.MINUTE, alarm.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (fallbackCal.timeInMillis <= now) {
                    fallbackCal.add(Calendar.DAY_OF_YEAR, 1)
                }
                return fallbackCal.timeInMillis
            }
        }

        private fun calculateMonthlyNextTrigger(alarm: Alarm, now: Long): Long {
            val baseCal = Calendar.getInstance().apply { timeInMillis = alarm.cyclicStartDate }
            val intervalMonths = alarm.recurrenceInterval.coerceAtLeast(1)
            val anchorTotalMonths = baseCal.get(Calendar.YEAR) * 12 + baseCal.get(Calendar.MONTH)

            return when (alarm.recurrenceSubtype) {
                "DAY_OF_WEEK" -> {
                    // e.g. 3rd Tuesday of every N months
                    val ordinal = if (alarm.monthlyDayOrdinal != 0) alarm.monthlyDayOrdinal
                    else ((baseCal.get(Calendar.DAY_OF_MONTH) - 1) / 7 + 1)
                    val dayOfWeek = if (alarm.monthlyDayOfWeek != 0) alarm.monthlyDayOfWeek
                    else baseCal.get(Calendar.DAY_OF_WEEK)

                    for (m in 0..(120 * intervalMonths.coerceAtMost(12))) {
                        val refCal = Calendar.getInstance().apply {
                            timeInMillis = now
                            add(Calendar.MONTH, m)
                        }
                        val targetMonth = refCal.get(Calendar.MONTH)
                        val targetYear = refCal.get(Calendar.YEAR)
                        val diffMonths = (targetYear * 12 + targetMonth) - anchorTotalMonths
                        if (intervalMonths > 1 && (diffMonths < 0 || diffMonths % intervalMonths != 0)) continue

                        val testCal = Calendar.getInstance().apply {
                            set(Calendar.YEAR, targetYear)
                            set(Calendar.MONTH, targetMonth)
                            set(Calendar.DAY_OF_MONTH, 1)
                            set(Calendar.HOUR_OF_DAY, alarm.hour)
                            set(Calendar.MINUTE, alarm.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        val firstDow = testCal.get(Calendar.DAY_OF_WEEK)
                        val daysUntilFirst = (dayOfWeek - firstDow + 7) % 7
                        testCal.add(Calendar.DAY_OF_MONTH, daysUntilFirst)
                        if (ordinal == -1) {
                            while (testCal.get(Calendar.DAY_OF_MONTH) + 7 <= testCal.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                                testCal.add(Calendar.DAY_OF_MONTH, 7)
                            }
                        } else if (ordinal > 1) {
                            testCal.add(Calendar.DAY_OF_MONTH, (ordinal - 1) * 7)
                        }
                        if (testCal.get(Calendar.MONTH) == targetMonth && testCal.timeInMillis > now) {
                            return testCal.timeInMillis
                        }
                    }
                    now + 24 * 60 * 60 * 1000L
                }
                "SELECTED_DATES" -> {
                    // e.g. 5th, 20th, 25th of every month
                    val dates = alarm.getMonthlyDatesSet().sorted()
                    val effectiveDates = if (dates.isEmpty()) {
                        listOf(baseCal.get(Calendar.DAY_OF_MONTH))
                    } else dates

                    for (m in 0..(120 * intervalMonths.coerceAtMost(12))) {
                        val refCal = Calendar.getInstance().apply {
                            timeInMillis = now
                            add(Calendar.MONTH, m)
                        }
                        val targetMonth = refCal.get(Calendar.MONTH)
                        val targetYear = refCal.get(Calendar.YEAR)
                        val diffMonths = (targetYear * 12 + targetMonth) - anchorTotalMonths
                        if (intervalMonths > 1 && (diffMonths < 0 || diffMonths % intervalMonths != 0)) continue
                        val maxDay = refCal.getActualMaximum(Calendar.DAY_OF_MONTH)

                        var earliestInMonth = Long.MAX_VALUE
                        for (d in effectiveDates) {
                            if (d <= maxDay) {
                                val testCal = Calendar.getInstance().apply {
                                    set(Calendar.YEAR, targetYear)
                                    set(Calendar.MONTH, targetMonth)
                                    set(Calendar.DAY_OF_MONTH, d)
                                    set(Calendar.HOUR_OF_DAY, alarm.hour)
                                    set(Calendar.MINUTE, alarm.minute)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }
                                if (testCal.timeInMillis > now && testCal.timeInMillis < earliestInMonth) {
                                    earliestInMonth = testCal.timeInMillis
                                }
                            }
                        }
                        if (earliestInMonth != Long.MAX_VALUE) {
                            return earliestInMonth
                        }
                    }
                    now + 24 * 60 * 60 * 1000L
                }
                else -> {
                    // "DATE" - e.g. on the 20th of every month
                    val targetDay = alarm.monthlyDates.split(",").firstOrNull()?.trim()?.toIntOrNull()
                        ?: baseCal.get(Calendar.DAY_OF_MONTH)

                    for (m in 0..(120 * intervalMonths.coerceAtMost(12))) {
                        val testCal = Calendar.getInstance().apply {
                            timeInMillis = now
                            add(Calendar.MONTH, m)
                            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                            set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(maxDay))
                            set(Calendar.HOUR_OF_DAY, alarm.hour)
                            set(Calendar.MINUTE, alarm.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        val diffMonths = (testCal.get(Calendar.YEAR) * 12 + testCal.get(Calendar.MONTH)) - anchorTotalMonths
                        if (intervalMonths > 1 && (diffMonths < 0 || diffMonths % intervalMonths != 0)) continue
                        if (testCal.timeInMillis > now) {
                            return testCal.timeInMillis
                        }
                    }
                    now + 24 * 60 * 60 * 1000L
                }
            }
        }

        private fun calculateYearlyNextTrigger(alarm: Alarm, now: Long): Long {
            val baseCal = Calendar.getInstance().apply { timeInMillis = alarm.cyclicStartDate }
            val intervalYears = alarm.recurrenceInterval.coerceAtLeast(1)
            val anchorYear = baseCal.get(Calendar.YEAR)

            return when (alarm.recurrenceSubtype) {
                "DAY_OF_WEEK" -> {
                    // e.g. 3rd Tuesday of October every N years
                    val targetMonth = baseCal.get(Calendar.MONTH)
                    val ordinal = if (alarm.monthlyDayOrdinal != 0) alarm.monthlyDayOrdinal
                    else ((baseCal.get(Calendar.DAY_OF_MONTH) - 1) / 7 + 1)
                    val dayOfWeek = if (alarm.monthlyDayOfWeek != 0) alarm.monthlyDayOfWeek
                    else baseCal.get(Calendar.DAY_OF_WEEK)

                    for (y in 0..(10 * intervalYears.coerceAtMost(10))) {
                        val refCal = Calendar.getInstance().apply {
                            timeInMillis = now
                            add(Calendar.YEAR, y)
                        }
                        val targetYear = refCal.get(Calendar.YEAR)
                        val diffYears = targetYear - anchorYear
                        if (intervalYears > 1 && (diffYears < 0 || diffYears % intervalYears != 0)) continue
                        val testCal = Calendar.getInstance().apply {
                            set(Calendar.YEAR, targetYear)
                            set(Calendar.MONTH, targetMonth)
                            set(Calendar.DAY_OF_MONTH, 1)
                            set(Calendar.HOUR_OF_DAY, alarm.hour)
                            set(Calendar.MINUTE, alarm.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        val firstDow = testCal.get(Calendar.DAY_OF_WEEK)
                        val daysUntilFirst = (dayOfWeek - firstDow + 7) % 7
                        testCal.add(Calendar.DAY_OF_MONTH, daysUntilFirst)
                        if (ordinal == -1) {
                            while (testCal.get(Calendar.DAY_OF_MONTH) + 7 <= testCal.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                                testCal.add(Calendar.DAY_OF_MONTH, 7)
                            }
                        } else if (ordinal > 1) {
                            testCal.add(Calendar.DAY_OF_MONTH, (ordinal - 1) * 7)
                        }
                        if (testCal.get(Calendar.MONTH) == targetMonth && testCal.timeInMillis > now) {
                            return testCal.timeInMillis
                        }
                    }
                    now + 24 * 60 * 60 * 1000L
                }
                "SELECTED_MONTHS" -> {
                    // e.g. 20th of selected months
                    val targetDay = alarm.monthlyDates.split(",").firstOrNull()?.trim()?.toIntOrNull()
                        ?: baseCal.get(Calendar.DAY_OF_MONTH)
                    val months = alarm.getYearlyMonthsSet().sorted()
                    val targetMonths = if (months.isEmpty()) listOf(baseCal.get(Calendar.MONTH) + 1) else months

                    for (y in 0..(10 * intervalYears.coerceAtMost(10))) {
                        val refCal = Calendar.getInstance().apply {
                            timeInMillis = now
                            add(Calendar.YEAR, y)
                        }
                        val targetYear = refCal.get(Calendar.YEAR)
                        val diffYears = targetYear - anchorYear
                        if (intervalYears > 1 && (diffYears < 0 || diffYears % intervalYears != 0)) continue

                        var earliestInYear = Long.MAX_VALUE
                        for (m in targetMonths) {
                            val mZero = m - 1
                            val testCal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, targetYear)
                                set(Calendar.MONTH, mZero)
                                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                                set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(maxDay))
                                set(Calendar.HOUR_OF_DAY, alarm.hour)
                                set(Calendar.MINUTE, alarm.minute)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            if (testCal.timeInMillis > now && testCal.timeInMillis < earliestInYear) {
                                earliestInYear = testCal.timeInMillis
                            }
                        }
                        if (earliestInYear != Long.MAX_VALUE) {
                            return earliestInYear
                        }
                    }
                    now + 24 * 60 * 60 * 1000L
                }
                else -> {
                    // "DATE" - e.g. 20th October
                    val targetMonth = baseCal.get(Calendar.MONTH)
                    val targetDay = alarm.monthlyDates.split(",").firstOrNull()?.trim()?.toIntOrNull()
                        ?: baseCal.get(Calendar.DAY_OF_MONTH)

                    for (y in 0..(10 * intervalYears.coerceAtMost(10))) {
                        val refCal = Calendar.getInstance().apply {
                            timeInMillis = now
                            add(Calendar.YEAR, y)
                        }
                        val targetYear = refCal.get(Calendar.YEAR)
                        val diffYears = targetYear - anchorYear
                        if (intervalYears > 1 && (diffYears < 0 || diffYears % intervalYears != 0)) continue
                        val testCal = Calendar.getInstance().apply {
                            set(Calendar.YEAR, targetYear)
                            set(Calendar.MONTH, targetMonth)
                            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                            set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(maxDay))
                            set(Calendar.HOUR_OF_DAY, alarm.hour)
                            set(Calendar.MINUTE, alarm.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        if (testCal.timeInMillis > now) {
                            return testCal.timeInMillis
                        }
                    }
                    now + 24 * 60 * 60 * 1000L
                }
            }
        }

        private fun mapToCalendarDay(dayOfWeek: Int): Int {
            return when (dayOfWeek) {
                1 -> Calendar.MONDAY
                2 -> Calendar.TUESDAY
                3 -> Calendar.WEDNESDAY
                4 -> Calendar.THURSDAY
                5 -> Calendar.FRIDAY
                6 -> Calendar.SATURDAY
                7 -> Calendar.SUNDAY
                else -> Calendar.MONDAY
            }
        }
    }
}
