package com.example.data

import org.json.JSONArray
import org.json.JSONObject

object AlarmExportImport {
    private const val EXPORT_VERSION = 1

    fun exportAlarmsToJson(alarms: List<Alarm>): String {
        val root = JSONObject()
        root.put("version", EXPORT_VERSION)
        val arr = JSONArray()
        for (alarm in alarms) {
            val obj = JSONObject().apply {
                put("label", alarm.label)
                put("hour", alarm.hour)
                put("minute", alarm.minute)
                put("isEnabled", alarm.isEnabled)
                put("alarmType", alarm.alarmType)
                put("weeklyDays", alarm.weeklyDays)
                put("cyclicIntervalDays", alarm.cyclicIntervalDays)
                put("cyclicStartDate", alarm.cyclicStartDate)
                put("soundPreset", alarm.soundPreset)
                put("customTrackUri", alarm.customTrackUri)
                put("vibrate", alarm.vibrate)
                put("volume", alarm.volume.toDouble())
                put("snoozeMinutes", alarm.snoozeMinutes)
                put("recurrenceSubtype", alarm.recurrenceSubtype)
                put("monthlyDates", alarm.monthlyDates)
                put("monthlyDayOrdinal", alarm.monthlyDayOrdinal)
                put("monthlyDayOfWeek", alarm.monthlyDayOfWeek)
                put("yearlyMonths", alarm.yearlyMonths)
                put("recurrenceInterval", alarm.recurrenceInterval)
                put("reminderEnabled", alarm.reminderEnabled)
                put("reminderMinutes", alarm.reminderMinutes)
                put("skippedDates", alarm.skippedDates)
                put("wakeUpAssuranceEnabled", alarm.wakeUpAssuranceEnabled)
                put("wakeUpMaxSnoozes", alarm.wakeUpMaxSnoozes)
                put("wakeUpChallengeType", alarm.wakeUpChallengeType)
                put("wakeUpMathDifficulty", alarm.wakeUpMathDifficulty)
                put("wakeUpMathCount", alarm.wakeUpMathCount)
                put("wakeUpStepsTarget", alarm.wakeUpStepsTarget)
                put("wakeUpQrCode", alarm.wakeUpQrCode)
            }
            arr.put(obj)
        }
        root.put("alarms", arr)
        return root.toString(2)
    }

    fun parseAlarmsFromJson(json: String): List<Alarm> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("alarms") ?: return emptyList()
        val result = mutableListOf<Alarm>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            result.add(
                Alarm(
                    id = 0,
                    label = obj.optString("label", ""),
                    hour = obj.optInt("hour", 7).coerceIn(0, 23),
                    minute = obj.optInt("minute", 0).coerceIn(0, 59),
                    isEnabled = obj.optBoolean("isEnabled", true),
                    alarmType = obj.optString("alarmType", "WEEKLY"),
                    weeklyDays = obj.optString("weeklyDays", ""),
                    cyclicIntervalDays = obj.optInt("cyclicIntervalDays", 3),
                    cyclicStartDate = obj.optLong("cyclicStartDate", System.currentTimeMillis()),
                    soundPreset = obj.optString("soundPreset", "High Pitch"),
                    customTrackUri = obj.optString("customTrackUri", ""),
                    vibrate = obj.optBoolean("vibrate", true),
                    volume = obj.optDouble("volume", 1.0).toFloat().coerceIn(0f, 1f),
                    snoozeMinutes = obj.optInt("snoozeMinutes", 5),
                    recurrenceSubtype = obj.optString("recurrenceSubtype", ""),
                    monthlyDates = obj.optString("monthlyDates", ""),
                    monthlyDayOrdinal = obj.optInt("monthlyDayOrdinal", 0),
                    monthlyDayOfWeek = obj.optInt("monthlyDayOfWeek", 0),
                    yearlyMonths = obj.optString("yearlyMonths", ""),
                    recurrenceInterval = obj.optInt("recurrenceInterval", 1).coerceAtLeast(1),
                    groupId = null,
                    reminderEnabled = obj.optBoolean("reminderEnabled", false),
                    reminderMinutes = obj.optInt("reminderMinutes", 30).coerceAtLeast(1),
                    skippedDates = obj.optString("skippedDates", ""),
                    wakeUpAssuranceEnabled = obj.optBoolean("wakeUpAssuranceEnabled", false),
                    wakeUpMaxSnoozes = obj.optInt("wakeUpMaxSnoozes", 3).coerceIn(0, 10),
                    wakeUpChallengeType = obj.optString("wakeUpChallengeType", "QR"),
                    wakeUpMathDifficulty = obj.optString("wakeUpMathDifficulty", "MEDIUM"),
                    wakeUpMathCount = obj.optInt("wakeUpMathCount", 3).coerceIn(1, 5),
                    wakeUpStepsTarget = obj.optInt("wakeUpStepsTarget", 25).coerceIn(10, 200),
                    wakeUpQrCode = obj.optString("wakeUpQrCode", "")
                )
            )
        }
        return result
    }

    fun isDuplicate(candidate: Alarm, existing: List<Alarm>): Boolean {
        return existing.any { e ->
            e.hour == candidate.hour &&
                e.minute == candidate.minute &&
                e.alarmType == candidate.alarmType &&
                e.weeklyDays == candidate.weeklyDays &&
                e.cyclicIntervalDays == candidate.cyclicIntervalDays &&
                e.recurrenceSubtype == candidate.recurrenceSubtype &&
                e.monthlyDates == candidate.monthlyDates &&
                e.yearlyMonths == candidate.yearlyMonths &&
                e.recurrenceInterval == candidate.recurrenceInterval
        }
    }
}
