package com.example.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class WorldClockZone(
    val zoneId: String,
    val city: String,
    val country: String,
    val flag: String = ""
) {
    val displayTitle: String
        get() = if (flag.isNotBlank()) "$flag $city" else city

    val subtitle: String
        get() = if (country.isNotBlank()) "$country • $zoneId" else zoneId
}

object WorldClockPrefs {
    private const val PREFS_NAME = "alarm_settings"
    private const val KEY_HOME_ZONE_ID = "world_clock_home_zone_id"
    private const val KEY_HOME_CITY = "world_clock_home_city"
    private const val KEY_HOME_COUNTRY = "world_clock_home_country"
    private const val KEY_HOME_FLAG = "world_clock_home_flag"
    private const val KEY_SELECTED_ZONES = "world_clock_selected_zones"

    fun getDeviceDefaultZone(): WorldClockZone {
        val tz = TimeZone.getDefault()
        val id = tz.id
        val matched = WorldClockCatalog.findByZoneId(id)
        if (matched != null) return matched
        val city = id.substringAfterLast('/').replace('_', ' ')
        val region = id.substringBefore('/', "").replace('_', ' ')
        return WorldClockZone(zoneId = id, city = city, country = region, flag = "🌐")
    }

    fun hasCustomHomeZone(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_HOME_ZONE_ID, null).isNullOrBlank()
    }

    fun getHomeZone(context: Context): WorldClockZone {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedId = prefs.getString(KEY_HOME_ZONE_ID, null)
        if (savedId.isNullOrBlank()) {
            return getDeviceDefaultZone()
        }
        val city = prefs.getString(KEY_HOME_CITY, null)
            ?: savedId.substringAfterLast('/').replace('_', ' ')
        val country = prefs.getString(KEY_HOME_COUNTRY, "") ?: ""
        val flag = prefs.getString(KEY_HOME_FLAG, "🌐") ?: "🌐"
        return WorldClockZone(zoneId = savedId, city = city, country = country, flag = flag)
    }

    fun setHomeZone(context: Context, zone: WorldClockZone) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_HOME_ZONE_ID, zone.zoneId)
            .putString(KEY_HOME_CITY, zone.city)
            .putString(KEY_HOME_COUNTRY, zone.country)
            .putString(KEY_HOME_FLAG, zone.flag)
            .apply()
    }

    fun resetHomeZoneToDevice(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_HOME_ZONE_ID)
            .remove(KEY_HOME_CITY)
            .remove(KEY_HOME_COUNTRY)
            .remove(KEY_HOME_FLAG)
            .apply()
    }

    fun getSelectedZones(context: Context): List<WorldClockZone> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SELECTED_ZONES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val zoneId = obj.optString("zoneId")
                    if (zoneId.isBlank()) continue
                    val city = obj.optString("city", zoneId.substringAfterLast('/').replace('_', ' '))
                    val country = obj.optString("country", "")
                    val flag = obj.optString("flag", "🌐")
                    add(WorldClockZone(zoneId = zoneId, city = city, country = country, flag = flag))
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSelectedZones(context: Context, zones: List<WorldClockZone>) {
        val arr = JSONArray()
        zones.forEach { z ->
            arr.put(
                JSONObject().apply {
                    put("zoneId", z.zoneId)
                    put("city", z.city)
                    put("country", z.country)
                    put("flag", z.flag)
                }
            )
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SELECTED_ZONES, arr.toString()).apply()
    }
}

object WorldClockCatalog {
    val popularZones: List<WorldClockZone> = listOf(
        WorldClockZone("Asia/Kolkata", "New Delhi / Mumbai", "India", "🇮🇳"),
        WorldClockZone("America/New_York", "New York", "United States", "🇺🇸"),
        WorldClockZone("America/Chicago", "Chicago", "United States", "🇺🇸"),
        WorldClockZone("America/Denver", "Denver", "United States", "🇺🇸"),
        WorldClockZone("America/Los_Angeles", "Los Angeles", "United States", "🇺🇸"),
        WorldClockZone("America/Anchorage", "Anchorage", "United States", "🇺🇸"),
        WorldClockZone("Pacific/Honolulu", "Honolulu", "United States", "🇺🇸"),
        WorldClockZone("America/Toronto", "Toronto", "Canada", "🇨🇦"),
        WorldClockZone("America/Vancouver", "Vancouver", "Canada", "🇨🇦"),
        WorldClockZone("America/Mexico_City", "Mexico City", "Mexico", "🇲🇽"),
        WorldClockZone("America/Sao_Paulo", "São Paulo", "Brazil", "🇧🇷"),
        WorldClockZone("America/Argentina/Buenos_Aires", "Buenos Aires", "Argentina", "🇦🇷"),
        WorldClockZone("America/Bogota", "Bogotá", "Colombia", "🇨🇴"),
        WorldClockZone("Europe/London", "London", "United Kingdom", "🇬🇧"),
        WorldClockZone("Europe/Dublin", "Dublin", "Ireland", "🇮🇪"),
        WorldClockZone("Europe/Paris", "Paris", "France", "🇫🇷"),
        WorldClockZone("Europe/Berlin", "Berlin", "Germany", "🇩🇪"),
        WorldClockZone("Europe/Madrid", "Madrid", "Spain", "🇪🇸"),
        WorldClockZone("Europe/Rome", "Rome", "Italy", "🇮🇹"),
        WorldClockZone("Europe/Amsterdam", "Amsterdam", "Netherlands", "🇳🇱"),
        WorldClockZone("Europe/Zurich", "Zurich", "Switzerland", "🇨🇭"),
        WorldClockZone("Europe/Stockholm", "Stockholm", "Sweden", "🇸🇪"),
        WorldClockZone("Europe/Warsaw", "Warsaw", "Poland", "🇵🇱"),
        WorldClockZone("Europe/Athens", "Athens", "Greece", "🇬🇷"),
        WorldClockZone("Europe/Istanbul", "Istanbul", "Turkey", "🇹🇷"),
        WorldClockZone("Europe/Moscow", "Moscow", "Russia", "🇷🇺"),
        WorldClockZone("Africa/Cairo", "Cairo", "Egypt", "🇪🇬"),
        WorldClockZone("Africa/Lagos", "Lagos", "Nigeria", "🇳🇬"),
        WorldClockZone("Africa/Johannesburg", "Johannesburg", "South Africa", "🇿🇦"),
        WorldClockZone("Africa/Nairobi", "Nairobi", "Kenya", "🇰🇪"),
        WorldClockZone("Asia/Dubai", "Dubai", "UAE", "🇦🇪"),
        WorldClockZone("Asia/Riyadh", "Riyadh", "Saudi Arabia", "🇸🇦"),
        WorldClockZone("Asia/Tehran", "Tehran", "Iran", "🇮🇷"),
        WorldClockZone("Asia/Karachi", "Karachi", "Pakistan", "🇵🇰"),
        WorldClockZone("Asia/Colombo", "Colombo", "Sri Lanka", "🇱🇰"),
        WorldClockZone("Asia/Dhaka", "Dhaka", "Bangladesh", "🇧🇩"),
        WorldClockZone("Asia/Kathmandu", "Kathmandu", "Nepal", "🇳🇵"),
        WorldClockZone("Asia/Bangkok", "Bangkok", "Thailand", "🇹🇭"),
        WorldClockZone("Asia/Jakarta", "Jakarta", "Indonesia", "🇮🇩"),
        WorldClockZone("Asia/Singapore", "Singapore", "Singapore", "🇸🇬"),
        WorldClockZone("Asia/Kuala_Lumpur", "Kuala Lumpur", "Malaysia", "🇲🇾"),
        WorldClockZone("Asia/Manila", "Manila", "Philippines", "🇵🇭"),
        WorldClockZone("Asia/Hong_Kong", "Hong Kong", "China", "🇭🇰"),
        WorldClockZone("Asia/Shanghai", "Beijing / Shanghai", "China", "🇨🇳"),
        WorldClockZone("Asia/Taipei", "Taipei", "Taiwan", "🇹🇼"),
        WorldClockZone("Asia/Seoul", "Seoul", "South Korea", "🇰🇷"),
        WorldClockZone("Asia/Tokyo", "Tokyo", "Japan", "🇯🇵"),
        WorldClockZone("Australia/Perth", "Perth", "Australia", "🇦🇺"),
        WorldClockZone("Australia/Sydney", "Sydney", "Australia", "🇦🇺"),
        WorldClockZone("Australia/Melbourne", "Melbourne", "Australia", "🇦🇺"),
        WorldClockZone("Pacific/Auckland", "Auckland", "New Zealand", "🇳🇿"),
        WorldClockZone("UTC", "UTC", "Coordinated Universal Time", "🌐")
    )

    private val byIdMap: Map<String, WorldClockZone> by lazy {
        popularZones.associateBy { it.zoneId }
    }

    fun findByZoneId(zoneId: String): WorldClockZone? {
        byIdMap[zoneId]?.let { return it }
        // Common JVM alias for India
        if (zoneId == "Asia/Calcutta") return byIdMap["Asia/Kolkata"]
        return null
    }

    fun search(query: String): List<WorldClockZone> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return popularZones

        val popularMatches = popularZones.filter {
            it.city.lowercase(Locale.ROOT).contains(q) ||
                it.country.lowercase(Locale.ROOT).contains(q) ||
                it.zoneId.lowercase(Locale.ROOT).contains(q)
        }
        val popularIds = popularMatches.map { it.zoneId }.toSet()

        val otherMatches = TimeZone.getAvailableIDs()
            .asSequence()
            .filter { it.contains('/') && !it.startsWith("Etc/") && it !in popularIds }
            .filter { it.lowercase(Locale.ROOT).contains(q) }
            .take(40)
            .map { id ->
                WorldClockZone(
                    zoneId = id,
                    city = id.substringAfterLast('/').replace('_', ' '),
                    country = id.substringBefore('/').replace('_', ' '),
                    flag = "🌐"
                )
            }
            .toList()

        return popularMatches + otherMatches
    }

    fun formatTime(zoneId: String, timeFormat: String, includeSeconds: Boolean = true, nowMs: Long = System.currentTimeMillis()): String {
        val pattern = when {
            timeFormat == "24H" && includeSeconds -> "HH:mm:ss"
            timeFormat == "24H" -> "HH:mm"
            includeSeconds -> "hh:mm:ss a"
            else -> "hh:mm a"
        }
        val fmt = SimpleDateFormat(pattern, Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone(zoneId)
        }
        return fmt.format(Date(nowMs)).uppercase(Locale.getDefault())
    }

    fun formatDate(zoneId: String, nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone(zoneId)
        }
        return fmt.format(Date(nowMs))
    }

    fun formatOffsetLabel(zoneId: String, nowMs: Long = System.currentTimeMillis()): String {
        val tz = TimeZone.getTimeZone(zoneId)
        val offsetMs = tz.getOffset(nowMs)
        val sign = if (offsetMs >= 0) "+" else "-"
        val totalMin = abs(offsetMs) / 60_000
        val h = totalMin / 60
        val m = totalMin % 60
        return String.format(Locale.ROOT, "UTC%s%02d:%02d", sign, h, m)
    }

    fun formatDiffFromHome(zoneId: String, homeZoneId: String, nowMs: Long = System.currentTimeMillis()): String {
        val tz = TimeZone.getTimeZone(zoneId)
        val homeTz = TimeZone.getTimeZone(homeZoneId)
        val diffMin = (tz.getOffset(nowMs) - homeTz.getOffset(nowMs)) / 60_000
        if (diffMin == 0) return "Same time"
        val sign = if (diffMin > 0) "+" else "-"
        val absMin = abs(diffMin)
        val h = absMin / 60
        val m = absMin % 60
        return when {
            h > 0 && m > 0 -> "$sign${h}h ${m}m"
            h > 0 -> "$sign${h}h"
            else -> "$sign${m}m"
        }
    }

    fun relativeDayLabel(zoneId: String, homeZoneId: String, nowMs: Long = System.currentTimeMillis()): String {
        val homeCal = Calendar.getInstance(TimeZone.getTimeZone(homeZoneId)).apply { timeInMillis = nowMs }
        val targetCal = Calendar.getInstance(TimeZone.getTimeZone(zoneId)).apply { timeInMillis = nowMs }
        val homeKey = homeCal.get(Calendar.YEAR) * 1000 + homeCal.get(Calendar.DAY_OF_YEAR)
        val targetKey = targetCal.get(Calendar.YEAR) * 1000 + targetCal.get(Calendar.DAY_OF_YEAR)
        return when {
            targetKey == homeKey -> "Today"
            targetKey > homeKey -> "Tomorrow"
            else -> "Yesterday"
        }
    }

    fun relativeDayDelta(zoneId: String, baseMs: Long, targetMs: Long): Int {
        val tz = TimeZone.getTimeZone(zoneId)
        val baseCal = Calendar.getInstance(tz).apply { timeInMillis = baseMs }
        val targetCal = Calendar.getInstance(tz).apply { timeInMillis = targetMs }
        val baseKey = baseCal.get(Calendar.YEAR) * 1000 + baseCal.get(Calendar.DAY_OF_YEAR)
        val targetKey = targetCal.get(Calendar.YEAR) * 1000 + targetCal.get(Calendar.DAY_OF_YEAR)
        return when {
            targetKey > baseKey -> 1
            targetKey < baseKey -> -1
            else -> 0
        }
    }

    fun getHourOfDay(zoneId: String, nowMs: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone(zoneId)).apply { timeInMillis = nowMs }
        return cal.get(Calendar.HOUR_OF_DAY)
    }
}
