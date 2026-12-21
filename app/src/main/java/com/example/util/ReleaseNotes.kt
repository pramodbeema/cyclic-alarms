package com.example.util

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat

data class AppVersionInfo(
    val versionName: String,
    val versionCode: Long
)

data class ReleaseNoteEntry(
    val versionName: String,
    val versionCode: Long,
    val title: String,
    val badge: String,
    val items: List<Pair<String, String>>
)

object ReleaseNotes {
    fun getInstalledVersion(context: Context): AppVersionInfo {
        return try {
            val pkg = context.packageManager.getPackageInfo(context.packageName, 0)
            AppVersionInfo(
                versionName = pkg.versionName ?: "2.7",
                versionCode = PackageInfoCompat.getLongVersionCode(pkg)
            )
        } catch (_: Exception) {
            AppVersionInfo(versionName = "2.7", versionCode = 2026122101L)
        }
    }

    val all: List<ReleaseNoteEntry> = listOf(
        ReleaseNoteEntry(
            versionName = "2.7",
            versionCode = 2026122101L,
            title = "v2.7",
            badge = "Latest",
            items = listOf(
                "⏭️" to "Skip Upcoming Occurrences — skip the next 1, 2, 3, or any number of consecutive occurrences for Daily, Cyclic, Weekly, Monthly, and Yearly alarms without changing their schedule, plus restore skipped dates anytime",
                "🔄" to "Improved Update Flow — shows installed version, latest version, source (F-Droid), live download progress, and APK integrity validation before installing",
                "⚡" to "Seamless Permission Resume — automatically resumes APK installation when returning from Android 'Install unknown apps' settings with no app restart needed",
                "📝" to "Dynamic Version & Release Notes — What's New and Settings → About now always reflect the actual installed version and latest changelog"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.6",
            versionCode = 2026121801L,
            title = "v2.6",
            badge = "v2.6",
            items = listOf(
                "📁" to "Alarm Groups — create, rename, delete, and toggle entire alarm groups with dedicated group details pages",
                "☑️" to "Bulk Alarm Management — long-press inside a group to multi-select alarms for bulk sound, vibration, ringtone, enable/disable, move, or delete actions",
                "🔔" to "Reminder Notifications — configurable pre-alarm reminder alerts (default 30 min before) for alarms and groups",
                "📤" to "JSON Export & Import — export selected alarms and re-import them later with a duplicate-alarm warning gate",
                "↩️" to "Global Back Navigation — consistent system back button and edge-swipe support across all nested screens"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.5",
            versionCode = 2026121701L,
            title = "v2.5",
            badge = "v2.5",
            items = listOf(
                "🧩" to "Layout & Stability Polish — refined card spacing, widget/tile sync, and reliability improvements"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.4",
            versionCode = 2026121501L,
            title = "v2.4",
            badge = "v2.4",
            items = listOf(
                "🛠️" to "Maintenance & F-Droid Polish — improved update compatibility and bug fixes"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.3",
            versionCode = 2026120802L,
            title = "v2.3",
            badge = "v2.3",
            items = listOf(
                "🔄" to "F-Droid Update Checker — check for updates in Settings or automatically on launch",
                "⬇️" to "Optional Auto-Download — automatically fetch new F-Droid APKs and prompt to install",
                "🎨" to "Card & Navigation Polish — distinct card colors, contrasting sound chips, tap-to-edit & auto-hide bar"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.1",
            versionCode = 2026120801L,
            title = "v2.1",
            badge = "v2.1",
            items = listOf(
                "✨" to "What's New Screen — shown immediately after install or update before requesting permissions",
                "🔁" to "Every N Weeks / Months / Years — configure custom N-week, N-month, and N-year alarm intervals",
                "⚙️" to "Grouped Settings — organized cleanly into General, Appearance, Timers & Alerts, Permissions, and About",
                "📦" to "F-Droid Update Info — added note explaining F-Droid signing and publishing delays"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.0",
            versionCode = 2026120301L,
            title = "v2.0",
            badge = "v2.0",
            items = listOf(
                "🏝️" to "Floating Island Navigation — sleek icon-only pill bar at the bottom for a cleaner layout",
                "🌫️" to "Intuitive Scroll Soft-Blur — subtle bottom fade effect whenever more content is available below",
                "✨" to "Cleaner Interval Badge — simplified cyclic alarm labels from 'CYCLIC · EVERY 3D' to 'EVERY 3D'"
            )
        )
    )

    fun forVersion(versionName: String): ReleaseNoteEntry {
        return all.firstOrNull { it.versionName == versionName } ?: all.first()
    }
}
