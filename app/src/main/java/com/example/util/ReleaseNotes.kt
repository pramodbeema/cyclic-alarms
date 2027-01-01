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
                versionName = pkg.versionName ?: "2.9.3",
                versionCode = PackageInfoCompat.getLongVersionCode(pkg)
            )
        } catch (_: Exception) {
            AppVersionInfo(versionName = "2.9.3", versionCode = 2027010101L)
        }
    }

    val all: List<ReleaseNoteEntry> = listOf(
        ReleaseNoteEntry(
            versionName = "2.9.3",
            versionCode = 2027010101L,
            title = "v2.9.3",
            badge = "Latest",
            items = listOf(
                "🔤" to "Character Encoding Fix — repaired corrupted UTF-8 characters (bullets, dashes, checkmarks, and non-Latin text) across all 11 languages, including the About description",
                "🎚️" to "Dedicated World Clock Slider Page — opened from a button inside the World Clock tab with a pinned -12h to +12h slider, custom Date & Time picker, quick-jump chips, Day/Night pills, and simultaneous date & day-change previews across all selected countries",
                "🧩" to "Modern Adaptive Clock Widgets — fixed dynamic text scaling on resize, renamed 'World Clock: Home' to 'Clock: Home', added stacked Dual layout switching, and introduced 3 new widgets: Clock: Minimal, Clock: Stacked, and World Clock: Trio",
                "📝" to "README Changelog — moved the Changelog to the very top of the README with the latest v2.9.3 release notes"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.9.2",
            versionCode = 2026123003L,
            title = "v2.9.2",
            badge = "v2.9.2",
            items = listOf(
                "🛡️" to "Wake-Up Assurance Mode — optional per-alarm mode (off by default) that ensures you wake up completely before completing an alarm",
                "💤" to "Configurable Snooze Cap & Interval — set max snoozes (0–10) and snooze interval per alarm; snoozes stay inside the original alarm session",
                "📷" to "QR Code Scan Challenge (Recommended & Strongest) — offline CameraX + ZXing QR scanner to register a code placed in another room",
                "🧮" to "Math & Steps Challenges — solve configurable arithmetic problems (Easy/Medium/Hard) or walk a target number of steps (with accelerometer fallback)",
                "🔀" to "Independent Concurrent Alarm Sessions — overlapping alarms ring and persist independently across device restarts without interfering with each other"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.9.1",
            versionCode = 2026123002L,
            title = "v2.9.1",
            badge = "v2.9.1",
            items = listOf(
                "🎚️" to "World Clock Time Converter Slider — slide across -12h to +12h in 15-minute steps to compare shifted times, dates, and time differences across Home and all selected countries simultaneously (inspired by Samsung Clock)",
                "🔄" to "Live Preview Mode & Quick Reset — displays a clear PREVIEW offset badge while scrubbing, hides seconds for clean readability, and resets to live ticking time with one tap"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.9",
            versionCode = 2026123001L,
            title = "v2.9",
            badge = "v2.9",
            items = listOf(
                "🌍" to "World Clock Tab — added a dedicated World Clock tab to the floating island to view your home country and selected countries' live times offline",
                "⚙️" to "Streamlined Settings Placement — moved Settings out of the island into the top bar across every tab so navigation stays compact and spacious",
                "🧩" to "Three World Clock Widgets — choose from Home Country only, Selected Country only, or Dual (Home & Selected) live home screen widgets",
                "➕" to "Fixed Add Alarm Button — pinned the Add Alarm button at the top of the Alarms tab so it stays accessible while scrolling",
                "♾️" to "Unlimited Timers & Stopwatches — removed the 5-timer limit and added support for creating unlimited named stopwatches with independent laps",
                "🧈" to "Smooth Scrolling Fix — eliminated bottom-of-list jerking and unexpected upward repositioning when scrolling"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.8",
            versionCode = 2026122801L,
            title = "v2.8",
            badge = "v2.8",
            items = listOf(
                "📁" to "Alarm Group Isolation — alarms added to a group now appear only inside that group, keeping the main alarm list clean and clutter-free",
                "🗑️" to "Deleted Alarm History — history entries for deleted alarms now show a clear DELETED badge and 'Alarm no longer exists' label",
                "🔔" to "Upcoming Alarm Controls — configure pre-alarm reminder notifications (default 30 min) with a direct 'Skip This Occurrence' notification action",
                "⏭️" to "Turn Off Next-Time Option — manually disabling a recurring alarm now offers a Samsung Clock–style option to skip just the next occurrence and turn back on automatically",
                "🔄" to "Improved In-App Updater — added redirect handling, highest-version fallback, and direct HTTP streaming download fallback when DownloadManager is unavailable",
                "📎" to "Feedback Attachments — attach images and videos when submitting bug reports, feedback, or feature requests, and share them directly via email or other apps",
                "ℹ️" to "Dynamic About Version — About subtitle now always reflects the actual installed app version across all 11 languages"
            )
        ),
        ReleaseNoteEntry(
            versionName = "2.7",
            versionCode = 2026122101L,
            title = "v2.7",
            badge = "v2.7",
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
